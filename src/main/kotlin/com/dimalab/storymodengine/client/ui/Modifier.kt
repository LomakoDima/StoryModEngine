package com.dimalab.storymodengine.client.ui

import com.dimalab.storymodengine.client.ui.motion.UiEasing
import com.dimalab.storymodengine.client.ui.motion.UiKeyframes
import com.dimalab.storymodengine.client.ui.motion.UiMotionProps

/**
 * Chains like `Modifier.padding(4f).background(color).onClick { ... }`. Two modifier kinds, mirroring
 * HollowEngine's own documented distinction (verified against their real `Modifier.kt`):
 *
 * - **Style modifiers** ([UiStyleModifier]) are declarative and order-independent *per property* —
 *   a later `padding(...)` on the same node simply overwrites an earlier one's value, it does not
 *   stack, unlike Jetpack Compose's own positional modifier semantics.
 * - **Event/behavior modifiers** ([UiEventModifier]) accumulate — two `onClick { }` calls on the
 *   same node both fire.
 *
 * [resolve] walks a chain exactly once per layout pass, folding style modifiers into one
 * [UiComputedStyle] and collecting event modifiers into one [UiEventHandlers].
 */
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

/** In the order their blocks are applied, so a later state overrides an earlier one. */
private enum class UiStyleState { HOVERED, PRESSED, FOCUSED, FOCUS_VISIBLE, DISABLED }

private class StateStyleModifier(val state: UiStyleState, val block: Modifier) : Modifier

/**
 * Folds one modifier chain into a fresh [UiComputedStyle] + [UiEventHandlers] pair — called once per node per layout pass by
 * [com.dimalab.storymodengine.client.ui.layout.UiLayoutPipeline].
 *
 * The style starts from what [parent] passes down ([UiComputedStyle.inheriting]), then takes the whole base chain, then the
 * blocks of every active state — hovered, pressed, focused, focus-visible, disabled, in that order — so a state style
 * overrides the base wherever it sits in the chain (as CSS `:hover`/`:active`/`:focus` do). While the node is disabled the
 * interaction states are ignored and only `disabled { }` applies.
 */
fun Modifier.resolve(
    parent: UiComputedStyle? = null,
    hovered: Boolean = false,
    pressed: Boolean = false,
    focused: Boolean = false,
    focusVisible: Boolean = false,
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
    // Whatever the node's own chain says, a disabled parent disables everything inside it.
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

/**
 * Applies only this chain's plain style modifiers onto [style]. State blocks and event handlers are skipped:
 * a handler that existed only while hovered would change what the cursor hits.
 */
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

// ---- size / layout ----

fun Modifier.size(width: UiLength, height: UiLength): Modifier = this then StylePropModifier { it.width = width; it.height = height }
fun Modifier.width(width: UiLength): Modifier = this then StylePropModifier { it.width = width }
fun Modifier.height(height: UiLength): Modifier = this then StylePropModifier { it.height = height }
fun Modifier.minSize(minWidth: Float? = null, minHeight: Float? = null): Modifier =
    this then StylePropModifier { minWidth?.let { w -> it.minWidth = w }; minHeight?.let { h -> it.minHeight = h } }
fun Modifier.maxSize(maxWidth: Float? = null, maxHeight: Float? = null): Modifier =
    this then StylePropModifier { maxWidth?.let { w -> it.maxWidth = w }; maxHeight?.let { h -> it.maxHeight = h } }
fun Modifier.aspectRatio(value: Float): Modifier = this then StylePropModifier { it.aspectRatio = value }
fun Modifier.grow(value: Float = 1f): Modifier = this then StylePropModifier { it.grow = value }
fun Modifier.position(x: Float, y: Float): Modifier = this then StylePropModifier { it.positionX = x; it.positionY = y }
fun Modifier.layer(value: Int): Modifier = this then StylePropModifier { it.layer = value }

// ---- spacing ----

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

// ---- alignment ----

fun Modifier.align(horizontal: UiAlign, vertical: UiAlign): Modifier =
    this then StylePropModifier { it.alignSelfHorizontal = horizontal; it.alignSelfVertical = vertical }
fun Modifier.alignItems(horizontal: UiAlign, vertical: UiAlign): Modifier =
    this then StylePropModifier { it.alignItemsHorizontal = horizontal; it.alignItemsVertical = vertical }

// ---- appearance ----

fun Modifier.background(color: Int): Modifier = this then StylePropModifier { it.backgroundColor = color }

/** Two-stop linear gradient background; [angleDegrees] runs clockwise from left-to-right. */
fun Modifier.backgroundGradient(from: Int, to: Int, angleDegrees: Float = 0f): Modifier =
    this then StylePropModifier {
        it.backgroundColor = from
        it.backgroundGradientColor = to
        it.backgroundGradientAngle = angleDegrees
    }

/** Text colour for this node and, unless they set their own, everything inside it. */
fun Modifier.foreground(color: Int): Modifier = this then StylePropModifier { it.foregroundColor = color }
fun Modifier.border(width: Float, color: Int, radius: Float = 0f): Modifier =
    this then StylePropModifier { it.borderWidth = width; it.borderColor = color; it.borderRadius = radius }
fun Modifier.borderRadius(radius: Float): Modifier = this then StylePropModifier { it.borderRadius = radius }
fun Modifier.opacity(value: Float): Modifier = this then StylePropModifier { it.opacity = value }

/** Blurs this node and everything inside it; [radius] is the gaussian standard deviation in GUI units, as in CSS `blur()`. */
fun Modifier.blur(radius: Float): Modifier = this then StylePropModifier { it.blurRadius = radius }

/** Blurs what is behind this node (frosted glass); pair it with a translucent background to see through it. */
fun Modifier.backdropBlur(radius: Float): Modifier = this then StylePropModifier { it.backdropBlurRadius = radius }
fun Modifier.tint(color: Int): Modifier = this then StylePropModifier { it.tint = color }
fun Modifier.imageFit(fit: UiImageFit): Modifier = this then StylePropModifier { it.imageFit = fit }
fun Modifier.clip(enabled: Boolean = true): Modifier = this then StylePropModifier { it.clip = enabled }

// ---- transform ----

fun Modifier.translate(x: Float, y: Float): Modifier = this then StylePropModifier { it.translateX = x; it.translateY = y }
fun Modifier.rotate(degrees: Float): Modifier = this then StylePropModifier { it.rotateDegrees = degrees }
fun Modifier.scale(x: Float, y: Float = x): Modifier = this then StylePropModifier { it.scaleX = x; it.scaleY = y }

// ---- interaction ----

fun Modifier.input(hoverable: Boolean = false, clickable: Boolean = false, draggable: Boolean = false): Modifier =
    this then StylePropModifier { it.hoverable = hoverable; it.clickable = clickable; it.draggable = draggable }

/** Pointer shape while this node (or anything inside it that sets none of its own) is under the cursor. */
fun Modifier.cursor(shape: UiCursorShape): Modifier = this then StylePropModifier { it.cursor = shape }
fun Modifier.inputTransparent(value: Boolean = true): Modifier = this then StylePropModifier { it.inputTransparent = value }

/** Turns this node and everything inside it off — see [UiComputedStyle.disabled]. Style it with [disabled] `{ }`. */
fun Modifier.disabled(value: Boolean = true): Modifier = this then StylePropModifier { it.disabled = value }

// [SmeUiInputController] hit-tests hover/click routing off whichever handler lists are non-empty —
// it does not additionally require `Modifier.input(hoverable = ..., clickable = ...)`; that
// declarative pair exists for styling purposes (e.g. an HSS `:hover` selector in a later pass) and
// for widgets that need hover/click state without a handler (a plain `Box` used as a button target).
fun Modifier.onEnter(handler: (UiEvent) -> Unit): Modifier = this then EventPropModifier { it.onEnter.add(handler) }
fun Modifier.onExit(handler: (UiEvent) -> Unit): Modifier = this then EventPropModifier { it.onExit.add(handler) }
fun Modifier.onHover(handler: (UiEvent) -> Unit): Modifier = this then EventPropModifier { it.onHover.add(handler) }

/** Fires when the pointer comes over this node or anything inside it (`true`), and when it leaves all of them (`false`). */
fun Modifier.onHoverChange(handler: (Boolean) -> Unit): Modifier = this then EventPropModifier { it.onHoverChange.add(handler) }
fun Modifier.onPress(handler: (UiEvent) -> Unit): Modifier = this then EventPropModifier { it.onPress.add(handler) }

/** A press and release on this node, with the pointer still over it when released. */
fun Modifier.onClick(handler: (UiEvent) -> Unit): Modifier = this then EventPropModifier { it.onClick.add(handler) }
fun Modifier.onRelease(handler: (UiEvent) -> Unit): Modifier = this then EventPropModifier { it.onRelease.add(handler) }

/** Pointer movement while a press that started on this node is held — delivered wherever the pointer goes. */
fun Modifier.onDrag(handler: (UiEvent) -> Unit): Modifier = this then EventPropModifier { it.onDrag.add(handler) }

/** Notified after a wheel notch scrolled this container. */
fun Modifier.onScroll(handler: (UiEvent) -> Unit): Modifier = this then EventPropModifier { it.onScroll.add(handler) }

/** Offered the wheel before any scroll container, deepest node first; return true to take it. */
fun Modifier.onWheel(handler: (UiEvent) -> Boolean): Modifier = this then EventPropModifier { it.onWheel.add(handler) }

// ---- state styles ----

/**
 * Style applied while the cursor is over this node or anything inside it (CSS `:hover`), e.g.
 * `Modifier.background(dark).transition("all", 150).hovered { background(light).scale(1.04f) }`.
 * Only style modifiers take effect inside the block.
 */
fun Modifier.hovered(block: Modifier.() -> Modifier): Modifier =
    this then StateStyleModifier(UiStyleState.HOVERED, Modifier.block())

/** Style applied while a press that started on this node or inside it is held (CSS `:active`); overrides [hovered]. */
fun Modifier.pressed(block: Modifier.() -> Modifier): Modifier =
    this then StateStyleModifier(UiStyleState.PRESSED, Modifier.block())

/** Style applied while this node holds keyboard focus, however it got it (CSS `:focus`). */
fun Modifier.focused(block: Modifier.() -> Modifier): Modifier =
    this then StateStyleModifier(UiStyleState.FOCUSED, Modifier.block())

/** Style applied while this node holds focus that came from the keyboard (CSS `:focus-visible`) — the place for a focus ring. */
fun Modifier.focusVisible(block: Modifier.() -> Modifier): Modifier =
    this then StateStyleModifier(UiStyleState.FOCUS_VISIBLE, Modifier.block())

/** Style applied while this node is disabled, by itself or by a parent; overrides every other state. */
fun Modifier.disabled(block: Modifier.() -> Modifier): Modifier =
    this then StateStyleModifier(UiStyleState.DISABLED, Modifier.block())

// ---- focus ----

/** Lets this node take keyboard focus: by a click on it or inside it, and by Tab. */
fun Modifier.focusable(enabled: Boolean = true): Modifier = this then StylePropModifier { it.focusable = enabled }
fun Modifier.focus(): Modifier = focusable()
fun Modifier.focusScope(): Modifier = this then StylePropModifier { it.focusScope = true }
fun Modifier.modal(enabled: Boolean = true): Modifier = this then StylePropModifier { it.modal = enabled }
fun Modifier.onFocus(handler: () -> Unit): Modifier = this then EventPropModifier { it.onFocus.add(handler) }
fun Modifier.onUnfocus(handler: () -> Unit): Modifier = this then EventPropModifier { it.onUnfocus.add(handler) }

/** A key pressed while this node or something inside it holds focus; return true to stop it going further up. */
fun Modifier.onKeyInput(handler: (UiEvent) -> Boolean): Modifier = this then EventPropModifier { it.onKeyInput.add(handler) }

/** A character typed while this node or something inside it holds focus ([UiEvent.char]); return true to take it. */
fun Modifier.onCharInput(handler: (UiEvent) -> Boolean): Modifier = this then EventPropModifier { it.onCharInput.add(handler) }

// ---- scroll ----

fun Modifier.scrollable(vertical: Boolean = true, horizontal: Boolean = false): Modifier =
    this then StylePropModifier { it.scrollableVertical = vertical; it.scrollableHorizontal = horizontal }

/** Appearance of a scroll container's scrollbars, which are drawn over its content; `visible = false` hides them (the wheel still scrolls). */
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

/** While [enabled], scrolls the nearest scroll container around this node just enough to show it whole. */
fun Modifier.bringIntoView(enabled: Boolean = true): Modifier = this then StylePropModifier { it.bringIntoView = enabled }

// ---- motion (applied per frame by motion/UiMotionState before layout) ----

/**
 * CSS `transition`: when [property] changes, move to the new value over [durationMillis] instead of jumping.
 * [property] is a name or group such as "all", "background", "transform", "size" (list in `motion/UiMotionProps.kt`).
 * A later `transition(...)` on the same chain replaces this one; pass several specs to one call to mix timings.
 */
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

/** CSS `animation`: plays [keyframes] on this node. It starts when the node first has it, and restarts if any setting changes. */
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

/** Same as the [UiKeyframes] overload, looking the set up by the name it was built with. */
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

// ---- text ----

fun Modifier.textWrap(enabled: Boolean = true): Modifier = this then StylePropModifier { it.textWrap = enabled }
fun Modifier.textAlign(value: UiAlign): Modifier = this then StylePropModifier { it.textAlign = value }
fun Modifier.fontSize(value: Float): Modifier = this then StylePropModifier { it.fontSize = value }
fun Modifier.fontFamily(name: String): Modifier = this then StylePropModifier { it.fontFamily = name }

/** Bold and/or italic text for this node and, unless they set their own, everything inside it. */
fun Modifier.fontStyle(bold: Boolean = false, italic: Boolean = false): Modifier =
    this then StylePropModifier { it.fontBold = bold; it.fontItalic = italic }

// ---- lifecycle ----

fun Modifier.onInit(handler: () -> Unit): Modifier = this then EventPropModifier { it.onInit.add(handler) }
fun Modifier.onPlaced(handler: (UiRect) -> Unit): Modifier = this then EventPropModifier { it.onPlaced.add(handler) }
fun Modifier.onResolvedStyle(handler: (UiComputedStyle) -> Unit): Modifier = this then EventPropModifier { it.onResolvedStyle.add(handler) }
