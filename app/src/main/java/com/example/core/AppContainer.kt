package com.example.core

import android.content.Context
import com.example.audio.LocalAudioPlayer
import com.example.data.VoxForgeRepository
import com.example.data.local.ScriptFileStore
import com.example.data.local.VoxForgeDatabase
import com.example.tts.GeminiTtsEngine
import com.example.tts.OfflineTtsEngine
import com.example.tts.SpeechSynthesisCoordinator

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val database: VoxForgeDatabase by lazy { VoxForgeDatabase.getInstance(appContext) }
    val fileStore: ScriptFileStore by lazy { ScriptFileStore(appContext) }
    val repository: VoxForgeRepository by lazy {
        VoxForgeRepository(appContext, database.voxForgeDao(), fileStore)
    }
    val offlineTtsEngine: OfflineTtsEngine by lazy { OfflineTtsEngine(appContext) }
    val geminiTtsEngine: GeminiTtsEngine by lazy { GeminiTtsEngine() }
    val synthesisCoordinator: SpeechSynthesisCoordinator by lazy {
        SpeechSynthesisCoordinator(repository, offlineTtsEngine, geminiTtsEngine)
    }
    val audioPlayer: LocalAudioPlayer by lazy { LocalAudioPlayer() }
}
