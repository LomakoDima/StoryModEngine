package com.dimalab.storymodengine.client.ui

import com.dimalab.storymodengine.client.ui.motion.UiEasing
import com.dimalab.storymodengine.client.ui.motion.UiKeyframes

/**
 * One node's fully-resolved style, after folding every [UiStyleModifier] in a node's modifier chain
 * in declaration order — each property is last-write-wins (a later modifier setting the same
 * property overwrites the earlier one), matching HollowEngine's own documented Modifier semantics:
 * style application is declarative and order-independent per property, unlike Jetpack Compose's own
 * positional modifier chaining.
 *
 * A few properties are inherited from the parent's resolved style when a node does not set them — see [inheriting].
 */
class UiComputedStyle {
    var width: UiLength = UiLength.Fit
    var height: UiLength = UiLength.Fit
    var minWidth: Float? = null
    var minHeight: Float? = null
    var maxWidth: Float? = null
    var maxHeight: Float? = null
    var aspectRatio: Float? = null

    var paddingLeft: Float = 0f
    var paddingTop: Float = 0f
    var paddingRight: Float = 0f
    var paddingBottom: Float = 0f
    var marginLeft: Float = 0f
    var marginTop: Float = 0f
    var marginRight: Float = 0f
    var marginBottom: Float = 0f
    var gap: Float = 0f

    var grow: Float = 0f
    var alignSelfHorizontal: UiAlign = UiAlign.AUTO
    var alignSelfVertical: UiAlign = UiAlign.AUTO
    var alignItemsHorizontal: UiAlign = UiAlign.START
    var alignItemsVertical: UiAlign = UiAlign.START

    var positionX: Float = 0f
    var positionY: Float = 0f
    var layer: Int = 0

    var backgroundColor: Int? = null

    /** End colour of a two-stop linear gradient starting at [backgroundColor]; null means a flat fill. */
    var backgroundGradientColor: Int? = null

    /** Gradient ramp direction in degrees, measured clockwise from left-to-right. */
    var backgroundGradientAngle: Float = 0f

    /** Text colour; inherited. */
    var foregroundColor: Int? = null
    var borderColor: Int? = null
    var borderWidth: Float = 0f
    var borderRadius: Float = 0f
    var opacity: Float = 1f

    /** Gaussian standard deviation, in GUI units, applied to this node's own rendered subtree. */
    var blurRadius: Float = 0f

    /** Gaussian standard deviation, in GUI units, applied to whatever is already drawn behind this node. */
    var backdropBlurRadius: Float = 0f
    var tint: Int? = null

    /** How an image fills its box when the two differ in shape. */
    var imageFit: UiImageFit = UiImageFit.FILL
    var clip: Boolean = false

    var translateX: Float = 0f
    var translateY: Float = 0f
    var rotateDegrees: Float = 0f
    var scaleX: Float = 1f
    var scaleY: Float = 1f

    var hoverable: Boolean = false
    var clickable: Boolean = false
    var draggable: Boolean = false

    /** Pointer shape while this node is under the cursor; inherited. */
    var cursor: UiCursorShape = UiCursorShape.DEFAULT
    var inputTransparent: Boolean = false

    /**
     * Shuts this node and everything inside it off from input: no handlers, no hover/press/focus styles, no focus. It still
     * takes the pointer, so a click on it never reaches what lies beneath. Inherited, and a child cannot turn it back off.
     */
    var disabled: Boolean = false

    var focusable: Boolean = false
    var focusScope: Boolean = false
    var modal: Boolean = false

    var scrollableVertical: Boolean = false
    var scrollableHorizontal: Boolean = false

    /** Keeps this node scrolled into view inside its nearest scroll container — see `layout/UiScrolling.kt`. */
    var bringIntoView: Boolean = false

    /** Scrollbars are drawn over the content, along the right and bottom edges, only on an axis that can scroll. */
    var scrollbarVisible: Boolean = true
    var scrollbarThickness: Float = 4f
    var scrollbarThumbColor: Int = 0xE6C7D6F0.toInt()
    var scrollbarTrackColor: Int = 0x6B000000

    /** Keyframe animation played over this node's style; see `motion/UiMotionState.kt`. */
    var animation: UiAnimationSpec? = null

    /** How changes to animatable properties move to their new value; empty means they jump. */
    var transitions: List<UiTransitionSpec> = emptyList()

    /** Requested line height; inherited. */
    var fontSize: Float? = null

    /** Inherited. */
    var fontFamily: String? = null

    /** Bold and italic text; inherited. */
    var fontBold: Boolean = false
    var fontItalic: Boolean = false

    /** Inherited. */
    var textAlign: UiAlign = UiAlign.START
    var textWrap: Boolean = true

    companion object {
        /**
         * A fresh style carrying what [parent] passes down — text colour, font size, family and weight, text alignment,
         * cursor and the disabled state, the same set CSS inherits — ready for a node's own modifiers to be applied over it.
         */
        fun inheriting(parent: UiComputedStyle?): UiComputedStyle {
            val style = UiComputedStyle()
            if (parent != null) {
                style.foregroundColor = parent.foregroundColor
                style.fontSize = parent.fontSize
                style.fontFamily = parent.fontFamily
                style.fontBold = parent.fontBold
                style.fontItalic = parent.fontItalic
                style.textAlign = parent.textAlign
                style.cursor = parent.cursor
                style.disabled = parent.disabled
            }
            return style
        }
    }
}

/**
 * CSS `transition` for one property name or group ("all", "background", "transform", "size", ...; the full
 * list is in `motion/UiMotionProps.kt`).
 */
data class UiTransitionSpec(
    val property: String,
    val durationMillis: Long,
    val easing: UiEasing = UiEasing.EASE,
    val delayMillis: Long = 0L,
)

/** CSS `animation`: [keyframes] played over [durationMillis], [iterationCount] times ([INFINITE] loops forever). */
data class UiAnimationSpec(
    val keyframes: UiKeyframes,
    val durationMillis: Long,
    val easing: UiEasing = UiEasing.EASE,
    val delayMillis: Long = 0L,
    val iterationCount: Float = 1f,
    val direction: UiAnimationDirection = UiAnimationDirection.NORMAL,
    val fillMode: UiAnimationFillMode = UiAnimationFillMode.NONE,
) {
    companion object {
        const val INFINITE: Float = Float.POSITIVE_INFINITY
    }
}

/** CSS `animation-direction`. */
enum class UiAnimationDirection { NORMAL, REVERSE, ALTERNATE, ALTERNATE_REVERSE }

/** CSS `animation-fill-mode`: whether the first/last keyframe holds before the delay ends / after the last iteration. */
enum class UiAnimationFillMode { NONE, FORWARDS, BACKWARDS, BOTH }

/** CSS `object-fit`, minus `none`/`scale-down`. [FILL] is the default, as it is in CSS. */
enum class UiImageFit {
    /** Stretches the whole texture over the box, ignoring its proportions. */
    FILL,

    /** Scales to fit entirely inside the box, keeping proportions and leaving bars where they differ. */
    CONTAIN,

    /** Scales to cover the whole box, keeping proportions and cropping the overflow equally on both sides. */
    COVER,
}

/** Every event/behavior modifier accumulates into here — never overwritten, always added (see [UiComputedStyle]'s doc for the contrast). */
class UiEventHandlers {
    val onClick = mutableListOf<(UiEvent) -> Unit>()
    val onRelease = mutableListOf<(UiEvent) -> Unit>()
    val onPress = mutableListOf<(UiEvent) -> Unit>()
    val onEnter = mutableListOf<(UiEvent) -> Unit>()
    val onExit = mutableListOf<(UiEvent) -> Unit>()
    val onHover = mutableListOf<(UiEvent) -> Unit>()
    val onHoverChange = mutableListOf<(Boolean) -> Unit>()
    val onDrag = mutableListOf<(UiEvent) -> Unit>()
    val onScroll = mutableListOf<(UiEvent) -> Unit>()
    val onWheel = mutableListOf<(UiEvent) -> Boolean>()
    val onKeyInput = mutableListOf<(UiEvent) -> Boolean>()
    val onCharInput = mutableListOf<(UiEvent) -> Boolean>()
    val onFocus = mutableListOf<() -> Unit>()
    val onUnfocus = mutableListOf<() -> Unit>()
    val onInit = mutableListOf<() -> Unit>()
    val onPlaced = mutableListOf<(UiRect) -> Unit>()
    val onResolvedStyle = mutableListOf<(UiComputedStyle) -> Unit>()
}
