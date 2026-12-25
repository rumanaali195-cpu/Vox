package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class VoiceEngine(val label: String) {
    AI("AI Studio"),
    OFFLINE("Offline")
}

enum class AudioExportFormat(val extension: String, val mimeType: String, val label: String) {
    MP3("mp3", "audio/mpeg", "MP3"),
    WAV("wav", "audio/wav", "WAV")
}

@Entity(tableName = "script_projects")
data class ScriptProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val previewText: String,
    val contentFilePath: String,
    val wordCount: Int,
    val characterCount: Int,
    val estimatedDurationSeconds: Int,
    val selectedVoiceId: String,
    val selectedVoiceEngine: String,
    val speechRate: Float,
    val pitch: Float,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "audio_exports")
data class AudioExportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long?,
    val title: String,
    val fileName: String,
    val localPath: String,
    val downloadUri: String? = null,
    val format: String,
    val qualityLabel: String,
    val voiceName: String,
    val voiceEngine: String,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val wordCount: Int,
    val chunkCount: Int,
    val waveformPeaksCsv: String,
    val createdAt: Long = System.currentTimeMillis()
)
