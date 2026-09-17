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

data class UiPoint(val x: Float, val y: Float)

object UiPainter {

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

    fun triangles(graphics: GuiGraphics, vertices: FloatArray, color: Int) {
        if (vertices.size < 6 || color ushr 24 == 0) {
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
        var i = 0
        while (i + 1 < vertices.size) {
            builder.vertex(matrix, vertices[i], vertices[i + 1], 0f).color(red, green, blue, alpha).endVertex()
            i += 2
        }
        tesselator.end()
        RenderSystem.enableCull()
        RenderSystem.enableDepthTest()
    }

    fun label(graphics: GuiGraphics, text: String, x: Float, y: Float) {
        val face = com.dimalab.storymodengine.client.ui.text.font.UiFonts.face(null, bold = false, italic = false)
        val font = Minecraft.getInstance().font
        val width = face.width(text) + 10f
        val height = face.lineHeight + 6f
        if (UiRectBatch.isAvailable()) {
            UiRectBatch.append(
                graphics.pose().last().pose(), x, y, width, height,
                0xF2141A24.toInt(), 0xBF738CB3.toInt(), 1f, 4f, 0, 0f, 0f,
            )
        }
        if (face.isVanilla || !UiTexturedBatch.isAvailable()) {
            flush(graphics)
            graphics.drawString(font, text, (x + 5f).toInt(), (y + 4f).toInt(), 0xFFF0F5FF.toInt(), false)
        } else {
            face.draw(graphics.pose().last().pose(), text, 0, text.length, x + 5f, y + 4f, 1f, 0xFFF0F5FF.toInt(), null)
            flush(graphics)
        }
    }

    fun flush(graphics: GuiGraphics) {
        graphics.flush()
        UiRectBatch.draw()
        UiTexturedBatch.draw()
    }
}
