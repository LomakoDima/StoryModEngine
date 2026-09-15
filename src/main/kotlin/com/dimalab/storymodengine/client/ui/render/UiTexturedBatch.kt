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

/**
 * Batches textured, vertex-tinted quads — the UI's glyphs and its images — and submits them through
 * [UiTexturedShader].
 *
 * Everything is kept in one buffer in submission order, split into *runs* by texture source: a run ends
 * as soon as a quad arrives for a different one. A glyph's source is a [RenderType], because that is the
 * only public handle on which atlas page it came from; an image's is a plain texture id. Either way the
 * ordering survives, and a string that fits one atlas page, or several images sharing a texture, stay a
 * single draw call.
 */
object UiTexturedBatch {

    private const val FLOATS_PER_VERTEX = 15
    private const val VERTICES_PER_QUAD = 6
    private const val STRIDE_BYTES = FLOATS_PER_VERTEX * Float.SIZE_BYTES
    private const val INITIAL_QUADS = 512
    private const val NO_TEXTURE = -1

    /** Mask box for quads that carry no mask: so large that every fragment lands deep inside it. */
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

    /** The four corners of the quad being assembled, held until it is complete and can be triangulated. */
    private val cornerData = FloatArray(4 * FLOATS_PER_VERTEX)
    private var cornerIndex = 0

    val pendingBounds = UiBatchBounds()

    fun isAvailable(): Boolean = UiTexturedShader.get() != null

    /** Starts (or continues) a glyph run for [type]; every following glyph belongs to it until this changes. */
    fun useRenderType(type: RenderType) {
        if (currentType === type) {
            return
        }
        startRun(type, NO_TEXTURE)
    }

    /**
     * Adds one glyph corner. Positions must already be in screen space — vanilla's glyph renderer applies
     * the pose matrix itself before handing vertices over, which is exactly what this relies on.
     */
    fun corner(x: Float, y: Float, z: Float, red: Float, green: Float, blue: Float, alpha: Float, u: Float, v: Float) {
        putCorner(x, y, z, red, green, blue, alpha, u, v, 0f, 0f, NO_MASK_HALF_SIZE, NO_MASK_HALF_SIZE, 0f)
    }

    /**
     * Adds one image. `x/y/width/height` is where the texture is stretched to and the UVs pick the part of
     * it that shows; the mask rect is where rounded corners cut it. Keeping those separate is what lets an
     * image letterboxed inside its box still be clipped by the *box's* corners rather than its own.
     */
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

        // Same corner order vanilla's glyphs arrive in — top-left, bottom-left, bottom-right, top-right —
        // so both paths share one triangulation in emitQuad.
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
                // Letting the RenderType set its own state is what resolves a glyph's atlas page to a bound
                // texture, which is then read back and handed to our shader instead of the vanilla one.
                type.setupRenderState()
                RenderSystem.getShaderTexture(0)
            } else {
                RenderSystem.disableDepthTest()
                runTextureIds[run]
            }
            shader.setSampler("Sampler0", textureId)
            shader.apply()
            // After apply(), which replays the JSON's vanilla blend node — see UiBlurShader for why that node
            // must stay vanilla's. Alpha composites rather than overwrites, so anything drawn into a layer
            // leaves that layer with the coverage it needs to be composited afterwards.
            RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
            )
            GL11.glDrawArrays(GL11.GL_TRIANGLES, runStarts[run], count)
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
