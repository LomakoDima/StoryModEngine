package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ComposeNode
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import net.minecraft.client.Minecraft
import org.lwjgl.glfw.GLFW
import kotlin.math.abs
import kotlin.math.pow

class UiScrub(
    val value: () -> Double,
    val perPixel: Double,
    val min: Double = Double.NEGATIVE_INFINITY,
    val max: Double = Double.POSITIVE_INFINITY,
    val decimals: Int = 2,
    val onScrub: (Double) -> Unit,
    val onScrubEnd: ((Double) -> Unit)? = null,
    val onScrubStart: (() -> Unit)? = null,
) {
    companion object {
        fun perPixelFor(decimals: Int, min: Double, max: Double, step: Double? = null): Double {
            val base = step ?: when {
                decimals <= 0 -> 1.0
                decimals == 1 -> 0.1
                else -> 0.02
            }
            val range = max - min
            if (range.isFinite() && range > 0.0) return minOf(base, range / 200.0).coerceAtLeast(10.0.pow(-decimals.coerceAtLeast(0)))
            return base
        }
    }
}

private class ScrubGesture(var lastX: Float, val startValue: Double) {
    var moved = false
    var travelled = 0f
    var current = startValue
    var emitted = startValue
}

private object ScrubCursor {
    private var owner: Any? = null
    private val savedX = DoubleArray(1)
    private val savedY = DoubleArray(1)

    fun begin(by: Any) {
        if (owner != null) return
        val window = Minecraft.getInstance().window.window
        GLFW.glfwGetCursorPos(window, savedX, savedY)
        GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_DISABLED)
        owner = by
    }

    fun end(by: Any) {
        if (owner !== by) return
        owner = null
        val window = Minecraft.getInstance().window.window
        GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL)
        GLFW.glfwSetCursorPos(window, savedX[0], savedY[0])
    }
}

@Composable
fun TextField(
    value: String,
    onValueChange: ((String) -> Unit)?,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    placeholder: String = "",
    singleLine: Boolean = true,
    maxLines: Int = 5,
    filter: UiTextFilter = UiTextFilter.ANY,
    maxLength: Int = Int.MAX_VALUE,
    password: Boolean = false,
    onSubmit: (() -> Unit)? = null,
    onFocusChange: ((Boolean) -> Unit)? = null,
    scrub: UiScrub? = null,
    id: String? = null,
    modifier: Modifier = Modifier,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val state = remember { UiTextEditState() }
    state.configure(
        value, placeholder, singleLine, maxLines, readOnly, enabled, password, filter, maxLength,
        onValueChange, onSubmit, colors.caret, colors.selection, colors.textMuted,
    )
    var editing by remember { mutableStateOf(false) }
    var focusGeneration by remember { mutableStateOf(0) }
    var wantFocus by remember { mutableStateOf(false) }
    var gesture by remember { mutableStateOf<ScrubGesture?>(null) }
    var dragging by remember { mutableStateOf(false) }
    var liveValue by remember { mutableStateOf<Double?>(null) }
    val softSpan = remember { DoubleArray(2) }
    var hovering by remember { mutableStateOf(false) }
    var fieldWidth by remember { mutableStateOf(0f) }
    var fieldHeight by remember { mutableStateOf(0f) }
    val scrubbing = scrub != null && enabled && !readOnly && !editing

    DisposableEffect(Unit) {
        onDispose { ScrubCursor.end(state) }
    }

    val look = Modifier
        .size(UiLength.Px(140f), UiLength.Fit)
        .padding(5f, 4f)
        .background(colors.surface)
        .border(1f, colors.border, theme.radius)
        .foreground(colors.text)
        .cursor(if (scrubbing) UiCursorShape.RESIZE_EW else UiCursorShape.TEXT)
        .focusable()
        .focusOnPress(!scrubbing)
        .autoFocus(wantFocus)
        .then(theme.transitions("border", "background"))
        .hovered { border(1f, colors.borderHover, theme.radius) }
        .focused { border(1f, colors.accent, theme.radius) }
        .then(theme.disabledLook())
        .disabled(!enabled)
        .onFocus {
            state.focused = true
            editing = true
            if (wantFocus) {
                wantFocus = false
                state.selectAll()
            }
            onFocusChange?.invoke(true)
        }
        .onUnfocus {
            state.focused = false
            editing = false
            onFocusChange?.invoke(false)
        }
        .onHoverChange { inside -> hovering = inside }
        .onPlaced { rect ->
            fieldWidth = rect.width
            fieldHeight = rect.height
        }
        .onPress { event ->
            if (scrubbing && event.button == 0) {
                gesture = ScrubGesture(event.x, scrub!!.value())
            } else {
                state.pointerPressed(event.x, event.y, event.clickCount, event.isShift)
            }
        }
        .onDrag { event ->
            val active = gesture
            if (active == null || scrub == null) {
                state.pointerDragged(event.x, event.y)
                return@onDrag
            }
            val delta = event.x - active.lastX
            active.lastX = event.x
            active.travelled += abs(delta)
            if (!active.moved) {
                if (active.travelled < DRAG_THRESHOLD) return@onDrag
                active.moved = true
                dragging = true
                ScrubCursor.begin(state)
                scrub.onScrubStart?.invoke()
            }
            val factor = when {
                event.isShift -> 10.0
                event.isControl || event.isAlt -> 0.1
                else -> 1.0
            }
            active.current = (active.current + delta * scrub.perPixel * factor).coerceIn(scrub.min, scrub.max)
            val scale = 10.0.pow(scrub.decimals.coerceAtLeast(0))
            val rounded = (Math.round(active.current * scale) / scale).coerceIn(scrub.min, scrub.max)
            liveValue = active.current
            if (rounded != active.emitted) {
                active.emitted = rounded
                scrub.onScrub(rounded)
            }
        }
        .onRelease {
            val active = gesture ?: return@onRelease
            gesture = null
            dragging = false
            liveValue = null
            if (active.moved) {
                ScrubCursor.end(state)
                scrub?.onScrubEnd?.invoke(active.emitted)
            } else if (scrubbing) {
                wantFocus = true
                focusGeneration++
            }
        }
        .onKeyInput { event -> state.keyPressed(event.key) }
        .onCharInput { event -> state.charTyped(event.char) }
        .onWheel { event -> state.wheel(event.scrollAmount) }

    key(focusGeneration) {
        Box(id = id, modifier = look then modifier) {
            if (scrub != null && enabled && !editing) {
                ScrubFill(scrub, liveValue?.takeIf { dragging }, softSpan, dragging, hovering, fieldWidth, fieldHeight, colors.accent)
            }
            TextEdit(state)
        }
    }
}

private const val DRAG_THRESHOLD = 3f
private const val PAD_X = 5f
private const val PAD_Y = 4f
private const val BORDER = 1f

@Composable
private fun ScrubFill(scrub: UiScrub, live: Double?, softSpan: DoubleArray, dragging: Boolean, hovering: Boolean, width: Float, height: Float, accent: Int) {
    val theme = LocalUiTheme.current
    val contentWidth = width - PAD_X * 2f
    val contentHeight = height - PAD_Y * 2f
    if (contentWidth <= 1f || contentHeight <= 1f) return
    val value = live ?: scrub.value()
    if (abs(value) < 0.5 * 10.0.pow(-scrub.decimals.coerceAtLeast(0))) return
    val bounded = scrub.min.isFinite() && scrub.max.isFinite() && scrub.max > scrub.min
    val range = if (bounded) {
        0f to (((value - scrub.min) / (scrub.max - scrub.min)).toFloat().coerceIn(0f, 1f))
    } else {
        softRange(scrub, value, softSpan, dragging, width)
    }
    val alpha = when {
        dragging -> 0x78
        hovering -> 0x50
        else -> 0x34
    }
    val innerWidth = width - BORDER * 2f
    val innerHeight = height - BORDER * 2f
    val left = -(PAD_X - BORDER)
    val top = -(PAD_Y - BORDER)
    val radius = (theme.radius - BORDER).coerceAtLeast(0f)
    val color = withAlpha(accent, alpha)
    Canvas(
        modifier = Modifier
            .size(UiLength.Px(contentWidth), UiLength.Px(contentHeight))
            .inputTransparent(),
    ) {
        val x0 = left + range.first * innerWidth
        val x1 = left + range.second * innerWidth
        val fill = x1 - x0
        if (fill >= 0.5f) rect(x0, top, fill, innerHeight, color, radius = radius.coerceAtMost(fill / 2f))
    }
}

private fun softRange(scrub: UiScrub, value: Double, window: DoubleArray, dragging: Boolean, width: Float): Pair<Float, Float> {
    val lower = scrub.min.takeIf { it.isFinite() }
    val span = maxOf(scrub.perPixel * (width - BORDER * 2f).coerceAtLeast(1f), 10.0.pow(-scrub.decimals.coerceAtLeast(0)))
    val valid = window[1] > window[0]
    val extent = window[1] - window[0]
    val far = valid && (value < window[0] - extent || value > window[1] + extent)
    if (!valid || (!dragging && far)) {
        window[0] = value - span / 2.0
        window[1] = value + span / 2.0
        if (lower != null && window[0] < lower) {
            window[1] += lower - window[0]
            window[0] = lower
        }
    }
    if (value > window[1]) window[1] = value
    if (value < window[0]) window[0] = if (lower != null) maxOf(lower, value) else value
    val fraction = ((value - window[0]) / (window[1] - window[0])).toFloat().coerceIn(0f, 1f)
    return 0f to fraction
}

@Composable
private fun TextEdit(state: UiTextEditState) {
    ComposeNode<UiNode, SmeUiApplier>(
        factory = { UiNode(UiNodeType.TEXT_EDIT) },
        update = {
            set(state) { textEdit = it }
            set(TextEditModifier) { modifier = it }
        },
    )
}

private val TextEditModifier = Modifier.width(UiLength.Fill).clip().inputTransparent()
