package com.dimalab.storymodengine.client.vfx.render

import com.dimalab.storymodengine.client.model.ModelInstance
import com.dimalab.storymodengine.client.model.ModelRenderer
import com.dimalab.storymodengine.client.model.gpu.InstanceFlush
import com.dimalab.storymodengine.client.vfx.compile.EmitterCompileContext
import com.dimalab.storymodengine.client.vfx.definition.RendererDef
import com.dimalab.storymodengine.client.vfx.definition.SimulationSpace
import com.dimalab.storymodengine.client.vfx.definition.VfxReader
import com.dimalab.storymodengine.client.vfx.sim.EmitterInstance
import com.dimalab.storymodengine.client.vfx.sim.ParticleBuffer
import com.dimalab.storymodengine.client.vfx.sim.VfxSimulator
import com.dimalab.storymodengine.common.model.physics.ModelPhysics
import com.mojang.blaze3d.vertex.PoseStack
import net.minecraft.client.Camera
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.LevelRenderer
import net.minecraft.client.renderer.LightTexture
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.texture.OverlayTexture
import net.minecraft.core.BlockPos
import org.joml.Quaternionf
import org.joml.Vector3f
import kotlin.math.floor
import kotlin.math.sqrt

enum class MeshAlign { RANDOM, VELOCITY, UPRIGHT, NONE }

data class MeshRendererDef(
    val model: String,
    val scale: Float,
    val align: MeshAlign,
    val emissive: Boolean,
    val centered: Boolean,
    val maxMeshes: Int,
) : RendererDef {
    override val type: String = "mesh"
}

class MeshParticleRenderer(private val def: MeshRendererDef) : ParticleRenderer {

    private var instance: ModelInstance? = null
    private var resolved = false
    private val cursor = BlockPos.MutableBlockPos()
    private val rotation = Quaternionf()
    private val axis = Vector3f()
    private val center = Vector3f()

    override val textures: List<TextureRequest> = emptyList()

    override val extent: Float get() = def.scale * 2f

    override fun bind() {
    }

    override fun render(emitter: EmitterInstance, buf: ParticleBuffer, view: VfxView, batches: VfxBatches) {
    }

    fun drawMeshes(emitter: EmitterInstance, buf: ParticleBuffer, view: VfxView, poseStack: PoseStack, buffers: MultiBufferSource, renderer: ModelRenderer, budget: Int): Int {
        val model = model() ?: return 0
        val count = minOf(buf.count, budget, def.maxMeshes)
        if (count <= 0) return 0
        val effect = emitter.effect
        val partial = view.partial
        var baseX = (effect.originX - view.camX).toFloat()
        var baseY = (effect.originY - view.camY).toFloat()
        var baseZ = (effect.originZ - view.camZ).toFloat()
        if (emitter.def.space == SimulationSpace.LOCAL) {
            baseX += (effect.prevPosX + (effect.posX - effect.prevPosX) * partial - effect.originX).toFloat()
            baseY += (effect.prevPosY + (effect.posY - effect.prevPosY) * partial - effect.originY).toFloat()
            baseZ += (effect.prevPosZ + (effect.posZ - effect.prevPosZ) * partial - effect.originZ).toFloat()
        }
        val appearance = emitter.def.appearance
        val sizeCurve = appearance.sizeOverLife
        val alphaCurve = appearance.alphaOverLife
        val level = view.level
        var drawn = 0
        for (i in 0 until count) {
            val life = buf.life[i]
            val t = ((buf.age[i] + partial * view.step) / life).coerceIn(0f, 1f)
            var alpha = buf.a[i]
            if (alphaCurve != null) alpha *= alphaCurve.sample(t)
            if (alpha <= 0.02f) continue
            var size = buf.size[i] * def.scale
            if (sizeCurve != null) size *= sizeCurve.sample(t)
            if (size <= 0.0005f) continue
            val x = baseX + buf.px[i] + (buf.x[i] - buf.px[i]) * partial
            val y = baseY + buf.py[i] + (buf.y[i] - buf.py[i]) * partial
            val z = baseZ + buf.pz[i] + (buf.z[i] - buf.pz[i]) * partial
            val light = if (def.emissive || level == null) LightTexture.FULL_BRIGHT else lightAt(buf, i, level, view.camX + x, view.camY + y, view.camZ + z)
            val angle = buf.prot[i] + (buf.rot[i] - buf.prot[i]) * partial
            orient(buf, i, angle)
            poseStack.pushPose()
            poseStack.translate(x.toDouble(), y.toDouble(), z.toDouble())
            poseStack.mulPose(rotation)
            poseStack.scale(size, size, size)
            if (def.centered) poseStack.translate(-center.x, -center.y, -center.z)
            renderer.render(model, poseStack, buffers, light, OverlayTexture.NO_OVERLAY, "", emptyMap())
            poseStack.popPose()
            drawn++
        }
        return drawn
    }

    private fun orient(buf: ParticleBuffer, i: Int, angle: Float) {
        when (def.align) {
            MeshAlign.NONE -> rotation.identity()
            MeshAlign.UPRIGHT -> rotation.identity().rotateY(angle)
            MeshAlign.VELOCITY -> {
                val vx = buf.vx[i]
                val vy = buf.vy[i]
                val vz = buf.vz[i]
                val speed = sqrt(vx * vx + vy * vy + vz * vz)
                if (speed < 1e-4f) {
                    rotation.identity().rotateY(angle)
                } else {
                    rotation.identity().rotateTo(0f, 1f, 0f, vx / speed, vy / speed, vz / speed).rotateY(angle)
                }
            }
            MeshAlign.RANDOM -> {
                val s = buf.seed[i]
                axis.set(kotlin.math.sin(s * 31f), kotlin.math.cos(s * 17f), kotlin.math.sin(s * 53f + 1.7f))
                if (axis.lengthSquared() < 1e-5f) axis.set(0f, 1f, 0f)
                axis.normalize()
                rotation.identity().rotateAxis(angle, axis)
            }
        }
    }

    private fun lightAt(buf: ParticleBuffer, i: Int, level: net.minecraft.world.level.Level, wx: Double, wy: Double, wz: Double): Int {
        val age = buf.age[i]
        if (buf.lightAge[i] >= 0f && age - buf.lightAge[i] < 0.25f) return buf.light[i]
        cursor.set(floor(wx).toInt(), floor(wy).toInt(), floor(wz).toInt())
        val light = LevelRenderer.getLightColor(level, cursor)
        buf.light[i] = light
        buf.lightAge[i] = age
        return light
    }

    private fun model(): ModelInstance? {
        if (!resolved) {
            val definition = ModelPhysics.resolve(def.model)
            if (definition != null) {
                instance = ModelInstance(definition).also { it.pose() }
                ModelPhysics.bounds(def.model).center(center)
                resolved = true
            }
        }
        return instance
    }

    companion object {

        fun parse(reader: VfxReader): RendererDef = MeshRendererDef(
            model = reader.stringOrNull("model") ?: reader.fail("model", "a mesh renderer needs a model name"),
            scale = reader.float("scale", 1f),
            align = reader.enum("align", MeshAlign.RANDOM),
            emissive = reader.bool("emissive", false),
            centered = reader.bool("centered", true),
            maxMeshes = reader.int("max_meshes", 300).coerceIn(1, 4000),
        )

        fun compile(def: RendererDef, ctx: EmitterCompileContext): ParticleRenderer {
            def as MeshRendererDef
            if (def.model.isEmpty()) ctx.fail("renderer.model", "a mesh renderer needs a model name")
            return MeshParticleRenderer(def)
        }
    }
}

private val modelPoint = FloatArray(3)
private val modelNodeCache = HashMap<String, ModelInstance?>()

private fun drawModelNode(
    effect: com.dimalab.storymodengine.client.vfx.sim.EffectInstance,
    node: com.dimalab.storymodengine.client.vfx.ir.CompiledNode,
    def: com.dimalab.storymodengine.client.vfx.render.prim.CompiledModelObject,
    view: VfxView,
    poseStack: PoseStack,
    buffers: MultiBufferSource,
    renderer: ModelRenderer,
) {
    val key = def.model
    val model = modelNodeCache.getOrPut(key) {
        ModelPhysics.resolve(key)?.let { ModelInstance(it).also { instance -> instance.pose() } }
    } ?: return
    effect.transforms.originOf(node.index, modelPoint)
    val x = (effect.originX - view.camX).toFloat() + modelPoint[0]
    val y = (effect.originY - view.camY).toFloat() + modelPoint[1]
    val z = (effect.originZ - view.camZ).toFloat() + modelPoint[2]
    val level = view.level
    val light = if (def.emissive || level == null) {
        LightTexture.FULL_BRIGHT
    } else {
        LevelRenderer.getLightColor(level, net.minecraft.core.BlockPos.containing(view.camX + x, view.camY + y, view.camZ + z))
    }
    poseStack.pushPose()
    poseStack.translate(x.toDouble(), y.toDouble(), z.toDouble())
    poseStack.scale(def.scale, def.scale, def.scale)
    renderer.render(model, poseStack, buffers, light, OverlayTexture.NO_OVERLAY, def.animation, emptyMap())
    poseStack.popPose()
}

object VfxMeshPass {

    private const val FRAME_BUDGET = 1200
    private val renderer = ModelRenderer()
    private val view = VfxView()

    fun render(poseStack: PoseStack, camera: Camera) {
        val preview = com.dimalab.storymodengine.client.vfx.preview.VfxPreview.worldEffects()
        val effects = if (preview.isEmpty()) VfxSimulator.effects() else VfxSimulator.effects() + preview
        if (effects.isEmpty()) return
        val minecraft = Minecraft.getInstance()
        var budget = FRAME_BUDGET
        var started = false
        val buffers = minecraft.renderBuffers().bufferSource()
        for (effect in effects) {
            if (!effect.alive || effect.frustumCulled) continue
            for (node in effect.effect.nodes) {
                val model = node.model ?: continue
                if (!node.enabled) continue
                if (!started) {
                    val position = camera.position
                    view.camX = position.x
                    view.camY = position.y
                    view.camZ = position.z
                    view.partial = VfxSimulator.partial
                    view.level = minecraft.level
                    started = true
                }
                drawModelNode(effect, node, model, view, poseStack, buffers, renderer)
            }
            for (emitter in effect.emitters) {
                val mesh = emitter.def.renderer as? MeshParticleRenderer ?: continue
                val buffer = emitter.buffer ?: continue
                if (buffer.count == 0 || budget <= 0) continue
                if (!started) {
                    val position = camera.position
                    view.camX = position.x
                    view.camY = position.y
                    view.camZ = position.z
                    view.partial = VfxSimulator.partial
                    view.level = minecraft.level
                    started = true
                }
                budget -= mesh.drawMeshes(emitter, buffer, view, poseStack, buffers, renderer, budget)
            }
        }
        if (started) {
            buffers.endBatch()
            InstanceFlush.flushPending()
        }
    }
}
