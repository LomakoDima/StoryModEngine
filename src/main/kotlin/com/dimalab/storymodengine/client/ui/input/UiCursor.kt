package com.dimalab.storymodengine.client.ui.input

import com.dimalab.storymodengine.client.ui.UiCursorShape
import net.minecraft.client.Minecraft
import org.lwjgl.glfw.GLFW

/**
 * Sets the window's mouse cursor from a [UiCursorShape], through GLFW's standard cursors — the way HollowEngine's
 * `UiCursorManager` does. Handles are created once per shape and kept for the session.
 */
object UiCursor {

    private val handles = HashMap<UiCursorShape, Long>()
    private var applied: UiCursorShape? = null

    fun apply(shape: UiCursorShape) {
        if (shape == applied) {
            return
        }
        applied = shape
        GLFW.glfwSetCursor(Minecraft.getInstance().window.window, handleFor(shape))
    }

    /** Back to the window's own arrow — when a screen closes, so no shape outlives it. */
    fun reset() {
        applied = null
        GLFW.glfwSetCursor(Minecraft.getInstance().window.window, 0L)
    }

    private fun handleFor(shape: UiCursorShape): Long {
        if (shape == UiCursorShape.DEFAULT) {
            return 0L
        }
        // A shape the native GLFW does not know comes back as 0, which is the arrow — and stays cached, so it is asked once.
        return handles.getOrPut(shape) { GLFW.glfwCreateStandardCursor(standardShape(shape)) }
    }

    private fun standardShape(shape: UiCursorShape): Int = when (shape) {
        UiCursorShape.DEFAULT -> GLFW.GLFW_ARROW_CURSOR
        UiCursorShape.POINTER, UiCursorShape.GRAB, UiCursorShape.GRABBING -> GLFW.GLFW_POINTING_HAND_CURSOR
        UiCursorShape.TEXT -> GLFW.GLFW_IBEAM_CURSOR
        UiCursorShape.NOT_ALLOWED -> GLFW.GLFW_NOT_ALLOWED_CURSOR
    }
}
