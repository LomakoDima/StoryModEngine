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

    private data class BatchKey(val page: Int, val blend: VfxBlend, val soft: Float, val glow: Float, val entity: Boolean)

    private class Batch(val key: BatchKey) {
        val builder = BufferBuilder(1 shl 16)
        var open = false
        var requests = 0
        var buffer: com.mojang.blaze3d.vertex.VertexBuffer? = null

        fun vertexBuffer(): com.mojang.blaze3d.vertex.VertexBuffer {
            val existing = buffer
            if (existing != null) return existing
            val created = com.mojang.blaze3d.vertex.VertexBuffer(com.mojang.blaze3d.vertex.VertexBuffer.Usage.DYNAMIC)
            buffer = created
            return created
        }
    }

    private class GlowDraw(
        val buffer: com.mojang.blaze3d.vertex.VertexBuffer,
        val key: BatchKey,
        val texture: net.minecraft.resources.ResourceLocation,
    )

    private val batches = LinkedHashMap<BatchKey, Batch>()
    private val glow = ArrayList<GlowDraw>()
    private val gpuDraws = ArrayList<com.dimalab.storymodengine.client.vfx.gpu.GpuParticleSystem>()
    private val gpuGlow = ArrayList<com.dimalab.storymodengine.client.vfx.gpu.GpuParticleSystem>()

    fun gpu(system: com.dimalab.storymodengine.client.vfx.gpu.GpuParticleSystem) {
        gpuDraws += system
    }

    private fun gpuKey(system: com.dimalab.storymodengine.client.vfx.gpu.GpuParticleSystem): BatchKey {
        val def = system.layout.renderer.def
        val shaded = if (VfxParticleShader.usable()) def.soft.coerceAtLeast(0f) else 0f
        return BatchKey(system.layout.renderer.gpuSprite().page, def.blend, shaded, def.glow.coerceAtLeast(0f), false)
    }
    var vertices = 0

    fun builder(page: Int, blend: VfxBlend, soft: Float = 0f, glow: Float = 0f, entity: Boolean = false): BufferBuilder {
        val shaded = if (VfxParticleShader.usable()) soft.coerceAtLeast(0f) else 0f
        val key = BatchKey(page, blend, shaded, glow.coerceAtLeast(0f), entity)
        val batch = batches.getOrPut(key) { Batch(key) }
        if (!batch.open) {
            val format = if (entity) DefaultVertexFormat.NEW_ENTITY else DefaultVertexFormat.PARTICLE
            batch.builder.begin(VertexFormat.Mode.QUADS, format)
            batch.open = true
            batch.requests = 0
        }
        batch.requests++
        return batch.builder
    }

    fun draw(): Int {
        var calls = 0
        glow.clear()
        gpuGlow.clear()
        val pages = VfxAtlas.pages
        val wantsShader = batches.values.any { it.open && (it.key.soft > 0f || it.key.glow > 0f) } ||
            gpuDraws.any { val key = gpuKey(it); key.soft > 0f || key.glow > 0f }
        val depthTexture = if (wantsShader) VfxSceneDepth.source() else 0
        val depth = depthTexture != 0
        for (blend in DRAW_ORDER) {
            for (batch in batches.values) {
                if (!batch.open || batch.key.blend != blend) continue
                batch.open = false
                if (blend == VfxBlend.ALPHA && batch.requests > 1) {
                    batch.builder.setQuadSorting(com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN)
                }
                val rendered = batch.builder.endOrDiscardIfEmpty() ?: continue
                val page = pages.getOrNull(batch.key.page)
                if (page == null) {
                    rendered.release()
                    continue
                }
                if (batch.key.entity) {
                    val type = net.minecraft.client.renderer.RenderType.entityTranslucent(page.location)
                    type.setupRenderState()
                    Minecraft.getInstance().textureManager.getTexture(page.location).setFilter(page.linear, false)
                    if (VfxShadowPass.active) {
                        RenderSystem.disableBlend()
                        RenderSystem.depthMask(true)
                    } else {
                        RenderSystem.depthMask(false)
                    }
                    VfxIrisAlphaTest.relaxed(RenderSystem.getShader()) { BufferUploader.drawWithShader(rendered) }
                    type.clearRenderState()
                    restoreSharedState()
                    calls++
                    continue
                }
                val custom = applyShader(batch.key, depth, depthTexture)
                val shader = if (custom) null else RenderSystem.getShader()
                val relaxed = VfxIrisAlphaTest.applies(shader)
                val premultiplied = !relaxed && premultipliedFor(blend)
                if (premultiplied) premultiplyColors(rendered)
                RenderSystem.setShaderTexture(0, if (premultiplied) page.premultiplied else page.location)
                val drawBuffers = if (custom) restrictDrawBuffers() else null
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
                if (batch.key.glow > 0f && VfxBloom.available()) {
                    val buffer = batch.vertexBuffer()
                    buffer.bind()
                    buffer.upload(rendered)
                    VfxIrisAlphaTest.relaxed(shader) {
                        buffer.drawWithShader(
                            RenderSystem.getModelViewMatrix(),
                            RenderSystem.getProjectionMatrix(),
                            RenderSystem.getShader(),
                        )
                    }
                    glow += GlowDraw(buffer, batch.key, page.location)
                    com.mojang.blaze3d.vertex.VertexBuffer.unbind()
                } else {
                    VfxIrisAlphaTest.relaxed(shader) { BufferUploader.drawWithShader(rendered) }
                }
                releaseDrawBuffers(drawBuffers)
                calls++
            }
            for (system in gpuDraws) {
                val key = gpuKey(system)
                if (key.blend != blend) continue
                val page = pages.getOrNull(key.page) ?: continue
                RenderSystem.setShaderTexture(0, page.location)
                val custom = applyShader(key, depth, depthTexture)
                val drawBuffers = if (custom) restrictDrawBuffers() else null
                applyBlend(blend)
                RenderSystem.getShader()?.let { active -> VfxIrisAlphaTest.relaxed(if (custom) null else active) { system.draw(active) } }
                releaseDrawBuffers(drawBuffers)
                if (key.glow > 0f && VfxBloom.available()) gpuGlow += system
                calls++
            }
        }
        gpuDraws.clear()
        return calls
    }

    private fun premultipliedFor(blend: VfxBlend): Boolean =
        blend == VfxBlend.ADDITIVE && !VfxShadowPass.active && com.dimalab.storymodengine.client.model.IrisCompat.isShaderPackActive()

    private fun premultiplyColors(rendered: BufferBuilder.RenderedBuffer) {
        val state = rendered.drawState()
        val format = state.format()
        val element = format.elements.indexOf(DefaultVertexFormat.ELEMENT_COLOR)
        if (element < 0) return
        val offset = format.getOffset(element)
        val stride = format.vertexSize
        val data = rendered.vertexBuffer()
        for (vertex in 0 until state.vertexCount()) {
            val at = vertex * stride + offset
            val a = data.get(at + 3).toInt() and 0xFF
            if (a == 255) continue
            for (channel in 0 until 3) {
                val c = data.get(at + channel).toInt() and 0xFF
                data.put(at + channel, ((c * a + 127) / 255).toByte())
            }
            data.put(at + 3, 255.toByte())
        }
    }

    private fun applyBlend(blend: VfxBlend) {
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
    }

    fun drawGlow() {
        for (system in gpuGlow) {
            val key = gpuKey(system)
            val page = VfxAtlas.pages.getOrNull(key.page) ?: continue
            RenderSystem.setShaderTexture(0, page.location)
            applyShader(key, false)
            RenderSystem.getShader()?.let { system.draw(it) }
        }
        if (glow.isEmpty()) return
        for (entry in glow) {
            RenderSystem.setShaderTexture(0, entry.texture)
            applyShader(entry.key, false)
            entry.buffer.bind()
            entry.buffer.drawWithShader(
                RenderSystem.getModelViewMatrix(),
                RenderSystem.getProjectionMatrix(),
                RenderSystem.getShader(),
            )
        }
        com.mojang.blaze3d.vertex.VertexBuffer.unbind()
    }

    fun hasGlow(): Boolean = glow.isNotEmpty() || gpuGlow.isNotEmpty()

    private fun applyShader(key: BatchKey, depth: Boolean, depthTexture: Int = 0): Boolean {
        val shaderPack = com.dimalab.storymodengine.client.model.IrisCompat.isShaderPackActive()
        val shader = if (shaderPack) null else VfxParticleShader.get()
        val soft = if (depth && key.soft > 0f) key.soft else 0f
        val glow = if (shaderPack) 0f else key.glow
        if (shader == null || (soft <= 0f && glow <= 0f)) {
            RenderSystem.setShader(GameRenderer::getParticleShader)
            return false
        }
        RenderSystem.setShader { shader }
        if (soft > 0f) {
            RenderSystem.setShaderTexture(3, depthTexture)
            val size = VfxSceneDepth.viewportSize()
            val params = VfxSceneDepth.depthParams()
            shader.getUniform("SmeScreenSize")?.set(size[0], size[1])
            shader.getUniform("SmeDepthParams")?.set(params[0], params[1])
        }
        shader.getUniform("SmeSoftFade")?.set(soft)
        shader.getUniform("SmeGlow")?.set(glow)
        shader.getUniform("SmeDebug")?.set(VfxSceneDepth.debugMode.toFloat())
        return true
    }

    private fun restoreSharedState() {
        RenderSystem.enableDepthTest()
        RenderSystem.disableCull()
        if (!VfxShadowPass.active) {
            Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer()
        }
    }

    private fun restrictDrawBuffers(): IntArray? {
        if (!VfxSceneDepth.restrictBuffers) return null
        if (!com.dimalab.storymodengine.client.model.IrisCompat.isShaderPackActive()) return null
        val saved = IntArray(MAX_DRAW_BUFFERS)
        var used = 0
        for (index in 0 until MAX_DRAW_BUFFERS) {
            val value = GL11.glGetInteger(org.lwjgl.opengl.GL20.GL_DRAW_BUFFER0 + index)
            saved[index] = value
            if (value != GL11.GL_NONE) used = index + 1
        }
        if (used <= 1) return null
        org.lwjgl.opengl.GL20.glDrawBuffers(intArrayOf(org.lwjgl.opengl.GL30.GL_COLOR_ATTACHMENT0))
        return saved.copyOf(used)
    }

    private fun releaseDrawBuffers(saved: IntArray?) {
        if (saved == null) return
        org.lwjgl.opengl.GL20.glDrawBuffers(saved)
    }

    fun abandon() {
        gpuDraws.clear()
        for (batch in batches.values) {
            if (batch.open) {
                batch.open = false
                batch.builder.endOrDiscardIfEmpty()?.release()
            }
        }
    }

    companion object {
        private const val MAX_DRAW_BUFFERS = 8
        private val DRAW_ORDER = listOf(VfxBlend.CUTOUT, VfxBlend.ALPHA, VfxBlend.ADDITIVE)
    }
}

object VfxRenderPass {

    private val view = VfxView()
    private val batches = VfxBatches()
    private val order = ArrayList<EffectInstance>()

    fun render(poseStack: PoseStack, camera: Camera, frustum: Frustum?) {
        VfxSceneDepth.reset()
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
        if (com.dimalab.storymodengine.client.vfx.gpu.GpuVfx.depthWanted()) {
            com.dimalab.storymodengine.client.vfx.gpu.GpuDepthFrame.capture(poseStack.last().pose(), position.x, position.y, position.z)
        }

        order.clear()
        var culled = 0
        for (effect in preview) {
            if (!effect.alive || (effect.particleCount == 0 && !effect.drawsGeometry)) continue
            effect.frustumCulled = false
            order += effect
        }
        for (effect in effects) {
            if (!effect.alive || (effect.particleCount == 0 && !effect.drawsGeometry)) continue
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
                    val gpu = emitter.gpu
                    if (gpu != null) {
                        val ready = try {
                            gpu.prepareDraw(view)
                        } catch (e: com.dimalab.storymodengine.client.gpu.GpuShaderException) {
                            emitter.gpuFailed(e)
                            false
                        }
                        if (ready) batches.gpu(gpu)
                        continue
                    }
                    val buffer = emitter.buffer ?: continue
                    if (buffer.count == 0) continue
                    emitter.def.renderer.render(emitter, buffer, view, batches)
                }
                for (node in effect.effect.nodes) {
                    if (!node.enabled) continue
                    node.primitive?.let { com.dimalab.storymodengine.client.vfx.render.prim.PrimitiveRenderer.render(effect, node, it, view, batches) }
                    node.beam?.let { com.dimalab.storymodengine.client.vfx.render.prim.ObjectRenderers.beam(effect, node, it, view, batches) }
                    node.trail?.let { def ->
                        effect.nodeTrails[node.index]?.let { com.dimalab.storymodengine.client.vfx.render.prim.ObjectRenderers.trail(effect, it, def, view, batches, effect.transforms.alphaOf(node.index)) }
                    }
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
        if (batches.hasGlow()) VfxBloom.render { batches.drawGlow() }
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
