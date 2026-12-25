package com.example.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.audio.DownloadExportManager
import com.example.data.local.AudioExportFormat
import com.example.ui.components.ExpandedAudioPlayerSheet
import com.example.ui.components.ExportStudioSheet
import com.example.ui.components.MiniAudioPlayerBar
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.VoicesScreen
import java.io.File

@Composable
fun VoxForgeApp(
    viewModel: MainViewModel
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val savedProjects by viewModel.savedProjects.collectAsStateWithLifecycle()
    val savedExports by viewModel.savedExports.collectAsStateWithLifecycle()
    val synthesisState by viewModel.synthesisState.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val previewState by viewModel.previewState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    // Zero-permission .TXT / .MD document picker
    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importDocument(uri)
    }

    // Zero-permission SAF Save-As launcher for MP3 / WAV export
    val createMp3Launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(AudioExportFormat.MP3.mimeType)
    ) { uri -> viewModel.completeSafSave(uri) }

    val createWavLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(AudioExportFormat.WAV.mimeType)
    ) { uri -> viewModel.completeSafSave(uri) }

    // Handle one-shot UI events (snackbars, SAF launch, share sheet)
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.Snackbar -> {
                    val result = snackbarHostState.showSnackbar(
                        message = event.message,
                        actionLabel = event.actionLabel,
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed && event.exportId != null) {
                        savedExports.firstOrNull { it.id == event.exportId }?.let {
                            viewModel.audioPlayer.playExport(it, expand = true)
                        }
                    }
                }
                is UiEvent.LaunchSafSave -> {
                    if (event.export.format == AudioExportFormat.MP3.name) {
                        createMp3Launcher.launch(event.export.fileName)
                    } else {
                        createWavLauncher.launch(event.export.fileName)
                    }
                }
                is UiEvent.LaunchShare -> {
                    val mime = if (event.export.format == AudioExportFormat.MP3.name) {
                        AudioExportFormat.MP3.mimeType
                    } else {
                        AudioExportFormat.WAV.mimeType
                    }
                    val file = File(event.export.localPath)
                    if (file.exists()) {
                        val intent = DownloadExportManager.buildShareIntent(context, file, mime, event.export.title)
                        context.startActivity(Intent.createChooser(intent, "Share audio"))
                    }
                }
            }
        }
    }

    // Return to Studio tab when pressing Back from secondary tabs
    BackHandler(enabled = uiState.activeTab != StudioDestination.STUDIO && !playerState.isExpanded) {
        viewModel.selectTab(StudioDestination.STUDIO)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 700.dp
        val miniPlayerExtraPadding = if (playerState.activeExport != null) 78.dp else 0.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    Column {
                        if (playerState.activeExport != null) {
                            MiniAudioPlayerBar(
                                playerState = playerState,
                                onTogglePlay = { viewModel.audioPlayer.togglePlayPause() },
                                onExpand = { viewModel.audioPlayer.setExpanded(true) },
                                onClose = { viewModel.audioPlayer.close() }
                            )
                        }
                        VoxForgeBottomNav(
                            activeTab = uiState.activeTab,
                            onSelectTab = viewModel::selectTab
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    VoxForgeNavRail(
                        activeTab = uiState.activeTab,
                        onSelectTab = viewModel::selectTab,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (uiState.activeTab) {
                        StudioDestination.STUDIO -> {
                            StudioScreen(
                                uiState = uiState,
                                onTitleChange = viewModel::updateScriptTitle,
                                onTextChange = viewModel::updateScriptText,
                                onImportDocument = {
                                    openDocumentLauncher.launch(arrayOf("text/plain", "text/markdown", "text/*"))
                                },
                                onLoadSample = viewModel::loadSampleScript,
                                onSaveDraft = viewModel::saveCurrentDraft,
                                onClearScript = viewModel::clearScript,
                                onOpenVoices = { viewModel.selectTab(StudioDestination.VOICES) },
                                onToggleChunkMode = viewModel::toggleChunkPreviewMode,
                                onOpenExport = viewModel::openExportSheet,
                                bottomContentPadding = if (useNavRail) miniPlayerExtraPadding else 8.dp
                            )
                        }

                        StudioDestination.VOICES -> {
                            VoicesScreen(
                                uiState = uiState,
                                previewState = previewState,
                                onFilterChange = viewModel::setVoiceFilter,
                                onSelectVoice = viewModel::selectVoice,
                                onPreviewVoice = viewModel::previewVoice,
                                onSpeechRateChange = viewModel::updateSpeechRate,
                                onPitchChange = viewModel::updatePitch,
                                bottomContentPadding = if (useNavRail) miniPlayerExtraPadding else 8.dp
                            )
                        }

                        StudioDestination.LIBRARY -> {
                            LibraryScreen(
                                uiState = uiState,
                                exports = savedExports,
                                drafts = savedProjects,
                                playerState = playerState,
                                onSelectTab = viewModel::selectLibraryTab,
                                onSearchChange = viewModel::updateLibrarySearch,
                                onFormatFilterChange = viewModel::setLibraryFormatFilter,
                                onPlayExport = { viewModel.audioPlayer.toggleExport(it) },
                                onDownloadExport = viewModel::downloadExport,
                                onSaveAsExport = viewModel::requestSafSaveAs,
                                onShareExport = viewModel::shareExport,
                                onDeleteExport = viewModel::deleteExport,
                                onOpenDraft = viewModel::openDraft,
                                onDeleteDraft = viewModel::deleteDraft,
                                onGoToStudio = { viewModel.selectTab(StudioDestination.STUDIO) },
                                bottomContentPadding = if (useNavRail) miniPlayerExtraPadding else 8.dp
                            )
                        }
                    }

                    if (useNavRail && playerState.activeExport != null) {
                        MiniAudioPlayerBar(
                            playerState = playerState,
                            onTogglePlay = { viewModel.audioPlayer.togglePlayPause() },
                            onExpand = { viewModel.audioPlayer.setExpanded(true) },
                            onClose = { viewModel.audioPlayer.close() },
                            modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
                        )
                    }
                }
            }
        }
    }

    if (uiState.exportConfig.isVisible) {
        ExportStudioSheet(
            uiState = uiState,
            synthesisState = synthesisState,
            estimatedSizeBytes = viewModel.estimateExportSizeBytes(),
            onDismiss = viewModel::dismissExportSheet,
            onFormatSelected = viewModel::setExportFormat,
            onMp3BitrateSelected = viewModel::setMp3Bitrate,
            onWavSampleRateSelected = viewModel::setWavSampleRate,
            onFileNameChange = viewModel::setExportFileName,
            onStartRender = viewModel::startExportRender,
            onCancelRender = viewModel::cancelExportRender,
            onFallbackOffline = viewModel::fallbackToOfflineAndRetry,
            onPlayExport = { viewModel.audioPlayer.playExport(it, expand = true) },
            onDownloadExport = viewModel::downloadExport,
            onShareExport = viewModel::shareExport
        )
    }

    if (playerState.isExpanded && playerState.activeExport != null) {
        ExpandedAudioPlayerSheet(
            playerState = playerState,
            onDismiss = { viewModel.audioPlayer.setExpanded(false) },
            onTogglePlay = { viewModel.audioPlayer.togglePlayPause() },
            onSeekFraction = { viewModel.audioPlayer.seekToFraction(it) },
            onSeekBy = { viewModel.audioPlayer.seekBy(it) },
            onCycleSpeed = { viewModel.audioPlayer.cyclePlaybackSpeed() },
            onDownload = viewModel::downloadExport,
            onShare = viewModel::shareExport
        )
    }
}

@Composable
private fun VoxForgeBottomNav(
    activeTab: StudioDestination,
    onSelectTab: (StudioDestination) -> Unit
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp
    ) {
        StudioDestination.entries.forEach { dest ->
            val selected = dest == activeTab
            val (labelRes, selectedIcon, unselectedIcon, tag) = when (dest) {
                StudioDestination.STUDIO -> NavItemMeta(R.string.nav_studio, Icons.Filled.GraphicEq, Icons.Outlined.GraphicEq, "nav_studio")
                StudioDestination.VOICES -> NavItemMeta(R.string.nav_voices, Icons.Filled.RecordVoiceOver, Icons.Outlined.RecordVoiceOver, "nav_voices")
                StudioDestination.LIBRARY -> NavItemMeta(R.string.nav_library, Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic, "nav_library")
            }
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(dest) },
                modifier = Modifier.testTag(tag),
                icon = { Icon(if (selected) selectedIcon else unselectedIcon, contentDescription = null) },
                label = { Text(stringResource(labelRes)) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}

@Composable
private fun VoxForgeNavRail(
    activeTab: StudioDestination,
    onSelectTab: (StudioDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationRail(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        StudioDestination.entries.forEach { dest ->
            val selected = dest == activeTab
            val (labelRes, selectedIcon, unselectedIcon, tag) = when (dest) {
                StudioDestination.STUDIO -> NavItemMeta(R.string.nav_studio, Icons.Filled.GraphicEq, Icons.Outlined.GraphicEq, "nav_studio")
                StudioDestination.VOICES -> NavItemMeta(R.string.nav_voices, Icons.Filled.RecordVoiceOver, Icons.Outlined.RecordVoiceOver, "nav_voices")
                StudioDestination.LIBRARY -> NavItemMeta(R.string.nav_library, Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic, "nav_library")
            }
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(dest) },
                modifier = Modifier.testTag(tag),
                icon = { Icon(if (selected) selectedIcon else unselectedIcon, contentDescription = null) },
                label = { Text(stringResource(labelRes)) }
            )
        }
    }
}

private data class NavItemMeta(
    val labelRes: Int,
    val selectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    val unselectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    val tag: String
)
