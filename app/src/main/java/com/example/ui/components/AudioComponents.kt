package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.local.AudioExportFormat
import com.example.data.local.VoiceEngine
import kotlin.math.sin

@Composable
fun FormatBadge(
    format: String,
    modifier: Modifier = Modifier
) {
    val isMp3 = format.equals(AudioExportFormat.MP3.name, ignoreCase = true)
    val accent = if (isMp3) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
    val container = if (isMp3) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer

    Surface(
        modifier = modifier,
        color = container.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = format.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun EngineBadge(
    engine: String,
    modifier: Modifier = Modifier
) {
    val isAi = engine.equals(VoiceEngine.AI.name, ignoreCase = true)
    val accent = if (isAi) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
    val container = if (isAi) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.tertiaryContainer
    val label = if (isAi) "AI STUDIO" else "OFFLINE"

    Surface(
        modifier = modifier,
        color = container.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(6.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = accent
            )
        }
    }
}

@Composable
fun EqualizerBars(
    color: Color = MaterialTheme.colorScheme.primary,
    height: Dp = 18.dp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "eq_bars")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "eq_phase"
    )

    Canvas(modifier = modifier.height(height)) {
        val barCount = 4
        val gap = 3.dp.toPx()
        val barWidth = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(2f)
        for (i in 0 until barCount) {
            val factor = (0.35f + 0.6f * ((sin(phase + i * 1.4f) + 1f) * 0.5f)).coerceIn(0.22f, 1f)
            val barH = size.height * factor
            val x = i * (barWidth + gap)
            drawRoundRect(
                color = color,
                topLeft = Offset(x, (size.height - barH) / 2f),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
fun LiveRenderWaveform(
    levels: List<Float>,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val muted = MaterialTheme.colorScheme.outline

    val transition = rememberInfiniteTransition(label = "render_wave")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
    ) {
        val barCount = 32
        val gap = 4.dp.toPx()
        val barWidth = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(2f)
        val brush = Brush.horizontalGradient(listOf(primary, secondary))

        for (i in 0 until barCount) {
            val level = if (levels.isNotEmpty() && i < levels.size) {
                levels[i]
            } else if (isActive) {
                (0.2f + 0.55f * ((sin(pulse + i * 0.45f) + 1f) * 0.5f))
            } else {
                0.15f
            }
            val barH = (size.height * level.coerceIn(0.1f, 0.96f)).coerceAtLeast(4.dp.toPx())
            val x = i * (barWidth + gap)
            val y = (size.height - barH) / 2f
            drawRoundRect(
                brush = if (i < levels.size || isActive) brush else Brush.linearGradient(listOf(muted, muted)),
                topLeft = Offset(x, y),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
fun InteractiveWaveformScrubber(
    peaks: List<Float>,
    progress: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val activeAccent = MaterialTheme.colorScheme.secondary
    val inactiveColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
    val playheadColor = MaterialTheme.colorScheme.onSurface

    val safePeaks = if (peaks.isNotEmpty()) peaks else List(64) { i ->
        (0.22f + 0.55f * ((sin(i * 0.55f) + 1f) * 0.5f))
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeek(frac)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeek(frac)
                }
            }
    ) {
        val count = safePeaks.size
        val gap = 2.5.dp.toPx()
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
        val clampedProgress = progress.coerceIn(0f, 1f)
        val playheadX = size.width * clampedProgress

        for (i in 0 until count) {
            val x = i * (barWidth + gap)
            val center = x + barWidth / 2f
            val h = (size.height * 0.85f * safePeaks[i].coerceIn(0.1f, 1f)).coerceAtLeast(5.dp.toPx())
            val y = (size.height - h) / 2f
            val isPlayed = center <= playheadX

            val color = if (isPlayed) {
                if (clampedProgress > 0.75f && i > count * 0.7f) activeAccent else activeColor
            } else {
                inactiveColor
            }

            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }

        // Crisp vertical playhead cursor
        drawRoundRect(
            color = playheadColor,
            topLeft = Offset((playheadX - 1.5.dp.toPx()).coerceIn(0f, size.width - 3.dp.toPx()), 2.dp.toPx()),
            size = Size(3.dp.toPx(), size.height - 4.dp.toPx()),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        )
    }
}

@Composable
fun CapacityVuBar(
    wordCount: Int,
    targetMaxWords: Int = 20_000,
    modifier: Modifier = Modifier
) {
    val ratio = (wordCount.toFloat() / targetMaxWords.toFloat()).coerceIn(0f, 1f)
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val cyan = MaterialTheme.colorScheme.primary
    val amber = MaterialTheme.colorScheme.secondary
    val emerald = MaterialTheme.colorScheme.tertiary

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
    ) {
        drawRoundRect(
            color = track,
            size = size,
            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
        )
        if (ratio > 0f) {
            val fillWidth = (size.width * ratio).coerceAtLeast(6.dp.toPx())
            val brush = Brush.horizontalGradient(
                listOf(emerald, cyan, amber)
            )
            drawRoundRect(
                brush = brush,
                size = Size(fillWidth, size.height),
                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
            )
        }
    }
}
