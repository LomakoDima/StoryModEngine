package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

@Composable
internal fun DragLayer() {
    val session = LocalUiDrag.current?.session ?: return
    var width by remember(session) { mutableStateOf(0f) }
    var height by remember(session) { mutableStateOf(0f) }
    Popup(
        anchorBounds = UiRect(session.pointerX - width / 2f, session.pointerY - height / 2f, 0f, 0f),
        dismissOnOutside = false,
        modifier = Modifier.inputTransparent(),
    ) {
        Box(
            modifier = Modifier
                .opacity(PREVIEW_OPACITY)
                .onPlaced {
                    if (it.width != width) width = it.width
                    if (it.height != height) height = it.height
                },
        ) {
            session.preview()
        }
    }
}

private const val PREVIEW_OPACITY = 0.85f
