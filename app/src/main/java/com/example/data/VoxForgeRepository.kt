package com.example.data

import android.content.Context
import com.example.audio.TextChunker
import com.example.data.local.AudioExportEntity
import com.example.data.local.ScriptFileStore
import com.example.data.local.ScriptProjectEntity
import com.example.data.local.VoxForgeDao
import kotlinx.coroutines.flow.Flow

class VoxForgeRepository(
    context: Context,
    private val dao: VoxForgeDao,
    val fileStore: ScriptFileStore
) {
    private val prefs = context.getSharedPreferences("voxforge_prefs", Context.MODE_PRIVATE)

    val allProjects: Flow<List<ScriptProjectEntity>> = dao.observeAllProjects()
    val allExports: Flow<List<AudioExportEntity>> = dao.observeAllExports()

    fun getLastVoiceId(): String = prefs.getString(KEY_VOICE_ID, "Kore") ?: "Kore"
    fun getLastVoiceEngine(): String = prefs.getString(KEY_VOICE_ENGINE, "AI") ?: "AI"
    fun getLastSpeechRate(): Float = prefs.getFloat(KEY_SPEECH_RATE, 1.0f).coerceIn(0.5f, 2.0f)
    fun getLastPitch(): Float = prefs.getFloat(KEY_PITCH, 1.0f).coerceIn(0.7f, 1.5f)

    fun saveVoicePreference(voiceId: String, engine: String, rate: Float, pitch: Float) {
        prefs.edit()
            .putString(KEY_VOICE_ID, voiceId)
            .putString(KEY_VOICE_ENGINE, engine)
            .putFloat(KEY_SPEECH_RATE, rate)
            .putFloat(KEY_PITCH, pitch)
            .apply()
    }

    suspend fun saveProject(
        existingId: Long?,
        title: String,
        content: String,
        voiceId: String,
        voiceEngine: String,
        speechRate: Float,
        pitch: Float
    ): ScriptProjectEntity {
        val existing = existingId?.let { dao.getProjectById(it) }
        val filePath = fileStore.writeScript(content, existing?.contentFilePath)
        val stats = TextChunker.computeStats(content, speechRate)
        val cleanTitle = title.trim().ifBlank { "Untitled Manuscript" }
        val preview = content.trim().replace(Regex("\\s+"), " ").take(220)

        val entity = ScriptProjectEntity(
            id = existing?.id ?: 0L,
            title = cleanTitle,
            previewText = preview,
            contentFilePath = filePath,
            wordCount = stats.wordCount,
            characterCount = stats.characterCount,
            estimatedDurationSeconds = stats.estimatedDurationSeconds,
            selectedVoiceId = voiceId,
            selectedVoiceEngine = voiceEngine,
            speechRate = speechRate,
            pitch = pitch,
            updatedAt = System.currentTimeMillis()
        )
        val savedId = if (existing != null) {
            dao.updateProject(entity)
            entity.id
        } else {
            dao.insertProject(entity)
        }
        return entity.copy(id = savedId)
    }

    suspend fun loadProjectContent(project: ScriptProjectEntity): String {
        return fileStore.readScript(project.contentFilePath)
    }

    suspend fun deleteProject(project: ScriptProjectEntity) {
        dao.deleteProjectById(project.id)
        fileStore.deleteFile(project.contentFilePath)
    }

    suspend fun saveExport(export: AudioExportEntity): AudioExportEntity {
        val id = dao.insertExport(export)
        return export.copy(id = id)
    }

    suspend fun updateExportDownloadUri(exportId: Long, uri: String) {
        dao.updateExportDownloadUri(exportId, uri)
    }

    suspend fun deleteExport(export: AudioExportEntity) {
        dao.deleteExportById(export.id)
        fileStore.deleteFile(export.localPath)
    }

    companion object {
        private const val KEY_VOICE_ID = "last_voice_id"
        private const val KEY_VOICE_ENGINE = "last_voice_engine"
        private const val KEY_SPEECH_RATE = "last_speech_rate"
        private const val KEY_PITCH = "last_pitch"
    }
}
