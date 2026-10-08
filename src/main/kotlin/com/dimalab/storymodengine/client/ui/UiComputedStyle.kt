package com.dimalab.storymodengine.client.ui

import com.dimalab.storymodengine.client.ui.motion.UiEasing
import com.dimalab.storymodengine.client.ui.motion.UiKeyframes

data class UiShadow(
    val offsetX: Float = 0f,
    val offsetY: Float = 2f,
    val blur: Float = 6f,
    val spread: Float = 0f,
    val color: Int = 0x59000000,
    val inset: Boolean = false,
)

data class UiTextEffects(
    val outlineWidth: Float = 0f,
    val outlineColor: Int? = null,
    val glowRadius: Float = 0f,
    val glowColor: Int? = null,
    val shadowX: Float = 0f,
    val shadowY: Float = 0f,
    val shadowColor: Int? = null,
    val shadowSoftness: Float = 0f,
)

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
    var shrink: Boolean = true
    var alignSelfHorizontal: UiAlign = UiAlign.AUTO
    var alignSelfVertical: UiAlign = UiAlign.AUTO
    var alignItemsHorizontal: UiAlign = UiAlign.START
    var alignItemsVertical: UiAlign = UiAlign.START

    var positionX: Float = 0f
    var positionY: Float = 0f
    var layer: Int = 0

    var backgroundColor: Int? = null

    var backgroundGradientColor: Int? = null

    var backgroundGradientAngle: Float = 0f

    var foregroundColor: Int? = null
    var borderColor: Int? = null
    var borderWidth: Float = 0f
    var borderRadius: Float = 0f
    var opacity: Float = 1f

    var shadows: List<UiShadow> = emptyList()

    var blurRadius: Float = 0f

    var backdropBlurRadius: Float = 0f
    var tint: Int? = null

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

    var cursor: UiCursorShape = UiCursorShape.DEFAULT
    var inputTransparent: Boolean = false

    var disabled: Boolean = false

    var focusable: Boolean = false

    var scrollRequest: UiScrollRequest? = null

    var autoFocus: Boolean = false
    var captureTab: Boolean = false
    var textInput: Boolean = false
    var focusOnPress: Boolean = true
    var focusScope: Boolean = false
    var modal: Boolean = false

    var scrollableVertical: Boolean = false
    var scrollableHorizontal: Boolean = false

    var bringIntoView: Boolean = false

    var containerSlot: Int = -1

    var containerPanel: Boolean = false

    var scrollbarVisible: Boolean = true
    var scrollbarThickness: Float = 4f
    var scrollbarThumbColor: Int = 0xE6C7D6F0.toInt()
    var scrollbarTrackColor: Int = 0x6B000000

    var animation: UiAnimationSpec? = null

    var transitions: List<UiTransitionSpec> = emptyList()

    var fontSize: Float? = null

    var fontFamily: String? = null

    var textEffects: UiTextEffects? = null

    var fontBold: Boolean = false
    var fontItalic: Boolean = false

    var textAlign: UiAlign = UiAlign.START
    var textWrap: Boolean = true
    var textOverflow: UiTextOverflow = UiTextOverflow.VISIBLE

    companion object {
        fun inheriting(parent: UiComputedStyle?): UiComputedStyle {
            val style = UiComputedStyle()
            if (parent != null) {
                style.foregroundColor = parent.foregroundColor
                style.fontSize = parent.fontSize
                style.fontFamily = parent.fontFamily
                style.fontBold = parent.fontBold
                style.fontItalic = parent.fontItalic
                style.textEffects = parent.textEffects
                style.textAlign = parent.textAlign
                style.cursor = parent.cursor
                style.disabled = parent.disabled
            }
            return style
        }
    }
}

data class UiTransitionSpec(
    val property: String,
    val durationMillis: Long,
    val easing: UiEasing = UiEasing.EASE,
    val delayMillis: Long = 0L,
)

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

enum class UiAnimationDirection { NORMAL, REVERSE, ALTERNATE, ALTERNATE_REVERSE }

enum class UiAnimationFillMode { NONE, FORWARDS, BACKWARDS, BOTH }

enum class UiImageFit {
    FILL,

    CONTAIN,

    COVER,
}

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

    val onContextMenu = mutableListOf<(UiEvent) -> Boolean>()

    val onScrollChanged = mutableListOf<(UiScrollInfo) -> Unit>()

    var dragSource: UiDragSourceSpec? = null

    var dropTarget: UiDropTargetSpec? = null
    val onResolvedStyle = mutableListOf<(UiComputedStyle) -> Unit>()
}
