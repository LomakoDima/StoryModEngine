package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.mojang.blaze3d.platform.GlStateManager
import net.minecraft.client.Minecraft
import org.lwjgl.BufferUtils
import org.lwjgl.glfw.GLFW
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL30
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object UiColorHistory {
    val recent = mutableStateListOf<Int>()

    fun add(color: Int) {
        recent.remove(color)
        recent.add(0, color)
        while (recent.size > 10) {
            recent.removeAt(recent.lastIndex)
        }
    }
}

data class UiHsv(val hue: Float, val saturation: Float, val value: Float)

object UiColors {

    fun toHsv(color: Int): UiHsv {
        val r = ((color ushr 16) and 0xFF) / 255f
        val g = ((color ushr 8) and 0xFF) / 255f
        val b = (color and 0xFF) / 255f
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        val hue = when {
            delta == 0f -> 0f
            maxC == r -> 60f * (((g - b) / delta) % 6f)
            maxC == g -> 60f * ((b - r) / delta + 2f)
            else -> 60f * ((r - g) / delta + 4f)
        }.let { if (it < 0f) it + 360f else it }
        val saturation = if (maxC == 0f) 0f else delta / maxC
        return UiHsv(hue, saturation, maxC)
    }

    fun fromHsv(hue: Float, saturation: Float, value: Float, alpha: Int = 0xFF): Int {
        val h = ((hue % 360f) + 360f) % 360f
        val c = value * saturation
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = value - c
        val (r, g, b) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        fun channel(v: Float) = ((v + m) * 255f).roundToInt().coerceIn(0, 255)
        return (alpha.coerceIn(0, 255) shl 24) or (channel(r) shl 16) or (channel(g) shl 8) or channel(b)
    }

    fun toHex(color: Int, alpha: Boolean): String =
        if (alpha) String.format(Locale.ROOT, "#%08X", color) else String.format(Locale.ROOT, "#%06X", color and 0xFFFFFF)

    fun parseHex(text: String): Int? {
        val raw = text.trim().removePrefix("#")
        if (raw.isEmpty() || raw.any { it.digitToIntOrNull(16) == null }) return null
        return when (raw.length) {
            3 -> {
                val r = raw[0].digitToInt(16) * 17
                val g = raw[1].digitToInt(16) * 17
                val b = raw[2].digitToInt(16) * 17
                (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
            6 -> (0xFF shl 24) or raw.toLong(16).toInt()
            8 -> raw.toLong(16).toInt()
            else -> null
        }
    }

    fun readScreenPixel(guiX: Float, guiY: Float): Int? {
        val minecraft = Minecraft.getInstance()
        val target = minecraft.mainRenderTarget
        val scale = com.dimalab.storymodengine.client.ui.UiScale.pixelsPerUnit()
        val px = (guiX * scale).toInt()
        val py = target.height - 1 - (guiY * scale).toInt()
        if (px < 0 || py < 0 || px >= target.width || py >= target.height) return null
        val buffer = BufferUtils.createByteBuffer(4)
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, target.frameBufferId)
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1)
        GL11.glReadPixels(px, py, 1, 1, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer)
        target.bindWrite(false)
        val r = buffer.get(0).toInt() and 0xFF
        val g = buffer.get(1).toInt() and 0xFF
        val b = buffer.get(2).toInt() and 0xFF
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    val defaultPresets: List<Int> = listOf(
        0xFFFFFFFF, 0xFFAAAAAA, 0xFF555555, 0xFF000000, 0xFFFF5555, 0xFFFFAA00, 0xFFFFFF55, 0xFF55FF55,
        0xFF55FFFF, 0xFF5555FF, 0xFFFF55FF, 0xFFAA00AA, 0xFF00AAAA, 0xFF8B5A2B,
    ).map { it.toInt() }
}

@Composable
fun ColorPicker(
    color: Int,
    onColorChange: (Int) -> Unit,
    alpha: Boolean = true,
    presets: List<Int> = UiColors.defaultPresets,
    onCommit: ((Int) -> Unit)? = null,
    id: String? = null,
    modifier: Modifier = Modifier,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    var hsv by remember { mutableStateOf(UiColors.toHsv(color)) }
    var lastReported by remember { mutableStateOf(color) }
    val initial = remember { color }
    var hexEditing by remember { mutableStateOf(false) }
    var hexBuffer by remember { mutableStateOf("") }
    var hexInvalid by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }

    if (color != lastReported) {
        val fresh = UiColors.toHsv(color)
        hsv = if (fresh.saturation == 0f || fresh.value == 0f) fresh.copy(hue = hsv.hue, saturation = if (fresh.value == 0f) hsv.saturation else fresh.saturation) else fresh
        lastReported = color
    }
    val alphaByte = if (alpha) (color ushr 24) and 0xFF else 0xFF

    fun report(next: UiHsv, nextAlpha: Int = alphaByte) {
        hsv = next
        val argb = UiColors.fromHsv(next.hue, next.saturation, next.value, nextAlpha)
        lastReported = argb
        if (argb != color) onColorChange(argb)
    }

    fun setArgb(argb: Int, commit: Boolean) {
        val value = if (alpha) argb else argb or (0xFF shl 24)
        val fresh = UiColors.toHsv(value)
        hsv = if (fresh.saturation == 0f) fresh.copy(hue = hsv.hue) else fresh
        lastReported = value
        if (value != color) onColorChange(value)
        if (commit) {
            UiColorHistory.add(value)
            onCommit?.invoke(value)
        }
    }

    fun commit() {
        UiColorHistory.add(color)
        onCommit?.invoke(color)
    }

    val hueColor = UiColors.fromHsv(hsv.hue, 1f, 1f)
    val panelWidth = FIELD + (STRIP + GAP) * (if (alpha) 2 else 1)

    Column(
        id = id,
        modifier = Modifier
            .width(UiLength.Px(panelWidth + PANEL_PADDING * 2f))
            .padding(PANEL_PADDING)
            .gap(6f)
            .background(colors.surfaceRaised)
            .border(1f, colors.border, theme.radius)
            .then(modifier),
    ) {
        Row(modifier = Modifier.gap(GAP)) {
            Canvas(
                modifier = Modifier
                    .size(UiLength.Px(FIELD), UiLength.Px(FIELD))
                    .cursor(UiCursorShape.POINTER)
                    .focusable()
                    .then(theme.focusRing(2f))
                    .onPress { report(hsv.copy(saturation = (it.localX / it.width).coerceIn(0f, 1f), value = 1f - (it.localY / it.height).coerceIn(0f, 1f))) }
                    .onDrag { report(hsv.copy(saturation = (it.localX / it.width).coerceIn(0f, 1f), value = 1f - (it.localY / it.height).coerceIn(0f, 1f))) }
                    .onRelease { commit() }
                    .onKeyInput { event ->
                        val step = if (event.isShift) 0.1f else 0.01f
                        val next = when (event.key) {
                            GLFW.GLFW_KEY_LEFT -> hsv.copy(saturation = (hsv.saturation - step).coerceIn(0f, 1f))
                            GLFW.GLFW_KEY_RIGHT -> hsv.copy(saturation = (hsv.saturation + step).coerceIn(0f, 1f))
                            GLFW.GLFW_KEY_UP -> hsv.copy(value = (hsv.value + step).coerceIn(0f, 1f))
                            GLFW.GLFW_KEY_DOWN -> hsv.copy(value = (hsv.value - step).coerceIn(0f, 1f))
                            else -> null
                        }
                        if (next != null) report(next)
                        next != null
                    },
            ) {
                rect(0f, 0f, width, height, 0xFFFFFFFF.toInt(), radius = 2f, gradientTo = hueColor, gradientAngle = 0f)
                rect(0f, 0f, width, height, 0x00000000, radius = 2f, gradientTo = 0xFF000000.toInt(), gradientAngle = 90f)
                val mx = hsv.saturation * width
                val my = (1f - hsv.value) * height
                circle(mx, my, 5f, 0, 1f, withAlpha(0xFF000000.toInt(), 0xA0))
                circle(mx, my, 4f, color or (0xFF shl 24), 1.5f, 0xFFFFFFFF.toInt())
            }
            Canvas(
                modifier = Modifier
                    .size(UiLength.Px(STRIP), UiLength.Px(FIELD))
                    .cursor(UiCursorShape.POINTER)
                    .focusable()
                    .then(theme.focusRing(2f))
                    .onPress { report(hsv.copy(hue = (it.localY / it.height).coerceIn(0f, 0.9999f) * 360f)) }
                    .onDrag { report(hsv.copy(hue = (it.localY / it.height).coerceIn(0f, 0.9999f) * 360f)) }
                    .onRelease { commit() }
                    .onKeyInput { event ->
                        val step = if (event.isShift) 10f else 1f
                        val delta = when (event.key) {
                            GLFW.GLFW_KEY_UP -> -step
                            GLFW.GLFW_KEY_DOWN -> step
                            else -> 0f
                        }
                        if (delta != 0f) report(hsv.copy(hue = ((hsv.hue + delta) % 360f + 360f) % 360f))
                        delta != 0f
                    },
            ) {
                val segment = height / 6f
                for (i in 0 until 6) {
                    rect(0f, i * segment, width, segment + 0.5f, UiColors.fromHsv(i * 60f, 1f, 1f), gradientTo = UiColors.fromHsv((i + 1) * 60f, 1f, 1f), gradientAngle = 90f)
                }
                val y = (hsv.hue / 360f * height).coerceIn(2f, height - 2f)
                rect(-2f, y - 3f, width + 4f, 6f, hueColor, radius = 2f, borderWidth = 1.5f, borderColor = 0xFFFFFFFF.toInt())
            }
            if (alpha) {
                Canvas(
                    modifier = Modifier
                        .size(UiLength.Px(STRIP), UiLength.Px(FIELD))
                        .cursor(UiCursorShape.POINTER)
                        .focusable()
                        .then(theme.focusRing(2f))
                        .onPress { report(hsv, (255f * (1f - (it.localY / it.height).coerceIn(0f, 1f))).roundToInt()) }
                        .onDrag { report(hsv, (255f * (1f - (it.localY / it.height).coerceIn(0f, 1f))).roundToInt()) }
                        .onRelease { commit() }
                        .onKeyInput { event ->
                            val step = if (event.isShift) 25 else 5
                            val delta = when (event.key) {
                                GLFW.GLFW_KEY_UP -> step
                                GLFW.GLFW_KEY_DOWN -> -step
                                else -> 0
                            }
                            if (delta != 0) report(hsv, (alphaByte + delta).coerceIn(0, 255))
                            delta != 0
                        },
                ) {
                    checkerboard(this, width, height)
                    val opaque = color or (0xFF shl 24)
                    rect(0f, 0f, width, height, opaque, gradientTo = opaque and 0x00FFFFFF, gradientAngle = 90f)
                    val y = ((1f - alphaByte / 255f) * height).coerceIn(2f, height - 2f)
                    rect(-2f, y - 3f, width + 4f, 6f, 0, radius = 2f, borderWidth = 1.5f, borderColor = 0xFFFFFFFF.toInt())
                }
            }
        }

        Row(modifier = Modifier.width(UiLength.Px(panelWidth)).gap(GAP).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Canvas(
                modifier = Modifier
                    .size(UiLength.Px(SWATCH_WIDTH), UiLength.Px(CONTROL_HEIGHT))
                    .cursor(UiCursorShape.POINTER)
                    .onClick { setArgb(initial, true) },
            ) {
                checkerboard(this, width, height)
                rect(0f, 0f, width / 2f, height, initial)
                rect(width / 2f, 0f, width / 2f, height, color)
                rect(0f, 0f, width, height, 0, radius = 2f, borderWidth = 1f, borderColor = colors.border)
            }
            TextField(
                value = if (hexEditing) hexBuffer else UiColors.toHex(color, alpha),
                onValueChange = {
                    hexBuffer = it
                    hexInvalid = UiColors.parseHex(it) == null
                },
                onFocusChange = { focused ->
                    if (focused) {
                        hexBuffer = UiColors.toHex(color, alpha)
                        hexInvalid = false
                        hexEditing = true
                    } else {
                        UiColors.parseHex(hexBuffer)?.let { setArgb(it, true) }
                        hexEditing = false
                        hexInvalid = false
                    }
                },
                onSubmit = { UiColors.parseHex(hexBuffer)?.let { setArgb(it, true) } },
                maxLength = 9,
                modifier = Modifier
                    .width(UiLength.Px(panelWidth - SWATCH_WIDTH - CONTROL_HEIGHT - GAP * 2f))
                    .then(if (hexInvalid) Modifier.border(1f, colors.danger, theme.radius) else Modifier),
            )
            Canvas(
                modifier = Modifier
                    .size(UiLength.Px(CONTROL_HEIGHT), UiLength.Px(CONTROL_HEIGHT))
                    .cursor(UiCursorShape.POINTER)
                    .focusable()
                    .then(theme.focusRing(3f))
                    .onClick { picking = !picking }
                    .onKeyInput { event -> activatesControl(event.key).also { if (it) picking = !picking } },
            ) {
                val lit = picking || hovered
                rect(0f, 0f, width, height, if (picking) colors.accent else if (hovered) colors.surfaceHover else colors.surface, radius = 3f, borderWidth = 1f, borderColor = colors.border)
                val ink = if (lit) colors.onAccent else colors.text
                line(4.5f, height - 4.5f, width - 7f, 7f, 1.6f, ink)
                circle(width - 5.5f, 5.5f, 2.6f, ink)
                circle(4.5f, height - 4.5f, 1f, ink)
            }
        }

        Row(modifier = Modifier.width(UiLength.Px(panelWidth)).gap(2f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            val channels = if (alpha) 4 else 3
            val fieldWidth = (panelWidth - 2f * (channels - 1)) / channels - LABEL_WIDTH
            ChannelField("R", (color ushr 16) and 0xFF, fieldWidth) { setArgb((color and 0xFF00FFFF.toInt()) or (it shl 16), false) }
            ChannelField("G", (color ushr 8) and 0xFF, fieldWidth) { setArgb((color and 0xFFFF00FF.toInt()) or (it shl 8), false) }
            ChannelField("B", color and 0xFF, fieldWidth) { setArgb((color and 0xFFFFFF00.toInt()) or it, false) }
            if (alpha) {
                ChannelField("A", alphaByte, fieldWidth) { setArgb((color and 0x00FFFFFF) or (it shl 24), false) }
            }
        }

        SwatchGrid("Палитра", presets, panelWidth, color) { setArgb(it, true) }
        if (UiColorHistory.recent.isNotEmpty()) {
            SwatchGrid("Недавние", UiColorHistory.recent.toList(), panelWidth, color) { setArgb(it, true) }
        }
        if (picking) {
            Text("Щёлкните в любом месте экрана · Esc — отмена", modifier = Modifier.width(UiLength.Px(panelWidth)).fontSize(7f).foreground(colors.accentHover))
        }
    }

    if (picking) {
        Popup(
            anchorBounds = UiRect(0f, 0f, 0f, 0f),
            modal = true,
            dismissOnOutside = true,
            onDismiss = { picking = false },
        ) {
            Box(
                modifier = Modifier
                    .size(UiLength.Px(UiScale.toEngine(Minecraft.getInstance().window.guiScaledWidth.toFloat())), UiLength.Px(UiScale.toEngine(Minecraft.getInstance().window.guiScaledHeight.toFloat())))
                    .cursor(UiCursorShape.POINTER)
                    .onPress { event ->
                        UiColors.readScreenPixel(event.x, event.y)?.let { setArgb((it and 0xFFFFFF) or (alphaByte shl 24), true) }
                        picking = false
                    },
            )
        }
    }
}

@Composable
private fun ChannelField(label: String, value: Int, fieldWidth: Float, onChange: (Int) -> Unit) {
    val colors = LocalUiTheme.current.colors
    var editing by remember { mutableStateOf(false) }
    var buffer by remember { mutableStateOf("") }
    Row(modifier = Modifier.gap(1f).alignItems(UiAlign.START, UiAlign.CENTER)) {
        Text(label, modifier = Modifier.width(UiLength.Px(LABEL_WIDTH - 1f)).foreground(colors.textMuted).fontSize(8f).textWrap(false))
        TextField(
            value = if (editing) buffer else value.toString(),
            onValueChange = { text ->
                buffer = text
                UiNumbers.parse(text)?.let { onChange(Math.round(it).toInt().coerceIn(0, 255)) }
            },
            onFocusChange = { focused ->
                if (focused) buffer = value.toString()
                editing = focused
            },
            filter = UiTextFilter.INTEGER,
            maxLength = 3,
            scrub = UiScrub(
                value = { value.toDouble() },
                perPixel = 1.0,
                min = 0.0,
                max = 255.0,
                decimals = 0,
                onScrub = { onChange(it.toInt()) },
            ),
            modifier = Modifier.width(UiLength.Px(fieldWidth)),
        )
    }
}

@Composable
private fun SwatchGrid(title: String, swatches: List<Int>, panelWidth: Float, current: Int, onPick: (Int) -> Unit) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val columns = ((panelWidth + SWATCH_GAP) / (SWATCH + SWATCH_GAP)).toInt().coerceAtLeast(1)
    Column(modifier = Modifier.gap(2f)) {
        Text(title, modifier = Modifier.fontSize(7f).foreground(colors.textMuted).textWrap(false))
        Grid(columns = columns, modifier = Modifier.gap(SWATCH_GAP)) {
            for (swatch in swatches) {
                Canvas(
                    modifier = Modifier
                        .size(UiLength.Px(SWATCH), UiLength.Px(SWATCH))
                        .cursor(UiCursorShape.POINTER)
                        .then(theme.transitions("transform"))
                        .hovered { scale(1.2f) }
                        .onClick { onPick(swatch) },
                ) {
                    checkerboard(this, width, height)
                    val selected = swatch == current
                    rect(0f, 0f, width, height, swatch, radius = 2f, borderWidth = if (selected) 1.5f else 1f, borderColor = if (selected) 0xFFFFFFFF.toInt() else withAlpha(0xFF000000.toInt(), 0x60))
                }
            }
        }
    }
}

@Composable
fun ColorField(
    color: Int,
    onColorChange: (Int) -> Unit,
    alpha: Boolean = true,
    id: String? = null,
    modifier: Modifier = Modifier,
) {
    val theme = LocalUiTheme.current
    var open by remember { mutableStateOf(false) }
    Box(id = id, modifier = modifier) {
        Canvas(
            modifier = Modifier
                .size(UiLength.Px(34f), UiLength.Px(16f))
                .cursor(UiCursorShape.POINTER)
                .focusable()
                .then(theme.focusRing(3f))
                .onClick { open = !open }
                .onKeyInput { event -> activatesControl(event.key).also { if (it) open = !open } },
        ) {
            checkerboard(this, width, height)
            rect(0f, 0f, width, height, color, radius = 3f, borderWidth = 1f, borderColor = theme.colors.border)
        }
        if (open) {
            Popup(alignment = UiPopupAlignment.BELOW_START, onDismiss = { open = false }) {
                ColorPicker(color, onColorChange, alpha, modifier = Modifier.then(theme.elevation(2)))
            }
        }
    }
}

private fun checkerboard(canvas: UiCanvas, width: Float, height: Float) {
    val cell = 4f
    var y = 0f
    var row = 0
    while (y < height) {
        var x = 0f
        var column = row
        while (x < width) {
            canvas.rect(x, y, min(cell, width - x), min(cell, height - y), if (column % 2 == 0) 0xFF9A9A9A.toInt() else 0xFF6A6A6A.toInt())
            x += cell
            column++
        }
        y += cell
        row++
    }
}

private const val FIELD = 120f
private const val PANEL_PADDING = 8f
private const val STRIP = 12f
private const val GAP = 6f
private const val CONTROL_HEIGHT = 18f
private const val SWATCH_WIDTH = 30f
private const val LABEL_WIDTH = 8f
private const val SWATCH = 12f
private const val SWATCH_GAP = 3f
