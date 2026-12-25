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
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.OfflineBolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.VoiceEngine
import com.example.tts.VoiceOption
import com.example.tts.VoicePreviewState
import com.example.ui.MainUiState
import com.example.ui.VoiceFilter
import com.example.ui.components.EngineBadge
import com.example.ui.components.EqualizerBars
import com.example.ui.theme.MonoMetricMedium

@Composable
fun VoicesScreen(
    uiState: MainUiState,
    previewState: VoicePreviewState,
    onFilterChange: (VoiceFilter) -> Unit,
    onSelectVoice: (VoiceOption) -> Unit,
    onPreviewVoice: (VoiceOption) -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    bottomContentPadding: Dp,
    modifier: Modifier = Modifier
) {
    val displayedVoices = remember(uiState.voiceFilter, uiState.aiVoices, uiState.offlineVoices) {
        when (uiState.voiceFilter) {
            VoiceFilter.ALL -> uiState.aiVoices + uiState.offlineVoices
            VoiceFilter.AI -> uiState.aiVoices
            VoiceFilter.OFFLINE -> uiState.offlineVoices
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 16.dp,
                bottom = bottomContentPadding + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.voices_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.voices_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Console Tuning Deck (Speed & Pitch)
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "DELIVERY CALIBRATION",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.label_speed),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = String.format("%.2f×", uiState.speechRate),
                                    style = MonoMetricMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = uiState.speechRate,
                                onValueChange = onSpeechRateChange,
                                valueRange = 0.5f..2.0f,
                                steps = 11,
                                modifier = Modifier.testTag("speech_rate_slider"),
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${stringResource(R.string.label_pitch)} (Offline voices)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = String.format("%.2f×", uiState.pitch),
                                    style = MonoMetricMedium,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                            Slider(
                                value = uiState.pitch,
                                onValueChange = onPitchChange,
                                valueRange = 0.7f..1.5f,
                                steps = 7,
                                modifier = Modifier.testTag("speech_pitch_slider"),
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.tertiary,
                                    activeTrackColor = MaterialTheme.colorScheme.tertiary
                                )
                            )
                        }
                    }
                }
            }

            // Engine Filter Chips
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VoiceFilterChip(
                        label = "All (${uiState.aiVoices.size + uiState.offlineVoices.size})",
                        selected = uiState.voiceFilter == VoiceFilter.ALL,
                        onClick = { onFilterChange(VoiceFilter.ALL) },
                        testTag = "voice_filter_all"
                    )
                    VoiceFilterChip(
                        label = "AI Studio (${uiState.aiVoices.size})",
                        selected = uiState.voiceFilter == VoiceFilter.AI,
                        onClick = { onFilterChange(VoiceFilter.AI) },
                        icon = Icons.Outlined.Cloud,
                        testTag = "voice_filter_ai"
                    )
                    VoiceFilterChip(
                        label = "Offline (${uiState.offlineVoices.size})",
                        selected = uiState.voiceFilter == VoiceFilter.OFFLINE,
                        onClick = { onFilterChange(VoiceFilter.OFFLINE) },
                        icon = Icons.Outlined.OfflineBolt,
                        testTag = "voice_filter_offline"
                    )
                }
            }

            if (uiState.voiceFilter == VoiceFilter.OFFLINE && uiState.offlineEngineError != null) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = uiState.offlineEngineError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            if (displayedVoices.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (uiState.offlineEngineReady) {
                                "No installed offline voices found on this device. You can still use AI Studio voices."
                            } else {
                                "Loading installed device voices…"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                items(
                    items = displayedVoices,
                    key = { "${it.engine.name}_${it.id}" }
                ) { voice ->
                    val isSelected = uiState.selectedVoice.id == voice.id &&
                        uiState.selectedVoice.engine == voice.engine
                    val isPreviewLoading = previewState is VoicePreviewState.Loading && previewState.voiceId == voice.id
                    val isPreviewPlaying = previewState is VoicePreviewState.Playing && previewState.voiceId == voice.id
                    val previewError = (previewState as? VoicePreviewState.Error)
                        ?.takeIf { it.voiceId == voice.id }?.message

                    VoiceChannelCard(
                        voice = voice,
                        isSelected = isSelected,
                        isPreviewLoading = isPreviewLoading,
                        isPreviewPlaying = isPreviewPlaying,
                        previewError = previewError,
                        onSelect = { onSelectVoice(voice) },
                        onPreview = { onPreviewVoice(voice) }
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
        leadingIcon = if (icon != null) {
            {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
            }
        } else null,
        modifier = Modifier.testTag(testTag),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.primary,
            selectedLeadingIconColor = MaterialTheme.colorScheme.primary
        )
    )
}

@Composable
private fun VoiceChannelCard(
    voice: VoiceOption,
    isSelected: Boolean,
    isPreviewLoading: Boolean,
    isPreviewPlaying: Boolean,
    previewError: String?,
    onSelect: () -> Unit,
    onPreview: () -> Unit
) {
    val accent = if (voice.engine == VoiceEngine.AI) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.tertiary
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("voice_card_${voice.id}")
            .clickable(onClick = onSelect),
        color = if (isSelected) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Avatar monogram pill
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (isPreviewPlaying) {
                        EqualizerBars(color = accent, height = 18.dp, modifier = Modifier.width(22.dp))
                    } else {
                        Text(
                            text = voice.displayName.take(2).uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = accent
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = voice.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = stringResource(R.string.label_voice_selected),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EngineBadge(engine = voice.engine.name)
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = voice.styleTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                FilledTonalIconButton(
                    onClick = onPreview,
                    modifier = Modifier.testTag("preview_voice_${voice.id}"),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (isPreviewPlaying) accent.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = if (isPreviewPlaying) accent else MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    when {
                        isPreviewLoading -> CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = accent
                        )
                        isPreviewPlaying -> Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = stringResource(R.string.action_stop_preview),
                            modifier = Modifier.size(20.dp)
                        )
                        else -> Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.action_preview_voice),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Text(
                text = voice.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (previewError != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = previewError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}
