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

/**
 * Accumulates every box the UI tree wants drawn this pass and submits them as one
 * `glDrawArrays` through [UiRectShader], instead of one `GuiGraphics.fill` per box.
 *
 * Owning a real VAO/VBO here rather than going through `BufferBuilder` is what makes the per-rect
 * shader parameters possible at all: `BufferBuilder`'s fluent API only knows vanilla's fixed element
 * usages, so there is no way to hand it a corner radius or a gradient direction per vertex. The same
 * raw-GL approach is already proven in this codebase by the model layer's own instanced buffers.
 *
 * Node transforms (rotate/scale/translate) are folded into the corner positions on the CPU, so a
 * rotated node still batches together with everything around it — the GPU never needs to know which
 * rect came from which subtree.
 */
object UiRectBatch {

    private const val FLOATS_PER_VERTEX = 23
    private const val VERTICES_PER_RECT = 6
    private const val FLOATS_PER_RECT = FLOATS_PER_VERTEX * VERTICES_PER_RECT
    private const val STRIDE_BYTES = FLOATS_PER_VERTEX * Float.SIZE_BYTES
    private const val INITIAL_RECTS = 256

    /** Two triangles as corner signs: top-left, bottom-left, bottom-right, top-left, bottom-right, top-right. */
    private val CORNER_X = floatArrayOf(-1f, -1f, 1f, -1f, 1f, 1f)
    private val CORNER_Y = floatArrayOf(-1f, 1f, 1f, -1f, 1f, -1f)

    private var vertexArray = 0
    private var vertexBuffer = 0

    private var floats: FloatBuffer = BufferUtils.createFloatBuffer(INITIAL_RECTS * FLOATS_PER_RECT)
    private var rectCount = 0

    val pendingBounds = UiBatchBounds()

    /** False until the shader has compiled and linked; callers fall back to `GuiGraphics` while it is. */
    fun isAvailable(): Boolean = UiRectShader.get() != null

    /**
     * @param pose the caller's current `GuiGraphics` pose — applied here on the CPU, so this rect can
     *   still share a draw call with differently-transformed ones.
     * @param fillColor ARGB; also the gradient's start colour when [gradientDirX]/[gradientDirY] is non-zero.
     * @param gradientDirX unit-vector gradient direction, or `0,0` for a flat fill.
     */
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
        ensureCapacity(FLOATS_PER_RECT)

        val halfWidth = width / 2f
        val halfHeight = height / 2f
        val centerX = x + halfWidth
        val centerY = y + halfHeight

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
            val localX = CORNER_X[corner] * halfWidth
            val localY = CORNER_Y[corner] * halfHeight
            val pointX = centerX + localX
            val pointY = centerY + localY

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
            floats.put(halfWidth); floats.put(halfHeight); floats.put(cornerRadius); floats.put(borderWidth)
            floats.put(gradientDirX); floats.put(gradientDirY)
        }
        rectCount++

        // This box lands on top of glyphs the text batch is still holding, so those have to reach the
        // screen first — see UiBatchBounds for why this is checked rather than flushed unconditionally.
        if (UiTexturedBatch.pendingBounds.overlaps(quadMinX, quadMinY, quadMaxX, quadMaxY)) {
            UiTexturedBatch.draw()
        }
        pendingBounds.add(quadMinX, quadMinY, quadMaxX, quadMaxY)
    }

    /**
     * Draws everything appended since the last call and empties the batch.
     *
     * Callers must keep painter's order themselves: flush this batch before drawing anything through
     * `GuiGraphics` (text, items, entities) and flush `GuiGraphics` before calling this, since the two
     * pipelines buffer independently — see `SmeUiRenderer.flushRects`.
     */
    fun draw() {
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
        // Submission order is already painter's order here (the tree is walked back-to-front and the
        // batch is flushed around every GuiGraphics draw), so depth testing could only reject
        // correctly-ordered pixels against whatever depth the surrounding screen happens to have left.
        RenderSystem.disableDepthTest()
        // A node scaled negatively on one axis flips its quad's winding; nothing here is a closed
        // solid, so culling has nothing useful to do either way.
        RenderSystem.disableCull()

        shader.MODEL_VIEW_MATRIX?.set(RenderSystem.getModelViewMatrix())
        shader.PROJECTION_MATRIX?.set(RenderSystem.getProjectionMatrix())
        shader.apply()
        // Vanilla's default blend overwrites destination alpha, which is fine on an opaque screen but
        // wrong inside a layer that starts fully transparent and must accumulate its own coverage. Set
        // after apply(), which replays the JSON's vanilla blend node — see UiBlurShader for why that node
        // must stay vanilla's.
        RenderSystem.blendFuncSeparate(
            GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
            GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
        )

        // BufferUploader remembers which VertexBuffer it bound last and skips re-binding that
        // buffer's VAO when the next draw uses the same one. Binding our own VAO behind its back and
        // leaving none bound therefore makes vanilla's *next* draw run with no vertex array active at
        // all — GL rejects it with "Array object is not active" and it silently renders nothing.
        // That is precisely what swallowed this UI's button labels. invalidate() is vanilla's own way
        // of saying that cached binding no longer holds.
        BufferUploader.invalidate()
        GlStateManager._glBindVertexArray(vertexArray)
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vertexBuffer)
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, floats, GL15.GL_STREAM_DRAW)
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, count * VERTICES_PER_RECT)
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
