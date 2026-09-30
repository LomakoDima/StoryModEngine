package com.dimalab.storymodengine.client.ui.render

import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.Tesselator
import com.mojang.blaze3d.vertex.VertexFormat
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.GameRenderer
import org.joml.Matrix4f
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

data class UiPoint(val x: Float, val y: Float)

object UiPainter {

    private const val FEATHER = 1.2f
    private const val MITER_LIMIT = 4f

    fun line(graphics: GuiGraphics, x1: Float, y1: Float, x2: Float, y2: Float, width: Float, color: Int) {
        strokes(graphics, listOf(listOf(UiPoint(x1, y1), UiPoint(x2, y2))), width, color)
    }

    fun polyline(graphics: GuiGraphics, points: List<UiPoint>, width: Float, color: Int, closed: Boolean = false) {
        stroke(graphics, points, width, color, closed)
    }

    fun curve(
        graphics: GuiGraphics,
        points: List<UiPoint>,
        width: Float,
        color: Int,
        closed: Boolean = false,
        samples: Int = 12,
        tension: Float = 0.5f,
    ) {
        stroke(graphics, smooth(points, closed, samples, tension), width, color, closed)
    }

    fun smooth(points: List<UiPoint>, closed: Boolean = false, samples: Int = 12, tension: Float = 0.5f): List<UiPoint> {
        if (points.size < 3) {
            return points
        }
        val steps = samples.coerceIn(2, 64)
        val spans = if (closed) points.size else points.size - 1
        val result = ArrayList<UiPoint>(spans * steps + 1)
        for (span in 0 until spans) {
            val p0 = points[wrap(span - 1, points.size, closed)]
            val p1 = points[wrap(span, points.size, closed)]
            val p2 = points[wrap(span + 1, points.size, closed)]
            val p3 = points[wrap(span + 2, points.size, closed)]
            for (step in 0 until steps) {
                val t = step / steps.toFloat()
                result += UiPoint(
                    spline(p0.x, p1.x, p2.x, p3.x, t, tension),
                    spline(p0.y, p1.y, p2.y, p3.y, t, tension),
                )
            }
        }
        if (!closed) {
            result += points.last()
        }
        return result
    }

    fun stroke(graphics: GuiGraphics, points: List<UiPoint>, width: Float, color: Int, closed: Boolean = false) {
        strokes(graphics, listOf(points), width, color, closed)
    }

    fun strokes(graphics: GuiGraphics, paths: List<List<UiPoint>>, width: Float, color: Int, closed: Boolean = false) {
        if (width <= 0f || color ushr 24 == 0) {
            return
        }
        val ready = paths.mapNotNull { source -> compact(source, closed).takeIf { it.size >= 2 } }
        if (ready.isEmpty()) {
            return
        }
        val pose = graphics.pose().last().pose()
        val margin = width * 0.5f + FEATHER * MITER_LIMIT + 1f
        for (path in ready) {
            reserve(pose, path, margin)
            emitStroke(pose, path, width, color, closed)
        }
    }

    private fun reserve(pose: Matrix4f, path: List<UiPoint>, margin: Float) {
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (point in path) {
            if (point.x < minX) minX = point.x
            if (point.x > maxX) maxX = point.x
            if (point.y < minY) minY = point.y
            if (point.y > maxY) maxY = point.y
        }
        minX -= margin
        minY -= margin
        maxX += margin
        maxY += margin
        var screenMinX = Float.MAX_VALUE
        var screenMinY = Float.MAX_VALUE
        var screenMaxX = -Float.MAX_VALUE
        var screenMaxY = -Float.MAX_VALUE
        for (corner in 0 until 4) {
            val x = if (corner and 1 == 0) minX else maxX
            val y = if (corner and 2 == 0) minY else maxY
            val screenX = pose.m00() * x + pose.m10() * y + pose.m30()
            val screenY = pose.m01() * x + pose.m11() * y + pose.m31()
            if (screenX < screenMinX) screenMinX = screenX
            if (screenX > screenMaxX) screenMaxX = screenX
            if (screenY < screenMinY) screenMinY = screenY
            if (screenY > screenMaxY) screenMaxY = screenY
        }
        UiStrokeBatch.reserve(screenMinX, screenMinY, screenMaxX, screenMaxY)
    }

    private fun emitStroke(
        pose: Matrix4f,
        path: List<UiPoint>,
        width: Float,
        color: Int,
        closed: Boolean,
    ) {
        val segments = if (closed) path.size else path.size - 1
        val tangentX = FloatArray(segments)
        val tangentY = FloatArray(segments)
        for (i in 0 until segments) {
            val from = path[i]
            val to = path[(i + 1) % path.size]
            var dx = to.x - from.x
            var dy = to.y - from.y
            val length = sqrt(dx * dx + dy * dy)
            if (length > 1e-6f) {
                dx /= length
                dy /= length
            } else {
                dx = 1f
                dy = 0f
            }
            tangentX[i] = dx
            tangentY[i] = dy
        }
        val half = (width * 0.5f).coerceAtLeast(0.02f)
        val feather = featherOf() * 0.5f
        val outer = half + feather
        val inner = (half - feather).coerceAtLeast(0f)
        val opacity = (((color ushr 24) and 0xFF) / 255f) * (half / feather).coerceAtMost(1f)
        val count = path.size + if (closed) 0 else 2
        val shift = if (closed) 0 else 1
        val pointX = FloatArray(count)
        val pointY = FloatArray(count)
        val normalX = FloatArray(count)
        val normalY = FloatArray(count)
        val core = FloatArray(count)
        for (i in path.indices) {
            val hasPrevious = closed || i > 0
            val hasNext = closed || i < segments
            val previous = if (closed) (i - 1 + segments) % segments else i - 1
            val next = if (closed) i % segments else i
            var ax = 0f
            var ay = 0f
            if (hasPrevious) {
                ax -= tangentY[previous]
                ay += tangentX[previous]
            }
            if (hasNext) {
                ax -= tangentY[next]
                ay += tangentX[next]
            }
            var length = sqrt(ax * ax + ay * ay)
            val reference = if (hasNext) next else previous
            if (length < 1e-5f) {
                ax = -tangentY[reference]
                ay = tangentX[reference]
                length = 1f
            }
            ax /= length
            ay /= length
            val projection = ax * -tangentY[reference] + ay * tangentX[reference]
            val scale = if (projection < 1e-3f) MITER_LIMIT else (1f / projection).coerceAtMost(MITER_LIMIT)
            val index = i + shift
            pointX[index] = path[i].x
            pointY[index] = path[i].y
            normalX[index] = ax * scale
            normalY[index] = ay * scale
            core[index] = opacity
        }
        if (!closed) {
            val last = count - 1
            pointX[0] = path.first().x - tangentX[0] * feather
            pointY[0] = path.first().y - tangentY[0] * feather
            normalX[0] = normalX[1]
            normalY[0] = normalY[1]
            core[0] = 0f
            pointX[last] = path.last().x + tangentX[segments - 1] * feather
            pointY[last] = path.last().y + tangentY[segments - 1] * feather
            normalX[last] = normalX[last - 1]
            normalY[last] = normalY[last - 1]
            core[last] = 0f
        }
        val rails = floatArrayOf(-outer, -inner, inner, outer)
        val weights = floatArrayOf(0f, 1f, 1f, 0f)
        val red = ((color ushr 16) and 0xFF) / 255f
        val green = ((color ushr 8) and 0xFF) / 255f
        val blue = (color and 0xFF) / 255f
        val spans = if (closed) count else count - 1
        for (i in 0 until spans) {
            val a = i
            val b = (i + 1) % count
            for (rail in 0 until 3) {
                emit(pose, pointX, pointY, normalX, normalY, core, rails, weights, a, rail, red, green, blue)
                emit(pose, pointX, pointY, normalX, normalY, core, rails, weights, a, rail + 1, red, green, blue)
                emit(pose, pointX, pointY, normalX, normalY, core, rails, weights, b, rail + 1, red, green, blue)
                emit(pose, pointX, pointY, normalX, normalY, core, rails, weights, b, rail + 1, red, green, blue)
                emit(pose, pointX, pointY, normalX, normalY, core, rails, weights, b, rail, red, green, blue)
                emit(pose, pointX, pointY, normalX, normalY, core, rails, weights, a, rail, red, green, blue)
            }
        }
    }

    private fun emit(
        pose: Matrix4f,
        pointX: FloatArray,
        pointY: FloatArray,
        normalX: FloatArray,
        normalY: FloatArray,
        core: FloatArray,
        rails: FloatArray,
        weights: FloatArray,
        index: Int,
        rail: Int,
        red: Float,
        green: Float,
        blue: Float,
    ) {
        val offset = rails[rail]
        UiStrokeBatch.vertex(
            pose,
            pointX[index] + normalX[index] * offset,
            pointY[index] + normalY[index] * offset,
            red,
            green,
            blue,
            (core[index] * weights[rail]).coerceIn(0f, 1f),
        )
    }

    private fun featherOf(): Float {
        val scale = Minecraft.getInstance().window.guiScale.toFloat()
        if (scale <= 0.5f) {
            return FEATHER * 0.5f
        }
        return (FEATHER / scale).coerceIn(0.2f, FEATHER)
    }

    private fun compact(points: List<UiPoint>, closed: Boolean): List<UiPoint> {
        if (points.size < 2) {
            return points
        }
        val result = ArrayList<UiPoint>(points.size)
        for (point in points) {
            val last = result.lastOrNull()
            if (last != null && abs(last.x - point.x) < 1e-4f && abs(last.y - point.y) < 1e-4f) {
                continue
            }
            result += point
        }
        if (closed && result.size > 2) {
            val first = result.first()
            val last = result.last()
            if (abs(first.x - last.x) < 1e-4f && abs(first.y - last.y) < 1e-4f) {
                result.removeAt(result.size - 1)
            }
        }
        return result
    }

    private fun wrap(index: Int, size: Int, closed: Boolean): Int =
        if (closed) ((index % size) + size) % size else index.coerceIn(0, size - 1)

    private fun spline(p0: Float, p1: Float, p2: Float, p3: Float, t: Float, tension: Float): Float {
        val m1 = (p2 - p0) * tension
        val m2 = (p3 - p1) * tension
        val t2 = t * t
        val t3 = t2 * t
        return (2f * t3 - 3f * t2 + 1f) * p1 + (t3 - 2f * t2 + t) * m1 + (-2f * t3 + 3f * t2) * p2 + (t3 - t2) * m2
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
        UiStrokeBatch.draw()
        UiRectBatch.draw()
        UiTexturedBatch.draw()
    }
}
