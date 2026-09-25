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
        return handles.getOrPut(shape) { create(shape) }
    }

    private fun create(shape: UiCursorShape): Long {
        for (candidate in standardShapes(shape)) {
            val handle = GLFW.glfwCreateStandardCursor(candidate)
            if (handle != 0L) {
                return handle
            }
        }
        return 0L
    }

    private fun standardShapes(shape: UiCursorShape): List<Int> = when (shape) {
        UiCursorShape.DEFAULT -> listOf(GLFW.GLFW_ARROW_CURSOR)
        UiCursorShape.POINTER, UiCursorShape.GRAB, UiCursorShape.GRABBING -> listOf(GLFW.GLFW_POINTING_HAND_CURSOR)
        UiCursorShape.TEXT -> listOf(GLFW.GLFW_IBEAM_CURSOR)
        UiCursorShape.NOT_ALLOWED -> listOf(GLFW.GLFW_NOT_ALLOWED_CURSOR, GLFW.GLFW_ARROW_CURSOR)
        UiCursorShape.CROSSHAIR -> listOf(GLFW.GLFW_CROSSHAIR_CURSOR)
        UiCursorShape.RESIZE_EW -> listOf(GLFW.GLFW_RESIZE_EW_CURSOR, GLFW.GLFW_HRESIZE_CURSOR)
        UiCursorShape.RESIZE_NS -> listOf(GLFW.GLFW_RESIZE_NS_CURSOR, GLFW.GLFW_VRESIZE_CURSOR)
        UiCursorShape.RESIZE_NWSE -> listOf(GLFW.GLFW_RESIZE_NWSE_CURSOR, GLFW.GLFW_RESIZE_ALL_CURSOR, GLFW.GLFW_RESIZE_EW_CURSOR, GLFW.GLFW_HRESIZE_CURSOR)
        UiCursorShape.RESIZE_NESW -> listOf(GLFW.GLFW_RESIZE_NESW_CURSOR, GLFW.GLFW_RESIZE_ALL_CURSOR, GLFW.GLFW_RESIZE_EW_CURSOR, GLFW.GLFW_HRESIZE_CURSOR)
        UiCursorShape.RESIZE_ALL -> listOf(GLFW.GLFW_RESIZE_ALL_CURSOR, GLFW.GLFW_ARROW_CURSOR)
    }
}
