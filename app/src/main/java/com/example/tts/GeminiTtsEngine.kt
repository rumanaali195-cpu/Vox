package com.example.tts

import android.util.Log
import com.example.audio.WavAudioUtils
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.Part
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import java.io.File

private const val TAG = "GeminiTtsEngine"
private const val PRIMARY_TTS_MODEL = "gemini-3.1-flash-tts-preview"
private const val REQUEST_TIMEOUT_MS = 35_000L
private const val MAX_RETRIES = 2

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

/**
 * Generates expressive studio narration via Firebase AI Logic TTS (no API key required).
 * Lazily caches GenerativeModel instances per voice name and surfaces real errors transparently.
 */
class GeminiTtsEngine {
    private val modelCache = mutableMapOf<String, GenerativeModel>()

    @OptIn(PublicPreviewAPI::class)
    private fun getOrCreateModel(voiceName: String, languageCode: String): GenerativeModel {
        val key = "$voiceName|$languageCode"
        return modelCache.getOrPut(key) {
            Firebase.ai.generativeModel(
                modelName = PRIMARY_TTS_MODEL,
                generationConfig = generationConfig {
                    responseModalities = listOf(ResponseModality.AUDIO)
                    speechConfig = SpeechConfig(
                        voice = Voice(voiceName),
                        languageCode = languageCode
                    )
                }
            )
        }
    }

    suspend fun synthesizeChunkToWav(
        text: String,
        voiceName: String,
        languageCode: String = "en-US",
        speechRate: Float = 1.0f,
        outputFile: File
    ): File {
        val model = getOrCreateModel(voiceName, languageCode)
        val paceHint = when {
            speechRate <= 0.8f -> "Read slowly and calmly. "
            speechRate >= 1.35f -> "Read at a brisk, crisp pace. "
            else -> ""
        }
        val prompt = "${paceHint}Read the following passage aloud verbatim without adding any commentary:\n\n$text"

        var lastError: Exception? = null
        for (attempt in 0..MAX_RETRIES) {
            currentCoroutineContext().ensureActive()
            try {
                val audioBytes = withTimeout(REQUEST_TIMEOUT_MS) {
                    val response = model.generateContent(prompt)
                    extractAudioBytes(response.candidates.firstOrNull()?.content?.parts.orEmpty())
                }
                if (audioBytes == null || audioBytes.isEmpty()) {
                    throw IllegalStateException("AI Studio voice returned no audio data for this chunk.")
                }
                outputFile.parentFile?.mkdirs()
                WavAudioUtils.writeAudioBytesAsWav(audioBytes, outputFile, fallbackSampleRate = 24_000)
                return outputFile
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                lastError = e
                Log.w(TAG, "AI TTS attempt ${attempt + 1} timed out for voice=$voiceName", e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientFailure(e) || attempt >= MAX_RETRIES) {
                    Log.e(TAG, "AI TTS failed permanently on attempt ${attempt + 1}", e)
                    throw e
                }
                lastError = e
                Log.w(TAG, "AI TTS transient error on attempt ${attempt + 1}; backing off", e)
            }
            if (attempt < MAX_RETRIES) {
                delay(1_200L * (attempt + 1))
            }
        }
        throw lastError ?: IllegalStateException("AI Studio voice generation failed.")
    }

    private fun extractAudioBytes(parts: List<Part>): ByteArray? {
        for (part in parts) {
            if (part is InlineDataPart && part.inlineData.isNotEmpty()) {
                return part.inlineData
            }
        }
        return null
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }
}
