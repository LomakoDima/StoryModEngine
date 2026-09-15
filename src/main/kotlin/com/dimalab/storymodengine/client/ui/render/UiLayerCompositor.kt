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
 * Draws an off-screen texture back into whatever the UI is currently rendering into, masked to a
 * node's rounded rect and faded by its opacity: finished layers, and blurred backdrops.
 *
 * One quad per call, so this submits immediately rather than batching — anything that reaches here
 * has already cost a render-target switch, and there are few of them per frame.
 */
object UiLayerCompositor {

    private const val FLOATS_PER_VERTEX = 15
    private const val VERTICES = 6
    private const val STRIDE_BYTES = FLOATS_PER_VERTEX * Float.SIZE_BYTES

    private val CORNER_X = floatArrayOf(-1f, -1f, 1f, -1f, 1f, 1f)
    private val CORNER_Y = floatArrayOf(-1f, 1f, 1f, -1f, 1f, -1f)
    // A framebuffer's rows run bottom-up while the UI's Y axis runs top-down, so V is flipped here
    // rather than by rendering the layer upside down.
    private val CORNER_U = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f)
    private val CORNER_V = floatArrayOf(1f, 0f, 0f, 1f, 0f, 1f)

    private var vertexArray = 0
    private var vertexBuffer = 0
    private val floats: FloatBuffer = BufferUtils.createFloatBuffer(VERTICES * FLOATS_PER_VERTEX)

    /**
     * The pixel rectangle of the current render target that a captured texture was copied from, top-left
     * origin. Lets each corner's texture coordinate be derived from where that corner actually lands,
     * which keeps a backdrop registered with what is behind it even under a rotate or scale.
     */
    class CaptureRegion(val leftPx: Int, val topPx: Int, val widthPx: Int, val heightPx: Int, val guiScale: Float)

    fun isAvailable(): Boolean = UiLayerShader.get() != null

    /** Composites a whole layer texture over the node's rect. */
    fun draw(pose: Matrix4f, x: Float, y: Float, width: Float, height: Float, textureId: Int, opacity: Float, cornerRadius: Float) {
        submit(pose, x, y, width, height, textureId, opacity, cornerRadius, capture = null, opaqueSource = false)
    }

    /**
     * Composites a texture captured from [capture] — typically a blurred copy of what was behind the
     * node — back over exactly the pixels it came from.
     */
    fun drawCaptured(
        pose: Matrix4f, x: Float, y: Float, width: Float, height: Float,
        textureId: Int, opacity: Float, cornerRadius: Float,
        capture: CaptureRegion, opaqueSource: Boolean,
    ) {
        submit(pose, x, y, width, height, textureId, opacity, cornerRadius, capture, opaqueSource)
    }

    private fun submit(
        pose: Matrix4f, x: Float, y: Float, width: Float, height: Float,
        textureId: Int, opacity: Float, cornerRadius: Float,
        capture: CaptureRegion?, opaqueSource: Boolean,
    ) {
        val shader = UiLayerShader.get() ?: return
        if (width <= 0f || height <= 0f) {
            return
        }
        ensureGlObjects()

        val halfWidth = width / 2f
        val halfHeight = height / 2f
        val centerX = x + halfWidth
        val centerY = y + halfHeight
        val alpha = opacity.coerceIn(0f, 1f)

        val m00 = pose.m00(); val m10 = pose.m10(); val m30 = pose.m30()
        val m01 = pose.m01(); val m11 = pose.m11(); val m31 = pose.m31()
        val m02 = pose.m02(); val m12 = pose.m12(); val m32 = pose.m32()

        floats.clear()
        for (corner in 0 until VERTICES) {
            val localX = CORNER_X[corner] * halfWidth
            val localY = CORNER_Y[corner] * halfHeight
            val pointX = centerX + localX
            val pointY = centerY + localY
            val screenX = m00 * pointX + m10 * pointY + m30
            val screenY = m01 * pointX + m11 * pointY + m31

            floats.put(screenX)
            floats.put(screenY)
            floats.put(m02 * pointX + m12 * pointY + m32)
            floats.put(1f); floats.put(1f); floats.put(1f); floats.put(alpha)
            if (capture == null) {
                floats.put(CORNER_U[corner])
                floats.put(CORNER_V[corner])
            } else {
                floats.put((screenX * capture.guiScale - capture.leftPx) / capture.widthPx)
                floats.put((capture.topPx + capture.heightPx - screenY * capture.guiScale) / capture.heightPx)
            }
            floats.put(localX); floats.put(localY)
            floats.put(halfWidth); floats.put(halfHeight); floats.put(cornerRadius); floats.put(0f)
        }
        floats.flip()

        RenderSystem.enableBlend()
        RenderSystem.disableDepthTest()
        RenderSystem.disableCull()

        BufferUploader.invalidate()
        GlStateManager._glBindVertexArray(vertexArray)
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vertexBuffer)
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, floats, GL15.GL_STREAM_DRAW)

        shader.setSampler("Sampler0", textureId)
        shader.safeGetUniform("OpaqueSource").set(if (opaqueSource) 1f else 0f)
        shader.MODEL_VIEW_MATRIX?.set(RenderSystem.getModelViewMatrix())
        shader.PROJECTION_MATRIX?.set(RenderSystem.getProjectionMatrix())
        shader.apply()
        // Premultiplied "over": a layer and a blurred backdrop are both premultiplied by now. Set after
        // apply(), which replays the JSON's vanilla blend node — see UiBlurShader for why that node must
        // stay vanilla's.
        RenderSystem.blendFuncSeparate(
            GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
            GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
        )
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, VERTICES)
        shader.clear()

        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, 0)
        VertexBuffer.unbind()

        RenderSystem.enableCull()
        RenderSystem.enableDepthTest()
        RenderSystem.defaultBlendFunc()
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
        attribute(UiLayerShader.LOC_POSITION, 3)
        attribute(UiLayerShader.LOC_COLOR, 4)
        attribute(UiLayerShader.LOC_UV, 2)
        attribute(UiLayerShader.LOC_LOCAL_POS, 2)
        attribute(UiLayerShader.LOC_RECT_PARAMS, 4)

        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, 0)
        VertexBuffer.unbind()
    }
}
