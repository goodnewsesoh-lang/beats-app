@file:OptIn(ExperimentalLayoutApi::class)

package com.beats.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.beats.app.ui.theme.Amber
import com.beats.app.ui.theme.Coral
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun parsePeaks(text: String): List<Float> =
    text.split(',').mapNotNull { it.trim().toIntOrNull()?.div(1000f) }

fun formatTime(milliseconds: Long): String {
    val totalSeconds = (milliseconds / 1000).coerceAtLeast(0)
    return "%d:%02d".format(Locale.US, totalSeconds / 60, totalSeconds % 60)
}

fun formatSeconds(seconds: Int): String = formatTime(seconds * 1000L)

fun formatDate(millis: Long): String =
    SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(millis))

fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        // No browser installed. Nothing else to do.
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.padding(top = 22.dp, bottom = 8.dp),
    )
}

@Composable
fun ChipGroup(options: List<String>, selected: Set<String>, onToggle: (String) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            FilterChip(
                selected = option in selected,
                onClick = { onToggle(option) },
                label = { Text(option) },
            )
        }
    }
}

/** The five-bar Beats mark, used on the welcome screen. */
@Composable
fun BeatsMark(modifier: Modifier = Modifier) {
    val heights = listOf(0.34f, 0.6f, 1f, 0.5f, 0.76f)
    Canvas(modifier) {
        val count = heights.size
        val gap = size.width * 0.07f
        val bar = (size.width - gap * (count - 1)) / count
        val brush = Brush.verticalGradient(listOf(Amber, Coral))
        heights.forEachIndexed { index, fraction ->
            val barHeight = size.height * fraction
            drawRoundRect(
                brush = brush,
                topLeft = Offset(index * (bar + gap), (size.height - barHeight) / 2),
                size = Size(bar, barHeight),
                cornerRadius = CornerRadius(bar / 2),
            )
        }
    }
}

/** Draws the song as bars. The part already played is coloured; tap or drag to jump. */
@Composable
fun Waveform(
    peaks: List<Float>,
    progress: Float,
    modifier: Modifier = Modifier,
    playedColor: Color = MaterialTheme.colorScheme.tertiary,
    restColor: Color = MaterialTheme.colorScheme.outlineVariant,
    onSeek: ((Float) -> Unit)? = null,
) {
    val currentSeek by rememberUpdatedState(onSeek)
    val seekModifier = if (onSeek != null) {
        Modifier
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    currentSeek?.invoke((offset.x / size.width).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    currentSeek?.invoke((change.position.x / size.width).coerceIn(0f, 1f))
                }
            }
    } else {
        Modifier
    }
    Canvas(modifier.then(seekModifier)) {
        val count = peaks.size
        if (count == 0) return@Canvas
        val gap = 3.dp.toPx()
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1f)
        peaks.forEachIndexed { index, peak ->
            val barHeight = (size.height * (0.12f + 0.88f * peak)).coerceAtMost(size.height)
            val played = (index + 0.5f) / count <= progress
            drawRoundRect(
                color = if (played) playedColor else restColor,
                topLeft = Offset(index * (barWidth + gap), (size.height - barHeight) / 2),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2),
            )
        }
    }
}
