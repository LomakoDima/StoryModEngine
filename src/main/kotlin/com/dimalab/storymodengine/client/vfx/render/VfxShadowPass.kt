package com.dimalab.storymodengine.client.vfx.render

import com.dimalab.storymodengine.client.vfx.sim.VfxSimulator
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.client.Minecraft
import org.joml.Matrix4f
import org.joml.Vector3f

object VfxShadowPass {

    var enabled = true
    var density = 1f
    var active = false
        private set
    var lastQuads = 0
        private set

    private val view = VfxView()
    private val batches = VfxBatches()
    private val right = Vector3f()
    private val up = Vector3f()

    @JvmStatic
    fun render(modelView: Matrix4f?) {
        if (!enabled) return
        lastQuads = 0
        if (VfxShaderPath.mode == VfxPathMode.PARTICLES) return
        if (VfxAtlas.pages.isEmpty()) return
        val minecraft = Minecraft.getInstance()
        val camera = minecraft.gameRenderer.mainCamera
        val effects = VfxSimulator.effects()
        val preview = com.dimalab.storymodengine.client.vfx.preview.VfxPreview.worldEffects()
        if (effects.isEmpty() && preview.isEmpty()) return

        val position = camera.position
        view.camX = position.x
        view.camY = position.y
        view.camZ = position.z
        if (modelView != null) {
            modelView.normalizedPositiveX(right)
            modelView.normalizedPositiveY(up)
        } else {
            right.set(1f, 0f, 0f)
            up.set(0f, 1f, 0f)
        }
        view.rightX = right.x
        view.rightY = right.y
        view.rightZ = right.z
        view.upX = up.x
        view.upY = up.y
        view.upZ = up.z
        view.partial = VfxSimulator.partial
        view.level = minecraft.level
        batches.vertices = 0

        val previousSoft = VfxSoftFallback.enabled
        VfxSoftFallback.enabled = false
        active = true
        try {
            for (effect in preview) {
                if (!effect.alive || effect.particleCount == 0) continue
                submit(effect)
            }
            for (effect in effects) {
                if (!effect.alive || effect.particleCount == 0) continue
                submit(effect)
            }
        } catch (e: RuntimeException) {
            batches.abandon()
            VfxSoftFallback.enabled = previousSoft
            active = false
            return
        }
        VfxSoftFallback.enabled = previousSoft

        val stack = RenderSystem.getModelViewStack()
        stack.pushPose()
        if (modelView != null) {
            stack.setIdentity()
            stack.mulPoseMatrix(modelView)
        }
        RenderSystem.applyModelViewMatrix()
        RenderSystem.enableDepthTest()
        RenderSystem.disableCull()
        batches.draw()
        RenderSystem.enableCull()
        RenderSystem.depthMask(true)
        stack.popPose()
        RenderSystem.applyModelViewMatrix()
        active = false
        lastQuads = batches.vertices / 4
    }

    private fun submit(effect: com.dimalab.storymodengine.client.vfx.sim.EffectInstance) {
        for (emitter in effect.emitters) {
            val buffer = emitter.buffer ?: continue
            if (buffer.count == 0) continue
            if (!emitter.def.shaded) continue
            val renderer = emitter.def.renderer
            if (renderer !is SpriteRenderer) continue
            if (!renderer.castsShadow()) continue
            renderer.render(emitter, buffer, view, batches)
        }
    }
}
