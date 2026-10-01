package com.dimalab.storymodengine.client.video

import com.dimalab.storymodengine.client.postfx.GlStateGuard
import com.dimalab.storymodengine.client.postfx.PostFxPass
import com.mojang.blaze3d.platform.GlStateManager
import com.mojang.blaze3d.platform.TextureUtil
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.client.renderer.texture.AbstractTexture
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.resources.ResourceManager
import org.joml.Matrix4f
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL12
import org.lwjgl.opengl.GL30

class VideoTexture(val location: ResourceLocation) : AbstractTexture() {

    var width = 0
        private set
    var height = 0
        private set
    var ready = false
        private set

    private var framebuffer = 0
    private val planes = IntArray(3)
    private val planeWidth = IntArray(3)
    private val planeHeight = IntArray(3)
    private var planeLayout: FrameLayout? = null
    private val guard = GlStateGuard()
    private val savedProjection = Matrix4f()
    private val viewport = IntArray(4)

    override fun load(manager: ResourceManager) {
    }

    fun upload(frame: VideoFrame, rotation: Int, displayWidth: Int, displayHeight: Int) {
        RenderSystem.assertOnRenderThread()
        val shader = VideoShaders.yuv() ?: return
        val swapped = rotation == 90 || rotation == 270
        val outWidth = (if (swapped) displayHeight else displayWidth).coerceAtLeast(2)
        val outHeight = (if (swapped) displayWidth else displayHeight).coerceAtLeast(2)
        ensureOutput(outWidth, outHeight)
        ensurePlanes(frame)
        uploadPlanes(frame)

        val drawBinding = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING)
        val readBinding = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING)
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport)
        savedProjection.set(RenderSystem.getProjectionMatrix())
        val sorting = RenderSystem.getVertexSorting()
        val depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST)
        val scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST)
        val cull = GL11.glIsEnabled(GL11.GL_CULL_FACE)
        if (scissor) GlStateManager._disableScissorTest()
        guard.save()
        val coefficients = when (frame.matrix) {
            ColorMatrix.BT601 -> floatArrayOf(0.299f, 0.114f)
            ColorMatrix.BT709 -> floatArrayOf(0.2126f, 0.0722f)
            ColorMatrix.BT2020 -> floatArrayOf(0.2627f, 0.0593f)
        }
        val textures = if (frame.layout == FrameLayout.NV12) intArrayOf(planes[0], planes[1], planes[1]) else intArrayOf(planes[0], planes[1], planes[2])
        PostFxPass.drawTextures(shader, framebuffer, width, height, textures) { instance ->
            instance.getUniform("SmeLayout")?.set(if (frame.layout == FrameLayout.NV12) 1f else 0f)
            instance.getUniform("SmeFullRange")?.set(if (frame.fullRange) 1f else 0f)
            instance.getUniform("SmeCoefficients")?.set(coefficients[0], coefficients[1])
            instance.getUniform("SmeRotation")?.set(rotation.toFloat())
        }
        guard.restore()
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawBinding)
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readBinding)
        RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3])
        RenderSystem.setProjectionMatrix(Matrix4f(savedProjection), sorting)
        if (depthTest) RenderSystem.enableDepthTest() else RenderSystem.disableDepthTest()
        if (cull) RenderSystem.enableCull() else RenderSystem.disableCull()
        if (scissor) GlStateManager._enableScissorTest()
        ready = true
    }

    private fun ensureOutput(w: Int, h: Int) {
        if (framebuffer != 0 && w == width && h == height) return
        val texture = getId()
        GlStateManager._bindTexture(texture)
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR)
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR)
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE)
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE)
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, null as java.nio.ByteBuffer?)
        if (framebuffer == 0) framebuffer = GlStateManager.glGenFramebuffers()
        val previous = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING)
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer)
        GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texture, 0)
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, previous)
        width = w
        height = h
    }

    private fun ensurePlanes(frame: VideoFrame) {
        val chromaWidth = (frame.width + 1) / 2
        val chromaHeight = (frame.height + 1) / 2
        val count = if (frame.layout == FrameLayout.NV12) 2 else 3
        if (planeLayout == frame.layout && planeWidth[0] == frame.width && planeHeight[0] == frame.height) return
        releasePlanes()
        for (index in 0 until count) {
            val w = if (index == 0) frame.width else chromaWidth
            val h = if (index == 0) frame.height else chromaHeight
            val texture = TextureUtil.generateTextureId()
            GlStateManager._bindTexture(texture)
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR)
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR)
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE)
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE)
            val rg = frame.layout == FrameLayout.NV12 && index == 1
            GL11.glTexImage2D(
                GL11.GL_TEXTURE_2D, 0, if (rg) GL30.GL_RG8 else GL30.GL_R8, w, h, 0,
                if (rg) GL30.GL_RG else GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, null as java.nio.ByteBuffer?,
            )
            planes[index] = texture
            planeWidth[index] = w
            planeHeight[index] = h
        }
        planeLayout = frame.layout
    }

    private fun uploadPlanes(frame: VideoFrame) {
        val alignment = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT)
        val rowLength = GL11.glGetInteger(GL12.GL_UNPACK_ROW_LENGTH)
        val skipRows = GL11.glGetInteger(GL12.GL_UNPACK_SKIP_ROWS)
        val skipPixels = GL11.glGetInteger(GL12.GL_UNPACK_SKIP_PIXELS)
        val unpackBuffer = GL11.glGetInteger(GL30.GL_PIXEL_UNPACK_BUFFER_BINDING)
        if (unpackBuffer != 0) GL30.glBindBuffer(GL30.GL_PIXEL_UNPACK_BUFFER, 0)
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 1)
        GlStateManager._pixelStore(GL12.GL_UNPACK_SKIP_ROWS, 0)
        GlStateManager._pixelStore(GL12.GL_UNPACK_SKIP_PIXELS, 0)
        val count = if (frame.layout == FrameLayout.NV12) 2 else 3
        for (index in 0 until count) {
            val rg = frame.layout == FrameLayout.NV12 && index == 1
            GlStateManager._bindTexture(planes[index])
            GlStateManager._pixelStore(GL12.GL_UNPACK_ROW_LENGTH, if (rg) frame.strides[index] / 2 else frame.strides[index])
            GL11.nglTexSubImage2D(
                GL11.GL_TEXTURE_2D, 0, 0, 0, planeWidth[index], planeHeight[index],
                if (rg) GL30.GL_RG else GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, frame.planes[index],
            )
        }
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, alignment)
        GlStateManager._pixelStore(GL12.GL_UNPACK_ROW_LENGTH, rowLength)
        GlStateManager._pixelStore(GL12.GL_UNPACK_SKIP_ROWS, skipRows)
        GlStateManager._pixelStore(GL12.GL_UNPACK_SKIP_PIXELS, skipPixels)
        if (unpackBuffer != 0) GL30.glBindBuffer(GL30.GL_PIXEL_UNPACK_BUFFER, unpackBuffer)
    }

    private fun releasePlanes() {
        for (index in planes.indices) {
            if (planes[index] != 0) TextureUtil.releaseTextureId(planes[index])
            planes[index] = 0
            planeWidth[index] = 0
            planeHeight[index] = 0
        }
        planeLayout = null
    }

    override fun close() {
        RenderSystem.assertOnRenderThread()
        releasePlanes()
        if (framebuffer != 0) GlStateManager._glDeleteFramebuffers(framebuffer)
        framebuffer = 0
        releaseId()
        width = 0
        height = 0
        ready = false
    }
}
