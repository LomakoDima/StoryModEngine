package com.dimalab.storymodengine.client.vfx.render.prim

import com.dimalab.storymodengine.client.vfx.ir.CompiledNode
import com.dimalab.storymodengine.client.vfx.render.TextureRequest
import com.dimalab.storymodengine.client.vfx.render.VfxAtlas
import com.dimalab.storymodengine.client.vfx.render.VfxBatches
import com.dimalab.storymodengine.client.vfx.render.VfxShaderPath
import com.dimalab.storymodengine.client.vfx.render.VfxShadowPass
import com.dimalab.storymodengine.client.vfx.render.VfxVertexWriter
import com.dimalab.storymodengine.client.vfx.render.VfxView
import com.dimalab.storymodengine.client.vfx.sim.EffectInstance
import net.minecraft.client.renderer.LightTexture
import kotlin.math.sqrt

object ObjectRenderers {

    private val a = FloatArray(3)
    private val b = FloatArray(3)
    private val side = FloatArray(3)

    fun beam(effect: EffectInstance, node: CompiledNode, def: CompiledBeam, view: VfxView, batches: VfxBatches) {
        a[0] = 0f; a[1] = 0f; a[2] = 0f
        effect.transforms.point(node.index, a)
        b[0] = def.targetX; b[1] = def.targetY; b[2] = def.targetZ
        effect.transforms.point(node.index, b)
        ribbon(effect, def.material, effect.transforms.alphaOf(node.index), view, batches, def.width, def.segments) { index, total, out ->
            val t = index / total.toFloat()
            out[0] = a[0] + (b[0] - a[0]) * t
            out[1] = a[1] + (b[1] - a[1]) * t
            out[2] = a[2] + (b[2] - a[2]) * t
        }
    }

    fun trail(effect: EffectInstance, trail: NodeTrail, def: CompiledTrailObject, view: VfxView, batches: VfxBatches, fade: Float = 1f) {
        val points = trail.count
        if (points < 2) return
        ribbon(effect, def.material, fade, view, batches, def.width, points - 1) { index, _, out ->
            trail.get(index, out)
        }
    }

    private inline fun ribbon(
        effect: EffectInstance,
        material: PrimitiveMaterial,
        fade: Float,
        view: VfxView,
        batches: VfxBatches,
        width: Float,
        segments: Int,
        sample: (Int, Int, FloatArray) -> Unit,
    ) {
        if (segments < 1) return
        val request = TextureRequest(material.texture, material.linear)
        val sprite = VfxAtlas.sprite(request)
        val entity = !material.emissive && (VfxShadowPass.active || VfxShaderPath.entityPath(material.blend))
        val builder = batches.builder(sprite.page, material.blend, material.soft, material.glow, entity)
        val baseX = (effect.originX - view.camX).toFloat()
        val baseY = (effect.originY - view.camY).toFloat()
        val baseZ = (effect.originZ - view.camZ).toFloat()
        val cr = (material.red.coerceIn(0f, 1f) * 255f).toInt()
        val cg = (material.green.coerceIn(0f, 1f) * 255f).toInt()
        val cb = (material.blue.coerceIn(0f, 1f) * 255f).toInt()
        val ca = ((material.alpha * fade).coerceIn(0f, 1f) * 255f).toInt()
        if (ca <= 1) return
        val light = LightTexture.FULL_BRIGHT
        val half = width * 0.5f
        val columns = material.columns.coerceAtLeast(1)
        val rows = material.rows.coerceAtLeast(1)
        val frame = material.frameAt(effect.time)
        val fu = (sprite.u1 - sprite.u0) / columns
        val fv = (sprite.v1 - sprite.v0) / rows
        val u0 = sprite.u0 + (frame % columns) * fu
        val u1 = u0 + fu
        val vStart = sprite.v0 + (frame / columns) * fv
        val current = FloatArray(3)
        val next = FloatArray(3)
        var drawn = 0
        for (i in 0 until segments) {
            sample(i, segments, current)
            sample(i + 1, segments, next)
            var dx = next[0] - current[0]
            var dy = next[1] - current[1]
            var dz = next[2] - current[2]
            val length = sqrt(dx * dx + dy * dy + dz * dz)
            if (length < 1e-4f) continue
            dx /= length; dy /= length; dz /= length
            val vx = baseX + current[0]
            val vy = baseY + current[1]
            val vz = baseZ + current[2]
            val camLen = sqrt(vx * vx + vy * vy + vz * vz).coerceAtLeast(1e-4f)
            val tx = -vx / camLen
            val ty = -vy / camLen
            val tz = -vz / camLen
            var sx = dy * tz - dz * ty
            var sy = dz * tx - dx * tz
            var sz = dx * ty - dy * tx
            val sl = sqrt(sx * sx + sy * sy + sz * sz)
            if (sl < 1e-4f) continue
            sx /= sl; sy /= sl; sz /= sl
            side[0] = sx * half; side[1] = sy * half; side[2] = sz * half
            val v0 = vStart + (i / segments.toFloat()) * fv
            val v1 = vStart + ((i + 1) / segments.toFloat()) * fv
            VfxVertexWriter.vertex(builder, entity, vx - side[0], vy - side[1], vz - side[2], u0, v0, cr, cg, cb, ca, light, tx, ty, tz)
            VfxVertexWriter.vertex(builder, entity, baseX + next[0] - side[0], baseY + next[1] - side[1], baseZ + next[2] - side[2], u0, v1, cr, cg, cb, ca, light, tx, ty, tz)
            VfxVertexWriter.vertex(builder, entity, baseX + next[0] + side[0], baseY + next[1] + side[1], baseZ + next[2] + side[2], u1, v1, cr, cg, cb, ca, light, tx, ty, tz)
            VfxVertexWriter.vertex(builder, entity, vx + side[0], vy + side[1], vz + side[2], u1, v0, cr, cg, cb, ca, light, tx, ty, tz)
            drawn++
        }
        batches.vertices += drawn * 4
    }
}
