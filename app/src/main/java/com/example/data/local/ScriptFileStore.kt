package com.example.data.local

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Stores full script texts (20,000+ words) on disk so SQLite CursorWindow limits are never hit.
 */
class ScriptFileStore(context: Context) {
    private val scriptsDir = File(context.filesDir, "scripts").apply { mkdirs() }
    val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
    val cacheDir = File(context.cacheDir, "audio_cache").apply { mkdirs() }

    suspend fun writeScript(text: String, existingPath: String? = null): String =
        withContext(Dispatchers.IO) {
            val file = if (!existingPath.isNullOrBlank()) {
                File(existingPath)
            } else {
                File(scriptsDir, "script_${UUID.randomUUID()}.txt")
            }
            file.parentFile?.mkdirs()
            file.writeText(text, Charsets.UTF_8)
            file.absolutePath
        }

    suspend fun readScript(path: String): String = withContext(Dispatchers.IO) {
        val file = File(path)
        if (file.exists()) file.readText(Charsets.UTF_8) else ""
    }

    suspend fun deleteFile(path: String?) = withContext(Dispatchers.IO) {
        if (!path.isNullOrBlank()) {
            runCatching { File(path).delete() }
        }
    }

    fun clearTempChunks() {
        runCatching {
            cacheDir.listFiles()?.forEach { file ->
                if (file.name.startsWith("chunk_") || file.name.startsWith("preview_")) {
                    file.delete()
                }
            }
        }
    }

    fun createExportFile(baseName: String, extension: String): File {
        val sanitized = sanitizeFileName(baseName)
        var candidate = File(exportsDir, "$sanitized.$extension")
        var counter = 1
        while (candidate.exists()) {
            candidate = File(exportsDir, "${sanitized}_$counter.$extension")
            counter++
        }
        return candidate
    }

    fun availableStorageBytes(): Long {
        return runCatching { exportsDir.usableSpace }.getOrDefault(0L)
    }

    companion object {
        fun sanitizeFileName(raw: String): String {
            val cleaned = raw
                .trim()
                .lowercase()
                .replace(Regex("[^a-z0-9\\-_ ]+"), "")
                .replace(Regex("\\s+"), "_")
                .trim('_')
                .take(48)
            return cleaned.ifBlank { "voxforge_audio" }
        }
    }
}
