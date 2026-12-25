package com.example.tts

import android.util.Log
import com.example.audio.StreamingMp3Encoder
import com.example.audio.TextChunker
import com.example.audio.WavAudioUtils
import com.example.data.VoxForgeRepository
import com.example.data.local.AudioExportEntity
import com.example.data.local.AudioExportFormat
import com.example.data.local.VoiceEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

private const val TAG = "SynthesisCoordinator"

class SpeechSynthesisCoordinator(
    private val repository: VoxForgeRepository,
    private val offlineEngine: OfflineTtsEngine,
    private val geminiEngine: GeminiTtsEngine
) {
    private val _jobState = MutableStateFlow<SynthesisJobState>(SynthesisJobState.Idle)
    val jobState: StateFlow<SynthesisJobState> = _jobState.asStateFlow()

    fun resetState() {
        _jobState.value = SynthesisJobState.Idle
    }

    suspend fun synthesizeAndExport(request: ExportRequest): AudioExportEntity? =
        withContext(Dispatchers.IO) {
            val startTime = System.currentTimeMillis()
            val fileStore = repository.fileStore

            // Tune chunk sizes per engine so both 20,000-word offline & cloud jobs complete reliably.
            val maxChunkChars = if (request.voice.engine == VoiceEngine.AI) 1_100 else 2_800
            val maxChunkWords = if (request.voice.engine == VoiceEngine.AI) 180 else 420

            val chunks = TextChunker.splitIntoChunks(
                text = request.text,
                maxChunkChars = maxChunkChars,
                maxChunkWords = maxChunkWords
            )
            if (chunks.isEmpty()) {
                _jobState.value = SynthesisJobState.Error(
                    message = "Please enter or import script text before rendering.",
                    canFallbackOffline = false
                )
                return@withContext null
            }

            val totalWords = chunks.sumOf { it.wordCount }
            val targetSampleRate = when (request.format) {
                AudioExportFormat.MP3 -> ExportPresets.mp3Presets
                    .firstOrNull { it.bitrateKbps == request.mp3BitrateKbps }?.sampleRateHz ?: 24_000
                AudioExportFormat.WAV -> request.wavSampleRateHz
            }
            val qualityLabel = when (request.format) {
                AudioExportFormat.MP3 -> "${request.mp3BitrateKbps} kbps"
                AudioExportFormat.WAV -> String.format(
                    "%.2f kHz PCM",
                    request.wavSampleRateHz / 1000f
                ).replace(".00 ", " ")
            }

            val outputFile = fileStore.createExportFile(
                baseName = request.fileNameBase.ifBlank { request.title },
                extension = request.format.extension
            )
            val tempChunkFiles = mutableListOf<File>()
            val rawPeakBuckets = mutableListOf<Float>()
            val recentLevels = ArrayDeque<Float>()
            var totalSamplesWritten = 0L

            var mp3Encoder: StreamingMp3Encoder? = null
            var wavStream: BufferedOutputStream? = null

            _jobState.value = SynthesisJobState.Preparing(
                totalChunks = chunks.size,
                statusLabel = "Preparing ${chunks.size} segments for ${request.format.label} mastering…"
            )

            try {
                // Initialize target audio writer directly on disk so RAM stays tiny even for 2-hour books.
                if (request.format == AudioExportFormat.MP3) {
                    mp3Encoder = StreamingMp3Encoder(
                        outputFile = outputFile,
                        sampleRateHz = targetSampleRate,
                        bitrateKbps = request.mp3BitrateKbps,
                        title = request.title
                    )
                } else {
                    wavStream = BufferedOutputStream(FileOutputStream(outputFile), 64 * 1024).apply {
                        // Reserve 44-byte placeholder header; rewritten cleanly at end via RandomAccessFile.
                        write(WavAudioUtils.buildWavHeader(0L, targetSampleRate, 1, 16))
                    }
                }

                val silencePause = WavAudioUtils.generateSilenceSamples(
                    durationMs = 260,
                    sampleRate = targetSampleRate
                )
                var pcmByteScratch = ByteArray(16384)

                for ((idx, chunk) in chunks.withIndex()) {
                    currentCoroutineContext().ensureActive()

                    val chunkFile = File(fileStore.cacheDir, "chunk_${System.currentTimeMillis()}_$idx.wav")
                    tempChunkFiles.add(chunkFile)

                    val elapsedBefore = System.currentTimeMillis() - startTime
                    val pctBefore = idx.toFloat() / chunks.size.toFloat()
                    val etaBefore = if (idx > 0 && pctBefore > 0.01f) {
                        ((elapsedBefore / pctBefore) * (1f - pctBefore)).toLong()
                    } else 0L

                    _jobState.value = SynthesisJobState.Synthesizing(
                        currentChunk = idx + 1,
                        totalChunks = chunks.size,
                        percent = pctBefore,
                        elapsedMs = elapsedBefore,
                        etaMs = etaBefore,
                        statusLabel = if (request.voice.engine == VoiceEngine.AI) {
                            "Synthesizing segment ${idx + 1}/${chunks.size} with ${request.voice.displayName} (AI)…"
                        } else {
                            "Rendering segment ${idx + 1}/${chunks.size} offline…"
                        },
                        recentLevels = recentLevels.toList()
                    )

                    if (request.voice.engine == VoiceEngine.AI) {
                        geminiEngine.synthesizeChunkToWav(
                            text = chunk.text,
                            voiceName = request.voice.id,
                            languageCode = request.voice.localeCode,
                            speechRate = request.speechRate,
                            outputFile = chunkFile
                        )
                    } else {
                        offlineEngine.synthesizeChunkToWav(
                            text = chunk.text,
                            voiceId = request.voice.id,
                            speechRate = request.speechRate,
                            pitch = request.pitch,
                            outputFile = chunkFile
                        )
                    }

                    currentCoroutineContext().ensureActive()

                    var chunkPeak = 0f
                    var samplesInChunk = 0L
                    val writtenFromChunk = WavAudioUtils.streamNormalizedMonoPcm(
                        wavFile = chunkFile,
                        targetSampleRate = targetSampleRate
                    ) { samples, count ->
                        // Sample amplitude peaks for live meter + final waveform scrubber
                        var localPeak = 0f
                        for (i in 0 until count step 8) {
                            val amp = abs(samples[i].toInt()) / 32768f
                            if (amp > localPeak) localPeak = amp
                        }
                        if (localPeak > chunkPeak) chunkPeak = localPeak
                        rawPeakBuckets.add(localPeak)
                        samplesInChunk += count

                        if (request.format == AudioExportFormat.MP3) {
                            mp3Encoder?.encodeMonoPcm(samples, count)
                        } else {
                            val neededBytes = count * 2
                            if (pcmByteScratch.size < neededBytes) {
                                pcmByteScratch = ByteArray(neededBytes)
                            }
                            WavAudioUtils.shortsToLittleEndianBytes(samples, count, pcmByteScratch)
                            wavStream?.write(pcmByteScratch, 0, neededBytes)
                        }
                    }

                    if (writtenFromChunk == 0L) {
                        throw IllegalStateException("Could not decode audio returned for segment ${idx + 1}.")
                    }
                    totalSamplesWritten += writtenFromChunk

                    // Add a subtle natural breath pause between paragraphs/chunks.
                    if (idx < chunks.lastIndex && silencePause.isNotEmpty()) {
                        if (request.format == AudioExportFormat.MP3) {
                            mp3Encoder?.encodeMonoPcm(silencePause, silencePause.size)
                        } else {
                            val neededBytes = silencePause.size * 2
                            if (pcmByteScratch.size < neededBytes) {
                                pcmByteScratch = ByteArray(neededBytes)
                            }
                            WavAudioUtils.shortsToLittleEndianBytes(silencePause, silencePause.size, pcmByteScratch)
                            wavStream?.write(pcmByteScratch, 0, neededBytes)
                        }
                        totalSamplesWritten += silencePause.size
                    }

                    if (recentLevels.size >= 28) recentLevels.removeFirst()
                    recentLevels.addLast(chunkPeak.coerceIn(0.12f, 1.0f))

                    // Delete each temp chunk immediately after appending so disk usage stays minimal.
                    runCatching { chunkFile.delete() }
                }

                currentCoroutineContext().ensureActive()

                _jobState.value = SynthesisJobState.Encoding(
                    format = request.format,
                    percent = 0.96f,
                    statusLabel = "Finalizing ${request.format.label} master header & waveform…"
                )

                if (request.format == AudioExportFormat.MP3) {
                    mp3Encoder?.finish()
                    mp3Encoder = null
                } else {
                    wavStream?.flush()
                    wavStream?.close()
                    wavStream = null
                    WavAudioUtils.finalizeWavHeader(outputFile, targetSampleRate, 1, 16)
                }

                val durationMs = ((totalSamplesWritten * 1000L) / targetSampleRate.toLong()).coerceAtLeast(500L)
                val peaksCsv = WavAudioUtils.normalizeAndSerializePeaks(rawPeakBuckets, targetBars = 84)

                val savedExport = repository.saveExport(
                    AudioExportEntity(
                        projectId = request.projectId,
                        title = request.title.ifBlank { "Untitled Audio" },
                        fileName = outputFile.name,
                        localPath = outputFile.absolutePath,
                        downloadUri = null,
                        format = request.format.name,
                        qualityLabel = qualityLabel,
                        voiceName = request.voice.displayName,
                        voiceEngine = request.voice.engine.name,
                        durationMs = durationMs,
                        fileSizeBytes = outputFile.length(),
                        wordCount = totalWords,
                        chunkCount = chunks.size,
                        waveformPeaksCsv = peaksCsv
                    )
                )

                _jobState.value = SynthesisJobState.Completed(savedExport)
                savedExport
            } catch (e: CancellationException) {
                Log.i(TAG, "Synthesis cancelled by user")
                runCatching { mp3Encoder?.close() }
                runCatching { wavStream?.close() }
                runCatching { outputFile.delete() }
                _jobState.value = SynthesisJobState.Cancelled
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Synthesis pipeline failed", e)
                runCatching { mp3Encoder?.close() }
                runCatching { wavStream?.close() }
                runCatching { outputFile.delete() }
                _jobState.value = SynthesisJobState.Error(
                    message = e.localizedMessage ?: "Audio generation failed. Please try again.",
                    canFallbackOffline = request.voice.engine == VoiceEngine.AI
                )
                null
            } finally {
                tempChunkFiles.forEach { file ->
                    runCatching { if (file.exists()) file.delete() }
                }
            }
        }
}
