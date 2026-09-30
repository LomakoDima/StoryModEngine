package com.dimalab.storymodengine.client.editor.gizmo

import com.dimalab.storymodengine.client.ui.UiCanvas
import com.dimalab.storymodengine.client.ui.render.UiPainter
import com.dimalab.storymodengine.client.ui.render.UiPoint
import net.minecraft.client.gui.GuiGraphics

interface GizmoCanvas {
    val clipWidth: Float
    val clipHeight: Float
    fun strokeLine(points: List<UiPoint>, color: Int, width: Float, closed: Boolean)
    fun fillPolygon(points: List<UiPoint>, color: Int)
    fun drawLabel(text: String, x: Float, y: Float)
}

class GizmoGuiCanvas(private val graphics: GuiGraphics, override val clipWidth: Float, override val clipHeight: Float) : GizmoCanvas {
    override fun strokeLine(points: List<UiPoint>, color: Int, width: Float, closed: Boolean) {
        UiPainter.polyline(graphics, points, width, color, closed)
    }

    override fun fillPolygon(points: List<UiPoint>, color: Int) {
        UiPainter.polygon(graphics, points, color)
    }

    override fun drawLabel(text: String, x: Float, y: Float) {
        UiPainter.label(graphics, text, x, y)
    }
}

class GizmoUiCanvas(private val canvas: UiCanvas) : GizmoCanvas {
    override val clipWidth: Float get() = canvas.width
    override val clipHeight: Float get() = canvas.height

    override fun strokeLine(points: List<UiPoint>, color: Int, width: Float, closed: Boolean) {
        canvas.polyline(points, width, color, closed)
    }

    override fun fillPolygon(points: List<UiPoint>, color: Int) {
        canvas.polygon(points, color)
    }

    override fun drawLabel(text: String, x: Float, y: Float) {
        val width = text.length * 5f + 8f
        canvas.rect(x - 3f, y - 2f, width, 13f, 0xC8101318.toInt(), radius = 2f)
        canvas.text(text, x + 1f, y + 1f, 0xFFF2F5FA.toInt(), 9f)
    }
}

object GizmoRenderer {

    private const val MAX_DRAW_SPAN = 8000f
    private const val MIN_STROKE_SCALE = 0.55f

    fun drawHandles(canvas: GizmoCanvas, handles: List<GizmoHandle>, hovered: GizmoHandleId?, dragging: GizmoHandleId?) {
        for (handle in handles.sortedByDescending { it.depth }) {
            val highlighted = handle.id == dragging || (dragging == null && handle.id == hovered)
            val base = if (highlighted) GizmoColors.highlighted(handle.color) else handle.color
            val emphasis = if (highlighted) 1f else handle.emphasis
            handle.fillPolygon?.let { fill ->
                val alpha = (if (handle.id.isSolid) 0.72f else 0.22f) * emphasis
                fill(canvas, fill, GizmoColors.withAlpha(base, alpha))
            }
            for (stroke in handle.renderLines) {
                val strokeEmphasis = if (highlighted) 1f else emphasis * stroke.emphasis
                stroke(
                    canvas,
                    stroke.points,
                    GizmoColors.scaleAlpha(base, strokeEmphasis),
                    handle.width * (MIN_STROKE_SCALE + (1f - MIN_STROKE_SCALE) * strokeEmphasis),
                    stroke.closed,
                )
            }
        }
    }

    fun drawRotationSector(canvas: GizmoCanvas, geometry: GizmoGeometry, projector: GizmoProjector, drag: GizmoDrag) {
        if (!drag.handleId.isRotation) {
            return
        }
        val axis = drag.axis ?: return
        val perPixel = projector.worldPerPixel(drag.origin)
        val sector = geometry.buildRotationSector(drag.origin, axis, drag.startAngle, drag.angle, perPixel) ?: return
        fill(canvas, sector, GizmoColors.SECTOR_FILL)
        stroke(canvas, sector, GizmoColors.SECTOR_STROKE, 1.5f, closed = true)
    }

    fun stroke(canvas: GizmoCanvas, points: List<UiPoint>, color: Int, width: Float, closed: Boolean) {
        if (points.size < 2 || !visible(canvas, points)) {
            return
        }
        canvas.strokeLine(points, color, width, closed)
    }

    fun fill(canvas: GizmoCanvas, points: List<UiPoint>, color: Int) {
        if (points.size < 3 || !visible(canvas, points)) {
            return
        }
        canvas.fillPolygon(points, color)
    }

    private fun visible(canvas: GizmoCanvas, points: List<UiPoint>): Boolean {
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (point in points) {
            if (!point.x.isFinite() || !point.y.isFinite()) {
                return false
            }
            minX = minOf(minX, point.x)
            minY = minOf(minY, point.y)
            maxX = maxOf(maxX, point.x)
            maxY = maxOf(maxY, point.y)
        }
        if (maxX - minX > MAX_DRAW_SPAN || maxY - minY > MAX_DRAW_SPAN) {
            return false
        }
        val margin = 8f
        return maxX >= -margin && maxY >= -margin && minX <= canvas.clipWidth + margin && minY <= canvas.clipHeight + margin
    }
}
