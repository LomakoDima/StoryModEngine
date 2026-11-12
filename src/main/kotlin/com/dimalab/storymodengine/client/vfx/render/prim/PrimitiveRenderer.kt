package com.dimalab.storymodengine.client.vfx.render.prim

import com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind
import com.dimalab.storymodengine.client.vfx.ir.CompiledNode
import com.dimalab.storymodengine.client.vfx.render.TextureRequest
import com.dimalab.storymodengine.client.vfx.render.VfxAtlas
import com.dimalab.storymodengine.client.vfx.render.VfxBatches
import com.dimalab.storymodengine.client.vfx.render.VfxBlend
import com.dimalab.storymodengine.client.vfx.render.VfxSprite
import com.dimalab.storymodengine.client.vfx.render.VfxVertexWriter
import com.dimalab.storymodengine.client.vfx.sim.EffectInstance
import net.minecraft.client.renderer.LevelRenderer
import net.minecraft.client.renderer.LightTexture
import net.minecraft.core.BlockPos
import kotlin.math.floor

class PrimitiveMaterial(
    val texture: net.minecraft.resources.ResourceLocation,
    val linear: Boolean,
    val blend: VfxBlend,
    val red: Float,
    val green: Float,
    val blue: Float,
    val alpha: Float,
    val emissive: Boolean,
    val soft: Float,
    val glow: Float,
    val tileU: Float,
    val tileV: Float,
    val scrollU: Float,
    val scrollV: Float,
    val columns: Int,
    val rows: Int,
    val frame: Int,
    val fps: Float,
) {
    fun frameAt(time: Float): Int {
        val total = (columns * rows).coerceAtLeast(1)
        if (total <= 1) return 0
        if (fps > 0f) return Math.floorMod((time * fps).toInt() + frame, total)
        return frame.coerceIn(0, total - 1)
    }
}

class CompiledPrimitive(
    val kind: VfxObjectKind,
    val sizeX: Float,
    val sizeY: Float,
    val sizeZ: Float,
    val segments: Int,
    val rings: Int,
    val caps: Boolean,
    val material: PrimitiveMaterial,
)

object PrimitiveRenderer {

    private val cursor = BlockPos.MutableBlockPos()
    private val point = FloatArray(3)
    private val normal = FloatArray(3)

    fun render(effect: EffectInstance, node: CompiledNode, prim: CompiledPrimitive, view: com.dimalab.storymodengine.client.vfx.render.VfxView, batches: VfxBatches) {
        val request = TextureRequest(prim.material.texture, prim.material.linear)
        val sprite: VfxSprite = VfxAtlas.sprite(request)
        val mesh = PrimitiveMeshes.of(prim.kind, prim.sizeX, prim.sizeY, prim.sizeZ, prim.segments, prim.rings, prim.caps)
        if (mesh.quads == 0) return
        val entity = !prim.material.emissive &&
            (com.dimalab.storymodengine.client.vfx.render.VfxShadowPass.active ||
                com.dimalab.storymodengine.client.vfx.render.VfxShaderPath.entityPath(prim.material.blend))
        val builder = batches.builder(sprite.page, prim.material.blend, prim.material.soft, prim.material.glow, entity)
        val baseX = (effect.originX - view.camX).toFloat()
        val baseY = (effect.originY - view.camY).toFloat()
        val baseZ = (effect.originZ - view.camZ).toFloat()
        val columns = prim.material.columns.coerceAtLeast(1)
        val rows = prim.material.rows.coerceAtLeast(1)
        val frame = prim.material.frameAt(effect.time)
        val du = (sprite.u1 - sprite.u0) / columns
        val dv = (sprite.v1 - sprite.v0) / rows
        val originU = sprite.u0 + (frame % columns) * du
        val originV = sprite.v0 + (frame / columns) * dv
        val time = effect.time
        val offsetU = prim.material.scrollU * time
        val offsetV = prim.material.scrollV * time
        val cr = (prim.material.red.coerceIn(0f, 1f) * 255f).toInt()
        val cg = (prim.material.green.coerceIn(0f, 1f) * 255f).toInt()
        val cb = (prim.material.blue.coerceIn(0f, 1f) * 255f).toInt()
        val ca = ((prim.material.alpha * effect.transforms.alphaOf(node.index)).coerceIn(0f, 1f) * 255f).toInt()
        if (ca <= 1) return
        val level = view.level
        var light = LightTexture.FULL_BRIGHT
        if (!prim.material.emissive && level != null) {
            effect.transforms.originOf(node.index, point)
            cursor.set(
                floor(effect.originX + point[0]).toInt(),
                floor(effect.originY + point[1]).toInt(),
                floor(effect.originZ + point[2]).toInt(),
            )
            light = LevelRenderer.getLightColor(level, cursor)
        }
        val positions = mesh.positions
        val uvs = mesh.uvs
        val normals = mesh.normals
        var quad = 0
        while (quad < mesh.quads) {
            val base = quad * 12
            val uvBase = quad * 8
            for (corner in 0 until 4) {
                val p = base + corner * 3
                point[0] = positions[p]
                point[1] = positions[p + 1]
                point[2] = positions[p + 2]
                effect.transforms.point(node.index, point)
                normal[0] = normals[p]
                normal[1] = normals[p + 1]
                normal[2] = normals[p + 2]
                effect.transforms.direction(node.index, normal)
                val u = originU + (uvs[uvBase + corner * 2] * prim.material.tileU + offsetU).coerceIn(0f, 1f) * du
                val v = originV + (uvs[uvBase + corner * 2 + 1] * prim.material.tileV + offsetV).coerceIn(0f, 1f) * dv
                VfxVertexWriter.vertex(
                    builder, entity,
                    baseX + point[0], baseY + point[1], baseZ + point[2],
                    u, v, cr, cg, cb, ca, light,
                    normal[0], normal[1], normal[2],
                )
            }
            quad++
        }
        batches.vertices += mesh.quads * 4
    }
}
