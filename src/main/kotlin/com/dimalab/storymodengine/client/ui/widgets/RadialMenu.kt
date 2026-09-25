package com.dimalab.storymodengine.client.ui

import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.UiCursorShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import net.minecraft.world.item.ItemStack
import org.lwjgl.glfw.GLFW
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class RadialItem(
    val label: String,
    val icon: ItemStack? = null,
    val image: String? = null,
    val hint: String? = null,
    val enabled: Boolean = true,
    val children: List<RadialItem> = emptyList(),
)

private class RadialAnimation {
    var openedAt = 0L
    var pathKey: List<Int>? = null
    var enterDirection = 1f
    val hover = FloatArray(MAX_SECTORS)
    var indicatorAngle = Float.NaN
    var indicatorAlpha = 0f
    var pulseIndex = -1
    var pulseAt = 0L
    var shakeIndex = -1
    var shakeAt = 0L
    var labelIndex = Int.MIN_VALUE
    var labelAt = 0L
    var pending: (() -> Unit)? = null
    var pendingAt = 0L
}

@Composable
fun RadialMenu(
    items: List<RadialItem>,
    onSelect: (List<Int>) -> Unit,
    onDismiss: () -> Unit,
    radius: Float = 70f,
    innerRadius: Float = 26f,
    id: String? = null,
    modifier: Modifier = Modifier,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    var path by remember { mutableStateOf(emptyList<Int>()) }
    var highlight by remember { mutableStateOf(-1) }
    val anim = remember { RadialAnimation() }

    var current = items
    for (index in path) {
        current = current.getOrNull(index)?.children ?: emptyList()
    }
    val count = current.size
    val sweep = if (count == 0) 360f else 360f / count
    val extent = radius * 2f + PADDING * 2f

    fun indexAt(localX: Float, localY: Float): Int {
        val dx = localX - extent / 2f
        val dy = localY - extent / 2f
        val distance = sqrt(dx * dx + dy * dy)
        if (count == 0 || distance < innerRadius || distance > radius + PADDING) return -1
        var degrees = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat() + 90f + sweep / 2f
        degrees = ((degrees % 360f) + 360f) % 360f
        return (degrees / sweep).toInt().coerceIn(0, count - 1)
    }

    fun back() {
        if (path.isNotEmpty()) {
            val parent = path.last()
            anim.enterDirection = -1f
            path = path.dropLast(1)
            highlight = parent
        } else {
            onDismiss()
        }
    }

    fun activate(index: Int) {
        val item = current.getOrNull(index) ?: return
        val now = System.nanoTime()
        if (!item.enabled) {
            anim.shakeIndex = index
            anim.shakeAt = now
            return
        }
        anim.pulseIndex = index
        anim.pulseAt = now
        if (item.children.isNotEmpty()) {
            val target = path + index
            anim.pending = {
                anim.enterDirection = 1f
                path = target
                highlight = -1
            }
            anim.pendingAt = now
        } else {
            onSelect(path + index)
        }
    }

    Canvas(
        id = id,
        modifier = Modifier
            .size(UiLength.Px(extent), UiLength.Px(extent))
            .focusable()
            .autoFocus()
            .onHover { event ->
                val index = indexAt(event.localX, event.localY)
                if (index != highlight) highlight = index
            }
            .cursor(UiCursorShape.POINTER)
            .onClick { event ->
                val index = indexAt(event.localX, event.localY)
                if (index >= 0) {
                    activate(index)
                } else {
                    val dx = event.localX - extent / 2f
                    val dy = event.localY - extent / 2f
                    if (sqrt(dx * dx + dy * dy) < innerRadius) back()
                }
            }
            .onContextMenu {
                back()
                true
            }
            .onWheel { event ->
                if (count > 0) {
                    val step = if (event.scrollAmount > 0f) -1 else 1
                    highlight = ((if (highlight < 0) 0 else highlight + step) + count) % count
                }
                true
            }
            .onKeyInput { event ->
                when (event.key) {
                    GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_UP -> {
                        if (count > 0) highlight = ((if (highlight < 0) 0 else highlight - 1) + count) % count
                        true
                    }
                    GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_TAB -> {
                        if (count > 0) highlight = ((if (highlight < 0) -1 else highlight) + 1) % count
                        true
                    }
                    GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> {
                        if (highlight >= 0) activate(highlight)
                        true
                    }
                    GLFW.GLFW_KEY_ESCAPE, GLFW.GLFW_KEY_BACKSPACE -> {
                        back()
                        true
                    }
                    in GLFW.GLFW_KEY_1..GLFW.GLFW_KEY_9 -> {
                        val index = event.key - GLFW.GLFW_KEY_1
                        if (index < count) {
                            highlight = index
                            activate(index)
                        }
                        true
                    }
                    else -> false
                }
            }
            .then(modifier),
    ) {
        anim.pending?.let { action ->
            if (frameNanos - anim.pendingAt >= SUBMENU_DELAY_NANOS) {
                anim.pending = null
                action()
            }
        }
        if (anim.pathKey != path) {
            anim.pathKey = path
            anim.openedAt = frameNanos
            anim.hover.fill(0f)
            anim.indicatorAngle = Float.NaN
            anim.pulseIndex = -1
        }
        val dt = deltaSeconds
        val elapsed = (frameNanos - anim.openedAt) / 1_000_000_000f
        val cx = width / 2f
        val cy = height / 2f
        val openT = (elapsed / OPEN_SECONDS).coerceIn(0f, 1f)
        val openEase = easeOutCubic(openT)
        withTransform(cx, cy, 0f, 0.9f + 0.1f * openEase) {
            circle(0f, 0f, radius + 4f, UiCanvas.withAlphaFraction(withAlpha(colors.surface, 0xB8), openEase))

            val focusIndex = if (highlight in 0 until count && current[highlight].enabled) highlight else -1
            for (i in 0 until minOf(count, MAX_SECTORS)) {
                val target = if (i == focusIndex) 1f else 0f
                anim.hover[i] += (target - anim.hover[i]) * (1f - kotlin.math.exp(-dt / HOVER_TAU))
            }

            for (i in 0 until minOf(count, MAX_SECTORS)) {
                val entry = current[i]
                val appear = ((elapsed - i * STAGGER_SECONDS) / SECTOR_SECONDS).coerceIn(0f, 1f)
                if (appear <= 0f) continue
                val grow = easeOutBack(appear)
                val alpha = easeOutCubic(appear)
                val h = anim.hover[i]
                var shake = 0f
                if (anim.shakeIndex == i) {
                    val st = (frameNanos - anim.shakeAt) / 1_000_000_000f
                    if (st < SHAKE_SECONDS) shake = kotlin.math.sin(st * 70f) * 4f * (1f - st / SHAKE_SECONDS) else anim.shakeIndex = -1
                }
                val spin = (1f - alpha) * -24f * anim.enterDirection
                val start = -90f - sweep / 2f + i * sweep + GAP_DEGREES / 2f + spin + shake
                val span = sweep - GAP_DEGREES
                val innerEdge = innerRadius + 3f + h * 2f
                val outer = innerEdge + (radius - innerEdge) * grow + h * 7f
                val base = if (entry.enabled) withAlpha(colors.surfaceRaised, 0xEC) else withAlpha(colors.surfaceRaised, 0x70)
                val fill = lerpColor(base, colors.accent, h)
                ringSector(0f, 0f, innerEdge, outer, start, span, UiCanvas.withAlphaFraction(fill, alpha))
                if (h > 0.02f) {
                    ringSector(0f, 0f, outer + 2f, outer + 3.5f, start, span, UiCanvas.withAlphaFraction(colors.accentHover, h * alpha), outlineWidth = 0f)
                }

                if (anim.pulseIndex == i) {
                    val pt = (frameNanos - anim.pulseAt) / 1_000_000_000f / PULSE_SECONDS
                    if (pt < 1f) {
                        val wave = easeOutCubic(pt)
                        ringSector(0f, 0f, outer + 1f + wave * 10f, outer + 3f + wave * 12f, start, span, UiCanvas.withAlphaFraction(0xFFFFFFFF.toInt(), (1f - pt) * 0.8f), outlineWidth = 0f)
                        ringSector(0f, 0f, innerEdge, outer, start, span, UiCanvas.withAlphaFraction(0xFFFFFFFF.toInt(), (1f - pt) * 0.45f), outlineWidth = 0f)
                    } else {
                        anim.pulseIndex = -1
                    }
                }

                val mid = Math.toRadians((start + span / 2f).toDouble())
                val iconRadius = (innerEdge + outer) / 2f + h * 1.5f
                val ix = cos(mid).toFloat() * iconRadius
                val iy = sin(mid).toFloat() * iconRadius
                val iconScale = 1f + 0.28f * h
                val iconAlpha = if (entry.enabled) alpha else alpha * 0.45f
                val size = 16f * iconScale
                when {
                    entry.icon != null && !entry.icon.isEmpty -> if (iconAlpha > 0.5f) item(entry.icon, ix - size / 2f, iy - size / 2f, size)
                    entry.image != null -> image(entry.image, ix - size / 2f, iy - size / 2f, size, size, UiCanvas.withAlphaFraction(0xFFFFFFFF.toInt(), iconAlpha))
                    else -> {
                        val short = entry.label.take(3)
                        text(short, ix - textWidth(short) / 2f, iy - 4.5f, UiCanvas.withAlphaFraction(lerpColor(colors.text, colors.onAccent, h), iconAlpha))
                    }
                }
                if (entry.children.isNotEmpty()) {
                    val arrowR = outer - 4f
                    val ax = cos(mid).toFloat() * arrowR
                    val ay = sin(mid).toFloat() * arrowR
                    circle(ax, ay, 1.4f + h * 0.6f, UiCanvas.withAlphaFraction(lerpColor(colors.textMuted, colors.onAccent, h), alpha))
                }
            }

            circle(0f, 0f, innerRadius, UiCanvas.withAlphaFraction(colors.surface, openEase), 1f, UiCanvas.withAlphaFraction(colors.border, openEase))

            if (focusIndex >= 0) {
                val targetAngle = -90f + focusIndex * sweep
                if (anim.indicatorAngle.isNaN()) anim.indicatorAngle = targetAngle
                var delta = (targetAngle - anim.indicatorAngle) % 360f
                if (delta > 180f) delta -= 360f
                if (delta < -180f) delta += 360f
                anim.indicatorAngle += delta * (1f - kotlin.math.exp(-dt / INDICATOR_TAU))
            }
            val indicatorTarget = if (focusIndex >= 0) 1f else 0f
            anim.indicatorAlpha += (indicatorTarget - anim.indicatorAlpha) * (1f - kotlin.math.exp(-dt / HOVER_TAU))
            if (anim.indicatorAlpha > 0.02f && !anim.indicatorAngle.isNaN()) {
                ringSector(0f, 0f, innerRadius - 3f, innerRadius - 0.5f, anim.indicatorAngle - 20f, 40f, UiCanvas.withAlphaFraction(colors.accent, anim.indicatorAlpha * openEase), outlineWidth = 0f)
            }

            if (anim.labelIndex != highlight) {
                anim.labelIndex = highlight
                anim.labelAt = frameNanos
            }
            val labelT = easeOutCubic(((frameNanos - anim.labelAt) / 1_000_000_000f / LABEL_SECONDS).coerceIn(0f, 1f))
            val focus = current.getOrNull(highlight)
            val title = focus?.label ?: if (path.isNotEmpty()) "‹ назад" else ""
            if (title.isNotEmpty()) {
                val rise = (1f - labelT) * 3f
                val textAlpha = labelT * openEase
                val shown = if (textWidth(title) > innerRadius * 1.8f) title.take(8) + "…" else title
                text(shown, -textWidth(shown) / 2f, (if (focus?.hint != null) -9f else -4.5f) + rise, UiCanvas.withAlphaFraction(if (focus != null && !focus.enabled) colors.textMuted else colors.text, textAlpha))
                val hint = focus?.hint
                if (hint != null) {
                    val hintShown = if (textWidth(hint, 7f) > innerRadius * 1.8f) hint.take(10) + "…" else hint
                    text(hintShown, -textWidth(hintShown, 7f) / 2f, 1f + rise, UiCanvas.withAlphaFraction(colors.textMuted, textAlpha), 7f)
                }
            }
        }
    }
}

private fun easeOutCubic(t: Float): Float {
    val u = 1f - t
    return 1f - u * u * u
}

private fun easeOutBack(t: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val u = t - 1f
    return 1f + c3 * u * u * u + c1 * u * u
}

private const val PADDING = 16f
private const val GAP_DEGREES = 2f
private const val MAX_SECTORS = 32
private const val OPEN_SECONDS = 0.2f
private const val SECTOR_SECONDS = 0.22f
private const val STAGGER_SECONDS = 0.028f
private const val HOVER_TAU = 0.06f
private const val INDICATOR_TAU = 0.07f
private const val PULSE_SECONDS = 0.35f
private const val SHAKE_SECONDS = 0.3f
private const val LABEL_SECONDS = 0.14f
private const val SUBMENU_DELAY_NANOS = 120_000_000L
