package com.example.audio

import com.example.data.local.AudioExportFormat
import kotlin.math.ceil
import kotlin.math.roundToInt

data class TextChunk(
    val index: Int,
    val text: String,
    val wordCount: Int
)

data class ScriptStats(
    val wordCount: Int,
    val characterCount: Int,
    val paragraphCount: Int,
    val estimatedDurationSeconds: Int,
    val chunkCount: Int
)

object TextChunker {
    const val RECOMMENDED_MAX_WORDS = 20_000
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val PARAGRAPH_SPLIT_REGEX = Regex("\\n\\s*\\n+")
    private val SENTENCE_SPLIT_REGEX = Regex("(?<=[.!?])\\s+")

    fun countWords(text: String): Int {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 0
        var count = 0
        var inWord = false
        for (c in trimmed) {
            if (c.isWhitespace()) {
                inWord = false
            } else if (!inWord) {
                count++
                inWord = true
            }
        }
        return count
    }

    fun computeStats(
        text: String,
        speechRate: Float = 1.0f,
        maxChunkChars: Int = 1_800
    ): ScriptStats {
        val words = countWords(text)
        val chars = text.length
        val paragraphs = if (text.isBlank()) 0 else PARAGRAPH_SPLIT_REGEX.split(text.trim()).size
        val effectiveWpm = (150f * speechRate.coerceIn(0.5f, 2.0f))
        val durationSec = if (words == 0) 0 else ((words / effectiveWpm) * 60f).roundToInt().coerceAtLeast(1)
        val chunkCount = if (words == 0) 0 else splitIntoChunks(text, maxChunkChars = maxChunkChars).size
        return ScriptStats(
            wordCount = words,
            characterCount = chars,
            paragraphCount = paragraphs,
            estimatedDurationSeconds = durationSec,
            chunkCount = chunkCount
        )
    }

    /**
     * Splits long manuscripts (20,000+ words) cleanly along paragraph and sentence boundaries
     * without ever breaking mid-word.
     */
    fun splitIntoChunks(
        text: String,
        maxChunkChars: Int = 1_800,
        maxChunkWords: Int = 280
    ): List<TextChunk> {
        val normalized = text.replace("\r\n", "\n").trim()
        if (normalized.isEmpty()) return emptyList()

        val safeMaxChars = maxChunkChars.coerceAtLeast(200)
        val safeMaxWords = maxChunkWords.coerceAtLeast(40)

        val paragraphs = PARAGRAPH_SPLIT_REGEX.split(normalized)
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val atomicSegments = mutableListOf<String>()
        for (paragraph in paragraphs) {
            if (paragraph.length <= safeMaxChars && countWords(paragraph) <= safeMaxWords) {
                atomicSegments.add(paragraph)
            } else {
                val sentences = SENTENCE_SPLIT_REGEX.split(paragraph)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                for (sentence in sentences) {
                    if (sentence.length <= safeMaxChars && countWords(sentence) <= safeMaxWords) {
                        atomicSegments.add(sentence)
                    } else {
                        atomicSegments.addAll(splitByWords(sentence, safeMaxChars, safeMaxWords))
                    }
                }
            }
        }

        val chunks = mutableListOf<TextChunk>()
        val current = StringBuilder()
        var currentWords = 0

        for (segment in atomicSegments) {
            val segWords = countWords(segment)
            val separator = if (current.isEmpty()) "" else "\n\n"
            val wouldExceedChars = current.length + separator.length + segment.length > safeMaxChars
            val wouldExceedWords = currentWords + segWords > safeMaxWords

            if (current.isNotEmpty() && (wouldExceedChars || wouldExceedWords)) {
                chunks.add(TextChunk(chunks.size, current.toString(), currentWords))
                current.clear()
                currentWords = 0
            }

            if (current.isNotEmpty()) current.append("\n\n")
            current.append(segment)
            currentWords += segWords
        }

        if (current.isNotEmpty()) {
            chunks.add(TextChunk(chunks.size, current.toString(), currentWords))
        }

        return chunks
    }

    private fun splitByWords(text: String, maxChars: Int, maxWords: Int): List<String> {
        val words = WHITESPACE_REGEX.split(text).filter { it.isNotEmpty() }
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var count = 0
        for (word in words) {
            val nextLen = if (sb.isEmpty()) word.length else sb.length + 1 + word.length
            if (sb.isNotEmpty() && (nextLen > maxChars || count + 1 > maxWords)) {
                result.add(sb.toString())
                sb.clear()
                count = 0
            }
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(word)
            count++
        }
        if (sb.isNotEmpty()) result.add(sb.toString())
        return result
    }

    fun estimateFileSizeBytes(
        durationSeconds: Int,
        format: AudioExportFormat,
        mp3BitrateKbps: Int,
        wavSampleRateHz: Int
    ): Long {
        if (durationSeconds <= 0) return 0L
        return when (format) {
            AudioExportFormat.MP3 -> {
                // kbps * 1000 / 8 bytes per second
                ((mp3BitrateKbps * 1000L) / 8L) * durationSeconds.toLong()
            }
            AudioExportFormat.WAV -> {
                // 16-bit mono PCM + 44 byte header
                (wavSampleRateHz.toLong() * 2L * durationSeconds.toLong()) + 44L
            }
        }
    }

    fun formatDuration(totalSeconds: Int): String {
        val s = totalSeconds.coerceAtLeast(0)
        val hours = s / 3600
        val minutes = (s % 3600) / 60
        val seconds = s % 60
        return if (hours > 0) {
            String.format("%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format("%02d:%02d", minutes, seconds)
        }
    }

    fun formatDurationMs(totalMs: Long): String {
        return formatDuration(ceil(totalMs.coerceAtLeast(0L) / 1000.0).toInt())
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 KB"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format("%.2f GB", gb)
            mb >= 1.0 -> String.format("%.1f MB", mb)
            else -> String.format("%.0f KB", kb.coerceAtLeast(1.0))
        }
    }
}
