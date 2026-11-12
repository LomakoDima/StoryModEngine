package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.api.math.interp.Easing
import com.dimalab.storymodengine.client.ui.render.UiPoint
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class UiCurveKey(val t: Float, val v: Float, val ease: String? = null)

object UiCurvePresets {

    val EASINGS = listOf("linear", "in_quad", "out_quad", "in_out_quad", "in_cubic", "out_cubic", "in_out_cubic", "in_sine", "out_sine", "in_out_sine", "in_expo", "out_expo", "in_back", "out_back", "step")

    val TITLES = mapOf(
        "linear" to "Линейно", "in_quad" to "Плавный старт", "out_quad" to "Плавный финиш", "in_out_quad" to "Плавно с двух сторон",
        "in_cubic" to "Резкий старт", "out_cubic" to "Резкий финиш", "in_out_cubic" to "Резко с двух сторон",
        "in_sine" to "Синус в начале", "out_sine" to "Синус в конце", "in_out_sine" to "Синус с двух сторон",
        "in_expo" to "Экспонента в начале", "out_expo" to "Экспонента в конце",
        "in_back" to "Отскок в начале", "out_back" to "Отскок в конце", "step" to "Ступенька",
    )

    val SHAPES = listOf(
        "Появление" to listOf(UiCurveKey(0f, 0f), UiCurveKey(0.15f, 1f), UiCurveKey(1f, 1f)),
        "Затухание" to listOf(UiCurveKey(0f, 1f), UiCurveKey(1f, 0f)),
        "Появление и затухание" to listOf(UiCurveKey(0f, 0f), UiCurveKey(0.15f, 1f), UiCurveKey(0.8f, 1f), UiCurveKey(1f, 0f)),
        "Рост" to listOf(UiCurveKey(0f, 0.2f), UiCurveKey(1f, 1f)),
        "Всплеск" to listOf(UiCurveKey(0f, 0.3f), UiCurveKey(0.2f, 1f), UiCurveKey(1f, 0.1f)),
        "Постоянная" to listOf(UiCurveKey(0f, 1f), UiCurveKey(1f, 1f)),
    )

    fun easing(name: String?): Easing = when (name?.lowercase()?.replace('-', '_')) {
        null, "linear" -> Easing.LINEAR
        "in_quad" -> Easing.EASE_IN_QUAD
        "out_quad" -> Easing.EASE_OUT_QUAD
        "in_out_quad" -> Easing.EASE_IN_OUT_QUAD
        "in_cubic" -> Easing.EASE_IN_CUBIC
        "out_cubic" -> Easing.EASE_OUT_CUBIC
        "in_out_cubic" -> Easing.EASE_IN_OUT_CUBIC
        "in_sine" -> Easing.EASE_IN_SINE
        "out_sine" -> Easing.EASE_OUT_SINE
        "in_out_sine" -> Easing.EASE_IN_OUT_SINE
        "in_expo" -> Easing.EASE_IN_EXPO
        "out_expo" -> Easing.EASE_OUT_EXPO
        "in_back" -> Easing.EASE_IN_BACK
        "out_back" -> Easing.EASE_OUT_BACK
        "step" -> Easing { if (it >= 1f) 1f else 0f }
        else -> Easing.LINEAR
    }

    fun sample(keys: List<UiCurveKey>, t: Float): Float {
        if (keys.isEmpty()) return 0f
        val sorted = keys
        if (t <= sorted.first().t) return sorted.first().v
        if (t >= sorted.last().t) return sorted.last().v
        for (i in 0 until sorted.size - 1) {
            val a = sorted[i]
            val b = sorted[i + 1]
            if (t <= b.t) {
                val span = (b.t - a.t).coerceAtLeast(1e-6f)
                val u = easing(b.ease).apply((t - a.t) / span)
                return a.v + (b.v - a.v) * u
            }
        }
        return sorted.last().v
    }
}

@Composable
fun CurveEditor(
    keys: List<UiCurveKey>,
    onChange: (List<UiCurveKey>) -> Unit,
    height: Float = 96f,
    modifier: Modifier = Modifier,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    var selected by remember { mutableStateOf(0) }
    var dragging by remember { mutableStateOf(-1) }
    var boxWidth by remember { mutableStateOf(200f) }
    val sorted = keys.sortedBy { it.t }
    var ceiling by remember { mutableStateOf<Float?>(null) }
    val highest = sorted.maxOfOrNull { it.v } ?: 1f
    val maxValue = max(ceiling ?: max(1f, highest * 1.25f), highest)
    val minValue = min(0f, sorted.minOfOrNull { it.v } ?: 0f)
    val span = (maxValue - minValue).coerceAtLeast(0.001f)

    fun toLocal(x: Float, y: Float, width: Float, boxHeight: Float): Pair<Float, Float> {
        val t = ((x - PADDING) / (width - PADDING * 2)).coerceIn(0f, 1f)
        val v = minValue + (1f - ((y - PADDING) / (boxHeight - PADDING * 2)).coerceIn(0f, 1f)) * span
        return t to v
    }

    fun commit(list: List<UiCurveKey>) {
        onChange(list.sortedBy { it.t })
    }

    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).then(modifier)) {
        Canvas(
            modifier = Modifier
                .size(UiLength.Percent(100f), UiLength.Px(height))
                .background(0xFF15181D.toInt())
                .border(1f, colors.border, theme.radius)
                .cursor(UiCursorShape.POINTER)
                .onPlaced { rect -> boxWidth = rect.width }
                .onPress { event ->
                    if (ceiling == null) ceiling = maxValue
                    val (t, v) = toLocal(event.localX, event.localY, boxWidth, height)
                    var nearest = -1
                    var best = Float.MAX_VALUE
                    for ((index, key) in sorted.withIndex()) {
                        val dx = (key.t - t) * (boxWidth - PADDING * 2)
                        val dy = ((key.v - v) / span) * (height - PADDING * 2)
                        val distance = dx * dx + dy * dy
                        if (distance < best) {
                            best = distance
                            nearest = index
                        }
                    }
                    if (nearest >= 0 && best <= GRAB * GRAB) {
                        selected = nearest
                        dragging = nearest
                        if (event.clickCount >= 2 && sorted.size > 2) {
                            commit(sorted.filterIndexed { index, _ -> index != nearest })
                            dragging = -1
                        }
                    } else {
                        val updated = sorted + UiCurveKey(t, v, sorted.getOrNull(0)?.ease)
                        commit(updated)
                        selected = updated.sortedBy { it.t }.indexOfFirst { it.t == t }
                        dragging = selected
                    }
                }
                .onDrag { event ->
                    val index = dragging
                    if (index < 0 || index >= sorted.size) return@onDrag
                    val (t, v) = toLocal(event.localX, event.localY, boxWidth, height)
                    val lower = if (index == 0) 0f else sorted[index - 1].t + 0.001f
                    val upper = if (index == sorted.size - 1) 1f else sorted[index + 1].t - 0.001f
                    val clampedT = if (index == 0) 0f else if (index == sorted.size - 1) 1f else t.coerceIn(lower, upper)
                    val updated = sorted.toMutableList()
                    updated[index] = UiCurveKey(clampedT, v, sorted[index].ease)
                    commit(updated)
                }
                .onRelease { dragging = -1 },
        ) {
            val innerWidth = width - PADDING * 2
            val innerHeight = height - PADDING * 2
            for (i in 0..4) {
                val y = PADDING + innerHeight * i / 4f
                line(PADDING, y, width - PADDING, y, 1f, if (i == 4 || i == 0) 0x40FFFFFF else 0x18FFFFFF)
            }
            for (i in 0..4) {
                val x = PADDING + innerWidth * i / 4f
                line(x, PADDING, x, height - PADDING, 1f, 0x18FFFFFF)
            }
            val points = ArrayList<UiPoint>(33)
            for (i in 0..32) {
                val t = i / 32f
                val v = UiCurvePresets.sample(sorted, t)
                points += UiPoint(PADDING + t * innerWidth, PADDING + (1f - (v - minValue) / span) * innerHeight)
            }
            polyline(points, 1.5f, colors.accent)
            for ((index, key) in sorted.withIndex()) {
                val x = PADDING + key.t * innerWidth
                val y = PADDING + (1f - (key.v - minValue) / span) * innerHeight
                circle(x, y, if (index == selected) 3.5f else 2.5f, if (index == selected) colors.onAccent else colors.accentHover)
            }
            text(formatCurveValue(maxValue), 2f, 1f, 0x80FFFFFF.toInt(), 6f)
            text(formatCurveValue(minValue), 2f, height - 8f, 0x80FFFFFF.toInt(), 6f)
        }
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            val current = sorted.getOrNull(selected)
            Text("Точка ${selected + 1}/${sorted.size}", modifier = Modifier.fontSize(7f).foreground(colors.textMuted))
            Dropdown(
                options = UiCurvePresets.EASINGS,
                selected = current?.ease ?: "linear",
                onSelect = { ease ->
                    val index = selected
                    if (index in sorted.indices) {
                        val updated = sorted.toMutableList()
                        updated[index] = UiCurveKey(sorted[index].t, sorted[index].v, ease.takeIf { it != "linear" })
                        commit(updated)
                    }
                },
                label = { UiCurvePresets.TITLES[it] ?: it },
                enabled = current != null,
                modifier = Modifier.width(UiLength.Px(120f)),
            )
            Button(
                onClick = {
                    if (sorted.size > 2 && selected in sorted.indices) {
                        commit(sorted.filterIndexed { index, _ -> index != selected })
                        selected = 0
                    }
                },
                enabled = sorted.size > 2,
                variant = UiButtonVariant.GHOST,
            ) { Icon("delete", size = 8f) }
        }
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            val current = sorted.getOrNull(selected)
            Text("Время", modifier = Modifier.fontSize(7f).foreground(colors.textMuted))
            NumberField(
                (current?.t ?: 0f).toDouble(),
                { value ->
                    val index = selected
                    if (index in sorted.indices && index != 0 && index != sorted.size - 1) {
                        val updated = sorted.toMutableList()
                        val lower = sorted[index - 1].t + 0.001f
                        val upper = sorted[index + 1].t - 0.001f
                        updated[index] = UiCurveKey(value.toFloat().coerceIn(lower, upper), sorted[index].v, sorted[index].ease)
                        commit(updated)
                    }
                },
                min = 0.0,
                max = 1.0,
                step = 0.01,
                decimals = 3,
                enabled = current != null && selected != 0 && selected != sorted.size - 1,
                modifier = Modifier.width(UiLength.Px(48f)),
            )
            Text("Значение", modifier = Modifier.fontSize(7f).foreground(colors.textMuted))
            NumberField(
                (current?.v ?: 0f).toDouble(),
                { value ->
                    val index = selected
                    if (index in sorted.indices) {
                        val updated = sorted.toMutableList()
                        updated[index] = UiCurveKey(sorted[index].t, value.toFloat(), sorted[index].ease)
                        if (value.toFloat() > maxValue) ceiling = value.toFloat() * 1.25f
                        commit(updated)
                    }
                },
                step = 0.05,
                decimals = 3,
                enabled = current != null,
                modifier = Modifier.width(UiLength.Px(56f)),
            )
            Text("Верх шкалы", modifier = Modifier.fontSize(7f).foreground(colors.textMuted))
            NumberField(
                maxValue.toDouble(),
                { value -> ceiling = value.toFloat().coerceAtLeast(highest).coerceAtLeast(0.01f) },
                step = 0.5,
                decimals = 2,
                modifier = Modifier.width(UiLength.Px(52f)),
            )
        }
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f)) {
            for ((title, shape) in UiCurvePresets.SHAPES) {
                Button(onClick = { commit(shape) }, variant = UiButtonVariant.GHOST) {
                    Text(title, modifier = Modifier.fontSize(6.5f))
                }
            }
        }
    }
}

private const val PADDING = 6f
private const val GRAB = 7f

private fun formatCurveValue(value: Float): String =
    if (abs(value - value.toInt()) < 0.001f) value.toInt().toString() else String.format(java.util.Locale.ROOT, "%.2f", value)
