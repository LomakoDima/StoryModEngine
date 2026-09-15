package com.dimalab.storymodengine.client.ui.render

import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.Tesselator
import com.mojang.blaze3d.vertex.VertexFormat
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.GameRenderer
import org.joml.Matrix4f
import kotlin.math.atan2
import kotlin.math.sqrt

/** A point in GUI coordinates. */
data class UiPoint(val x: Float, val y: Float)

/**
 * Immediate drawing primitives for code that paints straight onto the screen rather than through a UI tree — overlays
 * such as the transform gizmo, drawn from `RenderGuiEvent`.
 *
 * Lines are anti-aliased capsules: one rounded rect of the framework's own SDF batch ([UiRectBatch]), as long as the
 * segment plus its width and rotated onto it, so no line shader is needed. Filled polygons go through vanilla's own
 * position-colour shader. Call [flush] once the overlay is done, before anything else draws.
 */
object UiPainter {

    /** A segment from ([x1], [y1]) to ([x2], [y2]) with round caps, [width] across. */
    fun line(graphics: GuiGraphics, x1: Float, y1: Float, x2: Float, y2: Float, width: Float, color: Int) {
        val dx = x2 - x1
        val dy = y2 - y1
        val length = sqrt(dx * dx + dy * dy)
        if (width <= 0f || color ushr 24 == 0 || !UiRectBatch.isAvailable()) {
            return
        }
        val pose = Matrix4f(graphics.pose().last().pose())
            .translate((x1 + x2) * 0.5f, (y1 + y2) * 0.5f, 0f)
            .rotateZ(atan2(dy, dx))
        val span = length + width
        UiRectBatch.append(pose, -span * 0.5f, -width * 0.5f, span, width, color, 0, 0f, width * 0.5f, 0, 0f, 0f)
    }

    fun polyline(graphics: GuiGraphics, points: List<UiPoint>, width: Float, color: Int, closed: Boolean = false) {
        if (points.size < 2) {
            return
        }
        for (i in 0 until points.size - 1) {
            line(graphics, points[i].x, points[i].y, points[i + 1].x, points[i + 1].y, width, color)
        }
        if (closed) {
            val last = points.last()
            val first = points.first()
            line(graphics, last.x, last.y, first.x, first.y, width, color)
        }
    }

    /**
     * A filled polygon, fanned from its first point — exact for convex shapes and for a sector fanned from its centre.
     * Drawn immediately, so everything batched before it is flushed first to keep painter's order.
     */
    fun polygon(graphics: GuiGraphics, points: List<UiPoint>, color: Int) {
        if (points.size < 3 || color ushr 24 == 0) {
            return
        }
        flush(graphics)
        val matrix = graphics.pose().last().pose()
        val alpha = (color ushr 24) and 0xFF
        val red = (color ushr 16) and 0xFF
        val green = (color ushr 8) and 0xFF
        val blue = color and 0xFF
        RenderSystem.enableBlend()
        RenderSystem.defaultBlendFunc()
        RenderSystem.disableCull()
        RenderSystem.disableDepthTest()
        RenderSystem.setShader(GameRenderer::getPositionColorShader)
        val tesselator = Tesselator.getInstance()
        val builder = tesselator.builder
        builder.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR)
        val first = points[0]
        for (i in 1 until points.size - 1) {
            builder.vertex(matrix, first.x, first.y, 0f).color(red, green, blue, alpha).endVertex()
            builder.vertex(matrix, points[i].x, points[i].y, 0f).color(red, green, blue, alpha).endVertex()
            builder.vertex(matrix, points[i + 1].x, points[i + 1].y, 0f).color(red, green, blue, alpha).endVertex()
        }
        tesselator.end()
        RenderSystem.enableCull()
        RenderSystem.enableDepthTest()
    }

    /** A small readout: [text] on a rounded dark plate whose top-left corner is ([x], [y]). */
    fun label(graphics: GuiGraphics, text: String, x: Float, y: Float) {
        val font = Minecraft.getInstance().font
        val width = font.width(text) + 10f
        val height = font.lineHeight + 6f
        if (UiRectBatch.isAvailable()) {
            UiRectBatch.append(
                graphics.pose().last().pose(), x, y, width, height,
                0xF2141A24.toInt(), 0xBF738CB3.toInt(), 1f, 4f, 0, 0f, 0f,
            )
        }
        flush(graphics)
        graphics.drawString(font, text, (x + 5f).toInt(), (y + 4f).toInt(), 0xFFF0F5FF.toInt(), false)
    }

    /** Draws everything batched so far — vanilla's buffered GUI draws first, then the framework's own batches. */
    fun flush(graphics: GuiGraphics) {
        graphics.flush()
        UiRectBatch.draw()
        UiTexturedBatch.draw()
    }
}
