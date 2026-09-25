package com.dimalab.storymodengine.client.ui

sealed interface UiLength {
    object Auto : UiLength
    object Fit : UiLength
    object Fill : UiLength
    data class Px(val value: Float) : UiLength
    data class Percent(val value: Float) : UiLength
}

enum class UiAlign {
    AUTO, START, CENTER, END, STRETCH, SPACE_BETWEEN, SPACE_AROUND, SPACE_EVENLY, JUSTIFY
}

enum class UiBoxMode { FREE, STACK }

enum class UiTextOverflow { VISIBLE, CLIP, ELLIPSIS, MARQUEE, MARQUEE_ON_HOVER }

enum class UiCheckboxVariant { CHECKBOX, RADIO, SWITCH }

enum class UiCursorShape {
    DEFAULT, POINTER, TEXT, GRAB, GRABBING, NOT_ALLOWED,
    RESIZE_EW, RESIZE_NS, RESIZE_NWSE, RESIZE_NESW, RESIZE_ALL, CROSSHAIR,
}

enum class UiPopupAlignment { BELOW_START, BELOW_END, ABOVE_START, ABOVE_END, END_TOP, START_TOP, CENTER }

data class UiPoint(val x: Float, val y: Float)

data class UiScrollInfo(
    val offsetX: Float,
    val offsetY: Float,
    val viewportWidth: Float,
    val viewportHeight: Float,
    val rangeX: Float,
    val rangeY: Float,
)

data class UiScrollRequest(val serial: Long, val x: Float?, val y: Float?, val animated: Boolean = true)

sealed interface UiEntityRotation {
    object FollowMouse : UiEntityRotation

    data class Fixed(val yaw: Float = 0f, val pitch: Float = 0f) : UiEntityRotation

    data class Drag(val initialYaw: Float = 0f, val initialPitch: Float = 0f) : UiEntityRotation
}

data class UiRect(val x: Float, val y: Float, val width: Float, val height: Float) {
    fun contains(px: Float, py: Float): Boolean =
        px >= x && px < x + width && py >= y && py < y + height
}
