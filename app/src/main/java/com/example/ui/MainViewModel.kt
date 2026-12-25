package com.example.ui

import android.app.Application
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.DownloadExportManager
import com.example.audio.PlayerState
import com.example.audio.ScriptStats
import com.example.audio.TextChunk
import com.example.audio.TextChunker
import com.example.core.AppContainer
import com.example.data.SampleScriptProvider
import com.example.data.local.AudioExportEntity
import com.example.data.local.AudioExportFormat
import com.example.data.local.ScriptFileStore
import com.example.data.local.ScriptProjectEntity
import com.example.data.local.VoiceEngine
import com.example.tts.AiVoiceCatalog
import com.example.tts.ExportPresets
import com.example.tts.ExportRequest
import com.example.tts.SynthesisJobState
import com.example.tts.VoiceOption
import com.example.tts.VoicePreviewState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val TAG = "VoxForgeViewModel"

enum class StudioDestination {
    STUDIO,
    VOICES,
    LIBRARY
}

enum class VoiceFilter {
    ALL,
    AI,
    OFFLINE
}

enum class LibraryTab {
    EXPORTS,
    DRAFTS
}

data class ExportSheetConfig(
    val isVisible: Boolean = false,
    val format: AudioExportFormat = AudioExportFormat.MP3,
    val mp3BitrateKbps: Int = 128,
    val wavSampleRateHz: Int = 24_000,
    val fileNameBase: String = "voxforge_narration",
    val availableStorageBytes: Long = 0L
)

data class MainUiState(
    val activeTab: StudioDestination = StudioDestination.STUDIO,
    val projectId: Long? = null,
    val scriptTitle: String = "",
    val scriptText: String = "",
    val scriptStats: ScriptStats = ScriptStats(0, 0, 0, 0, 0),
    val scriptChunksPreview: List<TextChunk> = emptyList(),
    val isChunkPreviewMode: Boolean = false,
    val selectedVoice: VoiceOption = AiVoiceCatalog.voices.first(),
    val speechRate: Float = 1.0f,
    val pitch: Float = 1.0f,
    val voiceFilter: VoiceFilter = VoiceFilter.ALL,
    val aiVoices: List<VoiceOption> = AiVoiceCatalog.voices,
    val offlineVoices: List<VoiceOption> = emptyList(),
    val offlineEngineReady: Boolean = false,
    val offlineEngineError: String? = null,
    val libraryTab: LibraryTab = LibraryTab.EXPORTS,
    val librarySearch: String = "",
    val libraryFormatFilter: String = "ALL",
    val exportConfig: ExportSheetConfig = ExportSheetConfig(),
    val pendingSafExport: AudioExportEntity? = null
)

sealed interface UiEvent {
    data class Snackbar(val message: String, val actionLabel: String? = null, val exportId: Long? = null) : UiEvent
    data class LaunchSafSave(val export: AudioExportEntity) : UiEvent
    data class LaunchShare(val export: AudioExportEntity) : UiEvent
}

class MainViewModel(
    application: Application
) : AndroidViewModel(application) {
    private val container = AppContainer(application)
    private val repository = container.repository
    private val offlineEngine = container.offlineTtsEngine
    private val geminiEngine = container.geminiTtsEngine
    private val coordinator = container.synthesisCoordinator
    val audioPlayer = container.audioPlayer

    private val _uiState = MutableStateFlow(
        MainUiState(
            speechRate = repository.getLastSpeechRate(),
            pitch = repository.getLastPitch()
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    val savedProjects: StateFlow<List<ScriptProjectEntity>> = repository.allProjects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedExports: StateFlow<List<AudioExportEntity>> = repository.allExports
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val synthesisState: StateFlow<SynthesisJobState> = coordinator.jobState
    val playerState: StateFlow<PlayerState> = audioPlayer.state

    private val _previewState = MutableStateFlow<VoicePreviewState>(VoicePreviewState.Idle)
    val previewState: StateFlow<VoicePreviewState> = _previewState.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>()
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    private var statsJob: Job? = null
    private var previewJob: Job? = null
    private var synthesisJob: Job? = null
    private var previewMediaPlayer: MediaPlayer? = null

    init {
        viewModelScope.launch {
            container.fileStore.clearTempChunks()
            offlineEngine.ensureInitialized()
        }

        // Observe offline voices and restore previously selected voice cleanly.
        viewModelScope.launch {
            combine(
                offlineEngine.voices,
                offlineEngine.isReady,
                offlineEngine.statusError
            ) { voices, ready, err -> Triple(voices, ready, err) }
                .collect { (voices, ready, err) ->
                    val lastId = repository.getLastVoiceId()
                    val lastEngine = repository.getLastVoiceEngine()
                    val currentVoice = _uiState.value.selectedVoice
                    val resolvedVoice = if (lastEngine == VoiceEngine.OFFLINE.name && currentVoice.engine == VoiceEngine.AI) {
                        voices.firstOrNull { it.id == lastId } ?: voices.firstOrNull() ?: currentVoice
                    } else if (lastEngine == VoiceEngine.AI.name) {
                        AiVoiceCatalog.voices.firstOrNull { it.id == lastId } ?: currentVoice
                    } else {
                        currentVoice
                    }
                    _uiState.update {
                        it.copy(
                            offlineVoices = voices,
                            offlineEngineReady = ready,
                            offlineEngineError = err,
                            selectedVoice = resolvedVoice
                        )
                    }
                }
        }
    }

    fun selectTab(tab: StudioDestination) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun updateScriptTitle(title: String) {
        _uiState.update { it.copy(scriptTitle = title) }
    }

    fun updateScriptText(text: String) {
        _uiState.update { it.copy(scriptText = text) }
        scheduleStatsRecompute(text, _uiState.value.speechRate, _uiState.value.selectedVoice.engine)
    }

    fun toggleChunkPreviewMode(enabled: Boolean) {
        _uiState.update { it.copy(isChunkPreviewMode = enabled) }
    }

    fun loadSampleScript() {
        val sample = SampleScriptProvider.SAMPLE_TEXT
        _uiState.update {
            it.copy(
                projectId = null,
                scriptTitle = SampleScriptProvider.SAMPLE_TITLE,
                scriptText = sample,
                isChunkPreviewMode = false
            )
        }
        scheduleStatsRecompute(sample, _uiState.value.speechRate, _uiState.value.selectedVoice.engine)
        viewModelScope.launch {
            _events.emit(UiEvent.Snackbar("Sample chapter loaded. Tap Generate & Export to try MP3 or WAV."))
        }
    }

    fun clearScript() {
        _uiState.update {
            it.copy(
                projectId = null,
                scriptTitle = "",
                scriptText = "",
                scriptStats = ScriptStats(0, 0, 0, 0, 0),
                scriptChunksPreview = emptyList(),
                isChunkPreviewMode = false
            )
        }
    }

    fun importDocument(uri: Uri) {
        viewModelScope.launch {
            DownloadExportManager.readDocument(getApplication(), uri)
                .onSuccess { doc ->
                    val wordCount = TextChunker.countWords(doc.content)
                    _uiState.update {
                        it.copy(
                            projectId = null,
                            scriptTitle = doc.title,
                            scriptText = doc.content,
                            isChunkPreviewMode = wordCount > 3_500,
                            activeTab = StudioDestination.STUDIO
                        )
                    }
                    scheduleStatsRecompute(doc.content, _uiState.value.speechRate, _uiState.value.selectedVoice.engine)
                    _events.emit(UiEvent.Snackbar("Imported \"${doc.title}\" ($wordCount words)."))
                }
                .onFailure { err ->
                    _events.emit(UiEvent.Snackbar(err.localizedMessage ?: "Failed to read selected file."))
                }
        }
    }

    fun saveCurrentDraft() {
        val state = _uiState.value
        if (state.scriptText.isBlank()) {
            viewModelScope.launch { _events.emit(UiEvent.Snackbar("Write or import text before saving a draft.")) }
            return
        }
        viewModelScope.launch {
            val saved = repository.saveProject(
                existingId = state.projectId,
                title = state.scriptTitle.ifBlank { "Untitled Manuscript" },
                content = state.scriptText,
                voiceId = state.selectedVoice.id,
                voiceEngine = state.selectedVoice.engine.name,
                speechRate = state.speechRate,
                pitch = state.pitch
            )
            _uiState.update { it.copy(projectId = saved.id, scriptTitle = saved.title) }
            _events.emit(UiEvent.Snackbar("Draft saved to local library."))
        }
    }

    fun openDraft(project: ScriptProjectEntity) {
        viewModelScope.launch {
            val content = repository.loadProjectContent(project)
            val allVoices = _uiState.value.aiVoices + _uiState.value.offlineVoices
            val matchedVoice = allVoices.firstOrNull {
                it.id == project.selectedVoiceId && it.engine.name == project.selectedVoiceEngine
            } ?: _uiState.value.selectedVoice

            _uiState.update {
                it.copy(
                    projectId = project.id,
                    scriptTitle = project.title,
                    scriptText = content,
                    selectedVoice = matchedVoice,
                    speechRate = project.speechRate,
                    pitch = project.pitch,
                    isChunkPreviewMode = project.wordCount > 3_500,
                    activeTab = StudioDestination.STUDIO
                )
            }
            scheduleStatsRecompute(content, project.speechRate, matchedVoice.engine)
        }
    }

    fun deleteDraft(project: ScriptProjectEntity) {
        viewModelScope.launch {
            repository.deleteProject(project)
            if (_uiState.value.projectId == project.id) {
                _uiState.update { it.copy(projectId = null) }
            }
            _events.emit(UiEvent.Snackbar("Draft deleted."))
        }
    }

    fun setVoiceFilter(filter: VoiceFilter) {
        _uiState.update { it.copy(voiceFilter = filter) }
    }

    fun selectVoice(voice: VoiceOption) {
        _uiState.update { it.copy(selectedVoice = voice) }
        repository.saveVoicePreference(
            voiceId = voice.id,
            engine = voice.engine.name,
            rate = _uiState.value.speechRate,
            pitch = _uiState.value.pitch
        )
        scheduleStatsRecompute(_uiState.value.scriptText, _uiState.value.speechRate, voice.engine)
    }

    fun updateSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.5f, 2.0f)
        _uiState.update { it.copy(speechRate = clamped) }
        val v = _uiState.value.selectedVoice
        repository.saveVoicePreference(v.id, v.engine.name, clamped, _uiState.value.pitch)
        scheduleStatsRecompute(_uiState.value.scriptText, clamped, v.engine)
    }

    fun updatePitch(pitch: Float) {
        val clamped = pitch.coerceIn(0.7f, 1.5f)
        _uiState.update { it.copy(pitch = clamped) }
        val v = _uiState.value.selectedVoice
        repository.saveVoicePreference(v.id, v.engine.name, _uiState.value.speechRate, clamped)
    }

    fun previewVoice(voice: VoiceOption) {
        val currentPreview = _previewState.value
        if (currentPreview is VoicePreviewState.Playing && currentPreview.voiceId == voice.id ||
            currentPreview is VoicePreviewState.Loading && currentPreview.voiceId == voice.id
        ) {
            stopVoicePreview()
            return
        }

        stopVoicePreview()
        audioPlayer.pause()

        previewJob = viewModelScope.launch {
            _previewState.value = VoicePreviewState.Loading(voice.id)
            try {
                if (voice.engine == VoiceEngine.OFFLINE) {
                    _previewState.value = VoicePreviewState.Playing(voice.id)
                    offlineEngine.speakPreview(
                        text = SampleScriptProvider.PREVIEW_SENTENCE,
                        voiceId = voice.id,
                        speechRate = _uiState.value.speechRate,
                        pitch = _uiState.value.pitch
                    )
                    _previewState.value = VoicePreviewState.Idle
                } else {
                    val tempFile = File(container.fileStore.cacheDir, "preview_${voice.id}.wav")
                    withContext(Dispatchers.IO) {
                        geminiEngine.synthesizeChunkToWav(
                            text = SampleScriptProvider.PREVIEW_SENTENCE,
                            voiceName = voice.id,
                            languageCode = voice.localeCode,
                            speechRate = _uiState.value.speechRate,
                            outputFile = tempFile
                        )
                    }
                    playPreviewWavFile(voice.id, tempFile)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice preview failed for ${voice.id}", e)
                _previewState.value = VoicePreviewState.Error(
                    voiceId = voice.id,
                    message = e.localizedMessage ?: "Preview unavailable."
                )
            }
        }
    }

    fun stopVoicePreview() {
        previewJob?.cancel()
        previewJob = null
        offlineEngine.stopSpeaking()
        previewMediaPlayer?.let { mp ->
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        previewMediaPlayer = null
        _previewState.value = VoicePreviewState.Idle
    }

    private fun playPreviewWavFile(voiceId: String, file: File) {
        try {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnPreparedListener { player ->
                    _previewState.value = VoicePreviewState.Playing(voiceId)
                    player.start()
                }
                setOnCompletionListener { player ->
                    runCatching { player.release() }
                    previewMediaPlayer = null
                    _previewState.value = VoicePreviewState.Idle
                    runCatching { file.delete() }
                }
                setOnErrorListener { player, _, _ ->
                    runCatching { player.release() }
                    previewMediaPlayer = null
                    _previewState.value = VoicePreviewState.Error(voiceId, "Could not play preview audio.")
                    true
                }
                prepareAsync()
            }
            previewMediaPlayer = mp
        } catch (e: Exception) {
            _previewState.value = VoicePreviewState.Error(voiceId, e.localizedMessage ?: "Playback failed.")
        }
    }

    fun openExportSheet() {
        val state = _uiState.value
        if (state.scriptText.isBlank()) {
            viewModelScope.launch {
                _events.emit(UiEvent.Snackbar("Paste or import a script first to export audio."))
            }
            return
        }
        val defaultName = ScriptFileStore.sanitizeFileName(state.scriptTitle.ifBlank { "voxforge_narration" })
        _uiState.update {
            it.copy(
                exportConfig = it.exportConfig.copy(
                    isVisible = true,
                    fileNameBase = defaultName,
                    availableStorageBytes = container.fileStore.availableStorageBytes()
                )
            )
        }
    }

    fun dismissExportSheet() {
        if (synthesisState.value is SynthesisJobState.Preparing ||
            synthesisState.value is SynthesisJobState.Synthesizing ||
            synthesisState.value is SynthesisJobState.Encoding
        ) {
            return
        }
        coordinator.resetState()
        _uiState.update { it.copy(exportConfig = it.exportConfig.copy(isVisible = false)) }
    }

    fun setExportFormat(format: AudioExportFormat) {
        _uiState.update { it.copy(exportConfig = it.exportConfig.copy(format = format)) }
    }

    fun setMp3Bitrate(bitrateKbps: Int) {
        _uiState.update { it.copy(exportConfig = it.exportConfig.copy(mp3BitrateKbps = bitrateKbps)) }
    }

    fun setWavSampleRate(sampleRateHz: Int) {
        _uiState.update { it.copy(exportConfig = it.exportConfig.copy(wavSampleRateHz = sampleRateHz)) }
    }

    fun setExportFileName(name: String) {
        _uiState.update { it.copy(exportConfig = it.exportConfig.copy(fileNameBase = name)) }
    }

    fun startExportRender() {
        val state = _uiState.value
        val config = state.exportConfig
        if (state.scriptText.isBlank()) return

        stopVoicePreview()
        audioPlayer.pause()

        synthesisJob?.cancel()
        synthesisJob = viewModelScope.launch {
            // Auto-save draft metadata when starting a render so scripts are never lost.
            val savedProject = repository.saveProject(
                existingId = state.projectId,
                title = state.scriptTitle.ifBlank { config.fileNameBase.ifBlank { "Untitled Manuscript" } },
                content = state.scriptText,
                voiceId = state.selectedVoice.id,
                voiceEngine = state.selectedVoice.engine.name,
                speechRate = state.speechRate,
                pitch = state.pitch
            )
            _uiState.update { it.copy(projectId = savedProject.id, scriptTitle = savedProject.title) }

            val request = ExportRequest(
                projectId = savedProject.id,
                title = savedProject.title,
                text = state.scriptText,
                fileNameBase = config.fileNameBase,
                format = config.format,
                mp3BitrateKbps = config.mp3BitrateKbps,
                wavSampleRateHz = config.wavSampleRateHz,
                voice = state.selectedVoice,
                speechRate = state.speechRate,
                pitch = state.pitch
            )
            val result = coordinator.synthesizeAndExport(request)
            if (result != null) {
                _events.emit(UiEvent.Snackbar("Rendered ${result.fileName} successfully!", "Play", result.id))
            }
        }
    }

    fun cancelExportRender() {
        synthesisJob?.cancel()
        synthesisJob = null
        offlineEngine.stopSpeaking()
    }

    fun fallbackToOfflineAndRetry() {
        val fallback = _uiState.value.offlineVoices.firstOrNull()
        if (fallback == null) {
            viewModelScope.launch {
                _events.emit(UiEvent.Snackbar("No offline device voices found on this device."))
            }
            return
        }
        selectVoice(fallback)
        coordinator.resetState()
        startExportRender()
    }

    fun selectLibraryTab(tab: LibraryTab) {
        _uiState.update { it.copy(libraryTab = tab) }
    }

    fun updateLibrarySearch(query: String) {
        _uiState.update { it.copy(librarySearch = query) }
    }

    fun setLibraryFormatFilter(filter: String) {
        _uiState.update { it.copy(libraryFormatFilter = filter) }
    }

    fun downloadExport(export: AudioExportEntity) {
        viewModelScope.launch {
            val file = File(export.localPath)
            val mimeType = if (export.format == AudioExportFormat.MP3.name) {
                AudioExportFormat.MP3.mimeType
            } else {
                AudioExportFormat.WAV.mimeType
            }
            DownloadExportManager.saveToDownloads(getApplication(), file, export.fileName, mimeType)
                .onSuccess { uri ->
                    if (uri != null) {
                        repository.updateExportDownloadUri(export.id, uri.toString())
                        _events.emit(UiEvent.Snackbar("Saved to Downloads/VoxForge/${export.fileName}"))
                    } else {
                        _uiState.update { it.copy(pendingSafExport = export) }
                        _events.emit(UiEvent.LaunchSafSave(export))
                    }
                }
                .onFailure { err ->
                    _events.emit(UiEvent.Snackbar(err.localizedMessage ?: "Download failed."))
                }
        }
    }

    fun requestSafSaveAs(export: AudioExportEntity) {
        _uiState.update { it.copy(pendingSafExport = export) }
        viewModelScope.launch { _events.emit(UiEvent.LaunchSafSave(export)) }
    }

    fun completeSafSave(destinationUri: Uri?) {
        val export = _uiState.value.pendingSafExport ?: return
        _uiState.update { it.copy(pendingSafExport = null) }
        if (destinationUri == null) return

        viewModelScope.launch {
            DownloadExportManager.copyToUri(getApplication(), File(export.localPath), destinationUri)
                .onSuccess {
                    repository.updateExportDownloadUri(export.id, destinationUri.toString())
                    _events.emit(UiEvent.Snackbar("Saved ${export.fileName} to selected folder."))
                }
                .onFailure { err ->
                    _events.emit(UiEvent.Snackbar(err.localizedMessage ?: "Save failed."))
                }
        }
    }

    fun shareExport(export: AudioExportEntity) {
        viewModelScope.launch { _events.emit(UiEvent.LaunchShare(export)) }
    }

    fun deleteExport(export: AudioExportEntity) {
        viewModelScope.launch {
            audioPlayer.notifyExportDeleted(export.id)
            repository.deleteExport(export)
            _events.emit(UiEvent.Snackbar("Deleted ${export.fileName}."))
        }
    }

    fun estimateExportSizeBytes(): Long {
        val state = _uiState.value
        val cfg = state.exportConfig
        return TextChunker.estimateFileSizeBytes(
            durationSeconds = state.scriptStats.estimatedDurationSeconds,
            format = cfg.format,
            mp3BitrateKbps = cfg.mp3BitrateKbps,
            wavSampleRateHz = cfg.wavSampleRateHz
        )
    }

    fun activeExportPresetLabel(): String {
        val cfg = _uiState.value.exportConfig
        return when (cfg.format) {
            AudioExportFormat.MP3 -> ExportPresets.mp3Presets.firstOrNull { it.bitrateKbps == cfg.mp3BitrateKbps }?.label ?: "${cfg.mp3BitrateKbps} kbps"
            AudioExportFormat.WAV -> ExportPresets.wavPresets.firstOrNull { it.sampleRateHz == cfg.wavSampleRateHz }?.label ?: "${cfg.wavSampleRateHz} Hz"
        }
    }

    private fun scheduleStatsRecompute(text: String, rate: Float, engine: VoiceEngine) {
        statsJob?.cancel()
        statsJob = viewModelScope.launch {
            if (text.length > 5_000) delay(180L)
            val maxChars = if (engine == VoiceEngine.AI) 1_100 else 2_800
            val maxWords = if (engine == VoiceEngine.AI) 180 else 420
            val (stats, chunks) = withContext(Dispatchers.Default) {
                val s = TextChunker.computeStats(text, rate, maxChars)
                val c = if (text.isBlank()) emptyList() else TextChunker.splitIntoChunks(text, maxChars, maxWords)
                s to c
            }
            _uiState.update {
                it.copy(
                    scriptStats = stats.copy(chunkCount = chunks.size),
                    scriptChunksPreview = chunks
                )
            }
        }
    }

    override fun onCleared() {
        stopVoicePreview()
        audioPlayer.close()
        offlineEngine.release()
        super.onCleared()
    }
}
