package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.audio.PlayerState
import com.example.audio.TextChunker
import com.example.data.local.AudioExportEntity
import com.example.data.local.ScriptProjectEntity
import com.example.ui.LibraryTab
import com.example.ui.MainUiState
import com.example.ui.components.EngineBadge
import com.example.ui.components.EqualizerBars
import com.example.ui.components.FormatBadge
import com.example.ui.theme.MonoTimecode
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LibraryScreen(
    uiState: MainUiState,
    exports: List<AudioExportEntity>,
    drafts: List<ScriptProjectEntity>,
    playerState: PlayerState,
    onSelectTab: (LibraryTab) -> Unit,
    onSearchChange: (String) -> Unit,
    onFormatFilterChange: (String) -> Unit,
    onPlayExport: (AudioExportEntity) -> Unit,
    onDownloadExport: (AudioExportEntity) -> Unit,
    onSaveAsExport: (AudioExportEntity) -> Unit,
    onShareExport: (AudioExportEntity) -> Unit,
    onDeleteExport: (AudioExportEntity) -> Unit,
    onOpenDraft: (ScriptProjectEntity) -> Unit,
    onDeleteDraft: (ScriptProjectEntity) -> Unit,
    onGoToStudio: () -> Unit,
    bottomContentPadding: Dp,
    modifier: Modifier = Modifier
) {
    var pendingDeleteExport by remember { mutableStateOf<AudioExportEntity?>(null) }
    var pendingDeleteDraft by remember { mutableStateOf<ScriptProjectEntity?>(null) }

    val filteredExports = remember(exports, uiState.librarySearch, uiState.libraryFormatFilter) {
        exports.filter { item ->
            val matchesFormat = uiState.libraryFormatFilter == "ALL" ||
                item.format.equals(uiState.libraryFormatFilter, ignoreCase = true)
            val matchesQuery = uiState.librarySearch.isBlank() ||
                item.title.contains(uiState.librarySearch, ignoreCase = true) ||
                item.fileName.contains(uiState.librarySearch, ignoreCase = true) ||
                item.voiceName.contains(uiState.librarySearch, ignoreCase = true)
            matchesFormat && matchesQuery
        }
    }

    val filteredDrafts = remember(drafts, uiState.librarySearch) {
        drafts.filter { item ->
            uiState.librarySearch.isBlank() ||
                item.title.contains(uiState.librarySearch, ignoreCase = true) ||
                item.previewText.contains(uiState.librarySearch, ignoreCase = true)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.library_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.library_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                SecondaryTabRow(
                    selectedTabIndex = if (uiState.libraryTab == LibraryTab.EXPORTS) 0 else 1,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Tab(
                        selected = uiState.libraryTab == LibraryTab.EXPORTS,
                        onClick = { onSelectTab(LibraryTab.EXPORTS) },
                        modifier = Modifier.testTag("library_tab_exports"),
                        text = { Text("${stringResource(R.string.tab_exports)} (${exports.size})") }
                    )
                    Tab(
                        selected = uiState.libraryTab == LibraryTab.DRAFTS,
                        onClick = { onSelectTab(LibraryTab.DRAFTS) },
                        modifier = Modifier.testTag("library_tab_drafts"),
                        text = { Text("${stringResource(R.string.tab_drafts)} (${drafts.size})") }
                    )
                }

                OutlinedTextField(
                    value = uiState.librarySearch,
                    onValueChange = onSearchChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("library_search_input"),
                    placeholder = { Text("Search titles, voices, or filenames…") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    )
                )

                if (uiState.libraryTab == LibraryTab.EXPORTS) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("ALL", "MP3", "WAV").forEach { fmt ->
                            FilterChip(
                                selected = uiState.libraryFormatFilter == fmt,
                                onClick = { onFormatFilterChange(fmt) },
                                label = { Text(fmt, style = MaterialTheme.typography.labelMedium) },
                                modifier = Modifier.testTag("library_filter_$fmt"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = bottomContentPadding + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (uiState.libraryTab == LibraryTab.EXPORTS) {
                    if (filteredExports.isEmpty()) {
                        item {
                            EmptyLibraryCard(
                                title = stringResource(R.string.empty_exports_title),
                                body = stringResource(R.string.empty_exports_body),
                                buttonLabel = "Go to Studio",
                                onAction = onGoToStudio
                            )
                        }
                    } else {
                        items(filteredExports, key = { it.id }) { item ->
                            val isActive = playerState.activeExport?.id == item.id
                            val isPlaying = isActive && playerState.isPlaying
                            AudioExportCard(
                                export = item,
                                isActive = isActive,
                                isPlaying = isPlaying,
                                onPlayToggle = { onPlayExport(item) },
                                onDownload = { onDownloadExport(item) },
                                onSaveAs = { onSaveAsExport(item) },
                                onShare = { onShareExport(item) },
                                onDelete = { pendingDeleteExport = item }
                            )
                        }
                    }
                } else {
                    if (filteredDrafts.isEmpty()) {
                        item {
                            EmptyLibraryCard(
                                title = stringResource(R.string.empty_drafts_title),
                                body = stringResource(R.string.empty_drafts_body),
                                buttonLabel = "New Script",
                                onAction = onGoToStudio
                            )
                        }
                    } else {
                        items(filteredDrafts, key = { it.id }) { draft ->
                            DraftProjectCard(
                                project = draft,
                                onOpen = { onOpenDraft(draft) },
                                onDelete = { pendingDeleteDraft = draft }
                            )
                        }
                    }
                }
            }
        }
    }

    pendingDeleteExport?.let { export ->
        AlertDialog(
            onDismissRequest = { pendingDeleteExport = null },
            title = { Text("Delete Export?") },
            text = { Text("Permanently remove \"${export.fileName}\" from your local library?") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteExport(export)
                    pendingDeleteExport = null
                }) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteExport = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    pendingDeleteDraft?.let { draft ->
        AlertDialog(
            onDismissRequest = { pendingDeleteDraft = null },
            title = { Text("Delete Draft?") },
            text = { Text("Permanently remove \"${draft.title}\" from your local drafts?") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteDraft(draft)
                    pendingDeleteDraft = null
                }) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteDraft = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun AudioExportCard(
    export: AudioExportEntity,
    isActive: Boolean,
    isPlaying: Boolean,
    onPlayToggle: () -> Unit,
    onDownload: () -> Unit,
    onSaveAs: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("export_card_${export.id}"),
        color = if (isActive) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FilledTonalIconButton(
                    onClick = onPlayToggle,
                    modifier = Modifier.testTag("play_export_${export.id}"),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (isPlaying) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        contentColor = if (isPlaying) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) {
                            stringResource(R.string.cd_pause)
                        } else {
                            stringResource(R.string.cd_play)
                        }
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = export.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isPlaying) {
                            EqualizerBars(
                                color = MaterialTheme.colorScheme.primary,
                                height = 14.dp,
                                modifier = Modifier.width(18.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FormatBadge(format = export.format)
                        EngineBadge(engine = export.voiceEngine)
                        Text(
                            text = export.qualityLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${TextChunker.formatDurationMs(export.durationMs)} • ${TextChunker.formatFileSize(export.fileSizeBytes)} • ${export.voiceName}",
                    style = MonoTimecode,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = dateFormat.format(Date(export.createdAt)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Action strip with full 48dp minimum touch targets
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDownload,
                        modifier = Modifier.testTag("download_export_${export.id}")
                    ) {
                        Icon(
                            imageVector = if (export.downloadUri != null) Icons.Rounded.CheckCircle else Icons.Outlined.Download,
                            contentDescription = null,
                            tint = if (export.downloadUri != null) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (export.downloadUri != null) "Saved" else stringResource(R.string.action_download),
                            color = if (export.downloadUri != null) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                        )
                    }

                    IconButton(
                        onClick = onSaveAs,
                        modifier = Modifier.testTag("save_as_export_${export.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DriveFileMove,
                            contentDescription = stringResource(R.string.action_save_as),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    IconButton(
                        onClick = onShare,
                        modifier = Modifier.testTag("share_export_${export.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = stringResource(R.string.action_share),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_export_${export.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DraftProjectCard(
    project: ScriptProjectEntity,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val numFormat = remember { NumberFormat.getIntegerInstance() }
    val dateFormat = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("draft_card_${project.id}")
            .clickable(onClick = onOpen),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Text(
                text = project.previewText.ifBlank { "Empty draft" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${numFormat.format(project.wordCount)} words • ${TextChunker.formatDuration(project.estimatedDurationSeconds)}",
                    style = MonoTimecode,
                    color = MaterialTheme.colorScheme.primary
                )
                TextButton(onClick = onOpen) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Open (${dateFormat.format(Date(project.updatedAt))})")
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryCard(
    title: String,
    body: String,
    buttonLabel: String,
    onAction: () -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_library_1798214459351)
    } else null

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AsyncImage(
                model = R.drawable.img_empty_library_1798214459351,
                contentDescription = stringResource(R.string.cd_empty_library),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onAction,
                shape = CircleShape,
                modifier = Modifier.testTag("empty_library_cta")
            ) {
                Text(buttonLabel)
            }
        }
    }
}
