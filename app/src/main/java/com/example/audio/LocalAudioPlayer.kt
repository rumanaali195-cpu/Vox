package com.example.audio

import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.util.Log
import com.example.data.local.AudioExportEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

private const val TAG = "LocalAudioPlayer"

data class PlayerState(
    val activeExport: AudioExportEntity? = null,
    val isPlaying: Boolean = false,
    val isPreparing: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val waveformPeaks: List<Float> = emptyList(),
    val isExpanded: Boolean = false,
    val errorMessage: String? = null
)

class LocalAudioPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    fun toggleExport(export: AudioExportEntity) {
        val current = _state.value.activeExport
        if (current?.id == export.id) {
            togglePlayPause()
            return
        }
        playExport(export, expand = false)
    }

    fun playExport(export: AudioExportEntity, expand: Boolean = false) {
        val file = File(export.localPath)
        if (!file.exists()) {
            _state.update {
                it.copy(
                    activeExport = export,
                    isPlaying = false,
                    isPreparing = false,
                    errorMessage = "Audio file is missing from device storage."
                )
            }
            return
        }

        releaseMediaPlayer()
        val peaks = WavAudioUtils.parsePeaksCsv(export.waveformPeaksCsv)
        _state.update {
            it.copy(
                activeExport = export,
                isPlaying = false,
                isPreparing = true,
                positionMs = 0L,
                durationMs = export.durationMs,
                waveformPeaks = peaks,
                isExpanded = expand || it.isExpanded,
                errorMessage = null
            )
        }

        try {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnPreparedListener { player ->
                    val realDuration = player.duration.toLong().coerceAtLeast(export.durationMs)
                    applySpeed(player, _state.value.playbackSpeed)
                    player.start()
                    _state.update {
                        it.copy(
                            isPreparing = false,
                            isPlaying = true,
                            durationMs = realDuration,
                            positionMs = 0L
                        )
                    }
                    startProgressPolling()
                }
                setOnCompletionListener {
                    stopProgressPolling()
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            positionMs = it.durationMs
                        )
                    }
                }
                setOnErrorListener { _, what, extra ->
                    Log.e(TAG, "MediaPlayer error what=$what extra=$extra")
                    stopProgressPolling()
                    _state.update {
                        it.copy(
                            isPreparing = false,
                            isPlaying = false,
                            errorMessage = "Could not play this audio file."
                        )
                    }
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start playback", e)
            _state.update {
                it.copy(
                    isPreparing = false,
                    isPlaying = false,
                    errorMessage = e.localizedMessage ?: "Playback failed."
                )
            }
        }
    }

    fun togglePlayPause() {
        val mp = mediaPlayer ?: run {
            _state.value.activeExport?.let { playExport(it) }
            return
        }
        try {
            if (mp.isPlaying) {
                mp.pause()
                stopProgressPolling()
                _state.update { it.copy(isPlaying = false) }
            } else {
                if (_state.value.positionMs >= _state.value.durationMs && _state.value.durationMs > 0) {
                    mp.seekTo(0)
                }
                applySpeed(mp, _state.value.playbackSpeed)
                mp.start()
                _state.update { it.copy(isPlaying = true) }
                startProgressPolling()
            }
        } catch (e: Exception) {
            Log.e(TAG, "togglePlayPause failed", e)
        }
    }

    fun pause() {
        val mp = mediaPlayer ?: return
        runCatching {
            if (mp.isPlaying) {
                mp.pause()
                stopProgressPolling()
                _state.update { it.copy(isPlaying = false) }
            }
        }
    }

    fun seekToFraction(fraction: Float) {
        val duration = _state.value.durationMs
        if (duration <= 0) return
        val target = (duration * fraction.coerceIn(0f, 1f)).toLong()
        seekTo(target)
    }

    fun seekBy(deltaMs: Long) {
        val target = (_state.value.positionMs + deltaMs).coerceIn(0L, _state.value.durationMs)
        seekTo(target)
    }

    fun seekTo(positionMs: Long) {
        val mp = mediaPlayer ?: return
        val clamped = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(0L))
        runCatching {
            mp.seekTo(clamped.toInt())
            _state.update { it.copy(positionMs = clamped) }
        }
    }

    fun cyclePlaybackSpeed() {
        val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val currentIdx = speeds.indexOfFirst { it == _state.value.playbackSpeed }
        val nextSpeed = speeds[(currentIdx + 1) % speeds.size]
        _state.update { it.copy(playbackSpeed = nextSpeed) }
        mediaPlayer?.let { mp -> applySpeed(mp, nextSpeed) }
    }

    fun setExpanded(expanded: Boolean) {
        _state.update { it.copy(isExpanded = expanded) }
    }

    fun close() {
        releaseMediaPlayer()
        _state.value = PlayerState()
    }

    fun notifyExportDeleted(exportId: Long) {
        if (_state.value.activeExport?.id == exportId) {
            close()
        }
    }

    private fun applySpeed(mp: MediaPlayer, speed: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                val params = mp.playbackParams ?: PlaybackParams()
                params.speed = speed
                mp.playbackParams = params
                if (!_state.value.isPlaying && !mp.isPlaying) {
                    // Setting playbackParams on some Android versions auto-starts; pause only if caller intended pause
                    mp.pause()
                }
            }
        }
    }

    private fun startProgressPolling() {
        stopProgressPolling()
        progressJob = scope.launch {
            while (isActive) {
                val mp = mediaPlayer
                if (mp != null && runCatching { mp.isPlaying }.getOrDefault(false)) {
                    val pos = runCatching { mp.currentPosition.toLong() }.getOrDefault(0L)
                    _state.update { it.copy(positionMs = pos.coerceAtLeast(0L)) }
                }
                delay(180L)
            }
        }
    }

    private fun stopProgressPolling() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun releaseMediaPlayer() {
        stopProgressPolling()
        mediaPlayer?.let { mp ->
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.reset()
                mp.release()
            }
        }
        mediaPlayer = null
    }
}
