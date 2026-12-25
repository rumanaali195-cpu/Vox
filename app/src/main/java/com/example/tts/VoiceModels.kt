package com.example.tts

import com.example.data.local.AudioExportEntity
import com.example.data.local.AudioExportFormat
import com.example.data.local.VoiceEngine

data class VoiceOption(
    val id: String,
    val displayName: String,
    val engine: VoiceEngine,
    val localeCode: String,
    val languageLabel: String,
    val styleTag: String,
    val qualityTier: String,
    val description: String,
    val isNetworkRequired: Boolean
)

data class Mp3QualityPreset(
    val bitrateKbps: Int,
    val sampleRateHz: Int,
    val label: String,
    val detail: String
)

data class WavQualityPreset(
    val sampleRateHz: Int,
    val label: String,
    val detail: String
)

object ExportPresets {
    val mp3Presets = listOf(
        Mp3QualityPreset(64, 24000, "64 kbps", "Compact audiobook"),
        Mp3QualityPreset(128, 24000, "128 kbps", "Balanced studio"),
        Mp3QualityPreset(192, 44100, "192 kbps", "High fidelity")
    )

    val wavPresets = listOf(
        WavQualityPreset(16000, "16 kHz PCM", "Voice-optimized"),
        WavQualityPreset(22050, "22.05 kHz PCM", "Standard mono"),
        WavQualityPreset(24000, "24 kHz PCM", "Studio master")
    )
}

object AiVoiceCatalog {
    val voices: List<VoiceOption> = listOf(
        VoiceOption(
            id = "Kore",
            displayName = "Kore",
            engine = VoiceEngine.AI,
            localeCode = "en-US",
            languageLabel = "English (US)",
            styleTag = "Firm & Clear",
            qualityTier = "Studio AI",
            description = "Balanced, authoritative narrator ideal for non-fiction and essays.",
            isNetworkRequired = true
        ),
        VoiceOption(
            id = "Charon",
            displayName = "Charon",
            engine = VoiceEngine.AI,
            localeCode = "en-US",
            languageLabel = "English (US)",
            styleTag = "Deep & Warm",
            qualityTier = "Studio AI",
            description = "Rich baritone presence suited for long-form books and documentaries.",
            isNetworkRequired = true
        ),
        VoiceOption(
            id = "Aoede",
            displayName = "Aoede",
            engine = VoiceEngine.AI,
            localeCode = "en-US",
            languageLabel = "English (US)",
            styleTag = "Breezy & Fluid",
            qualityTier = "Studio AI",
            description = "Natural, melodic delivery that feels effortless across hours of listening.",
            isNetworkRequired = true
        ),
        VoiceOption(
            id = "Fenrir",
            displayName = "Fenrir",
            engine = VoiceEngine.AI,
            localeCode = "en-US",
            languageLabel = "English (US)",
            styleTag = "Dynamic",
            qualityTier = "Studio AI",
            description = "Energetic, expressive pacing for dramatic stories and commentary.",
            isNetworkRequired = true
        ),
        VoiceOption(
            id = "Puck",
            displayName = "Puck",
            engine = VoiceEngine.AI,
            localeCode = "en-US",
            languageLabel = "English (US)",
            styleTag = "Upbeat",
            qualityTier = "Studio AI",
            description = "Bright, conversational tone great for podcasts and explainers.",
            isNetworkRequired = true
        ),
        VoiceOption(
            id = "Zephyr",
            displayName = "Zephyr",
            engine = VoiceEngine.AI,
            localeCode = "en-US",
            languageLabel = "English (US)",
            styleTag = "Crisp & Bright",
            qualityTier = "Studio AI",
            description = "Clean articulation built for study guides, technical notes, and lectures.",
            isNetworkRequired = true
        ),
        VoiceOption(
            id = "Leda",
            displayName = "Leda",
            engine = VoiceEngine.AI,
            localeCode = "en-US",
            languageLabel = "English (US)",
            styleTag = "Calm & Soft",
            qualityTier = "Studio AI",
            description = "Gentle, steady cadence crafted for late-night reading and reflection.",
            isNetworkRequired = true
        ),
        VoiceOption(
            id = "Orus",
            displayName = "Orus",
            engine = VoiceEngine.AI,
            localeCode = "en-US",
            languageLabel = "English (US)",
            styleTag = "Measured",
            qualityTier = "Studio AI",
            description = "Grounded studio broadcaster tone with crisp paragraph pauses.",
            isNetworkRequired = true
        )
    )
}

data class ExportRequest(
    val projectId: Long?,
    val title: String,
    val text: String,
    val fileNameBase: String,
    val format: AudioExportFormat,
    val mp3BitrateKbps: Int,
    val wavSampleRateHz: Int,
    val voice: VoiceOption,
    val speechRate: Float,
    val pitch: Float
)

sealed interface SynthesisJobState {
    data object Idle : SynthesisJobState
    data class Preparing(val totalChunks: Int, val statusLabel: String) : SynthesisJobState
    data class Synthesizing(
        val currentChunk: Int,
        val totalChunks: Int,
        val percent: Float,
        val elapsedMs: Long,
        val etaMs: Long,
        val statusLabel: String,
        val recentLevels: List<Float>
    ) : SynthesisJobState

    data class Encoding(
        val format: AudioExportFormat,
        val percent: Float,
        val statusLabel: String
    ) : SynthesisJobState

    data class Completed(val export: AudioExportEntity) : SynthesisJobState
    data object Cancelled : SynthesisJobState
    data class Error(
        val message: String,
        val canFallbackOffline: Boolean
    ) : SynthesisJobState
}

sealed interface VoicePreviewState {
    data object Idle : VoicePreviewState
    data class Loading(val voiceId: String) : VoicePreviewState
    data class Playing(val voiceId: String) : VoicePreviewState
    data class Error(val voiceId: String, val message: String) : VoicePreviewState
}
