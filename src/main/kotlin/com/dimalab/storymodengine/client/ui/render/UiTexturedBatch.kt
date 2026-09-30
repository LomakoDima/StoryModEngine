package com.dimalab.storymodengine.client.ui.render

import com.mojang.blaze3d.platform.GlStateManager
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.BufferUploader
import com.mojang.blaze3d.vertex.VertexBuffer
import net.minecraft.client.renderer.RenderType
import org.joml.Matrix4f
import org.lwjgl.BufferUtils
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL15
import org.lwjgl.opengl.GL20
import org.lwjgl.opengl.GL30
import java.nio.FloatBuffer

object UiTexturedBatch {

    private const val FLOATS_PER_VERTEX = 19
    private const val VERTICES_PER_QUAD = 6
    private const val STRIDE_BYTES = FLOATS_PER_VERTEX * Float.SIZE_BYTES
    private const val INITIAL_QUADS = 512
    private const val NO_TEXTURE = -1
    private const val GLYPH_MODE_MSDF = 1f

    private const val NO_MASK_HALF_SIZE = 1.0e6f

    private var vertexArray = 0
    private var vertexBuffer = 0

    private var floats: FloatBuffer = BufferUtils.createFloatBuffer(INITIAL_QUADS * VERTICES_PER_QUAD * FLOATS_PER_VERTEX)
    private var vertexCount = 0

    private val runTypes = ArrayList<RenderType?>()
    private val runTextureIds = ArrayList<Int>()
    private val runStarts = ArrayList<Int>()
    private val runCounts = ArrayList<Int>()
    private var currentType: RenderType? = null
    private var currentTextureId = NO_TEXTURE

    private val cornerData = FloatArray(4 * FLOATS_PER_VERTEX)
    private var cornerIndex = 0

    val pendingBounds = UiBatchBounds()

    fun isAvailable(): Boolean = UiTexturedShader.get() != null

    fun useRenderType(type: RenderType) {
        if (currentType === type) {
            return
        }
        startRun(type, NO_TEXTURE)
    }

    fun corner(x: Float, y: Float, z: Float, red: Float, green: Float, blue: Float, alpha: Float, u: Float, v: Float) {
        putCorner(x, y, z, red, green, blue, alpha, u, v, 0f, 0f, NO_MASK_HALF_SIZE, NO_MASK_HALF_SIZE, 0f)
    }

    fun glyph(
        pose: Matrix4f,
        textureId: Int,
        x0: Float, y0: Float, x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float,
        u0: Float, v0: Float, u1: Float, v1: Float,
        color: Int,
        unitRange: Float, expand: Float, softness: Float,
    ) {
        if (currentType != null || currentTextureId != textureId) {
            startRun(null, textureId)
        }
        val red = ((color ushr 16) and 0xFF) / 255f
        val green = ((color ushr 8) and 0xFF) / 255f
        val blue = (color and 0xFF) / 255f
        val alpha = ((color ushr 24) and 0xFF) / 255f
        val xs = floatArrayOf(x0, x1, x2, x3)
        val ys = floatArrayOf(y0, y1, y2, y3)
        val us = floatArrayOf(u0, u0, u1, u1)
        val vs = floatArrayOf(v0, v1, v1, v0)
        for (corner in 0 until 4) {
            val pointX = xs[corner]
            val pointY = ys[corner]
            putCorner(
                pose.m00() * pointX + pose.m10() * pointY + pose.m30(),
                pose.m01() * pointX + pose.m11() * pointY + pose.m31(),
                pose.m02() * pointX + pose.m12() * pointY + pose.m32(),
                red, green, blue, alpha, us[corner], vs[corner],
                0f, 0f, NO_MASK_HALF_SIZE, NO_MASK_HALF_SIZE, 0f,
                GLYPH_MODE_MSDF, unitRange, expand, softness,
            )
        }
    }

    fun image(
        pose: Matrix4f,
        textureId: Int,
        x: Float, y: Float, width: Float, height: Float,
        u0: Float, v0: Float, u1: Float, v1: Float,
        color: Int,
        maskX: Float, maskY: Float, maskWidth: Float, maskHeight: Float, maskRadius: Float,
    ) {
        if (width <= 0f || height <= 0f) {
            return
        }
        if (currentType != null || currentTextureId != textureId) {
            startRun(null, textureId)
        }
        val red = ((color ushr 16) and 0xFF) / 255f
        val green = ((color ushr 8) and 0xFF) / 255f
        val blue = (color and 0xFF) / 255f
        val alpha = ((color ushr 24) and 0xFF) / 255f
        val maskHalfWidth = maskWidth / 2f
        val maskHalfHeight = maskHeight / 2f
        val maskCenterX = maskX + maskHalfWidth
        val maskCenterY = maskY + maskHalfHeight

        val cornersX = floatArrayOf(x, x, x + width, x + width)
        val cornersY = floatArrayOf(y, y + height, y + height, y)
        val cornersU = floatArrayOf(u0, u0, u1, u1)
        val cornersV = floatArrayOf(v0, v1, v1, v0)
        for (corner in 0 until 4) {
            val pointX = cornersX[corner]
            val pointY = cornersY[corner]
            putCorner(
                pose.m00() * pointX + pose.m10() * pointY + pose.m30(),
                pose.m01() * pointX + pose.m11() * pointY + pose.m31(),
                pose.m02() * pointX + pose.m12() * pointY + pose.m32(),
                red, green, blue, alpha,
                cornersU[corner], cornersV[corner],
                pointX - maskCenterX, pointY - maskCenterY, maskHalfWidth, maskHalfHeight, maskRadius,
            )
        }
    }

    private fun startRun(type: RenderType?, textureId: Int) {
        currentType = type
        currentTextureId = textureId
        runTypes.add(type)
        runTextureIds.add(textureId)
        runStarts.add(vertexCount)
        runCounts.add(0)
    }

    private fun putCorner(
        x: Float, y: Float, z: Float,
        red: Float, green: Float, blue: Float, alpha: Float,
        u: Float, v: Float,
        localX: Float, localY: Float, maskHalfWidth: Float, maskHalfHeight: Float, maskRadius: Float,
        glyphMode: Float = 0f, unitRange: Float = 0f, expand: Float = 0f, softness: Float = 0f,
    ) {
        val base = cornerIndex * FLOATS_PER_VERTEX
        cornerData[base] = x
        cornerData[base + 1] = y
        cornerData[base + 2] = z
        cornerData[base + 3] = red
        cornerData[base + 4] = green
        cornerData[base + 5] = blue
        cornerData[base + 6] = alpha
        cornerData[base + 7] = u
        cornerData[base + 8] = v
        cornerData[base + 9] = localX
        cornerData[base + 10] = localY
        cornerData[base + 11] = maskHalfWidth
        cornerData[base + 12] = maskHalfHeight
        cornerData[base + 13] = maskRadius
        cornerData[base + 14] = 0f
        cornerData[base + 15] = glyphMode
        cornerData[base + 16] = unitRange
        cornerData[base + 17] = expand
        cornerData[base + 18] = softness
        cornerIndex++
        if (cornerIndex == 4) {
            cornerIndex = 0
            emitQuad()
        }
    }

    private fun emitQuad() {
        var quadMinX = Float.MAX_VALUE
        var quadMinY = Float.MAX_VALUE
        var quadMaxX = -Float.MAX_VALUE
        var quadMaxY = -Float.MAX_VALUE
        for (corner in 0 until 4) {
            val x = cornerData[corner * FLOATS_PER_VERTEX]
            val y = cornerData[corner * FLOATS_PER_VERTEX + 1]
            if (x < quadMinX) quadMinX = x
            if (x > quadMaxX) quadMaxX = x
            if (y < quadMinY) quadMinY = y
            if (y > quadMaxY) quadMaxY = y
        }
        if (UiRectBatch.pendingBounds.overlaps(quadMinX, quadMinY, quadMaxX, quadMaxY)) {
            UiRectBatch.draw()
        }
        if (UiStrokeBatch.pendingBounds.overlaps(quadMinX, quadMinY, quadMaxX, quadMaxY)) {
            UiStrokeBatch.draw()
        }
        pendingBounds.add(quadMinX, quadMinY, quadMaxX, quadMaxY)

        ensureCapacity(VERTICES_PER_QUAD * FLOATS_PER_VERTEX)
        putVertex(0); putVertex(1); putVertex(2)
        putVertex(0); putVertex(2); putVertex(3)
        vertexCount += VERTICES_PER_QUAD
        if (runCounts.isNotEmpty()) {
            runCounts[runCounts.size - 1] = runCounts[runCounts.size - 1] + VERTICES_PER_QUAD
        }
    }

    private fun putVertex(corner: Int) {
        val base = corner * FLOATS_PER_VERTEX
        for (offset in 0 until FLOATS_PER_VERTEX) {
            floats.put(cornerData[base + offset])
        }
    }

    fun draw() {
        closeRun()
        com.dimalab.storymodengine.client.ui.UiFrameStats.batches++
        if (vertexCount == 0) {
            reset()
            return
        }
        val shader = UiTexturedShader.get()
        if (shader == null) {
            reset()
            return
        }
        ensureGlObjects()
        floats.flip()

        RenderSystem.enableBlend()
        RenderSystem.disableCull()

        BufferUploader.invalidate()
        GlStateManager._glBindVertexArray(vertexArray)
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vertexBuffer)
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, floats, GL15.GL_STREAM_DRAW)

        shader.MODEL_VIEW_MATRIX?.set(RenderSystem.getModelViewMatrix())
        shader.PROJECTION_MATRIX?.set(RenderSystem.getProjectionMatrix())

        for (run in runTypes.indices) {
            val count = runCounts[run]
            if (count == 0) {
                continue
            }
            val type = runTypes[run]
            val textureId = if (type != null) {
                type.setupRenderState()
                RenderSystem.getShaderTexture(0)
            } else {
                RenderSystem.disableDepthTest()
                runTextureIds[run]
            }
            shader.setSampler("Sampler0", textureId)
            shader.apply()
            RenderSystem.enableBlend()
            RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
            )
            GL11.glDrawArrays(GL11.GL_TRIANGLES, runStarts[run], count)
            com.dimalab.storymodengine.client.ui.UiFrameStats.drawCalls++
            shader.clear()
            type?.clearRenderState()
        }

        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, 0)
        VertexBuffer.unbind()

        RenderSystem.enableCull()
        RenderSystem.enableDepthTest()
        RenderSystem.defaultBlendFunc()
        reset()
    }

    private fun closeRun() {
        currentType = null
        currentTextureId = NO_TEXTURE
    }

    private fun reset() {
        floats.clear()
        vertexCount = 0
        cornerIndex = 0
        closeRun()
        runTypes.clear()
        runTextureIds.clear()
        runStarts.clear()
        runCounts.clear()
        pendingBounds.clear()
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
        attribute(UiTexturedShader.LOC_POSITION, 3)
        attribute(UiTexturedShader.LOC_COLOR, 4)
        attribute(UiTexturedShader.LOC_UV, 2)
        attribute(UiTexturedShader.LOC_LOCAL_POS, 2)
        attribute(UiTexturedShader.LOC_RECT_PARAMS, 4)
        attribute(UiTexturedShader.LOC_GLYPH_PARAMS, 4)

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
}
