package com.dimalab.storymodengine.client.ui.render

import com.mojang.blaze3d.platform.GlStateManager
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.BufferUploader
import com.mojang.blaze3d.vertex.VertexBuffer
import net.minecraft.client.renderer.ShaderInstance
import org.lwjgl.BufferUtils
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL15
import org.lwjgl.opengl.GL20
import org.lwjgl.opengl.GL30

/**
 * Gaussian-blurs a region of any framebuffer into a pooled [UiFramebuffer].
 *
 * Large blurs are downsampled before filtering rather than widened: halving the resolution halves the
 * sigma in texels, so the kernel stays a bounded number of taps however strong the requested blur is,
 * and the lost detail is exactly what a blur would have removed anyway.
 */
object UiBlur {

    /** Largest sigma, in texels of the working texture, before another halving is taken. */
    private const val MAX_SIGMA_TEXELS = 5f
    private const val MAX_DOWNSAMPLE = 16

    private const val FLOATS_PER_VERTEX = 5
    private const val STRIDE_BYTES = FLOATS_PER_VERTEX * Float.SIZE_BYTES

    /** Full-target quad already in clip space, so the pass needs no projection at all. */
    private val QUAD = floatArrayOf(
        -1f, -1f, 0f, 0f, 0f,
        1f, -1f, 0f, 1f, 0f,
        1f, 1f, 0f, 1f, 1f,
        -1f, -1f, 0f, 0f, 0f,
        1f, 1f, 0f, 1f, 1f,
        -1f, 1f, 0f, 0f, 1f,
    )

    private var vertexArray = 0
    private var vertexBuffer = 0

    fun isAvailable(): Boolean = UiBlurShader.get() != null

    /**
     * Blurs `(x, y, width, height)` of [readFramebufferId] — in that framebuffer's own pixel
     * coordinates, rows counted bottom-up as GL does — and returns the result. The caller owns the
     * returned framebuffer and must hand it back to [UiFramebufferPool] once it has been drawn, and must
     * re-bind whatever target it was rendering into: this leaves a pooled buffer bound.
     */
    fun blur(readFramebufferId: Int, x: Int, y: Int, width: Int, height: Int, sigmaPixels: Float): UiFramebuffer {
        val shader = checkNotNull(UiBlurShader.get()) { "UiBlur.blur called while the blur shader is unavailable" }

        var factor = 1
        while (sigmaPixels / factor > MAX_SIGMA_TEXELS && factor < MAX_DOWNSAMPLE) {
            factor *= 2
        }
        val workWidth = ((width + factor - 1) / factor).coerceAtLeast(1)
        val workHeight = ((height + factor - 1) / factor).coerceAtLeast(1)

        val result = UiFramebufferPool.acquire(workWidth, workHeight)
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFramebufferId)
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, result.framebufferId)
        GL30.glBlitFramebuffer(
            x, y, x + width, y + height,
            0, 0, workWidth, workHeight,
            GL11.GL_COLOR_BUFFER_BIT,
            if (factor > 1) GL11.GL_LINEAR else GL11.GL_NEAREST,
        )

        val scratch = UiFramebufferPool.acquire(workWidth, workHeight)
        val sigma = sigmaPixels / factor
        ensureGlObjects()
        RenderSystem.disableBlend()
        RenderSystem.disableDepthTest()
        RenderSystem.disableCull()
        pass(shader, result.textureId, scratch, 1f / workWidth, 0f, sigma)
        pass(shader, scratch.textureId, result, 0f, 1f / workHeight, sigma)
        UiFramebufferPool.release(scratch)
        RenderSystem.enableBlend()
        RenderSystem.enableDepthTest()
        RenderSystem.enableCull()
        return result
    }

    private fun pass(shader: ShaderInstance, sourceTexture: Int, target: UiFramebuffer, stepX: Float, stepY: Float, sigma: Float) {
        target.bind()
        shader.setSampler("Sampler0", sourceTexture)
        shader.safeGetUniform("TexelStep").set(stepX, stepY)
        shader.safeGetUniform("Sigma").set(sigma)
        shader.apply()
        // A pass overwrites its target. Set after apply(), which replays the JSON's vanilla blend node —
        // see UiBlurShader for why that node must stay vanilla's.
        RenderSystem.disableBlend()
        BufferUploader.invalidate()
        GlStateManager._glBindVertexArray(vertexArray)
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, QUAD.size / FLOATS_PER_VERTEX)
        VertexBuffer.unbind()
        shader.clear()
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
        val data = BufferUtils.createFloatBuffer(QUAD.size).put(QUAD)
        data.flip()
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, data, GL15.GL_STATIC_DRAW)

        GL20.glEnableVertexAttribArray(UiBlurShader.LOC_POSITION)
        GL20.glVertexAttribPointer(UiBlurShader.LOC_POSITION, 3, GL11.GL_FLOAT, false, STRIDE_BYTES, 0L)
        GL20.glEnableVertexAttribArray(UiBlurShader.LOC_UV)
        GL20.glVertexAttribPointer(UiBlurShader.LOC_UV, 2, GL11.GL_FLOAT, false, STRIDE_BYTES, 3L * Float.SIZE_BYTES)

        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, 0)
        VertexBuffer.unbind()
    }
}
