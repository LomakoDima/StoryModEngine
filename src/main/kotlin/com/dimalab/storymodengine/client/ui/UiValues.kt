package com.dimalab.storymodengine.client.ui

/** Sizing for one axis. `Fit` (content-sized, never stretches) is the real default for width/height. */
sealed interface UiLength {
    object Auto : UiLength
    object Fit : UiLength
    object Fill : UiLength
    data class Px(val value: Float) : UiLength
    data class Percent(val value: Float) : UiLength
}

/** Alignment along one axis — used both for a container's `alignItems` and a child's own `align` override. */
enum class UiAlign {
    AUTO, START, CENTER, END, STRETCH, SPACE_BETWEEN, SPACE_AROUND, SPACE_EVENLY, JUSTIFY
}

enum class UiBoxMode { FREE, STACK }

enum class UiCheckboxVariant { CHECKBOX, RADIO, SWITCH }

enum class UiCursorShape { DEFAULT, POINTER, TEXT, GRAB, GRABBING, NOT_ALLOWED }

enum class UiPopupAlignment { BELOW_START, BELOW_END, ABOVE_START, ABOVE_END, CENTER }

/** How an `Entity` widget turns the entity it shows. Angles are degrees; yaw 0 faces the viewer. */
sealed interface UiEntityRotation {
    /** Looks toward the cursor, the way the player does in the vanilla inventory. */
    object FollowMouse : UiEntityRotation

    /** A still portrait: turned by [yaw], seen from [pitch] above. */
    data class Fixed(val yaw: Float = 0f, val pitch: Float = 0f) : UiEntityRotation

    /** Starts at the given angles and turns while it is dragged. */
    data class Drag(val initialYaw: Float = 0f, val initialPitch: Float = 0f) : UiEntityRotation
}

/** Top-left/width-height, resolved layout-space coordinates for one node this frame. */
data class UiRect(val x: Float, val y: Float, val width: Float, val height: Float) {
    fun contains(px: Float, py: Float): Boolean =
        px >= x && px < x + width && py >= y && py < y + height
}
