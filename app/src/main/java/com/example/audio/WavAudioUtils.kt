package com.example.audio

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.min

data class PcmInfo(
    val sampleRate: Int,
    val channels: Int,
    val bitsPerSample: Int,
    val dataOffset: Long,
    val dataSize: Long
)

/**
 * Disk-streaming utilities for RIFF/WAVE parsing, mono 16-bit resampling,
 * header finalization, and waveform peak extraction without loading full 20,000-word audio in RAM.
 */
object WavAudioUtils {
    private const val WAVE_HEADER_SIZE = 44

    fun parseWavInfo(file: File): PcmInfo? {
        if (!file.exists() || file.length() < WAVE_HEADER_SIZE) return null
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val header = ByteArray(12)
                if (raf.read(header) != 12) return null
                val riff = String(header, 0, 4, Charsets.US_ASCII)
                val wave = String(header, 8, 4, Charsets.US_ASCII)
                if (riff != "RIFF" || wave != "WAVE") return null

                var sampleRate = 24000
                var channels = 1
                var bitsPerSample = 16
                var dataOffset = -1L
                var dataSize = 0L

                val chunkHeader = ByteArray(8)
                while (raf.filePointer + 8 <= raf.length()) {
                    raf.readFully(chunkHeader)
                    val chunkId = String(chunkHeader, 0, 4, Charsets.US_ASCII)
                    val chunkSize = ByteBuffer.wrap(chunkHeader, 4, 4)
                        .order(ByteOrder.LITTLE_ENDIAN)
                        .int.toLong() and 0xFFFFFFFFL

                    when (chunkId) {
                        "fmt " -> {
                            val fmtBytes = ByteArray(min(chunkSize.toInt(), 64))
                            raf.readFully(fmtBytes)
                            if (fmtBytes.size >= 16) {
                                val bb = ByteBuffer.wrap(fmtBytes).order(ByteOrder.LITTLE_ENDIAN)
                                val audioFormat = bb.short.toInt() and 0xFFFF
                                if (audioFormat != 1 && audioFormat != 65534) return null
                                channels = bb.short.toInt() and 0xFFFF
                                sampleRate = bb.int
                                bb.int // byteRate
                                bb.short // blockAlign
                                bitsPerSample = bb.short.toInt() and 0xFFFF
                            }
                            val remaining = chunkSize - fmtBytes.size
                            if (remaining > 0) raf.seek(raf.filePointer + remaining)
                        }
                        "data" -> {
                            dataOffset = raf.filePointer
                            dataSize = min(chunkSize, raf.length() - dataOffset)
                            break
                        }
                        else -> {
                            val skip = chunkSize + (chunkSize and 1L)
                            raf.seek((raf.filePointer + skip).coerceAtMost(raf.length()))
                        }
                    }
                }

                if (dataOffset < 0 || dataSize <= 0 || channels <= 0 || bitsPerSample != 16) {
                    null
                } else {
                    PcmInfo(sampleRate, channels, bitsPerSample, dataOffset, dataSize)
                }
            }
        }.getOrNull()
    }

    /**
     * Checks if bytes begin with RIFF/WAVE header. If so parses it; otherwise assumes raw 16-bit mono PCM at fallbackRate.
     */
    fun writeAudioBytesAsWav(bytes: ByteArray, destination: File, fallbackSampleRate: Int = 24_000) {
        if (bytes.size >= 12 &&
            String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" &&
            String(bytes, 8, 4, Charsets.US_ASCII) == "WAVE"
        ) {
            destination.writeBytes(bytes)
        } else {
            FileOutputStream(destination).use { fos ->
                fos.write(buildWavHeader(bytes.size.toLong(), fallbackSampleRate, 1, 16))
                fos.write(bytes)
            }
        }
    }

    fun buildWavHeader(
        pcmDataSize: Long,
        sampleRate: Int,
        channels: Int = 1,
        bitsPerSample: Int = 16
    ): ByteArray {
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)
        val totalDataLen = pcmDataSize + 36L
        return ByteBuffer.allocate(WAVE_HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalDataLen.coerceAtMost(0xFFFFFFFFL).toInt())
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // Subchunk1Size for PCM
            putShort(1) // PCM format
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcmDataSize.coerceAtMost(0xFFFFFFFFL).toInt())
        }.array()
    }

    fun finalizeWavHeader(wavFile: File, sampleRate: Int, channels: Int = 1, bitsPerSample: Int = 16) {
        val pcmSize = (wavFile.length() - WAVE_HEADER_SIZE).coerceAtLeast(0L)
        RandomAccessFile(wavFile, "rw").use { raf ->
            raf.seek(0)
            raf.write(buildWavHeader(pcmSize, sampleRate, channels, bitsPerSample))
        }
    }

    /**
     * Reads a chunk WAV file, converts to 16-bit mono PCM at targetSampleRate, and invokes onPcmSamples incrementally.
     */
    fun streamNormalizedMonoPcm(
        wavFile: File,
        targetSampleRate: Int,
        onPcmSamples: (ShortArray, Int) -> Unit
    ): Long {
        val info = parseWavInfo(wavFile) ?: return 0L
        val frameBytes = info.channels * 2
        val maxReadFrames = 4096
        val byteBuffer = ByteArray(maxReadFrames * frameBytes)

        var totalTargetSamples = 0L
        val ratio = info.sampleRate.toDouble() / targetSampleRate.toDouble()
        var srcPos = 0.0
        var prevSample = 0f

        FileInputStream(wavFile).use { fis ->
            var skipped = 0L
            while (skipped < info.dataOffset) {
                val n = fis.skip(info.dataOffset - skipped)
                if (n <= 0) break
                skipped += n
            }

            var remaining = info.dataSize
            while (remaining > 0) {
                val toRead = min(byteBuffer.size.toLong(), remaining).toInt()
                val read = fis.read(byteBuffer, 0, toRead)
                if (read <= 0) break
                remaining -= read

                val frames = read / frameBytes
                if (frames == 0) continue

                val monoSamples = ShortArray(frames)
                for (f in 0 until frames) {
                    val base = f * frameBytes
                    if (info.channels == 1) {
                        val lo = byteBuffer[base].toInt() and 0xFF
                        val hi = byteBuffer[base + 1].toInt()
                        monoSamples[f] = ((hi shl 8) or lo).toShort()
                    } else {
                        var sum = 0
                        for (c in 0 until info.channels) {
                            val idx = base + c * 2
                            val lo = byteBuffer[idx].toInt() and 0xFF
                            val hi = byteBuffer[idx + 1].toInt()
                            sum += ((hi shl 8) or lo).toShort().toInt()
                        }
                        monoSamples[f] = (sum / info.channels).toShort()
                    }
                }

                if (info.sampleRate == targetSampleRate) {
                    onPcmSamples(monoSamples, frames)
                    totalTargetSamples += frames
                } else {
                    // Linear interpolation resampling across chunk boundary
                    val estimatedOut = ((frames / ratio).toInt() + 8).coerceAtLeast(8)
                    val out = ShortArray(estimatedOut)
                    var outCount = 0
                    while (srcPos < frames) {
                        val idx0 = srcPos.toInt()
                        val frac = (srcPos - idx0).toFloat()
                        val s0 = if (idx0 == 0 && srcPos < 0.0) prevSample else monoSamples[idx0].toFloat()
                        val s1 = if (idx0 + 1 < frames) monoSamples[idx0 + 1].toFloat() else s0
                        val interp = (s0 + (s1 - s0) * frac).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        if (outCount >= out.size) {
                            onPcmSamples(out, outCount)
                            totalTargetSamples += outCount
                            outCount = 0
                        }
                        out[outCount++] = interp.toShort()
                        srcPos += ratio
                    }
                    if (outCount > 0) {
                        onPcmSamples(out, outCount)
                        totalTargetSamples += outCount
                    }
                    srcPos -= frames
                    prevSample = monoSamples[frames - 1].toFloat()
                }
            }
        }
        return totalTargetSamples
    }

    /**
     * Writes silence padding between paragraphs/chunks (natural breathing pause).
     */
    fun generateSilenceSamples(durationMs: Int, sampleRate: Int): ShortArray {
        val count = ((sampleRate * durationMs) / 1000).coerceAtLeast(0)
        return ShortArray(count)
    }

    fun shortsToLittleEndianBytes(samples: ShortArray, count: Int, out: ByteArray) {
        for (i in 0 until count) {
            val s = samples[i].toInt()
            out[i * 2] = (s and 0xFF).toByte()
            out[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
        }
    }

    /**
     * Compresses an amplitude bucket list down to a fixed target bar count (0f..1f) CSV string.
     */
    fun normalizeAndSerializePeaks(rawPeaks: List<Float>, targetBars: Int = 84): String {
        if (rawPeaks.isEmpty()) {
            return List(targetBars) { 0.25f }.joinToString(",") { String.format("%.2f", it) }
        }
        val bucketed = FloatArray(targetBars)
        for (i in 0 until targetBars) {
            val start = (i * rawPeaks.size) / targetBars
            val end = (((i + 1) * rawPeaks.size) / targetBars).coerceAtLeast(start + 1).coerceAtMost(rawPeaks.size)
            var peak = 0f
            for (j in start until end) {
                val v = abs(rawPeaks[j])
                if (v > peak) peak = v
            }
            bucketed[i] = peak
        }
        val maxPeak = bucketed.maxOrNull()?.takeIf { it > 0.001f } ?: 1f
        return bucketed.joinToString(",") { v ->
            val norm = (v / maxPeak).coerceIn(0.08f, 1.0f)
            String.format("%.2f", norm)
        }
    }

    fun parsePeaksCsv(csv: String): List<Float> {
        if (csv.isBlank()) return emptyList()
        return csv.split(",").mapNotNull { it.trim().toFloatOrNull()?.coerceIn(0.05f, 1f) }
    }
}
