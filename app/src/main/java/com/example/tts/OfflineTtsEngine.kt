package com.example.tts

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.data.local.VoiceEngine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "OfflineTtsEngine"

class OfflineTtsEngine(private val context: Context) {
    private val initMutex = Mutex()
    private val synthMutex = Mutex()
    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private val pendingResults = ConcurrentHashMap<String, (Result<Unit>) -> Unit>()

    private val _voices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val voices: StateFlow<List<VoiceOption>> = _voices.asStateFlow()

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _statusError = MutableStateFlow<String?>(null)
    val statusError: StateFlow<String?> = _statusError.asStateFlow()

    suspend fun ensureInitialized(): Boolean = initMutex.withLock {
        if (isInitialized && tts != null) return true

        val deferred = CompletableDeferred<Boolean>()
        withContext(Dispatchers.Main) {
            try {
                var instance: TextToSpeech? = null
                instance = TextToSpeech(context.applicationContext) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        instance?.let { engine ->
                            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                                override fun onStart(utteranceId: String?) = Unit

                                override fun onDone(utteranceId: String?) {
                                    utteranceId?.let { id ->
                                        pendingResults.remove(id)?.invoke(Result.success(Unit))
                                    }
                                }

                                @Deprecated("Deprecated in API 21")
                                override fun onError(utteranceId: String?) {
                                    utteranceId?.let { id ->
                                        pendingResults.remove(id)?.invoke(
                                            Result.failure(IllegalStateException("Offline speech synthesis failed."))
                                        )
                                    }
                                }

                                override fun onError(utteranceId: String?, errorCode: Int) {
                                    utteranceId?.let { id ->
                                        pendingResults.remove(id)?.invoke(
                                            Result.failure(IllegalStateException("Offline TTS error ($errorCode)."))
                                        )
                                    }
                                }

                                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                                    utteranceId?.let { id ->
                                        pendingResults.remove(id)?.invoke(
                                            Result.failure(IllegalStateException("Synthesis stopped."))
                                        )
                                    }
                                }
                            })
                            tts = engine
                            isInitialized = true
                            _isReady.value = true
                            _statusError.value = null
                            _voices.value = loadVoiceOptions(engine)
                        }
                        if (!deferred.isCompleted) deferred.complete(true)
                    } else {
                        Log.e(TAG, "TextToSpeech init failed with status=$status")
                        _statusError.value = "Device speech engine unavailable (code $status)."
                        if (!deferred.isCompleted) deferred.complete(false)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "TextToSpeech creation threw exception", e)
                _statusError.value = e.localizedMessage ?: "Failed to start device speech engine."
                if (!deferred.isCompleted) deferred.complete(false)
            }
        }
        deferred.await()
    }

    private fun loadVoiceOptions(engine: TextToSpeech): List<VoiceOption> {
        val rawVoices: Set<Voice> = runCatching { engine.voices.orEmpty() }.getOrDefault(emptySet())
        if (rawVoices.isEmpty()) {
            val defaultLocale = Locale.getDefault()
            return listOf(
                VoiceOption(
                    id = "system-default",
                    displayName = "System Default",
                    engine = VoiceEngine.OFFLINE,
                    localeCode = defaultLocale.toLanguageTag(),
                    languageLabel = defaultLocale.displayName,
                    styleTag = "On-Device",
                    qualityTier = "Standard",
                    description = "Built-in device narrator for unlimited offline synthesis.",
                    isNetworkRequired = false
                )
            )
        }

        val offlineVoices = rawVoices
            .filter { !it.isNetworkConnectionRequired }
            .ifEmpty { rawVoices.toList() }

        val mapped = offlineVoices.map { voice ->
            val locale = voice.locale ?: Locale.getDefault()
            val qualityTier = when {
                voice.quality >= Voice.QUALITY_VERY_HIGH -> "HD"
                voice.quality >= Voice.QUALITY_HIGH -> "High"
                else -> "Standard"
            }
            val friendlyName = prettifyVoiceName(voice.name, locale)
            VoiceOption(
                id = voice.name,
                displayName = friendlyName,
                engine = VoiceEngine.OFFLINE,
                localeCode = locale.toLanguageTag(),
                languageLabel = locale.getDisplayName(Locale.ENGLISH),
                styleTag = if (locale.country.isNotBlank()) locale.country else "Offline",
                qualityTier = qualityTier,
                description = "Unlimited on-device voice (${locale.displayLanguage}, zero quota).",
                isNetworkRequired = voice.isNetworkConnectionRequired
            )
        }

        // Prioritize English voices first, then highest quality, then alphabetically.
        return mapped
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<VoiceOption> { it.localeCode.startsWith("en", ignoreCase = true) }
                    .thenByDescending {
                        when (it.qualityTier) {
                            "HD" -> 3
                            "High" -> 2
                            else -> 1
                        }
                    }
                    .thenBy { it.languageLabel }
                    .thenBy { it.displayName }
            )
            .take(40)
    }

    private fun prettifyVoiceName(raw: String, locale: Locale): String {
        val cleaned = raw
            .removeSuffix("-local")
            .removeSuffix("-network")
            .replace("#", " ")
            .replace("_", " ")
            .replace("-", " ")
        val parts = cleaned.split(" ").filter { it.isNotBlank() }
        val suffix = parts.lastOrNull()?.uppercase(Locale.US) ?: "Voice"
        val region = locale.country.uppercase(Locale.US).ifBlank { locale.language.uppercase(Locale.US) }
        return if (parts.size >= 2) {
            "Device $region $suffix"
        } else {
            raw.replaceFirstChar { it.uppercaseChar() }
        }
    }

    suspend fun synthesizeChunkToWav(
        text: String,
        voiceId: String,
        speechRate: Float,
        pitch: Float,
        outputFile: File
    ): File = synthMutex.withLock {
        val ready = ensureInitialized()
        if (!ready) {
            throw IllegalStateException(_statusError.value ?: "Device speech engine is not ready.")
        }
        val engine = tts ?: throw IllegalStateException("TextToSpeech engine unavailable.")

        outputFile.parentFile?.mkdirs()
        if (outputFile.exists()) outputFile.delete()

        val utteranceId = "vf_${UUID.randomUUID()}"
        suspendCancellableCoroutine<Unit> { cont ->
            pendingResults[utteranceId] = { result ->
                if (cont.isActive) {
                    result.onSuccess { cont.resume(Unit) }
                        .onFailure { cont.resumeWithException(it) }
                }
            }
            cont.invokeOnCancellation {
                pendingResults.remove(utteranceId)
                runCatching { engine.stop() }
            }

            try {
                applyVoiceSettings(engine, voiceId, speechRate, pitch)
                val params = Bundle()
                val queueResult = engine.synthesizeToFile(text, params, outputFile, utteranceId)
                if (queueResult != TextToSpeech.SUCCESS) {
                    pendingResults.remove(utteranceId)
                    if (cont.isActive) {
                        cont.resumeWithException(
                            IllegalStateException("Could not queue chunk for offline synthesis.")
                        )
                    }
                }
            } catch (e: Exception) {
                pendingResults.remove(utteranceId)
                if (cont.isActive) cont.resumeWithException(e)
            }
        }

        if (!outputFile.exists() || outputFile.length() <= 44L) {
            throw IllegalStateException("Offline TTS produced an empty audio segment.")
        }
        outputFile
    }

    suspend fun speakPreview(
        text: String,
        voiceId: String,
        speechRate: Float,
        pitch: Float
    ): Unit = synthMutex.withLock {
        val ready = ensureInitialized()
        if (!ready) throw IllegalStateException(_statusError.value ?: "Device speech engine is not ready.")
        val engine = tts ?: throw IllegalStateException("TextToSpeech engine unavailable.")
        val utteranceId = "prev_${UUID.randomUUID()}"

        suspendCancellableCoroutine<Unit> { cont ->
            pendingResults[utteranceId] = { result ->
                if (cont.isActive) {
                    result.onSuccess { cont.resume(Unit) }
                        .onFailure { cont.resumeWithException(it) }
                }
            }
            cont.invokeOnCancellation {
                pendingResults.remove(utteranceId)
                runCatching { engine.stop() }
            }

            applyVoiceSettings(engine, voiceId, speechRate, pitch)
            val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            if (result != TextToSpeech.SUCCESS) {
                pendingResults.remove(utteranceId)
                if (cont.isActive) {
                    cont.resumeWithException(IllegalStateException("Unable to start voice preview."))
                }
            }
        }
    }

    fun stopSpeaking() {
        pendingResults.clear()
        runCatching { tts?.stop() }
    }

    fun release() {
        pendingResults.clear()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        isInitialized = false
        _isReady.value = false
    }

    private fun applyVoiceSettings(
        engine: TextToSpeech,
        voiceId: String,
        speechRate: Float,
        pitch: Float
    ) {
        engine.setSpeechRate(speechRate.coerceIn(0.5f, 2.0f))
        engine.setPitch(pitch.coerceIn(0.7f, 1.5f))
        if (voiceId != "system-default") {
            val matched = runCatching {
                engine.voices?.firstOrNull { it.name == voiceId }
            }.getOrNull()
            if (matched != null) {
                engine.voice = matched
            }
        }
    }
}
