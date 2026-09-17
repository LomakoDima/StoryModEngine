package com.dimalab.storymodengine.client.ui.render

import com.mojang.blaze3d.platform.GlStateManager
import com.mojang.blaze3d.systems.RenderSystem
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL12
import org.lwjgl.opengl.GL14
import org.lwjgl.opengl.GL30

class UiFramebuffer(val width: Int, val height: Int) {

    val framebufferId: Int = GL30.glGenFramebuffers()
    val textureId: Int = GL11.glGenTextures()
    private val depthBufferId: Int = GL30.glGenRenderbuffers()

    init {
        GlStateManager._bindTexture(textureId)
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR)
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR)
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE)
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE)
        GlStateManager._texImage2D(
            GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, width, height, 0,
            GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, null,
        )

        GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, depthBufferId)
        GL30.glRenderbufferStorage(GL30.GL_RENDERBUFFER, GL14.GL_DEPTH_COMPONENT24, width, height)
        GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, 0)

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebufferId)
        GL30.glFramebufferTexture2D(
            GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, textureId, 0,
        )
        GL30.glFramebufferRenderbuffer(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_RENDERBUFFER, depthBufferId)
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0)
        GlStateManager._bindTexture(0)
    }

    fun bind() {
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebufferId)
        RenderSystem.viewport(0, 0, width, height)
    }

    fun bindAndClear() {
        bind()
        GlStateManager._clearColor(0f, 0f, 0f, 0f)
        GlStateManager._clearDepth(1.0)
        GlStateManager._depthMask(true)
        GlStateManager._clear(GL11.GL_COLOR_BUFFER_BIT or GL11.GL_DEPTH_BUFFER_BIT, false)
    }

    fun delete() {
        GL30.glDeleteFramebuffers(framebufferId)
        GL30.glDeleteRenderbuffers(depthBufferId)
        GL11.glDeleteTextures(textureId)
    }
}

object UiFramebufferPool {

    private const val MAX_IDLE = 8

    private val idle = ArrayList<UiFramebuffer>()

    fun acquire(width: Int, height: Int): UiFramebuffer {
        for (index in idle.indices) {
            val candidate = idle[index]
            if (candidate.width == width && candidate.height == height) {
                idle.removeAt(index)
                return candidate
            }
        }
        return UiFramebuffer(width, height)
    }

    fun release(framebuffer: UiFramebuffer) {
        if (idle.size >= MAX_IDLE) {
            idle.removeAt(0).delete()
        }
        idle.add(framebuffer)
    }
}
