package com.dimalab.storymodengine.client.vfx.render

import com.dimalab.storymodengine.client.vfx.debug.VfxStats
import com.dimalab.storymodengine.client.vfx.sim.EffectInstance
import com.dimalab.storymodengine.client.vfx.sim.VfxSimulator
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.BufferBuilder
import com.mojang.blaze3d.vertex.BufferUploader
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexFormat
import net.minecraft.client.Camera
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.GameRenderer
import net.minecraft.client.renderer.culling.Frustum
import net.minecraft.world.level.Level
import net.minecraft.world.phys.AABB
import org.lwjgl.opengl.GL11

class VfxView {
    var camX = 0.0
    var camY = 0.0
    var camZ = 0.0
    var rightX = 0f
    var rightY = 0f
    var rightZ = 0f
    var upX = 0f
    var upY = 0f
    var upZ = 0f
    var partial = 0f
    var step = VfxSimulator.STEP
    var level: Level? = null
}

class VfxBatches {

    private class Batch(val page: Int, val blend: VfxBlend) {
        val builder = BufferBuilder(1 shl 16)
        var open = false
    }

    private val batches = LinkedHashMap<Int, Batch>()
    var vertices = 0

    fun builder(page: Int, blend: VfxBlend): BufferBuilder {
        val key = page * 8 + blend.ordinal
        val batch = batches.getOrPut(key) { Batch(page, blend) }
        if (!batch.open) {
            batch.builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE)
            batch.open = true
        }
        return batch.builder
    }

    fun draw(): Int {
        var calls = 0
        val pages = VfxAtlas.pages
        for (blend in DRAW_ORDER) {
            for (batch in batches.values) {
                if (!batch.open || batch.blend != blend) continue
                batch.open = false
                val rendered = batch.builder.endOrDiscardIfEmpty() ?: continue
                val page = pages.getOrNull(batch.page)
                if (page == null) {
                    rendered.release()
                    continue
                }
                RenderSystem.setShaderTexture(0, page.location)
                when (blend) {
                    VfxBlend.ALPHA -> {
                        RenderSystem.enableBlend()
                        RenderSystem.defaultBlendFunc()
                        RenderSystem.depthMask(false)
                    }
                    VfxBlend.ADDITIVE -> {
                        RenderSystem.enableBlend()
                        RenderSystem.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE)
                        RenderSystem.depthMask(false)
                    }
                    VfxBlend.CUTOUT -> {
                        RenderSystem.disableBlend()
                        RenderSystem.depthMask(true)
                    }
                }
                BufferUploader.drawWithShader(rendered)
                calls++
            }
        }
        return calls
    }

    fun abandon() {
        for (batch in batches.values) {
            if (batch.open) {
                batch.open = false
                batch.builder.endOrDiscardIfEmpty()?.release()
            }
        }
    }

    companion object {
        private val DRAW_ORDER = listOf(VfxBlend.CUTOUT, VfxBlend.ALPHA, VfxBlend.ADDITIVE)
    }
}

object VfxRenderPass {

    private val view = VfxView()
    private val batches = VfxBatches()
    private val order = ArrayList<EffectInstance>()

    fun render(poseStack: PoseStack, camera: Camera, frustum: Frustum?) {
        val effects = VfxSimulator.effects()
        val preview = com.dimalab.storymodengine.client.vfx.preview.VfxPreview.worldEffects()
        if ((effects.isEmpty() && preview.isEmpty()) || VfxAtlas.pages.isEmpty()) {
            VfxStats.recordRender(0L, 0, 0, 0)
            return
        }
        val start = System.nanoTime()
        val minecraft = Minecraft.getInstance()
        val position = camera.position
        view.camX = position.x
        view.camY = position.y
        view.camZ = position.z
        val left = camera.leftVector
        val up = camera.upVector
        view.rightX = -left.x
        view.rightY = -left.y
        view.rightZ = -left.z
        view.upX = up.x
        view.upY = up.y
        view.upZ = up.z
        view.partial = VfxSimulator.partial
        view.level = minecraft.level
        batches.vertices = 0

        order.clear()
        var culled = 0
        for (effect in preview) {
            if (!effect.alive || effect.particleCount == 0) continue
            effect.frustumCulled = false
            order += effect
        }
        for (effect in effects) {
            if (!effect.alive || effect.particleCount == 0) continue
            if (frustum != null) {
                val box = AABB(
                    effect.originX + effect.boundsMinX, effect.originY + effect.boundsMinY, effect.originZ + effect.boundsMinZ,
                    effect.originX + effect.boundsMaxX, effect.originY + effect.boundsMaxY, effect.originZ + effect.boundsMaxZ,
                )
                effect.frustumCulled = !frustum.isVisible(box)
                if (effect.frustumCulled) {
                    culled++
                    continue
                }
            }
            order += effect
        }
        order.sortByDescending { it.distance }
        try {
            for (effect in order) {
                for (emitter in effect.emitters) {
                    val buffer = emitter.buffer ?: continue
                    if (buffer.count == 0) continue
                    emitter.def.renderer.render(emitter, buffer, view, batches)
                }
            }
        } catch (e: RuntimeException) {
            batches.abandon()
            throw e
        }

        val modelView = RenderSystem.getModelViewStack()
        modelView.pushPose()
        modelView.mulPoseMatrix(poseStack.last().pose())
        RenderSystem.applyModelViewMatrix()
        val lightTexture = minecraft.gameRenderer.lightTexture()
        lightTexture.turnOnLightLayer()
        RenderSystem.setShader(GameRenderer::getParticleShader)
        RenderSystem.enableDepthTest()
        RenderSystem.disableCull()
        val calls = batches.draw()
        RenderSystem.enableCull()
        RenderSystem.depthMask(true)
        RenderSystem.defaultBlendFunc()
        RenderSystem.disableBlend()
        lightTexture.turnOffLightLayer()
        modelView.popPose()
        RenderSystem.applyModelViewMatrix()
        VfxStats.recordRender(System.nanoTime() - start, calls, batches.vertices, culled)
    }
}
