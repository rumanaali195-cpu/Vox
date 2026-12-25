package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.OfflineBolt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.TextChunker
import com.example.data.local.AudioExportEntity
import com.example.data.local.AudioExportFormat
import com.example.tts.ExportPresets
import com.example.tts.SynthesisJobState
import com.example.ui.MainUiState
import com.example.ui.theme.MonoMetricLarge
import com.example.ui.theme.MonoMetricMedium
import com.example.ui.theme.MonoTimecode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportStudioSheet(
    uiState: MainUiState,
    synthesisState: SynthesisJobState,
    estimatedSizeBytes: Long,
    onDismiss: () -> Unit,
    onFormatSelected: (AudioExportFormat) -> Unit,
    onMp3BitrateSelected: (Int) -> Unit,
    onWavSampleRateSelected: (Int) -> Unit,
    onFileNameChange: (String) -> Unit,
    onStartRender: () -> Unit,
    onCancelRender: () -> Unit,
    onFallbackOffline: () -> Unit,
    onPlayExport: (AudioExportEntity) -> Unit,
    onDownloadExport: (AudioExportEntity) -> Unit,
    onShareExport: (AudioExportEntity) -> Unit
) {
    val isBusy = synthesisState is SynthesisJobState.Preparing ||
        synthesisState is SynthesisJobState.Synthesizing ||
        synthesisState is SynthesisJobState.Encoding

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = { if (!isBusy) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.export_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${uiState.scriptStats.wordCount} words  •  ${uiState.selectedVoice.displayName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!isBusy) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }
            }

            when (synthesisState) {
                is SynthesisJobState.Idle, SynthesisJobState.Cancelled -> {
                    ExportSetupBody(
                        uiState = uiState,
                        estimatedSizeBytes = estimatedSizeBytes,
                        onFormatSelected = onFormatSelected,
                        onMp3BitrateSelected = onMp3BitrateSelected,
                        onWavSampleRateSelected = onWavSampleRateSelected,
                        onFileNameChange = onFileNameChange,
                        onStartRender = onStartRender
                    )
                }

                is SynthesisJobState.Preparing -> {
                    RenderConsoleBody(
                        percent = 0.04f,
                        title = "Preparing Pipeline",
                        statusLabel = synthesisState.statusLabel,
                        chunkLabel = "0 / ${synthesisState.totalChunks}",
                        elapsedLabel = "00:00",
                        etaLabel = "Calculating…",
                        levels = emptyList(),
                        onCancel = onCancelRender
                    )
                }

                is SynthesisJobState.Synthesizing -> {
                    RenderConsoleBody(
                        percent = synthesisState.percent,
                        title = "Rendering Audio",
                        statusLabel = synthesisState.statusLabel,
                        chunkLabel = "${synthesisState.currentChunk} / ${synthesisState.totalChunks}",
                        elapsedLabel = TextChunker.formatDurationMs(synthesisState.elapsedMs),
                        etaLabel = if (synthesisState.etaMs > 0L) TextChunker.formatDurationMs(synthesisState.etaMs) else "Calculating…",
                        levels = synthesisState.recentLevels,
                        onCancel = onCancelRender
                    )
                }

                is SynthesisJobState.Encoding -> {
                    RenderConsoleBody(
                        percent = synthesisState.percent,
                        title = "Mastering ${synthesisState.format.label}",
                        statusLabel = synthesisState.statusLabel,
                        chunkLabel = "Finalizing",
                        elapsedLabel = "Almost done",
                        etaLabel = "00:02",
                        levels = List(24) { 0.45f },
                        onCancel = onCancelRender
                    )
                }

                is SynthesisJobState.Completed -> {
                    ExportCompletedBody(
                        export = synthesisState.export,
                        onPlay = {
                            onPlayExport(synthesisState.export)
                            onDismiss()
                        },
                        onDownload = { onDownloadExport(synthesisState.export) },
                        onShare = { onShareExport(synthesisState.export) },
                        onDone = onDismiss
                    )
                }

                is SynthesisJobState.Error -> {
                    ExportErrorBody(
                        message = synthesisState.message,
                        canFallbackOffline = synthesisState.canFallbackOffline && uiState.offlineVoices.isNotEmpty(),
                        onRetry = onStartRender,
                        onFallbackOffline = onFallbackOffline,
                        onClose = onDismiss
                    )
                }
            }
        }
    }
}

@Composable
private fun ExportSetupBody(
    uiState: MainUiState,
    estimatedSizeBytes: Long,
    onFormatSelected: (AudioExportFormat) -> Unit,
    onMp3BitrateSelected: (Int) -> Unit,
    onWavSampleRateSelected: (Int) -> Unit,
    onFileNameChange: (String) -> Unit,
    onStartRender: () -> Unit
) {
    val cfg = uiState.exportConfig
    val lowSpaceWarning = cfg.availableStorageBytes > 0L && estimatedSizeBytes > (cfg.availableStorageBytes * 0.9)

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Format selector cards
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.export_format).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FormatChoiceCard(
                    format = AudioExportFormat.MP3,
                    subtitle = "Compact • Shareable",
                    selected = cfg.format == AudioExportFormat.MP3,
                    onClick = { onFormatSelected(AudioExportFormat.MP3) },
                    modifier = Modifier.weight(1f).testTag("export_format_mp3")
                )
                FormatChoiceCard(
                    format = AudioExportFormat.WAV,
                    subtitle = "Uncompressed PCM",
                    selected = cfg.format == AudioExportFormat.WAV,
                    onClick = { onFormatSelected(AudioExportFormat.WAV) },
                    modifier = Modifier.weight(1f).testTag("export_format_wav")
                )
            }
        }

        // Quality Presets
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.export_quality).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (cfg.format == AudioExportFormat.MP3) {
                    ExportPresets.mp3Presets.forEach { preset ->
                        PresetCard(
                            label = preset.label,
                            detail = preset.detail,
                            selected = cfg.mp3BitrateKbps == preset.bitrateKbps,
                            onClick = { onMp3BitrateSelected(preset.bitrateKbps) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    ExportPresets.wavPresets.forEach { preset ->
                        PresetCard(
                            label = preset.label,
                            detail = preset.detail,
                            selected = cfg.wavSampleRateHz == preset.sampleRateHz,
                            onClick = { onWavSampleRateSelected(preset.sampleRateHz) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Filename input
        OutlinedTextField(
            value = cfg.fileNameBase,
            onValueChange = onFileNameChange,
            modifier = Modifier.fillMaxWidth().testTag("export_filename_input"),
            label = { Text(stringResource(R.string.export_filename)) },
            suffix = {
                Text(
                    text = ".${cfg.format.extension}",
                    style = MonoMetricMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            },
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
            )
        )

        // Size & Duration Estimator Card
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = MaterialTheme.shapes.medium
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.export_est_size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = TextChunker.formatFileSize(estimatedSizeBytes),
                        style = MonoMetricMedium,
                        color = if (lowSpaceWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Est. Duration",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = TextChunker.formatDuration(uiState.scriptStats.estimatedDurationSeconds),
                        style = MonoMetricMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.export_free_space),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = TextChunker.formatFileSize(cfg.availableStorageBytes),
                        style = MonoTimecode,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
        }

        if (lowSpaceWarning) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                shape = MaterialTheme.shapes.small
            ) {
                Text(
                    text = "Low storage warning: consider switching to MP3 64 kbps for a much smaller file.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        Button(
            onClick = onStartRender,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("start_render_button"),
            shape = MaterialTheme.shapes.medium
        ) {
            Icon(Icons.Rounded.GraphicEq, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Render ${cfg.format.label} Audio",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
            )
        }
    }
}

@Composable
private fun FormatChoiceCard(
    format: AudioExportFormat,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (format == AudioExportFormat.MP3) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        color = if (selected) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) accent else MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = format.label,
                style = MaterialTheme.typography.titleLarge,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PresetCard(
    label: String,
    detail: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
        }
    }
}

@Composable
private fun RenderConsoleBody(
    percent: Float,
    title: String,
    statusLabel: String,
    chunkLabel: String,
    elapsedLabel: String,
    etaLabel: String,
    levels: List<Float>,
    onCancel: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${(percent * 100).toInt().coerceIn(0, 100)}%",
                    style = MonoMetricLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            LiveRenderWaveform(levels = levels, isActive = true)

            LinearProgressIndicator(
                progress = { percent.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )

            Text(
                text = statusLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("SEGMENTS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(chunkLabel, style = MonoMetricMedium, color = MaterialTheme.colorScheme.onSurface)
                }
                Column {
                    Text("ELAPSED", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(elapsedLabel, style = MonoMetricMedium, color = MaterialTheme.colorScheme.onSurface)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("ETA", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(etaLabel, style = MonoMetricMedium, color = MaterialTheme.colorScheme.tertiary)
                }
            }
        }
    }

    OutlinedButton(
        onClick = onCancel,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("cancel_render_button"),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
    ) {
        Text(stringResource(R.string.action_cancel_render))
    }
}

@Composable
private fun ExportCompletedBody(
    export: AudioExportEntity,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    onDone: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(44.dp)
            )
            Text(
                text = "Master Export Ready",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = export.fileName,
                style = MonoTimecode,
                color = MaterialTheme.colorScheme.tertiary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FormatBadge(format = export.format)
                EngineBadge(engine = export.voiceEngine)
                Text(
                    text = "${TextChunker.formatDurationMs(export.durationMs)} • ${TextChunker.formatFileSize(export.fileSizeBytes)}",
                    style = MonoTimecode,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Button(
            onClick = onDownload,
            modifier = Modifier.weight(1f).height(50.dp).testTag("export_complete_download")
        ) {
            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.action_download))
        }
        FilledTonalButton(
            onClick = onPlay,
            modifier = Modifier.weight(1f).height(50.dp).testTag("export_complete_play")
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text("Play")
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedButton(
            onClick = onShare,
            modifier = Modifier.weight(1f).height(48.dp)
        ) {
            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.action_share))
        }
        OutlinedButton(
            onClick = onDone,
            modifier = Modifier.weight(1f).height(48.dp)
        ) {
            Text(stringResource(R.string.action_done))
        }
    }
}

@Composable
private fun ExportErrorBody(
    message: String,
    canFallbackOffline: Boolean,
    onRetry: () -> Unit,
    onFallbackOffline: () -> Unit,
    onClose: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Synthesis Interrupted",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }

    if (canFallbackOffline) {
        Button(
            onClick = onFallbackOffline,
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("fallback_offline_button"),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.tertiary,
                contentColor = MaterialTheme.colorScheme.onTertiary
            )
        ) {
            Icon(Icons.Outlined.OfflineBolt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.action_switch_offline))
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedButton(onClick = onRetry, modifier = Modifier.weight(1f).height(48.dp)) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.action_retry))
        }
        OutlinedButton(onClick = onClose, modifier = Modifier.weight(1f).height(48.dp)) {
            Text("Close")
        }
    }
}
