package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.dimalab.storymodengine.client.ui.render.UiPoint
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class ChartSeries(val name: String, val values: List<Float>, val color: Int, val fillArea: Boolean = false)

private fun formatValue(value: Float): String =
    if (abs(value) >= 100f || value == value.roundToInt().toFloat()) value.roundToInt().toString() else String.format(Locale.ROOT, "%.1f", value)

@Composable
fun LineChart(
    series: List<ChartSeries>,
    width: Float,
    height: Float,
    yMin: Float? = null,
    yMax: Float? = null,
    gridLines: Int = 4,
    showLegend: Boolean = true,
    id: String? = null,
    modifier: Modifier = Modifier,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    Column(id = id, modifier = Modifier.gap(3f).then(modifier)) {
        Canvas(modifier = Modifier.size(UiLength.Px(width), UiLength.Px(height))) {
            val all = series.flatMap { it.values }
            if (all.isEmpty()) return@Canvas
            val low = yMin ?: all.min()
            val high = (yMax ?: all.max()).let { if (it <= low) low + 1f else it }
            val labelWidth = max(textWidth(formatValue(high), 7f), textWidth(formatValue(low), 7f)) + 4f
            val left = labelWidth
            val top = 4f
            val plotW = width - left - 2f
            val plotH = height - top - 4f
            rect(left, top, plotW, plotH, withAlpha(0xFF000000.toInt(), 0x40), radius = 2f)
            for (i in 0..gridLines) {
                val y = top + plotH * i / gridLines
                rect(left, y, plotW, 0.5f, withAlpha(0xFFFFFFFF.toInt(), 0x18))
                val value = high - (high - low) * i / gridLines
                if (i == 0 || i == gridLines) {
                    val label = formatValue(value)
                    text(label, left - 3f - textWidth(label, 7f), y - 3.5f, colors.textMuted, 7f)
                }
            }
            fun pointOf(index: Int, count: Int, value: Float): UiPoint {
                val x = left + if (count <= 1) 0f else plotW * index / (count - 1)
                val y = top + plotH * (1f - ((value - low) / (high - low)).coerceIn(0f, 1f))
                return UiPoint(x, y)
            }
            for (s in series) {
                if (s.values.size < 2) continue
                val points = s.values.mapIndexed { index, value -> pointOf(index, s.values.size, value) }
                if (s.fillArea) {
                    val vertices = FloatArray((points.size - 1) * 12)
                    val base = top + plotH
                    for (i in 0 until points.size - 1) {
                        val a = points[i]
                        val b = points[i + 1]
                        val quad = floatArrayOf(a.x, a.y, b.x, b.y, b.x, base, a.x, a.y, b.x, base, a.x, base)
                        System.arraycopy(quad, 0, vertices, i * 12, 12)
                    }
                    triangles(vertices, withAlpha(s.color, 0x30))
                }
                polyline(points, 1.2f, s.color)
            }
            val longest = series.maxOf { it.values.size }
            if (hovered && longest > 1 && pointerX >= left && pointerX <= left + plotW) {
                val index = ((pointerX - left) / plotW * (longest - 1)).roundToInt().coerceIn(0, longest - 1)
                val guideX = left + plotW * index / (longest - 1)
                rect(guideX - 0.5f, top, 1f, plotH, withAlpha(0xFFFFFFFF.toInt(), 0x60))
                val lines = series.mapNotNull { s -> s.values.getOrNull(index)?.let { s to it } }
                val boxW = lines.maxOf { (s, v) -> textWidth("${s.name}: ${formatValue(v)}", 7f) } + 8f
                val boxH = lines.size * 8f + 4f
                val boxX = if (guideX + boxW + 4f > width) guideX - boxW - 4f else guideX + 4f
                rect(boxX, top + 2f, boxW, boxH, colors.tooltip, radius = 2f, borderWidth = 1f, borderColor = colors.border)
                lines.forEachIndexed { row, (s, v) ->
                    circle(boxX + 4f, top + 6.5f + row * 8f, 1.5f, s.color)
                    text("${s.name}: ${formatValue(v)}", boxX + 7f, top + 3f + row * 8f, colors.text, 7f)
                    val p = pointOf(index, s.values.size, v)
                    circle(p.x, p.y, 2f, s.color, 1f, 0xFFFFFFFF.toInt())
                }
            }
        }
        if (showLegend && series.size > 1) {
            Row(modifier = Modifier.gap(8f)) {
                for (s in series) {
                    Row(modifier = Modifier.gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                        Box(modifier = Modifier.size(UiLength.Px(6f), UiLength.Px(6f)).background(s.color).borderRadius(1f))
                        Text(s.name, modifier = Modifier.textWrap(false).foreground(colors.textMuted))
                    }
                }
            }
        }
    }
}

private class GrowClock {
    var start = 0L
}

@Composable
fun BarChart(
    values: List<Pair<String, Float>>,
    width: Float,
    height: Float,
    color: Int = LocalUiTheme.current.colors.accent,
    id: String? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalUiTheme.current.colors
    val clock = remember { GrowClock() }
    Canvas(id = id, modifier = Modifier.size(UiLength.Px(width), UiLength.Px(height)).then(modifier)) {
        if (values.isEmpty()) return@Canvas
        if (clock.start == 0L) clock.start = frameNanos
        val grow = ((frameNanos - clock.start) / 500_000_000f).coerceIn(0f, 1f).let { 1f - (1f - it) * (1f - it) }
        val high = max(values.maxOf { it.second }, 0.0001f)
        val labelH = 9f
        val plotH = height - labelH - 8f
        val slot = width / values.size
        val barW = slot * 0.62f
        values.forEachIndexed { index, (label, value) ->
            val x = index * slot + (slot - barW) / 2f
            val h = plotH * (value / high).coerceIn(0f, 1f) * grow
            val lit = hovered && pointerX >= index * slot && pointerX < (index + 1) * slot
            rect(x, 8f + plotH - h, barW, h, if (lit) lerpColor(color, 0xFFFFFFFF.toInt(), 0.3f) else color, radius = min(2f, barW / 2f))
            val shown = if (textWidth(label, 7f) > slot) label.take(3) else label
            text(shown, index * slot + (slot - textWidth(shown, 7f)) / 2f, height - labelH + 1f, colors.textMuted, 7f)
            if (lit) {
                val v = formatValue(value)
                text(v, x + (barW - textWidth(v, 7f)) / 2f, 8f + plotH - h - 8f, colors.text, 7f)
            }
        }
    }
}

@Composable
fun Sparkline(values: List<Float>, width: Float = 60f, height: Float = 14f, color: Int = LocalUiTheme.current.colors.accent, modifier: Modifier = Modifier) {
    Canvas(modifier = Modifier.size(UiLength.Px(width), UiLength.Px(height)).then(modifier)) {
        if (values.size < 2) return@Canvas
        val low = values.min()
        val high = values.max().let { if (it <= low) low + 1f else it }
        val points = values.mapIndexed { i, v -> UiPoint(1f + (width - 4f) * i / (values.size - 1), 2f + (height - 4f) * (1f - (v - low) / (high - low))) }
        polyline(points, 1f, withAlpha(color, 0xC0))
        val last = points.last()
        circle(last.x, last.y, 1.8f, color)
    }
}
