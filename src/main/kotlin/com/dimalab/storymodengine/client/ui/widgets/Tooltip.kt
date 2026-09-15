package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.isActive

/**
 * Shows [text] next to [content] once the pointer has rested over it for [delayMillis]. The tooltip never takes the
 * pointer itself, so it cannot get in the way of what it describes.
 */
@Composable
fun Tooltip(
    text: String,
    delayMillis: Long = 500L,
    alignment: UiPopupAlignment = UiPopupAlignment.ABOVE_START,
    id: String? = null,
    modifier: Modifier = Modifier,
    content: UiContent,
) {
    val colors = LocalUiTheme.current.colors
    var hovering by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(hovering) {
        if (!hovering) {
            shown = false
            return@LaunchedEffect
        }
        // Counted in frames: the composition runs on an unconfined dispatcher, where delay() would resume off the client thread.
        val start = withFrameNanos { it }
        val delayNanos = delayMillis * 1_000_000L
        while (isActive && withFrameNanos { it } - start < delayNanos) {
            // Waiting out the delay.
        }
        shown = true
    }

    Box(id = id, modifier = Modifier.onHoverChange { hovering = it } then modifier) {
        content()
        if (shown) {
            val gap = if (alignment == UiPopupAlignment.ABOVE_START || alignment == UiPopupAlignment.ABOVE_END) {
                Modifier.padding(0f, 0f, 0f, 3f)
            } else {
                Modifier.padding(0f, 3f, 0f, 0f)
            }
            Popup(alignment = alignment, dismissOnOutside = false, modifier = gap.inputTransparent()) {
                Box(
                    modifier = Modifier
                        .padding(6f, 3f)
                        .background(colors.tooltip)
                        .border(1f, colors.border, 3f)
                        .foreground(colors.text),
                ) {
                    Text(text, modifier = Modifier.textWrap(false))
                }
            }
        }
    }
}
