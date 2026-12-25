package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VoxForgeDao {
    @Query("SELECT * FROM script_projects ORDER BY updatedAt DESC")
    fun observeAllProjects(): Flow<List<ScriptProjectEntity>>

    @Query("SELECT * FROM script_projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: Long): ScriptProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: ScriptProjectEntity): Long

    @Update
    suspend fun updateProject(project: ScriptProjectEntity)

    @Query("DELETE FROM script_projects WHERE id = :id")
    suspend fun deleteProjectById(id: Long)

    @Query("SELECT * FROM audio_exports ORDER BY createdAt DESC")
    fun observeAllExports(): Flow<List<AudioExportEntity>>

    @Query("SELECT * FROM audio_exports WHERE id = :id LIMIT 1")
    suspend fun getExportById(id: Long): AudioExportEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExport(export: AudioExportEntity): Long

    @Query("UPDATE audio_exports SET downloadUri = :downloadUri WHERE id = :id")
    suspend fun updateExportDownloadUri(id: Long, downloadUri: String)

    @Query("DELETE FROM audio_exports WHERE id = :id")
    suspend fun deleteExportById(id: Long)
}
