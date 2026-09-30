package com.dimalab.storymodengine.client.vfx.render

import com.dimalab.storymodengine.client.vfx.compile.EmitterCompileContext
import com.dimalab.storymodengine.client.vfx.definition.RendererDef
import com.dimalab.storymodengine.client.vfx.definition.SimulationSpace
import com.dimalab.storymodengine.client.vfx.definition.VfxReader
import com.dimalab.storymodengine.client.vfx.ir.FloatLut
import com.dimalab.storymodengine.client.vfx.sim.EmitterInstance
import com.dimalab.storymodengine.client.vfx.sim.ParticleBuffer
import com.mojang.blaze3d.vertex.BufferBuilder
import net.minecraft.client.renderer.LevelRenderer
import net.minecraft.client.renderer.LightTexture
import net.minecraft.core.BlockPos
import net.minecraft.resources.ResourceLocation
import kotlin.math.floor
import kotlin.math.sqrt

data class TrailRendererDef(
    val texture: ResourceLocation,
    val length: Int,
    val every: Int,
    val width: Float,
    val widthCurve: List<com.dimalab.storymodengine.client.vfx.definition.CurveKey>?,
    val alphaCurve: List<com.dimalab.storymodengine.client.vfx.definition.CurveKey>?,
    val gradient: List<com.dimalab.storymodengine.client.vfx.definition.GradientKey>?,
    val blend: VfxBlend,
    val emissive: Boolean,
    val soft: Float = 0f,
    val glow: Float = 0f,
    val linear: Boolean,
    val tile: Float,
    val useSize: Boolean,
    val minDistance: Float,
) : RendererDef {
    override val type: String = "trail"
}

class TrailRenderer(private val def: TrailRendererDef, private val widthLut: FloatLut?, private val alphaLut: FloatLut?, private val colorLut: com.dimalab.storymodengine.client.vfx.ir.ColorLut?) : ParticleRenderer {

    private val request = TextureRequest(def.texture, def.linear)
    private var sprite = VfxSprite(0, 0f, 0f, 0f, 0f)
    private var page = 0
    private var generation = -1
    private val cursor = BlockPos.MutableBlockPos()
    private val points = FloatArray(MAX_POINTS * 3)
    private val sides = FloatArray(MAX_POINTS * 3)
    private val widths = FloatArray(MAX_POINTS)

    override val textures: List<TextureRequest> = listOf(request)

    override val extent: Float get() = def.width * 2f

    override fun bind() {
        sprite = VfxAtlas.sprite(request)
        page = sprite.page
        generation = VfxAtlas.generation
    }

    private fun resolve() {
        if (generation != VfxAtlas.generation) bind()
    }

    override fun render(emitter: EmitterInstance, buf: ParticleBuffer, view: VfxView, batches: VfxBatches) {
        val trail = buf.trail ?: return
        val count = buf.count
        if (count == 0) return
        resolve()
        lit = emitter.def.shaded && (VfxShadowPass.active || VfxShaderPath.entityPath(def.blend))
        val builder = batches.builder(page, def.blend, def.soft, def.glow, lit)
        val effect = emitter.effect
        val appearance = emitter.def.appearance
        val partial = view.partial
        var baseX = (effect.originX - view.camX).toFloat()
        var baseY = (effect.originY - view.camY).toFloat()
        var baseZ = (effect.originZ - view.camZ).toFloat()
        if (emitter.def.space == SimulationSpace.LOCAL) {
            baseX += (effect.prevPosX + (effect.posX - effect.prevPosX) * partial - effect.originX).toFloat()
            baseY += (effect.prevPosY + (effect.posY - effect.prevPosY) * partial - effect.originY).toFloat()
            baseZ += (effect.prevPosZ + (effect.posZ - effect.prevPosZ) * partial - effect.originZ).toFloat()
        }
        val sizeCurve = appearance.sizeOverLife
        val colorCurve = appearance.colorOverLife
        val alphaCurve = appearance.alphaOverLife
        val level = view.level
        val skipFirst = if (emitter.trailFresh) 1 else 0
        var quads = 0
        for (i in 0 until count) {
            val life = buf.life[i]
            val t = ((buf.age[i] + partial * view.step) / life).coerceIn(0f, 1f)
            var alpha = buf.a[i]
            var r = buf.r[i]
            var g = buf.g[i]
            var b = buf.b[i]
            if (colorCurve != null) {
                r *= colorCurve.r.sample(t)
                g *= colorCurve.g.sample(t)
                b *= colorCurve.b.sample(t)
                alpha *= colorCurve.a.sample(t)
            }
            if (alphaCurve != null) alpha *= alphaCurve.sample(t)
            if (alpha <= 0.004f) continue
            var size = if (def.useSize) buf.size[i] else 1f
            if (def.useSize && sizeCurve != null) size *= sizeCurve.sample(t)
            val headX = baseX + buf.px[i] + (buf.x[i] - buf.px[i]) * partial
            val headY = baseY + buf.py[i] + (buf.y[i] - buf.py[i]) * partial
            val headZ = baseZ + buf.pz[i] + (buf.z[i] - buf.pz[i]) * partial
            points[0] = headX
            points[1] = headY
            points[2] = headZ
            var n = 1
            var k = skipFirst
            val stored = trail.count[i]
            while (k < stored && n < MAX_POINTS) {
                val index = trail.index(i, k)
                val px = baseX + trail.xs[index]
                val py = baseY + trail.ys[index]
                val pz = baseZ + trail.zs[index]
                val dx = px - points[(n - 1) * 3]
                val dy = py - points[(n - 1) * 3 + 1]
                val dz = pz - points[(n - 1) * 3 + 2]
                if (dx * dx + dy * dy + dz * dz >= def.minDistance * def.minDistance) {
                    points[n * 3] = px
                    points[n * 3 + 1] = py
                    points[n * 3 + 2] = pz
                    n++
                }
                k++
            }
            if (n < 2) continue
            val light = if (def.emissive || level == null) LightTexture.FULL_BRIGHT else lightAt(buf, i, level, view.camX + headX, view.camY + headY, view.camZ + headZ)
            val span = (def.length - skipFirst).coerceAtLeast(1)
            for (j in 0 until n) {
                val u = (j.toFloat() / span).coerceIn(0f, 1f)
                val px = points[j * 3]
                val py = points[j * 3 + 1]
                val pz = points[j * 3 + 2]
                val prev = if (j == 0) 0 else j - 1
                val next = if (j == n - 1) j else j + 1
                var tx = points[next * 3] - points[prev * 3]
                var ty = points[next * 3 + 1] - points[prev * 3 + 1]
                var tz = points[next * 3 + 2] - points[prev * 3 + 2]
                val tl = sqrt(tx * tx + ty * ty + tz * tz)
                if (tl < 1e-5f) {
                    tx = 0f; ty = 1f; tz = 0f
                } else {
                    tx /= tl; ty /= tl; tz /= tl
                }
                val cl = sqrt(px * px + py * py + pz * pz).coerceAtLeast(1e-4f)
                val vx = -px / cl
                val vy = -py / cl
                val vz = -pz / cl
                var sx = ty * vz - tz * vy
                var sy = tz * vx - tx * vz
                var sz = tx * vy - ty * vx
                val sl = sqrt(sx * sx + sy * sy + sz * sz)
                if (sl < 1e-5f) {
                    sx = 1f; sy = 0f; sz = 0f
                } else {
                    sx /= sl; sy /= sl; sz /= sl
                }
                val w = def.width * size * (widthLut?.sample(u) ?: 1f) * 0.5f
                widths[j] = w
                sides[j * 3] = sx * w
                sides[j * 3 + 1] = sy * w
                sides[j * 3 + 2] = sz * w
            }
            val du = sprite.u1 - sprite.u0
            val dv = sprite.v1 - sprite.v0
            for (j in 0 until n - 1) {
                val u0 = (j.toFloat() / span).coerceIn(0f, 1f)
                val u1 = ((j + 1).toFloat() / span).coerceIn(0f, 1f)
                if (widths[j] <= 0f && widths[j + 1] <= 0f) continue
                val a0 = (alpha * (alphaLut?.sample(u0) ?: 1f)).coerceIn(0f, 1f)
                val a1 = (alpha * (alphaLut?.sample(u1) ?: 1f)).coerceIn(0f, 1f)
                var r0 = r; var g0 = g; var b0 = b
                var r1 = r; var g1 = g; var b1 = b
                if (colorLut != null) {
                    r0 *= colorLut.r.sample(u0); g0 *= colorLut.g.sample(u0); b0 *= colorLut.b.sample(u0)
                    r1 *= colorLut.r.sample(u1); g1 *= colorLut.g.sample(u1); b1 *= colorLut.b.sample(u1)
                }
                val v0 = if (def.tile > 0f) sprite.v0 + dv * ((u0 * def.tile) % 1f) else sprite.v0 + dv * u0
                val v1 = if (def.tile > 0f) sprite.v0 + dv * ((u1 * def.tile) % 1f) else sprite.v0 + dv * u1
                val x0 = points[j * 3]; val y0 = points[j * 3 + 1]; val z0 = points[j * 3 + 2]
                val x1 = points[(j + 1) * 3]; val y1 = points[(j + 1) * 3 + 1]; val z1 = points[(j + 1) * 3 + 2]
                val s0x = sides[j * 3]; val s0y = sides[j * 3 + 1]; val s0z = sides[j * 3 + 2]
                val s1x = sides[(j + 1) * 3]; val s1y = sides[(j + 1) * 3 + 1]; val s1z = sides[(j + 1) * 3 + 2]
                vertex(builder, x0 - s0x, y0 - s0y, z0 - s0z, sprite.u0, v0, r0, g0, b0, a0, light)
                vertex(builder, x1 - s1x, y1 - s1y, z1 - s1z, sprite.u0, v1, r1, g1, b1, a1, light)
                vertex(builder, x1 + s1x, y1 + s1y, z1 + s1z, sprite.u0 + du, v1, r1, g1, b1, a1, light)
                vertex(builder, x0 + s0x, y0 + s0y, z0 + s0z, sprite.u0 + du, v0, r0, g0, b0, a0, light)
                quads++
            }
        }
        batches.vertices += quads * 4
    }

    private var lit = false

    private fun vertex(builder: BufferBuilder, x: Float, y: Float, z: Float, u: Float, v: Float, r: Float, g: Float, b: Float, a: Float, light: Int) {
        val entity = lit
        var nx = 0f
        var ny = 1f
        var nz = 0f
        if (entity) {
            val length = kotlin.math.sqrt(x * x + y * y + z * z)
            if (length > 1e-4f) {
                nx = -x / length
                ny = -y / length
                nz = -z / length
            }
        }
        VfxVertexWriter.vertex(
            builder, entity, x, y, z, u, v,
            (r.coerceIn(0f, 1f) * 255f).toInt(), (g.coerceIn(0f, 1f) * 255f).toInt(),
            (b.coerceIn(0f, 1f) * 255f).toInt(), (a * 255f).toInt(), light, nx, ny, nz,
        )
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

    companion object {
        private const val MAX_POINTS = 96

        fun parse(reader: VfxReader): RendererDef {
            val texture = reader.stringOrNull("texture")?.let { ResourceLocation.tryParse(it) ?: reader.fail("texture", "bad texture id '$it'") } ?: VfxAtlas.MISSING
            return TrailRendererDef(
                texture = texture,
                length = reader.int("length", 16).coerceIn(2, MAX_POINTS),
                every = reader.int("sample_every", 1).coerceAtLeast(1),
                width = reader.float("width", 0.2f).coerceAtLeast(0f),
                widthCurve = reader.curve("width_over_trail"),
                alphaCurve = reader.curve("alpha_over_trail"),
                gradient = reader.gradient("color_over_trail"),
                blend = reader.enum("blend", VfxBlend.ALPHA),
                emissive = reader.bool("emissive", false),
            soft = reader.float("soft", 0f),
            glow = reader.float("glow", 0f),
                linear = reader.string("filter", "linear") != "nearest",
                tile = reader.float("tile", 0f).coerceAtLeast(0f),
                useSize = reader.bool("use_size", true),
                minDistance = reader.float("min_distance", 0.01f).coerceAtLeast(0f),
            )
        }

        fun compile(def: RendererDef, ctx: EmitterCompileContext): ParticleRenderer {
            def as TrailRendererDef
            ctx.trailLength = maxOf(ctx.trailLength, def.length)
            ctx.trailEvery = def.every
            return TrailRenderer(
                def,
                def.widthCurve?.let { ctx.lut(it) },
                def.alphaCurve?.let { ctx.lut(it) },
                def.gradient?.let { ctx.gradient(it) },
            )
        }
    }
}
