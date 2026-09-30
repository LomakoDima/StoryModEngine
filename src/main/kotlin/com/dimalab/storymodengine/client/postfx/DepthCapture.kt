package com.dimalab.storymodengine.client.postfx

import com.dimalab.storymodengine.common.logging.EngineLog
import com.mojang.blaze3d.platform.GlStateManager
import com.mojang.blaze3d.platform.TextureUtil
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.client.Minecraft
import org.joml.Matrix4f
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL30

enum class FocusDebug { NORMAL, NO_CAPTURE, NO_DRAW }

object DepthCapture {

    private const val DEMAND_NANOS = 2_000_000_000L

    private var framebuffer = 0
    private var texture = 0
    private var width = 0
    private var height = 0
    private var demandUntil = 0L
    private var frame = 0L
    private var capturedFrame = -1L
    private var probed = false
    private var failed = false
    private val inverse = Matrix4f()
    private val savedProjection = Matrix4f()
    private val viewport = IntArray(4)
    private val guard = GlStateGuard()

    var lastProbe = "глубина ещё не снималась"
        private set

    fun demand() {
        demandUntil = System.nanoTime() + DEMAND_NANOS
    }

    fun beginFrame() {
        frame++
    }

    fun texture(targetWidth: Int, targetHeight: Int): Int? {
        if (capturedFrame != frame || texture == 0) return null
        if (targetWidth != width || targetHeight != height) return null
        return texture
    }

    private var worldProbe = false

    fun probeNextWorld() {
        worldProbe = true
    }

    fun capture(projection: Matrix4f) {
        if (worldProbe) {
            worldProbe = false
            val target = Minecraft.getInstance().mainRenderTarget
            EngineLog.channel("PostFx").info(
                "Замер фокуса, мир следующего кадра до копии глубины: {} ; привязан кадровый буфер {} (главный {}), отсечение {}, смешивание {}, тест глубины {}, запись глубины {}",
                PostFxPass.samplePixels(target), GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING), target.frameBufferId,
                GL11.glIsEnabled(GL11.GL_CULL_FACE), GL11.glIsEnabled(GL11.GL_BLEND), GL11.glIsEnabled(GL11.GL_DEPTH_TEST),
                GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK),
            )
        }
        if (failed || System.nanoTime() > demandUntil) return
        if (PostFxStack.focusMode == FocusDebug.NO_CAPTURE) return
        val main = Minecraft.getInstance().mainRenderTarget
        val shader = PostFxShaders.get("depth") ?: return
        if (!ensure(main.width, main.height)) return
        inverse.set(projection).invert()

        val drawBinding = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING)
        val readBinding = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING)
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport)
        savedProjection.set(RenderSystem.getProjectionMatrix())
        val sorting = RenderSystem.getVertexSorting()
        guard.save()
        val depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST)
        val scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST)
        if (scissor) GlStateManager._disableScissorTest()

        PostFxPass.drawRaw(shader, framebuffer, width, height, main.depthTextureId) { instance ->
            instance.getUniform("SmeInvProj")?.set(inverse)
        }

        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawBinding)
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readBinding)
        RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3])
        RenderSystem.setProjectionMatrix(Matrix4f(savedProjection), sorting)
        if (depthTest) RenderSystem.enableDepthTest() else RenderSystem.disableDepthTest()
        if (scissor) GlStateManager._enableScissorTest()
        guard.restore()
        capturedFrame = frame

        if (!probed) {
            probed = true
            lastProbe = probe()
            EngineLog.channel("PostFx").info(
                "Глубина для фокуса: {}x{}, пакет шейдеров: {}, расстояния в блоках: {}",
                width, height, if (PostFxCapabilities.shaderPack()) "да" else "нет", lastProbe,
            )
        }
    }

    fun release() {
        if (framebuffer != 0) GlStateManager._glDeleteFramebuffers(framebuffer)
        if (texture != 0) TextureUtil.releaseTextureId(texture)
        framebuffer = 0
        texture = 0
        width = 0
        height = 0
        capturedFrame = -1L
    }

    private fun ensure(w: Int, h: Int): Boolean {
        if (framebuffer != 0 && w == width && h == height) return true
        release()
        texture = TextureUtil.generateTextureId()
        GlStateManager._bindTexture(texture)
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST)
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST)
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL30.GL_CLAMP_TO_EDGE)
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL30.GL_CLAMP_TO_EDGE)
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_R32F, w, h, 0, GL11.GL_RED, GL11.GL_FLOAT, null as java.nio.FloatBuffer?)
        GlStateManager._bindTexture(0)
        framebuffer = GlStateManager.glGenFramebuffers()
        val previous = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING)
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer)
        GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texture, 0)
        val status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER)
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, previous)
        if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
            EngineLog.channel("PostFx").error("Буфер глубины для фокуса не собрался (статус {}), фокус отключён", status)
            release()
            failed = true
            return false
        }
        width = w
        height = h
        return true
    }

    fun sampleNow(): String = if (framebuffer == 0) "нет буфера" else probe()

    private fun probe(): String {
        val buffer = java.nio.ByteBuffer.allocateDirect(4).order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer()
        val previous = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING)
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, framebuffer)
        val points = listOf(width / 2 to height / 2, width / 2 to height / 5, width / 5 to height / 2)
        val parts = points.map { (x, y) ->
            buffer.clear()
            GL11.glReadPixels(x, y, 1, 1, GL11.GL_RED, GL11.GL_FLOAT, buffer)
            String.format(java.util.Locale.ROOT, "%.2f", buffer.get(0))
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, previous)
        return parts.joinToString(" | ")
    }
}
