package com.dimalab.storymodengine.client.vfx.render

import com.dimalab.storymodengine.common.logging.EngineLog
import com.mojang.blaze3d.platform.GlStateManager
import com.mojang.blaze3d.platform.TextureUtil
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.client.Minecraft
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL12
import org.lwjgl.opengl.GL14
import org.lwjgl.opengl.GL30
import java.nio.ByteBuffer

object VfxSceneDepth {

    private var texture = 0
    private var width = 0
    private var height = 0
    private var captured = false
    private var warned = false

    var supported = true
        private set

    var allowed = true
    var restrictBuffers = false
    var debugMode = 0
    var preferAttachment = false

    var borrowed = false
        private set

    fun reset() {
        captured = false
    }

    fun available(): Boolean = allowed && supported

    fun texture(): Int = texture

    fun source(): Int {
        if (!available()) return 0
        val attached = if (preferAttachment) attachedDepthTexture() else 0
        if (attached != 0) {
            borrowed = true
            return attached
        }
        borrowed = false
        return if (capture()) texture else 0
    }

    fun viewportSize(): FloatArray {
        val view = IntArray(4)
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, view)
        return floatArrayOf(view[2].toFloat().coerceAtLeast(1f), view[3].toFloat().coerceAtLeast(1f))
    }

    private fun attachedDepthTexture(): Int {
        val framebuffer = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING)
        if (framebuffer == 0) return 0
        val type = GL30.glGetFramebufferAttachmentParameteri(
            GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE,
        )
        if (type != GL11.GL_TEXTURE) return 0
        val id = GL30.glGetFramebufferAttachmentParameteri(
            GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME,
        )
        return if (id > 0) id else 0
    }

    fun capture(): Boolean {
        if (!available()) return false
        if (captured) return true
        val target = Minecraft.getInstance().mainRenderTarget ?: return false
        val w = target.width
        val h = target.height
        if (w <= 0 || h <= 0) return false
        if (!ensure(w, h)) return false
        RenderSystem.assertOnRenderThread()
        GlStateManager._activeTexture(GL13_TEXTURE0)
        GlStateManager._bindTexture(texture)
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, w, h)
        val error = GL11.glGetError()
        if (error != GL11.GL_NO_ERROR) {
            if (!warned) {
                warned = true
                EngineLog.channel("Vfx").warn("Копия буфера глубины недоступна (GL {}), мягкие края выключены", error)
            }
            supported = false
            release()
            return false
        }
        captured = true
        return true
    }

    fun depthParams(): FloatArray {
        val projection = RenderSystem.getProjectionMatrix()
        return floatArrayOf(projection.m22(), projection.m32())
    }

    fun screenSize(): FloatArray = floatArrayOf(width.toFloat().coerceAtLeast(1f), height.toFloat().coerceAtLeast(1f))

    private fun ensure(w: Int, h: Int): Boolean {
        if (texture != 0 && width == w && height == h) return true
        release()
        texture = TextureUtil.generateTextureId()
        if (texture == 0) return false
        width = w
        height = h
        GlStateManager._bindTexture(texture)
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST)
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST)
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE)
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE)
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_MODE, GL11.GL_NONE)
        GL11.glTexImage2D(
            GL11.GL_TEXTURE_2D, 0, GL11.GL_DEPTH_COMPONENT, w, h, 0,
            GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, null as ByteBuffer?,
        )
        return true
    }

    private fun release() {
        if (texture != 0) {
            TextureUtil.releaseTextureId(texture)
            texture = 0
        }
        width = 0
        height = 0
        captured = false
    }

    private const val GL13_TEXTURE0 = 33984
}
