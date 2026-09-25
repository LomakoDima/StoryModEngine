package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

class UiGradientStop(val t: Float, val color: Int)

object UiGradientPresets {

    val PRESETS = listOf(
        "Огонь" to listOf(UiGradientStop(0f, 0xFFFFE9A0.toInt()), UiGradientStop(0.4f, 0xFFFF7A2A.toInt()), UiGradientStop(1f, 0xFF401010.toInt())),
        "Дым" to listOf(UiGradientStop(0f, 0xFF9AA0A8.toInt()), UiGradientStop(1f, 0xFF2A2C31.toInt())),
        "Магия" to listOf(UiGradientStop(0f, 0xFFFFFFFF.toInt()), UiGradientStop(0.5f, 0xFF9A6BFF.toInt()), UiGradientStop(1f, 0xFF2A1060.toInt())),
        "Лёд" to listOf(UiGradientStop(0f, 0xFFFFFFFF.toInt()), UiGradientStop(1f, 0xFF3FA8FF.toInt())),
        "Яд" to listOf(UiGradientStop(0f, 0xFFB8F06A.toInt()), UiGradientStop(1f, 0xFF204010.toInt())),
    )

    fun sample(stops: List<UiGradientStop>, t: Float): Int {
        if (stops.isEmpty()) return 0xFFFFFFFF.toInt()
        val sorted = stops
        if (t <= sorted.first().t) return sorted.first().color
        if (t >= sorted.last().t) return sorted.last().color
        for (i in 0 until sorted.size - 1) {
            val a = sorted[i]
            val b = sorted[i + 1]
            if (t <= b.t) {
                val span = (b.t - a.t).coerceAtLeast(1e-6f)
                return UiCanvas.mix(a.color, b.color, (t - a.t) / span)
            }
        }
        return sorted.last().color
    }
}

@Composable
fun GradientEditor(
    stops: List<UiGradientStop>,
    onChange: (List<UiGradientStop>) -> Unit,
    height: Float = 26f,
    modifier: Modifier = Modifier,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    var selected by remember { mutableStateOf(0) }
    var dragging by remember { mutableStateOf(-1) }
    var boxWidth by remember { mutableStateOf(200f) }
    val sorted = stops.sortedBy { it.t }

    fun commit(list: List<UiGradientStop>) {
        onChange(list.sortedBy { it.t })
    }

    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).then(modifier)) {
        Canvas(
            modifier = Modifier
                .size(UiLength.Percent(100f), UiLength.Px(height + 10f))
                .cursor(UiCursorShape.POINTER)
                .onPlaced { rect -> boxWidth = rect.width }
                .onPress { event ->
                    val t = (event.localX / boxWidth.coerceAtLeast(1f)).coerceIn(0f, 1f)
                    var nearest = -1
                    var best = Float.MAX_VALUE
                    for ((index, stop) in sorted.withIndex()) {
                        val distance = kotlin.math.abs(stop.t - t) * boxWidth
                        if (distance < best) {
                            best = distance
                            nearest = index
                        }
                    }
                    if (nearest >= 0 && best <= 6f) {
                        selected = nearest
                        dragging = nearest
                        if (event.clickCount >= 2 && sorted.size > 2) {
                            commit(sorted.filterIndexed { index, _ -> index != nearest })
                            dragging = -1
                        }
                    } else {
                        val color = UiGradientPresets.sample(sorted, t)
                        val updated = sorted + UiGradientStop(t, color)
                        commit(updated)
                        selected = updated.sortedBy { it.t }.indexOfFirst { it.t == t }
                        dragging = selected
                    }
                }
                .onDrag { event ->
                    val index = dragging
                    if (index < 0 || index >= sorted.size) return@onDrag
                    val t = (event.localX / boxWidth.coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val updated = sorted.toMutableList()
                    updated[index] = UiGradientStop(t, sorted[index].color)
                    commit(updated)
                }
                .onRelease { dragging = -1 },
        ) {
            val steps = 48
            val stepWidth = width / steps
            for (i in 0 until steps) {
                val t = i / (steps - 1f)
                rect(i * stepWidth, 0f, stepWidth + 0.5f, height, UiGradientPresets.sample(sorted, t))
            }
            rect(0f, 0f, width, height, 0, borderWidth = 1f, borderColor = colors.border, radius = 2f)
            for ((index, stop) in sorted.withIndex()) {
                val x = stop.t * width
                val y = height + 4f
                circle(x, y, if (index == selected) 4f else 3f, stop.color)
                circle(x, y, if (index == selected) 4f else 3f, 0, borderWidth = 1f, borderColor = if (index == selected) colors.onAccent else colors.border)
            }
        }
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            val current = sorted.getOrNull(selected)
            if (current != null) {
                ColorField(current.color, { color ->
                    val updated = sorted.toMutableList()
                    updated[selected] = UiGradientStop(current.t, color)
                    commit(updated)
                })
                Text(
                    "${(current.t * 100f).toInt()}%",
                    modifier = Modifier.fontSize(7f).foreground(colors.textMuted),
                )
            }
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
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f)) {
            for ((title, preset) in UiGradientPresets.PRESETS) {
                Button(onClick = { commit(preset) }, variant = UiButtonVariant.GHOST) {
                    Text(title, modifier = Modifier.fontSize(6.5f))
                }
            }
        }
    }
}
