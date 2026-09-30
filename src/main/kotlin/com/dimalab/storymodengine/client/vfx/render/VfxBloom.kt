package com.dimalab.storymodengine.client.vfx.render

import com.dimalab.storymodengine.client.model.IrisCompat
import com.mojang.blaze3d.pipeline.RenderTarget
import com.mojang.blaze3d.pipeline.TextureTarget
import com.mojang.blaze3d.platform.GlStateManager
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.Tesselator
import com.mojang.blaze3d.vertex.VertexFormat
import com.mojang.blaze3d.vertex.VertexSorting
import net.minecraft.client.Minecraft
import org.joml.Matrix4f
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL30

object VfxBloom {

    private const val DOWNSCALE = 2

    var enabled = false
    var intensity = 0.85f
    var threshold = 0.25f
    var radius = 1.6f

    private var first: RenderTarget? = null
    private var second: RenderTarget? = null
    private var width = 0
    private var height = 0
    private val scissor = IntArray(4)
    private val viewport = IntArray(4)

    fun available(): Boolean = enabled && !IrisCompat.isShaderPackActive() && VfxBlurShader.isAvailable()

    fun render(draw: () -> Unit) {
        if (!available()) return
        try {
            renderPass(draw)
        } catch (e: Exception) {
            enabled = false
            release()
            com.dimalab.storymodengine.common.logging.EngineLog.channel("Vfx")
                .error("Проход свечения отключён после ошибки", e)
        }
    }

    private fun renderPass(draw: () -> Unit) {
        val main = Minecraft.getInstance().mainRenderTarget ?: return
        val bound = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING)
        if (bound != main.frameBufferId) return
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport)
        val target = ensure(main.width / DOWNSCALE, main.height / DOWNSCALE) ?: return
        val blur = second ?: return
        val shader = VfxBlurShader.get() ?: return
        val projection = RenderSystem.getProjectionMatrix()
        val scissorWas = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST)
        if (scissorWas) {
            GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, scissor)
            GlStateManager._disableScissorTest()
        }

        target.clear(false)
        target.bindWrite(false)
        RenderSystem.enableBlend()
        RenderSystem.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE)
        RenderSystem.depthMask(false)
        RenderSystem.disableDepthTest()
        draw()

        RenderSystem.disableBlend()
        pass(target, blur, shader, 1f, 0f, threshold)
        pass(blur, target, shader, 0f, 1f, 0f)

        main.bindWrite(false)
        GlStateManager._viewport(viewport[0], viewport[1], viewport[2], viewport[3])
        if (scissorWas) {
            GL11.glScissor(scissor[0], scissor[1], scissor[2], scissor[3])
            GlStateManager._enableScissorTest()
        }
        composite(target)
        RenderSystem.disableBlend()

        RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN)
        RenderSystem.enableDepthTest()
        RenderSystem.depthMask(true)
        RenderSystem.defaultBlendFunc()
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f)
        GlStateManager._viewport(viewport[0], viewport[1], viewport[2], viewport[3])
    }

    private fun pass(
        from: RenderTarget,
        to: RenderTarget,
        shader: net.minecraft.client.renderer.ShaderInstance,
        dirX: Float,
        dirY: Float,
        cut: Float,
    ) {
        to.clear(false)
        to.bindWrite(false)
        RenderSystem.disableBlend()
        RenderSystem.disableDepthTest()
        RenderSystem.depthMask(false)
        RenderSystem.setShader { shader }
        RenderSystem.setShaderTexture(0, from.colorTextureId)
        shader.getUniform("SmeBlurDir")?.set(dirX * radius, dirY * radius)
        shader.getUniform("SmeTexel")?.set(1f / width.toFloat().coerceAtLeast(1f), 1f / height.toFloat().coerceAtLeast(1f))
        shader.getUniform("SmeThreshold")?.set(cut)
        quad()
    }

    private fun composite(from: RenderTarget) {
        val shader = VfxBlurShader.composite() ?: return
        RenderSystem.enableBlend()
        RenderSystem.blendFunc(GL11.GL_ONE, GL11.GL_ONE)
        RenderSystem.disableDepthTest()
        RenderSystem.depthMask(false)
        RenderSystem.setShader { shader }
        RenderSystem.setShaderTexture(0, from.colorTextureId)
        shader.getUniform("SmeIntensity")?.set(intensity)
        quad()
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

    private fun ensure(w: Int, h: Int): RenderTarget? {
        val safeW = w.coerceAtLeast(16)
        val safeH = h.coerceAtLeast(16)
        if (first != null && width == safeW && height == safeH) return first
        release()
        width = safeW
        height = safeH
        first = TextureTarget(safeW, safeH, false, Minecraft.ON_OSX)
        second = TextureTarget(safeW, safeH, false, Minecraft.ON_OSX)
        first?.setClearColor(0f, 0f, 0f, 0f)
        second?.setClearColor(0f, 0f, 0f, 0f)
        first?.setFilterMode(GL11.GL_LINEAR)
        second?.setFilterMode(GL11.GL_LINEAR)
        return first
    }

    fun release() {
        first?.destroyBuffers()
        second?.destroyBuffers()
        first = null
        second = null
        width = 0
        height = 0
    }

    private val ORTHO: Matrix4f = Matrix4f().setOrtho(0f, 1f, 0f, 1f, -1f, 1f)
}
