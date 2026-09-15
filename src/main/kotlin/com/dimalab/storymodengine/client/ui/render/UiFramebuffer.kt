package com.dimalab.storymodengine.client.ui.render

import com.mojang.blaze3d.platform.GlStateManager
import com.mojang.blaze3d.systems.RenderSystem
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL12
import org.lwjgl.opengl.GL14
import org.lwjgl.opengl.GL30

/**
 * One off-screen target a UI subtree can be rendered into before being composited back.
 *
 * Deliberately not vanilla's `RenderTarget`, whose stencil handling and blit-to-screen path are built around full-window
 * post-processing that a small UI layer does not want. It does carry a depth buffer, though: block items and entities
 * are real 3D models, and without depth a scrolled list would draw their faces and limbs in submission order.
 */
class UiFramebuffer(val width: Int, val height: Int) {

    val framebufferId: Int = GL30.glGenFramebuffers()
    val textureId: Int = GL11.glGenTextures()
    private val depthBufferId: Int = GL30.glGenRenderbuffers()

    init {
        GlStateManager._bindTexture(textureId)
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR)
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR)
        // Clamping matters: a layer's own edge pixels must not be sampled from the opposite side when
        // the composite quad lands on a fractional pixel boundary.
        // CLAMP_TO_EDGE, not the legacy GL_CLAMP: the latter was removed from the core profile
        // Minecraft runs on, so it would be rejected and leave the default REPEAT in place — which
        // bleeds the opposite edge into a layer whenever its composite lands on a fractional pixel.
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

    /** Binds this as the draw target, leaving whatever it already holds intact. */
    fun bind() {
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebufferId)
        RenderSystem.viewport(0, 0, width, height)
    }

    /** Binds this as the draw target and clears it to fully transparent, with an empty depth buffer. */
    fun bindAndClear() {
        bind()
        GlStateManager._clearColor(0f, 0f, 0f, 0f)
        GlStateManager._clearDepth(1.0)
        // A disabled depth mask would silently skip the depth clear.
        GlStateManager._depthMask(true)
        GlStateManager._clear(GL11.GL_COLOR_BUFFER_BIT or GL11.GL_DEPTH_BUFFER_BIT, false)
    }

    fun delete() {
        GL30.glDeleteFramebuffers(framebufferId)
        GL30.glDeleteRenderbuffers(depthBufferId)
        GL11.glDeleteTextures(textureId)
    }
}

/**
 * Hands out layer targets and takes them back when a layer is done.
 *
 * Layer sizes follow node sizes, which are stable from frame to frame, so matching on exact
 * dimensions reuses the same target every frame in practice while keeping the bookkeeping trivial.
 * The idle cap exists for the case that breaks that assumption — a window resize, or an animated
 * size — so stale targets cannot pile up unbounded.
 */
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
