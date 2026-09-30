package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ComposeNode
import com.dimalab.storymodengine.client.ui.render.UiImageTextures
import com.dimalab.storymodengine.client.ui.render.UiPainter
import com.dimalab.storymodengine.client.ui.render.UiPoint
import com.dimalab.storymodengine.client.ui.render.UiRectBatch
import com.dimalab.storymodengine.client.ui.render.UiTexturedBatch
import com.dimalab.storymodengine.client.ui.text.font.UiFonts
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.world.item.ItemStack
import org.joml.Matrix4f
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

@Composable
fun Canvas(id: String? = null, modifier: Modifier = Modifier, draw: UiCanvas.() -> Unit) {
    ComposeNode<UiNode, SmeUiApplier>(
        factory = { UiNode(UiNodeType.CANVAS) },
        update = {
            set(draw) { canvasDraw = it }
            set(modifier) { this.modifier = it }
            set(id) { debugId = it }
        },
    )
}

class UiCanvas internal constructor() {

    internal lateinit var graphics: GuiGraphics
    internal var originX = 0f
    internal var originY = 0f
    internal var opacity = 1f
    internal lateinit var flush: () -> Unit
    internal var scene3DHook: (Float, Float, Float, Float, (Int, Int) -> Unit) -> Unit = { _, _, _, _, _ -> }

    var width = 0f
        internal set
    var height = 0f
        internal set
    var frameNanos = 0L
        internal set
    var deltaSeconds = 0f
        internal set
    var pointerX = 0f
        internal set
    var pointerY = 0f
        internal set
    var hovered = false
        internal set

    val seconds: Float get() = ((frameNanos % 3_600_000_000_000L) / 1_000_000_000.0).toFloat()

    private val imageCache = HashMap<String, UiImageTextures.Resolved?>()
    private var imageCacheFrame = -1L

    private val pose: Matrix4f get() = graphics.pose().last().pose()

    fun fade(color: Int): Int {
        if (opacity >= 1f) return color
        val alpha = ((color ushr 24) and 0xFF) * opacity.coerceIn(0f, 1f)
        return (color and 0x00FFFFFF) or (alpha.toInt().coerceIn(0, 255) shl 24)
    }

    fun rect(
        x: Float, y: Float, w: Float, h: Float, color: Int,
        radius: Float = 0f, borderWidth: Float = 0f, borderColor: Int = 0,
        gradientTo: Int? = null, gradientAngle: Float = 0f,
    ) {
        if (w <= 0f || h <= 0f || !UiRectBatch.isAvailable()) return
        val radians = Math.toRadians(gradientAngle.toDouble())
        UiRectBatch.append(
            pose, originX + x, originY + y, w, h,
            fade(color), fade(borderColor), borderWidth, radius,
            if (gradientTo != null) fade(gradientTo) else 0,
            if (gradientTo != null) cos(radians).toFloat() else 0f,
            if (gradientTo != null) sin(radians).toFloat() else 0f,
        )
    }

    fun circle(cx: Float, cy: Float, r: Float, color: Int, borderWidth: Float = 0f, borderColor: Int = 0) {
        rect(cx - r, cy - r, r * 2f, r * 2f, color, r, borderWidth, borderColor)
    }

    fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float, color: Int) {
        UiPainter.line(graphics, originX + x1, originY + y1, originX + x2, originY + y2, width, fade(color))
    }

    fun polyline(points: List<UiPoint>, width: Float, color: Int, closed: Boolean = false) {
        UiPainter.polyline(graphics, points.map { UiPoint(originX + it.x, originY + it.y) }, width, fade(color), closed)
    }

    fun curve(
        points: List<UiPoint>,
        width: Float,
        color: Int,
        closed: Boolean = false,
        samples: Int = 12,
        tension: Float = 0.5f,
    ) {
        UiPainter.curve(
            graphics,
            points.map { UiPoint(originX + it.x, originY + it.y) },
            width,
            fade(color),
            closed,
            samples,
            tension,
        )
    }

    fun polygon(points: List<UiPoint>, color: Int) {
        UiPainter.polygon(graphics, points.map { UiPoint(originX + it.x, originY + it.y) }, fade(color))
    }

    fun triangles(vertices: FloatArray, color: Int) {
        val shifted = FloatArray(vertices.size)
        for (i in vertices.indices) {
            shifted[i] = vertices[i] + if (i % 2 == 0) originX else originY
        }
        UiPainter.triangles(graphics, shifted, fade(color))
    }

    fun ringSector(
        cx: Float, cy: Float, innerRadius: Float, outerRadius: Float,
        startDegrees: Float, sweepDegrees: Float, color: Int, outlineWidth: Float = 0.75f,
    ) {
        if (sweepDegrees <= 0f || outerRadius <= innerRadius) return
        val steps = max(2, ceil(sweepDegrees / 6f).toInt())
        val outer = ArrayList<UiPoint>(steps + 1)
        val inner = ArrayList<UiPoint>(steps + 1)
        for (i in 0..steps) {
            val angle = Math.toRadians((startDegrees + sweepDegrees * i / steps).toDouble())
            val c = cos(angle).toFloat()
            val s = sin(angle).toFloat()
            outer += UiPoint(cx + c * outerRadius, cy + s * outerRadius)
            inner += UiPoint(cx + c * innerRadius, cy + s * innerRadius)
        }
        val vertices = FloatArray(steps * 12)
        for (i in 0 until steps) {
            val quad = floatArrayOf(
                inner[i].x, inner[i].y, outer[i].x, outer[i].y, outer[i + 1].x, outer[i + 1].y,
                inner[i].x, inner[i].y, outer[i + 1].x, outer[i + 1].y, inner[i + 1].x, inner[i + 1].y,
            )
            System.arraycopy(quad, 0, vertices, i * 12, 12)
        }
        triangles(vertices, color)
        if (outlineWidth > 0f) {
            polyline(outer, outlineWidth, color)
            polyline(inner, outlineWidth, color)
            line(inner.first().x, inner.first().y, outer.first().x, outer.first().y, outlineWidth, color)
            line(inner.last().x, inner.last().y, outer.last().x, outer.last().y, outlineWidth, color)
        }
    }

    fun image(source: String, x: Float, y: Float, w: Float, h: Float, tint: Int = 0xFFFFFFFF.toInt()) {
        if (w <= 0f || h <= 0f || !UiTexturedBatch.isAvailable()) return
        if (imageCacheFrame != frameNanos) {
            imageCache.clear()
            imageCacheFrame = frameNanos
        }
        val texture = imageCache.getOrPut(source) { UiImageTextures.resolve(source) } ?: return
        UiTexturedBatch.image(
            pose, texture.textureId, originX + x, originY + y, w, h, 0f, 0f, 1f, 1f, fade(tint),
            originX + x, originY + y, w, h, 0f,
        )
    }

    fun imageRegion(
        source: String, x: Float, y: Float, w: Float, h: Float,
        u0: Float, v0: Float, u1: Float, v1: Float, tint: Int = 0xFFFFFFFF.toInt(),
    ) {
        if (w <= 0f || h <= 0f || !UiTexturedBatch.isAvailable()) return
        val texture = resolveImage(source) ?: return
        UiTexturedBatch.image(
            pose, texture.textureId, originX + x, originY + y, w, h, u0, v0, u1, v1, fade(tint),
            originX + x, originY + y, w, h, 0f,
        )
    }

    fun sdfRegion(
        source: String, x: Float, y: Float, w: Float, h: Float,
        u0: Float, v0: Float, u1: Float, v1: Float,
        unitRange: Float, tint: Int = 0xFFFFFFFF.toInt(), expand: Float = 0f, softness: Float = 0f,
    ): Boolean {
        if (w <= 0f || h <= 0f || !UiTexturedBatch.isAvailable()) return false
        val texture = resolveImage(source) ?: return false
        val left = originX + x
        val top = originY + y
        UiTexturedBatch.glyph(
            pose, texture.textureId,
            left, top, left, top + h, left + w, top + h, left + w, top,
            u0, v0, u1, v1, fade(tint), unitRange, expand, softness,
        )
        return true
    }

    fun texture(
        textureId: Int, x: Float, y: Float, w: Float, h: Float,
        u0: Float = 0f, v0: Float = 0f, u1: Float = 1f, v1: Float = 1f, tint: Int = 0xFFFFFFFF.toInt(),
    ) {
        if (w <= 0f || h <= 0f || textureId <= 0 || !UiTexturedBatch.isAvailable()) return
        UiTexturedBatch.image(
            pose, textureId, originX + x, originY + y, w, h, u0, v0, u1, v1, fade(tint),
            originX + x, originY + y, w, h, 0f,
        )
    }

    fun imageSize(source: String): Pair<Int, Int>? = resolveImage(source)?.let { it.width to it.height }

    private fun resolveImage(source: String): UiImageTextures.Resolved? {
        if (imageCacheFrame != frameNanos) {
            imageCache.clear()
            imageCacheFrame = frameNanos
        }
        return imageCache.getOrPut(source) { UiImageTextures.resolve(source) }
    }

    fun text(value: String, x: Float, y: Float, color: Int, size: Float = 9f, fontFamily: String? = null, bold: Boolean = false) {
        if (value.isEmpty()) return
        val face = UiFonts.face(fontFamily, bold, false)
        val scale = size / face.lineHeight
        face.draw(pose, value, 0, value.length, originX + x, originY + y, scale, fade(color), null)
    }

    fun textWidth(value: String, size: Float = 9f, fontFamily: String? = null, bold: Boolean = false): Float {
        val face = UiFonts.face(fontFamily, bold, false)
        return face.width(value, 0, value.length) * size / face.lineHeight
    }

    fun item(stack: ItemStack, x: Float, y: Float, size: Float = 16f, decorations: Boolean = false) {
        if (stack.isEmpty) return
        flush()
        val poseStack = graphics.pose()
        poseStack.pushPose()
        poseStack.translate((originX + x).toDouble(), (originY + y).toDouble(), 0.0)
        val scale = size / 16f
        poseStack.scale(scale, scale, scale)
        graphics.renderItem(stack, 0, 0)
        if (decorations) {
            graphics.renderItemDecorations(Minecraft.getInstance().font, stack, 0, 0)
        }
        graphics.flush()
        poseStack.popPose()
    }

    fun scene3D(x: Float = 0f, y: Float = 0f, w: Float = width, h: Float = height, render: (widthPx: Int, heightPx: Int) -> Unit) {
        scene3DHook(originX + x, originY + y, w, h, render)
    }

    fun withTransform(translateX: Float = 0f, translateY: Float = 0f, rotateDegrees: Float = 0f, scale: Float = 1f, block: UiCanvas.() -> Unit) {
        val poseStack = graphics.pose()
        poseStack.pushPose()
        poseStack.last().pose()
            .translate(originX + translateX, originY + translateY, 0f)
            .rotateZ((rotateDegrees * PI / 180.0).toFloat())
            .scale(scale, scale, 1f)
        val savedX = originX
        val savedY = originY
        originX = 0f
        originY = 0f
        try {
            block()
        } finally {
            originX = savedX
            originY = savedY
            poseStack.popPose()
        }
    }

    companion object {
        fun mix(from: Int, to: Int, t: Float): Int {
            val k = min(1f, max(0f, t))
            fun channel(shift: Int): Int {
                val a = (from ushr shift) and 0xFF
                val b = (to ushr shift) and 0xFF
                return (a + (b - a) * k).toInt() and 0xFF
            }
            return (channel(24) shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
        }

        fun withAlphaFraction(color: Int, alpha: Float): Int =
            (color and 0x00FFFFFF) or ((((color ushr 24) and 0xFF) * alpha.coerceIn(0f, 1f)).toInt() shl 24)
    }
}
