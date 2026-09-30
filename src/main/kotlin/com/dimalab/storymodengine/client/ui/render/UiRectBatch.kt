package com.dimalab.storymodengine.client.ui.render

import com.mojang.blaze3d.platform.GlStateManager
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.BufferUploader
import com.mojang.blaze3d.vertex.VertexBuffer
import org.joml.Matrix4f
import org.lwjgl.BufferUtils
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL15
import org.lwjgl.opengl.GL20
import org.lwjgl.opengl.GL30
import java.nio.FloatBuffer

object UiRectBatch {

    private const val FLOATS_PER_VERTEX = 30
    private const val VERTICES_PER_RECT = 6
    private const val FLOATS_PER_RECT = FLOATS_PER_VERTEX * VERTICES_PER_RECT
    private const val STRIDE_BYTES = FLOATS_PER_VERTEX * Float.SIZE_BYTES
    private const val INITIAL_RECTS = 256

    private const val MODE_RECT = 0f
    private const val MODE_OUTER = 1f
    private const val MODE_INSET = 2f

    private val CORNER_X = floatArrayOf(-1f, -1f, 1f, -1f, 1f, 1f)
    private val CORNER_Y = floatArrayOf(-1f, 1f, 1f, -1f, 1f, -1f)

    private var vertexArray = 0
    private var vertexBuffer = 0

    private var floats: FloatBuffer = BufferUtils.createFloatBuffer(INITIAL_RECTS * FLOATS_PER_RECT)
    private var rectCount = 0

    val pendingBounds = UiBatchBounds()

    fun isAvailable(): Boolean = UiRectShader.get() != null

    fun append(
        pose: Matrix4f,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        fillColor: Int,
        borderColor: Int,
        borderWidth: Float,
        cornerRadius: Float,
        gradientColor: Int,
        gradientDirX: Float,
        gradientDirY: Float,
    ) {
        if (width <= 0f || height <= 0f) {
            return
        }
        val halfWidth = width / 2f
        val halfHeight = height / 2f
        appendQuad(
            pose, x + halfWidth, y + halfHeight, 0f, 0f, halfWidth, halfHeight,
            fillColor, borderColor, gradientColor, halfWidth, halfHeight, cornerRadius, borderWidth, gradientDirX, gradientDirY,
            0f, 0f, 0f, 0f, 0f, MODE_RECT, 0f,
        )
    }

    fun appendShadow(
        pose: Matrix4f,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        cornerRadius: Float,
        offsetX: Float,
        offsetY: Float,
        blur: Float,
        spread: Float,
        color: Int,
        inset: Boolean,
    ) {
        if (width <= 0f || height <= 0f || color ushr 24 == 0) {
            return
        }
        val boxHalfWidth = width / 2f
        val boxHalfHeight = height / 2f
        val originX = x + boxHalfWidth + offsetX
        val originY = y + boxHalfHeight + offsetY
        val softness = blur.coerceAtLeast(0f)
        if (inset) {
            appendQuad(
                pose, originX, originY, -offsetX, -offsetY, boxHalfWidth, boxHalfHeight,
                color, 0, 0,
                (boxHalfWidth - spread).coerceAtLeast(0f), (boxHalfHeight - spread).coerceAtLeast(0f),
                (cornerRadius - spread).coerceAtLeast(0f), 0f, 0f, 0f,
                -offsetX, -offsetY, boxHalfWidth, boxHalfHeight, softness, MODE_INSET, cornerRadius,
            )
        } else {
            val shapeHalfWidth = boxHalfWidth + spread
            val shapeHalfHeight = boxHalfHeight + spread
            if (shapeHalfWidth <= 0f || shapeHalfHeight <= 0f) {
                return
            }
            appendQuad(
                pose, originX, originY, 0f, 0f, shapeHalfWidth + softness, shapeHalfHeight + softness,
                color, 0, 0, shapeHalfWidth, shapeHalfHeight, (cornerRadius + spread).coerceAtLeast(0f), 0f, 0f, 0f,
                -offsetX, -offsetY, boxHalfWidth, boxHalfHeight, softness, MODE_OUTER, cornerRadius,
            )
        }
    }

    private fun appendQuad(
        pose: Matrix4f,
        originX: Float,
        originY: Float,
        quadOffsetX: Float,
        quadOffsetY: Float,
        quadHalfWidth: Float,
        quadHalfHeight: Float,
        fillColor: Int,
        borderColor: Int,
        gradientColor: Int,
        shapeHalfWidth: Float,
        shapeHalfHeight: Float,
        cornerRadius: Float,
        borderWidth: Float,
        gradientDirX: Float,
        gradientDirY: Float,
        boxCenterX: Float,
        boxCenterY: Float,
        boxHalfWidth: Float,
        boxHalfHeight: Float,
        softness: Float,
        mode: Float,
        boxRadius: Float,
    ) {
        ensureCapacity(FLOATS_PER_RECT)

        val fillR = red(fillColor); val fillG = green(fillColor); val fillB = blue(fillColor); val fillA = alpha(fillColor)
        val borderR = red(borderColor); val borderG = green(borderColor); val borderB = blue(borderColor); val borderA = alpha(borderColor)
        val gradR = red(gradientColor); val gradG = green(gradientColor); val gradB = blue(gradientColor); val gradA = alpha(gradientColor)

        val m00 = pose.m00(); val m10 = pose.m10(); val m30 = pose.m30()
        val m01 = pose.m01(); val m11 = pose.m11(); val m31 = pose.m31()
        val m02 = pose.m02(); val m12 = pose.m12(); val m32 = pose.m32()

        var quadMinX = Float.MAX_VALUE
        var quadMinY = Float.MAX_VALUE
        var quadMaxX = -Float.MAX_VALUE
        var quadMaxY = -Float.MAX_VALUE

        for (corner in 0 until VERTICES_PER_RECT) {
            val localX = quadOffsetX + CORNER_X[corner] * quadHalfWidth
            val localY = quadOffsetY + CORNER_Y[corner] * quadHalfHeight
            val pointX = originX + localX
            val pointY = originY + localY

            val screenX = m00 * pointX + m10 * pointY + m30
            val screenY = m01 * pointX + m11 * pointY + m31
            if (screenX < quadMinX) quadMinX = screenX
            if (screenX > quadMaxX) quadMaxX = screenX
            if (screenY < quadMinY) quadMinY = screenY
            if (screenY > quadMaxY) quadMaxY = screenY

            floats.put(screenX)
            floats.put(screenY)
            floats.put(m02 * pointX + m12 * pointY + m32)

            floats.put(fillR); floats.put(fillG); floats.put(fillB); floats.put(fillA)
            floats.put(borderR); floats.put(borderG); floats.put(borderB); floats.put(borderA)
            floats.put(gradR); floats.put(gradG); floats.put(gradB); floats.put(gradA)

            floats.put(localX); floats.put(localY)
            floats.put(shapeHalfWidth); floats.put(shapeHalfHeight); floats.put(cornerRadius); floats.put(borderWidth)
            floats.put(gradientDirX); floats.put(gradientDirY)
            floats.put(boxCenterX); floats.put(boxCenterY); floats.put(boxHalfWidth); floats.put(boxHalfHeight)
            floats.put(softness); floats.put(mode); floats.put(boxRadius)
        }
        rectCount++

        if (UiTexturedBatch.pendingBounds.overlaps(quadMinX, quadMinY, quadMaxX, quadMaxY)) {
            UiTexturedBatch.draw()
        }
        if (UiStrokeBatch.pendingBounds.overlaps(quadMinX, quadMinY, quadMaxX, quadMaxY)) {
            UiStrokeBatch.draw()
        }
        pendingBounds.add(quadMinX, quadMinY, quadMaxX, quadMaxY)
    }

    fun draw() {
        com.dimalab.storymodengine.client.ui.UiFrameStats.batches++
        val count = rectCount
        rectCount = 0
        pendingBounds.clear()
        if (count == 0) {
            return
        }
        val shader = UiRectShader.get()
        if (shader == null) {
            floats.clear()
            return
        }
        ensureGlObjects()
        floats.flip()

        RenderSystem.enableBlend()
        RenderSystem.disableDepthTest()
        RenderSystem.disableCull()

        shader.MODEL_VIEW_MATRIX?.set(RenderSystem.getModelViewMatrix())
        shader.PROJECTION_MATRIX?.set(RenderSystem.getProjectionMatrix())
        shader.apply()
        RenderSystem.enableBlend()
        RenderSystem.blendFuncSeparate(
            GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
            GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
        )

        BufferUploader.invalidate()
        GlStateManager._glBindVertexArray(vertexArray)
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vertexBuffer)
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, floats, GL15.GL_STREAM_DRAW)
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, count * VERTICES_PER_RECT)
        com.dimalab.storymodengine.client.ui.UiFrameStats.drawCalls++
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, 0)
        VertexBuffer.unbind()

        shader.clear()
        RenderSystem.enableCull()
        RenderSystem.enableDepthTest()
        RenderSystem.defaultBlendFunc()
        floats.clear()
    }

    private fun ensureGlObjects() {
        if (vertexArray != 0) {
            return
        }
        vertexArray = GL30.glGenVertexArrays()
        vertexBuffer = GL15.glGenBuffers()
        BufferUploader.invalidate()
        GlStateManager._glBindVertexArray(vertexArray)
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vertexBuffer)

        var offset = 0L
        fun attribute(location: Int, count: Int) {
            GL20.glEnableVertexAttribArray(location)
            GL20.glVertexAttribPointer(location, count, GL11.GL_FLOAT, false, STRIDE_BYTES, offset)
            offset += count.toLong() * Float.SIZE_BYTES
        }
        attribute(UiRectShader.LOC_POSITION, 3)
        attribute(UiRectShader.LOC_FILL_COLOR, 4)
        attribute(UiRectShader.LOC_BORDER_COLOR, 4)
        attribute(UiRectShader.LOC_GRADIENT_COLOR, 4)
        attribute(UiRectShader.LOC_LOCAL_POS, 2)
        attribute(UiRectShader.LOC_RECT_PARAMS, 4)
        attribute(UiRectShader.LOC_GRADIENT_DIR, 2)
        attribute(UiRectShader.LOC_SHADOW_BOX, 4)
        attribute(UiRectShader.LOC_SHADOW_PARAMS, 3)

        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, 0)
        VertexBuffer.unbind()
    }

    private fun ensureCapacity(additionalFloats: Int) {
        if (floats.position() + additionalFloats <= floats.capacity()) {
            return
        }
        val grown = BufferUtils.createFloatBuffer(
            maxOf(floats.capacity() * 2, floats.position() + additionalFloats),
        )
        floats.flip()
        grown.put(floats)
        floats = grown
    }

    private fun alpha(color: Int): Float = ((color ushr 24) and 0xFF) / 255f
    private fun red(color: Int): Float = ((color ushr 16) and 0xFF) / 255f
    private fun green(color: Int): Float = ((color ushr 8) and 0xFF) / 255f
    private fun blue(color: Int): Float = (color and 0xFF) / 255f
}
