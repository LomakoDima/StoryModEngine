package com.dimalab.storymodengine.client.ui

import com.dimalab.storymodengine.client.ui.motion.UiEasing
import com.dimalab.storymodengine.client.ui.motion.UiKeyframes
import com.dimalab.storymodengine.client.ui.motion.UiMotionProps

interface Modifier {

    infix fun then(other: Modifier): Modifier =
        if (other === Companion) this else CombinedModifier(this, other)

    companion object : Modifier {
        override infix fun then(other: Modifier): Modifier = other
        override fun toString() = "Modifier"
    }
}

private class CombinedModifier(val outer: Modifier, val inner: Modifier) : Modifier

private class StylePropModifier(private val apply: (UiComputedStyle) -> Unit) : Modifier {
    fun applyTo(style: UiComputedStyle) = apply(style)
}

private class EventPropModifier(private val apply: (UiEventHandlers) -> Unit) : Modifier {
    fun applyTo(handlers: UiEventHandlers) = apply(handlers)
}

private enum class UiStyleState { HOVERED, PRESSED, FOCUSED, FOCUS_VISIBLE, DRAG_OVER, DISABLED }

private class StateStyleModifier(val state: UiStyleState, val block: Modifier) : Modifier

fun Modifier.resolve(
    parent: UiComputedStyle? = null,
    hovered: Boolean = false,
    pressed: Boolean = false,
    focused: Boolean = false,
    focusVisible: Boolean = false,
    dragOver: Boolean = false,
): Pair<UiComputedStyle, UiEventHandlers> {
    val style = UiComputedStyle.inheriting(parent)
    val handlers = UiEventHandlers()
    var stateBlocks: MutableList<StateStyleModifier>? = null
    fun walk(modifier: Modifier) {
        when (modifier) {
            is CombinedModifier -> {
                walk(modifier.outer)
                walk(modifier.inner)
            }
            is StylePropModifier -> modifier.applyTo(style)
            is EventPropModifier -> modifier.applyTo(handlers)
            is StateStyleModifier -> (stateBlocks ?: ArrayList<StateStyleModifier>().also { stateBlocks = it }).add(modifier)
        }
    }
    walk(this)
    if (parent?.disabled == true) {
        style.disabled = true
    }
    stateBlocks?.let { blocks ->
        val disabled = style.disabled
        for (state in UiStyleState.values()) {
            val active = when (state) {
                UiStyleState.HOVERED -> hovered && !disabled
                UiStyleState.PRESSED -> pressed && !disabled
                UiStyleState.FOCUSED -> focused && !disabled
                UiStyleState.FOCUS_VISIBLE -> focusVisible && !disabled
                UiStyleState.DRAG_OVER -> dragOver && !disabled
                UiStyleState.DISABLED -> disabled
            }
            if (!active) {
                continue
            }
            for (block in blocks) {
                if (block.state == state) {
                    block.block.applyStyleTo(style)
                }
            }
        }
    }
    if (parent?.disabled == true) {
        style.disabled = true
    }
    for (callback in handlers.onResolvedStyle) callback(style)
    return style to handlers
}

internal fun Modifier.applyStyleTo(style: UiComputedStyle) {
    when (this) {
        is CombinedModifier -> {
            outer.applyStyleTo(style)
            inner.applyStyleTo(style)
        }
        is StylePropModifier -> applyTo(style)
        else -> Unit
    }
}

fun Modifier.size(width: UiLength, height: UiLength): Modifier = this then StylePropModifier { it.width = width; it.height = height }
fun Modifier.width(width: UiLength): Modifier = this then StylePropModifier { it.width = width }
fun Modifier.height(height: UiLength): Modifier = this then StylePropModifier { it.height = height }
fun Modifier.minSize(minWidth: Float? = null, minHeight: Float? = null): Modifier =
    this then StylePropModifier { minWidth?.let { w -> it.minWidth = w }; minHeight?.let { h -> it.minHeight = h } }
fun Modifier.maxSize(maxWidth: Float? = null, maxHeight: Float? = null): Modifier =
    this then StylePropModifier { maxWidth?.let { w -> it.maxWidth = w }; maxHeight?.let { h -> it.maxHeight = h } }
fun Modifier.aspectRatio(value: Float): Modifier = this then StylePropModifier { it.aspectRatio = value }
fun Modifier.grow(value: Float = 1f): Modifier = this then StylePropModifier { it.grow = value }

fun Modifier.shrink(enabled: Boolean = true): Modifier = this then StylePropModifier { it.shrink = enabled }
fun Modifier.position(x: Float, y: Float): Modifier = this then StylePropModifier { it.positionX = x; it.positionY = y }
fun Modifier.layer(value: Int): Modifier = this then StylePropModifier { it.layer = value }

fun Modifier.padding(value: Float): Modifier =
    this then StylePropModifier { it.paddingLeft = value; it.paddingTop = value; it.paddingRight = value; it.paddingBottom = value }
fun Modifier.padding(horizontal: Float, vertical: Float): Modifier =
    this then StylePropModifier { it.paddingLeft = horizontal; it.paddingRight = horizontal; it.paddingTop = vertical; it.paddingBottom = vertical }
fun Modifier.padding(left: Float, top: Float, right: Float, bottom: Float): Modifier =
    this then StylePropModifier { it.paddingLeft = left; it.paddingTop = top; it.paddingRight = right; it.paddingBottom = bottom }
fun Modifier.margin(value: Float): Modifier =
    this then StylePropModifier { it.marginLeft = value; it.marginTop = value; it.marginRight = value; it.marginBottom = value }
fun Modifier.margin(horizontal: Float, vertical: Float): Modifier =
    this then StylePropModifier { it.marginLeft = horizontal; it.marginRight = horizontal; it.marginTop = vertical; it.marginBottom = vertical }
fun Modifier.margin(left: Float, top: Float, right: Float, bottom: Float): Modifier =
    this then StylePropModifier { it.marginLeft = left; it.marginTop = top; it.marginRight = right; it.marginBottom = bottom }
fun Modifier.gap(value: Float): Modifier = this then StylePropModifier { it.gap = value }

fun Modifier.align(horizontal: UiAlign, vertical: UiAlign): Modifier =
    this then StylePropModifier { it.alignSelfHorizontal = horizontal; it.alignSelfVertical = vertical }
fun Modifier.alignItems(horizontal: UiAlign, vertical: UiAlign): Modifier =
    this then StylePropModifier { it.alignItemsHorizontal = horizontal; it.alignItemsVertical = vertical }
fun Modifier.alignItemsX(horizontal: UiAlign): Modifier =
    this then StylePropModifier { it.alignItemsHorizontal = horizontal }
fun Modifier.alignItemsY(vertical: UiAlign): Modifier =
    this then StylePropModifier { it.alignItemsVertical = vertical }
fun Modifier.centerItems(): Modifier =
    this then StylePropModifier { it.alignItemsHorizontal = UiAlign.CENTER; it.alignItemsVertical = UiAlign.CENTER }

fun Modifier.background(color: Int): Modifier = this then StylePropModifier { it.backgroundColor = color }

fun Modifier.backgroundGradient(from: Int, to: Int, angleDegrees: Float = 0f): Modifier =
    this then StylePropModifier {
        it.backgroundColor = from
        it.backgroundGradientColor = to
        it.backgroundGradientAngle = angleDegrees
    }

fun Modifier.foreground(color: Int): Modifier = this then StylePropModifier { it.foregroundColor = color }
fun Modifier.border(width: Float, color: Int, radius: Float = 0f): Modifier =
    this then StylePropModifier { it.borderWidth = width; it.borderColor = color; it.borderRadius = radius }
fun Modifier.borderRadius(radius: Float): Modifier = this then StylePropModifier { it.borderRadius = radius }
fun Modifier.opacity(value: Float): Modifier = this then StylePropModifier { it.opacity = value }

fun Modifier.shadow(
    offsetX: Float = 0f,
    offsetY: Float = 2f,
    blur: Float = 6f,
    spread: Float = 0f,
    color: Int = 0x59000000,
    inset: Boolean = false,
): Modifier = shadows(UiShadow(offsetX, offsetY, blur, spread, color, inset))

fun Modifier.shadows(vararg shadows: UiShadow): Modifier = this then StylePropModifier { it.shadows = shadows.toList() }

fun Modifier.blur(radius: Float): Modifier = this then StylePropModifier { it.blurRadius = radius }

fun Modifier.backdropBlur(radius: Float): Modifier = this then StylePropModifier { it.backdropBlurRadius = radius }
fun Modifier.tint(color: Int): Modifier = this then StylePropModifier { it.tint = color }
fun Modifier.imageFit(fit: UiImageFit): Modifier = this then StylePropModifier { it.imageFit = fit }
fun Modifier.clip(enabled: Boolean = true): Modifier = this then StylePropModifier { it.clip = enabled }

fun Modifier.translate(x: Float, y: Float): Modifier = this then StylePropModifier { it.translateX = x; it.translateY = y }
fun Modifier.rotate(degrees: Float): Modifier = this then StylePropModifier { it.rotateDegrees = degrees }
fun Modifier.scale(x: Float, y: Float = x): Modifier = this then StylePropModifier { it.scaleX = x; it.scaleY = y }

fun Modifier.input(hoverable: Boolean = false, clickable: Boolean = false, draggable: Boolean = false): Modifier =
    this then StylePropModifier { it.hoverable = hoverable; it.clickable = clickable; it.draggable = draggable }

fun Modifier.cursor(shape: UiCursorShape): Modifier = this then StylePropModifier { it.cursor = shape }
fun Modifier.inputTransparent(value: Boolean = true): Modifier = this then StylePropModifier { it.inputTransparent = value }

fun Modifier.disabled(value: Boolean = true): Modifier = this then StylePropModifier { it.disabled = value }

fun Modifier.onEnter(handler: (UiEvent) -> Unit): Modifier = this then EventPropModifier { it.onEnter.add(handler) }
fun Modifier.onExit(handler: (UiEvent) -> Unit): Modifier = this then EventPropModifier { it.onExit.add(handler) }
fun Modifier.onHover(handler: (UiEvent) -> Unit): Modifier = this then EventPropModifier { it.onHover.add(handler) }

fun Modifier.onHoverChange(handler: (Boolean) -> Unit): Modifier = this then EventPropModifier { it.onHoverChange.add(handler) }
fun Modifier.onPress(handler: (UiEvent) -> Unit): Modifier = this then EventPropModifier { it.onPress.add(handler) }

fun Modifier.onClick(handler: (UiEvent) -> Unit): Modifier = this then EventPropModifier { it.onClick.add(handler) }
fun Modifier.onRelease(handler: (UiEvent) -> Unit): Modifier = this then EventPropModifier { it.onRelease.add(handler) }

fun Modifier.onDrag(handler: (UiEvent) -> Unit): Modifier = this then EventPropModifier { it.onDrag.add(handler) }

fun Modifier.onScroll(handler: (UiEvent) -> Unit): Modifier = this then EventPropModifier { it.onScroll.add(handler) }

fun Modifier.onWheel(handler: (UiEvent) -> Boolean): Modifier = this then EventPropModifier { it.onWheel.add(handler) }

fun Modifier.hovered(block: Modifier.() -> Modifier): Modifier =
    this then StateStyleModifier(UiStyleState.HOVERED, Modifier.block())

fun Modifier.pressed(block: Modifier.() -> Modifier): Modifier =
    this then StateStyleModifier(UiStyleState.PRESSED, Modifier.block())

fun Modifier.focused(block: Modifier.() -> Modifier): Modifier =
    this then StateStyleModifier(UiStyleState.FOCUSED, Modifier.block())

fun Modifier.focusVisible(block: Modifier.() -> Modifier): Modifier =
    this then StateStyleModifier(UiStyleState.FOCUS_VISIBLE, Modifier.block())

fun Modifier.dragOver(block: Modifier.() -> Modifier): Modifier =
    this then StateStyleModifier(UiStyleState.DRAG_OVER, Modifier.block())

fun Modifier.disabled(block: Modifier.() -> Modifier): Modifier =
    this then StateStyleModifier(UiStyleState.DISABLED, Modifier.block())

fun Modifier.focusable(enabled: Boolean = true): Modifier = this then StylePropModifier { it.focusable = enabled }
fun Modifier.focus(): Modifier = focusable()

fun Modifier.autoFocus(enabled: Boolean = true): Modifier = this then StylePropModifier { it.autoFocus = enabled }
fun Modifier.focusScope(): Modifier = this then StylePropModifier { it.focusScope = true }
fun Modifier.captureTab(enabled: Boolean = true): Modifier = this then StylePropModifier { it.captureTab = enabled }
fun Modifier.textInput(enabled: Boolean = true): Modifier = this then StylePropModifier { it.textInput = enabled }
fun Modifier.focusOnPress(enabled: Boolean = true): Modifier = this then StylePropModifier { it.focusOnPress = enabled }
fun Modifier.modal(enabled: Boolean = true): Modifier = this then StylePropModifier { it.modal = enabled }
fun Modifier.onFocus(handler: () -> Unit): Modifier = this then EventPropModifier { it.onFocus.add(handler) }
fun Modifier.onUnfocus(handler: () -> Unit): Modifier = this then EventPropModifier { it.onUnfocus.add(handler) }

fun Modifier.onKeyInput(handler: (UiEvent) -> Boolean): Modifier = this then EventPropModifier { it.onKeyInput.add(handler) }

fun Modifier.onCharInput(handler: (UiEvent) -> Boolean): Modifier = this then EventPropModifier { it.onCharInput.add(handler) }

fun Modifier.scrollable(vertical: Boolean = true, horizontal: Boolean = false): Modifier =
    this then StylePropModifier { it.scrollableVertical = vertical; it.scrollableHorizontal = horizontal }

fun Modifier.scrollbar(
    visible: Boolean = true,
    thickness: Float = 4f,
    thumbColor: Int = 0xE6C7D6F0.toInt(),
    trackColor: Int = 0x6B000000,
): Modifier = this then StylePropModifier {
    it.scrollbarVisible = visible
    it.scrollbarThickness = thickness
    it.scrollbarThumbColor = thumbColor
    it.scrollbarTrackColor = trackColor
}

fun Modifier.bringIntoView(enabled: Boolean = true): Modifier = this then StylePropModifier { it.bringIntoView = enabled }

fun Modifier.containerSlot(index: Int): Modifier = this then StylePropModifier { it.containerSlot = index }

fun Modifier.containerPanel(): Modifier = this then StylePropModifier { it.containerPanel = true }

fun Modifier.transition(
    property: String = "all",
    durationMillis: Long,
    easing: UiEasing = UiEasing.EASE,
    delayMillis: Long = 0L,
): Modifier = transition(UiTransitionSpec(property, durationMillis, easing, delayMillis))

fun Modifier.transition(vararg specs: UiTransitionSpec): Modifier {
    for (spec in specs) {
        UiMotionProps.checkTransitionName(spec.property)
    }
    val list = specs.toList()
    return this then StylePropModifier { it.transitions = list }
}

fun Modifier.animation(
    keyframes: UiKeyframes,
    durationMillis: Long,
    easing: UiEasing = UiEasing.EASE,
    delayMillis: Long = 0L,
    iterationCount: Float = 1f,
    direction: UiAnimationDirection = UiAnimationDirection.NORMAL,
    fillMode: UiAnimationFillMode = UiAnimationFillMode.NONE,
): Modifier {
    val spec = UiAnimationSpec(keyframes, durationMillis, easing, delayMillis, iterationCount, direction, fillMode)
    return this then StylePropModifier { it.animation = spec }
}

fun Modifier.animation(
    name: String,
    durationMillis: Long,
    easing: UiEasing = UiEasing.EASE,
    delayMillis: Long = 0L,
    iterationCount: Float = 1f,
    direction: UiAnimationDirection = UiAnimationDirection.NORMAL,
    fillMode: UiAnimationFillMode = UiAnimationFillMode.NONE,
): Modifier {
    val keyframes = UiKeyframes.named(name)
    if (keyframes == null) {
        UiMotionProps.warnOnce("keyframes-missing:$name", "No keyframes named '$name' have been built; the animation is skipped")
        return this
    }
    return animation(keyframes, durationMillis, easing, delayMillis, iterationCount, direction, fillMode)
}

fun Modifier.textWrap(enabled: Boolean = true): Modifier = this then StylePropModifier { it.textWrap = enabled }
fun Modifier.textOverflow(mode: UiTextOverflow): Modifier = this then StylePropModifier { it.textOverflow = mode; it.textWrap = false }
fun Modifier.textAlign(value: UiAlign): Modifier = this then StylePropModifier { it.textAlign = value }
fun Modifier.fontSize(value: Float): Modifier = this then StylePropModifier { it.fontSize = value }
fun Modifier.fontFamily(name: String): Modifier = this then StylePropModifier { it.fontFamily = name }

fun Modifier.textOutline(width: Float, color: Int): Modifier =
    this then StylePropModifier { it.textEffects = (it.textEffects ?: UiTextEffects()).copy(outlineWidth = width, outlineColor = color) }

fun Modifier.textGlow(radius: Float, color: Int): Modifier =
    this then StylePropModifier { it.textEffects = (it.textEffects ?: UiTextEffects()).copy(glowRadius = radius, glowColor = color) }

fun Modifier.textShadow(offsetX: Float = 1f, offsetY: Float = 1f, color: Int = 0xA0000000.toInt(), softness: Float = 0f): Modifier =
    this then StylePropModifier {
        it.textEffects = (it.textEffects ?: UiTextEffects()).copy(shadowX = offsetX, shadowY = offsetY, shadowColor = color, shadowSoftness = softness)
    }

fun Modifier.noTextEffects(): Modifier = this then StylePropModifier { it.textEffects = null }

fun Modifier.fontStyle(bold: Boolean = false, italic: Boolean = false): Modifier =
    this then StylePropModifier { it.fontBold = bold; it.fontItalic = italic }

fun Modifier.onInit(handler: () -> Unit): Modifier = this then EventPropModifier { it.onInit.add(handler) }
fun Modifier.onPlaced(handler: (UiRect) -> Unit): Modifier = this then EventPropModifier { it.onPlaced.add(handler) }

fun Modifier.dragSource(onDragEnd: (UiDragEnd) -> Unit = {}, offer: (UiDragStart) -> UiDragOffer?): Modifier =
    this then EventPropModifier { it.dragSource = UiDragSourceSpec(offer, onDragEnd) }

fun Modifier.dropTarget(
    accepts: (Any) -> Boolean,
    onDragOver: ((payload: Any, event: UiEvent) -> Unit)? = null,
    onDrop: (payload: Any, event: UiEvent) -> Boolean,
): Modifier = this then EventPropModifier { it.dropTarget = UiDropTargetSpec(accepts, onDragOver, onDrop) }

fun Modifier.onContextMenu(handler: (UiEvent) -> Boolean): Modifier = this then EventPropModifier { it.onContextMenu.add(handler) }

fun Modifier.onScrollChanged(handler: (UiScrollInfo) -> Unit): Modifier = this then EventPropModifier { it.onScrollChanged.add(handler) }

fun Modifier.scrollRequest(request: UiScrollRequest?): Modifier = this then StylePropModifier { it.scrollRequest = request }
fun Modifier.onResolvedStyle(handler: (UiComputedStyle) -> Unit): Modifier = this then EventPropModifier { it.onResolvedStyle.add(handler) }
