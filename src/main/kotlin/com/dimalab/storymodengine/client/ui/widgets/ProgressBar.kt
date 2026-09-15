package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.ui.motion.UiEasing
import kotlinx.coroutines.isActive

/**
 * How far something has got: [progress] from 0 to 1, easing to each new value. `null` means it cannot be told — a
 * segment then sweeps across the bar for as long as that lasts.
 */
@Composable
fun ProgressBar(progress: Float?, id: String? = null, modifier: Modifier = Modifier) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    var width by remember { mutableStateOf(0f) }
    var phase by remember { mutableStateOf(0f) }
    if (progress == null) {
        // Counted in frames: the composition runs on an unconfined dispatcher, where delay() would resume off the client thread.
        LaunchedEffect(Unit) {
            val start = withFrameNanos { it }
            while (isActive) {
                val now = withFrameNanos { it }
                phase = ((now - start) % SWEEP_NANOS).toFloat() / SWEEP_NANOS
            }
        }
    }

    Box(
        id = id,
        modifier = Modifier
            .size(UiLength.Px(120f), UiLength.Px(6f))
            .borderRadius(3f)
            .background(colors.track)
            .clip()
            .onPlaced { if (it.width != width) width = it.width }
            then modifier,
    ) {
        if (progress != null) {
            Box(
                modifier = Modifier
                    .size(UiLength.Percent(progress.coerceIn(0f, 1f) * 100f), UiLength.Fill)
                    .borderRadius(3f)
                    .background(colors.accent)
                    .transition("size", 200L, UiEasing.EASE_OUT),
            )
        } else {
            val segment = width * 0.35f
            Box(
                modifier = Modifier
                    .size(UiLength.Px(segment), UiLength.Fill)
                    .position(phase * (width + segment) - segment, 0f)
                    .borderRadius(3f)
                    .background(colors.accent),
            )
        }
    }
}

private const val SWEEP_NANOS = 1_100_000_000L
