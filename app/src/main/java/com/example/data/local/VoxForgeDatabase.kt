package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ScriptProjectEntity::class, AudioExportEntity::class],
    version = 1,
    exportSchema = false
)
abstract class VoxForgeDatabase : RoomDatabase() {
    abstract fun voxForgeDao(): VoxForgeDao

    companion object {
        @Volatile
        private var instance: VoxForgeDatabase? = null

        fun getInstance(context: Context): VoxForgeDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    VoxForgeDatabase::class.java,
                    "voxforge_studio.db"
                ).build().also { instance = it }
            }
        }
    }
}
