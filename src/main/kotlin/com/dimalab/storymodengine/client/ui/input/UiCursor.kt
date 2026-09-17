package com.dimalab.storymodengine.client.ui.input

import com.dimalab.storymodengine.client.ui.UiCursorShape
import net.minecraft.client.Minecraft
import org.lwjgl.glfw.GLFW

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

    fun reset() {
        applied = null
        GLFW.glfwSetCursor(Minecraft.getInstance().window.window, 0L)
    }

    private fun handleFor(shape: UiCursorShape): Long {
        if (shape == UiCursorShape.DEFAULT) {
            return 0L
        }
        return handles.getOrPut(shape) { GLFW.glfwCreateStandardCursor(standardShape(shape)) }
    }

    private fun standardShape(shape: UiCursorShape): Int = when (shape) {
        UiCursorShape.DEFAULT -> GLFW.GLFW_ARROW_CURSOR
        UiCursorShape.POINTER, UiCursorShape.GRAB, UiCursorShape.GRABBING -> GLFW.GLFW_POINTING_HAND_CURSOR
        UiCursorShape.TEXT -> GLFW.GLFW_IBEAM_CURSOR
        UiCursorShape.NOT_ALLOWED -> GLFW.GLFW_NOT_ALLOWED_CURSOR
    }
}
