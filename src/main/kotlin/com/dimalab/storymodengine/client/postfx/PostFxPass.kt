package com.dimalab.storymodengine.client.postfx

import com.mojang.blaze3d.platform.GlStateManager
import com.mojang.blaze3d.pipeline.RenderTarget
import com.mojang.blaze3d.pipeline.TextureTarget
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.Tesselator
import com.mojang.blaze3d.vertex.VertexFormat
import com.mojang.blaze3d.vertex.VertexSorting
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.ShaderInstance
import org.joml.Matrix4f
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL30

object PostFxPass {

    private val ORTHO: Matrix4f = Matrix4f().setOrtho(0f, 1f, 0f, 1f, -1f, 1f)

    private class Bucket(val first: TextureTarget, val second: TextureTarget)

    private val buckets = LinkedHashMap<Long, Bucket>()
    private var current: Bucket? = null

    fun capture(main: RenderTarget): RenderTarget? {
        val bucket = ensure(main.width, main.height) ?: return null
        current = bucket
        blit(main, bucket.first)
        return bucket.first
    }

    fun scratch(): RenderTarget? = current?.second

    fun draw(
        shader: ShaderInstance,
        target: RenderTarget,
        source: Int,
        aux: Int = 0,
        setup: (ShaderInstance) -> Unit,
    ) {
        target.bindWrite(false)
        RenderSystem.viewport(0, 0, target.width, target.height)
        RenderSystem.colorMask(true, true, true, true)
        RenderSystem.disableBlend()
        RenderSystem.disableDepthTest()
        RenderSystem.depthMask(false)
        RenderSystem.setShaderTexture(0, source)
        if (aux != 0) RenderSystem.setShaderTexture(1, aux)
        RenderSystem.setShader { shader }
        setup(shader)
        quad()
        RenderSystem.depthMask(true)
    }

    fun drawRaw(
        shader: ShaderInstance,
        framebuffer: Int,
        width: Int,
        height: Int,
        source: Int,
        setup: (ShaderInstance) -> Unit,
    ) {
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer)
        RenderSystem.viewport(0, 0, width, height)
        RenderSystem.colorMask(true, true, true, true)
        RenderSystem.disableBlend()
        RenderSystem.disableDepthTest()
        RenderSystem.depthMask(false)
        RenderSystem.setShaderTexture(0, source)
        RenderSystem.setShader { shader }
        setup(shader)
        quad()
        RenderSystem.depthMask(true)
    }

    fun drawTextures(
        shader: ShaderInstance,
        framebuffer: Int,
        width: Int,
        height: Int,
        textures: IntArray,
        setup: (ShaderInstance) -> Unit,
    ) {
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer)
        RenderSystem.viewport(0, 0, width, height)
        RenderSystem.colorMask(true, true, true, true)
        RenderSystem.disableBlend()
        RenderSystem.disableDepthTest()
        RenderSystem.depthMask(false)
        for ((slot, texture) in textures.withIndex()) RenderSystem.setShaderTexture(slot, texture)
        RenderSystem.setShader { shader }
        setup(shader)
        quad()
        RenderSystem.depthMask(true)
    }

    fun sizeOf(target: RenderTarget): FloatArray =
        floatArrayOf(target.width.toFloat().coerceAtLeast(1f), target.height.toFloat().coerceAtLeast(1f))

    fun samplePixels(target: RenderTarget): String {
        val buffer = java.nio.ByteBuffer.allocateDirect(4).order(java.nio.ByteOrder.nativeOrder())
        val previous = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING)
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, target.frameBufferId)
        val points = listOf(
            target.width / 2 to target.height / 2,
            target.width / 4 to target.height / 2,
            target.width / 2 to target.height / 4,
        )
        val parts = points.map { (x, y) ->
            buffer.clear()
            GL11.glReadPixels(x, y, 1, 1, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer)
            "%d,%d,%d".format(
                buffer.get(0).toInt() and 0xFF,
                buffer.get(1).toInt() and 0xFF,
                buffer.get(2).toInt() and 0xFF,
            )
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, previous)
        return parts.joinToString(" | ")
    }

    fun release() {
        for (bucket in buckets.values) {
            bucket.first.destroyBuffers()
            bucket.second.destroyBuffers()
        }
        buckets.clear()
        current = null
    }

    private fun ensure(w: Int, h: Int): Bucket? {
        val safeW = w.coerceAtLeast(16)
        val safeH = h.coerceAtLeast(16)
        val key = (safeW.toLong() shl 32) or safeH.toLong()
        buckets[key]?.let { return it }
        val created = Bucket(
            TextureTarget(safeW, safeH, false, Minecraft.ON_OSX),
            TextureTarget(safeW, safeH, false, Minecraft.ON_OSX),
        )
        for (target in listOf(created.first, created.second)) {
            target.setClearColor(0f, 0f, 0f, 1f)
            target.setFilterMode(GL11.GL_LINEAR)
        }
        buckets[key] = created
        while (buckets.size > MAX_BUCKETS) {
            val oldest = buckets.keys.first()
            buckets.remove(oldest)?.let {
                if (it === current) current = null
                it.first.destroyBuffers()
                it.second.destroyBuffers()
            }
        }
        return created
    }

    private const val MAX_BUCKETS = 3

    private fun blit(from: RenderTarget, to: RenderTarget) {
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, from.frameBufferId)
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, to.frameBufferId)
        GlStateManager._glBlitFrameBuffer(
            0, 0, from.width, from.height,
            0, 0, to.width, to.height,
            GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST,
        )
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, from.frameBufferId)
    }

    private fun quad() {
        RenderSystem.setProjectionMatrix(ORTHO, VertexSorting.ORTHOGRAPHIC_Z)
        val modelView = RenderSystem.getModelViewStack()
        modelView.pushPose()
        modelView.setIdentity()
        RenderSystem.applyModelViewMatrix()
        val tesselator = Tesselator.getInstance()
        val builder = tesselator.builder
        RenderSystem.disableCull()
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX)
        builder.vertex(0.0, 0.0, 0.0).uv(0f, 0f).endVertex()
        builder.vertex(1.0, 0.0, 0.0).uv(1f, 0f).endVertex()
        builder.vertex(1.0, 1.0, 0.0).uv(1f, 1f).endVertex()
        builder.vertex(0.0, 1.0, 0.0).uv(0f, 1f).endVertex()
        tesselator.end()
        RenderSystem.enableCull()
        modelView.popPose()
        RenderSystem.applyModelViewMatrix()
    }
}
