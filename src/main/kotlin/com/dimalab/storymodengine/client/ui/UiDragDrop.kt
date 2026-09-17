package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

data class UiDragStart(val button: Int, val modifiers: Int, val localX: Float, val localY: Float) {
    val isShift: Boolean get() = (modifiers and org.lwjgl.glfw.GLFW.GLFW_MOD_SHIFT) != 0
    val isControl: Boolean get() = (modifiers and org.lwjgl.glfw.GLFW.GLFW_MOD_CONTROL) != 0
}

class UiDragOffer(val payload: Any, val preview: UiContent)

data class UiDragEnd(val payload: Any, val dropped: Boolean)

class UiDragSourceSpec(val offer: (UiDragStart) -> UiDragOffer?, val onDragEnd: (UiDragEnd) -> Unit)

class UiDropTargetSpec(
    val accepts: (Any) -> Boolean,
    val onDragOver: ((payload: Any, event: UiEvent) -> Unit)?,
    val onDrop: (payload: Any, event: UiEvent) -> Boolean,
)

class UiDragSession internal constructor(
    val payload: Any,
    val preview: UiContent,
    internal val source: UiDragSourceSpec,
    x: Float,
    y: Float,
) {
    var pointerX: Float by mutableStateOf(x)
        internal set
    var pointerY: Float by mutableStateOf(y)
        internal set
}

class UiDragController internal constructor() {
    var session: UiDragSession? by mutableStateOf(null)
        internal set
}

val LocalUiDrag = staticCompositionLocalOf<UiDragController?> { null }
