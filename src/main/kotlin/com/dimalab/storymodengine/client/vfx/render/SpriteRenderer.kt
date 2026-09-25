package com.dimalab.storymodengine.client.vfx.render

import com.dimalab.storymodengine.client.vfx.compile.EmitterCompileContext
import com.dimalab.storymodengine.client.vfx.definition.RendererDef
import com.dimalab.storymodengine.client.vfx.definition.SimulationSpace
import com.dimalab.storymodengine.client.vfx.definition.VfxReader
import com.dimalab.storymodengine.client.vfx.sim.EmitterInstance
import com.dimalab.storymodengine.client.vfx.sim.ParticleBuffer
import com.mojang.blaze3d.vertex.BufferBuilder
import net.minecraft.client.renderer.LevelRenderer
import net.minecraft.client.renderer.LightTexture
import net.minecraft.core.BlockPos
import net.minecraft.resources.ResourceLocation
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

enum class SpriteAlign { CAMERA, VELOCITY, HORIZONTAL, AXIS }

data class SpriteRendererDef(
    val texture: ResourceLocation,
    val columns: Int = 1,
    val rows: Int = 1,
    val frames: Int = 1,
    val fps: Float = 0f,
    val randomStart: Boolean = false,
    val blend: VfxBlend = VfxBlend.ALPHA,
    val align: SpriteAlign = SpriteAlign.CAMERA,
    val stretch: Float = 0.1f,
    val emissive: Boolean = false,
    val linear: Boolean = true,
    val length: Float = 0f,
) : RendererDef {
    override val type: String = "sprite"
}

class SpriteRenderer(private val def: SpriteRendererDef) : ParticleRenderer {

    private val request = TextureRequest(def.texture, def.linear)
    private var sprite = VfxSprite(0, 0f, 0f, 1f, 1f)
    private var page = 0
    private val cursor = BlockPos.MutableBlockPos()
    private var order = IntArray(0)
    private var depth = FloatArray(0)

    override val textures: List<TextureRequest> = listOf(request)

    override val extent: Float get() = def.length

    override fun bind() {
        sprite = VfxAtlas.sprite(request)
        page = sprite.page
    }

    override fun render(emitter: EmitterInstance, buf: ParticleBuffer, view: VfxView, batches: VfxBatches) {
        val count = buf.count
        if (count == 0) return
        val builder = batches.builder(page, def.blend)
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
        val indices = if (emitter.def.sort && def.blend == VfxBlend.ALPHA) sortedIndices(buf, baseX, baseY, baseZ, partial) else null
        val frames = def.frames.coerceAtLeast(1)
        val du = (sprite.u1 - sprite.u0) / def.columns.coerceAtLeast(1)
        val dv = (sprite.v1 - sprite.v0) / def.rows.coerceAtLeast(1)
        val sizeCurve = appearance.sizeOverLife
        val colorCurve = appearance.colorOverLife
        val alphaCurve = appearance.alphaOverLife
        val level = view.level
        var drawn = 0
        for (n in 0 until count) {
            val i = indices?.get(n) ?: n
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
            var size = buf.size[i]
            if (sizeCurve != null) size *= sizeCurve.sample(t)
            if (size <= 0.0005f) continue
            val x = baseX + buf.px[i] + (buf.x[i] - buf.px[i]) * partial
            val y = baseY + buf.py[i] + (buf.y[i] - buf.py[i]) * partial
            val z = baseZ + buf.pz[i] + (buf.z[i] - buf.pz[i]) * partial
            val light = if (def.emissive || level == null) LightTexture.FULL_BRIGHT else lightAt(buf, i, level, view.camX + x, view.camY + y, view.camZ + z)
            val frame = if (frames <= 1) 0 else if (def.fps > 0f) {
                val start = if (def.randomStart) (buf.seed[i] * frames).toInt() else 0
                (floor(buf.age[i] * def.fps).toInt() + start) % frames
            } else {
                (t * frames).toInt().coerceAtMost(frames - 1)
            }
            val columns = def.columns.coerceAtLeast(1)
            val u0 = sprite.u0 + (frame % columns) * du
            val v0 = sprite.v0 + (frame / columns) * dv
            val u1 = u0 + du
            val v1 = v0 + dv
            val half = size * 0.5f
            val tall = if (def.length > 0f) def.length * 0.5f else half
            val cr = (r.coerceIn(0f, 1f) * 255f).toInt()
            val cg = (g.coerceIn(0f, 1f) * 255f).toInt()
            val cb = (b.coerceIn(0f, 1f) * 255f).toInt()
            val ca = (alpha.coerceIn(0f, 1f) * 255f).toInt()
            when (def.align) {
                SpriteAlign.CAMERA -> {
                    val angle = buf.prot[i] + (buf.rot[i] - buf.prot[i]) * partial
                    val c = cos(angle)
                    val s = sin(angle)
                    val rx = view.rightX * c + view.upX * s
                    val ry = view.rightY * c + view.upY * s
                    val rz = view.rightZ * c + view.upZ * s
                    val ux = -view.rightX * s + view.upX * c
                    val uy = -view.rightY * s + view.upY * c
                    val uz = -view.rightZ * s + view.upZ * c
                    quad(builder, x, y, z, rx * half, ry * half, rz * half, ux * tall, uy * tall, uz * tall, u0, v0, u1, v1, cr, cg, cb, ca, light)
                }
                SpriteAlign.VELOCITY -> {
                    val vx = buf.vx[i]
                    val vy = buf.vy[i]
                    val vz = buf.vz[i]
                    val speed = sqrt(vx * vx + vy * vy + vz * vz)
                    val lenCam = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-4f)
                    if (speed < 1e-4f) {
                        quad(builder, x, y, z, view.rightX * half, view.rightY * half, view.rightZ * half, view.upX * half, view.upY * half, view.upZ * half, u0, v0, u1, v1, cr, cg, cb, ca, light)
                    } else {
                        val dx = vx / speed
                        val dy = vy / speed
                        val dz = vz / speed
                        val tx = -x / lenCam
                        val ty = -y / lenCam
                        val tz = -z / lenCam
                        var sx = dy * tz - dz * ty
                        var sy = dz * tx - dx * tz
                        var sz = dx * ty - dy * tx
                        val sl = sqrt(sx * sx + sy * sy + sz * sz).coerceAtLeast(1e-4f)
                        sx /= sl; sy /= sl; sz /= sl
                        val length = (size + speed * def.stretch) * 0.5f
                        quad(builder, x, y, z, sx * half, sy * half, sz * half, dx * length, dy * length, dz * length, u0, v0, u1, v1, cr, cg, cb, ca, light)
                    }
                }
                SpriteAlign.HORIZONTAL -> {
                    val angle = buf.prot[i] + (buf.rot[i] - buf.prot[i]) * partial
                    val c = cos(angle) * half
                    val s = sin(angle) * half
                    quad(builder, x, y, z, c, 0f, s, -s, 0f, c, u0, v0, u1, v1, cr, cg, cb, ca, light)
                }
                SpriteAlign.AXIS -> {
                    val lenCam = sqrt(x * x + z * z).coerceAtLeast(1e-4f)
                    val sx = -z / lenCam
                    val sz = x / lenCam
                    quad(builder, x, y, z, sx * half, 0f, sz * half, 0f, tall, 0f, u0, v0, u1, v1, cr, cg, cb, ca, light)
                }
            }
            drawn++
        }
        batches.vertices += drawn * 4
    }

    private fun quad(
        builder: BufferBuilder,
        x: Float, y: Float, z: Float,
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float,
        u0: Float, v0: Float, u1: Float, v1: Float,
        r: Int, g: Int, b: Int, a: Int, light: Int,
    ) {
        builder.vertex((x - ax - bx).toDouble(), (y - ay - by).toDouble(), (z - az - bz).toDouble()).uv(u0, v1).color(r, g, b, a).uv2(light).endVertex()
        builder.vertex((x - ax + bx).toDouble(), (y - ay + by).toDouble(), (z - az + bz).toDouble()).uv(u0, v0).color(r, g, b, a).uv2(light).endVertex()
        builder.vertex((x + ax + bx).toDouble(), (y + ay + by).toDouble(), (z + az + bz).toDouble()).uv(u1, v0).color(r, g, b, a).uv2(light).endVertex()
        builder.vertex((x + ax - bx).toDouble(), (y + ay - by).toDouble(), (z + az - bz).toDouble()).uv(u1, v1).color(r, g, b, a).uv2(light).endVertex()
    }

    private fun lightAt(buf: ParticleBuffer, i: Int, level: net.minecraft.world.level.Level, wx: Double, wy: Double, wz: Double): Int {
        val age = buf.age[i]
        if (buf.lightAge[i] >= 0f && age - buf.lightAge[i] < LIGHT_REFRESH) return buf.light[i]
        cursor.set(floor(wx).toInt(), floor(wy).toInt(), floor(wz).toInt())
        val light = LevelRenderer.getLightColor(level, cursor)
        buf.light[i] = light
        buf.lightAge[i] = age
        return light
    }

    private fun sortedIndices(buf: ParticleBuffer, bx: Float, by: Float, bz: Float, partial: Float): IntArray {
        val n = buf.count
        if (order.size < n) {
            order = IntArray(n * 2)
            depth = FloatArray(n * 2)
        }
        for (i in 0 until n) {
            val x = bx + buf.x[i]
            val y = by + buf.y[i]
            val z = bz + buf.z[i]
            order[i] = i
            depth[i] = x * x + y * y + z * z
        }
        sort(0, n - 1)
        return order
    }

    private fun sort(lo: Int, hi: Int) {
        if (lo >= hi) return
        if (hi - lo < 16) {
            for (i in lo + 1..hi) {
                val key = order[i]
                val d = depth[key]
                var j = i - 1
                while (j >= lo && depth[order[j]] < d) {
                    order[j + 1] = order[j]
                    j--
                }
                order[j + 1] = key
            }
            return
        }
        val pivot = depth[order[(lo + hi) ushr 1]]
        var i = lo
        var j = hi
        while (i <= j) {
            while (depth[order[i]] > pivot) i++
            while (depth[order[j]] < pivot) j--
            if (i <= j) {
                val tmp = order[i]; order[i] = order[j]; order[j] = tmp
                i++; j--
            }
        }
        sort(lo, j)
        sort(i, hi)
    }

    companion object {
        private const val LIGHT_REFRESH = 0.25f

        fun parse(reader: VfxReader): RendererDef {
            val texture = reader.stringOrNull("texture")?.let { ResourceLocation.tryParse(it) ?: reader.fail("texture", "bad texture id '$it'") } ?: VfxAtlas.MISSING
            var columns = 1
            var rows = 1
            if (reader.has("flipbook")) {
                val book = reader.obj.get("flipbook")
                if (book.isJsonArray && book.asJsonArray.size() == 2) {
                    columns = book.asJsonArray[0].asInt
                    rows = book.asJsonArray[1].asInt
                } else {
                    val flip = reader.obj("flipbook")!!
                    columns = flip.int("columns", 1)
                    rows = flip.int("rows", 1)
                }
            }
            val frames = reader.int("frames", columns * rows)
            return SpriteRendererDef(
                texture = texture,
                columns = columns,
                rows = rows,
                frames = frames,
                fps = reader.float("fps", 0f),
                randomStart = reader.bool("random_start", false),
                blend = reader.enum("blend", VfxBlend.ALPHA),
                align = reader.enum("align", SpriteAlign.CAMERA),
                stretch = reader.float("stretch", 0.1f),
                emissive = reader.bool("emissive", false),
                linear = reader.string("filter", "linear") != "nearest",
                length = reader.float("length", 0f).coerceAtLeast(0f),
            )
        }

        fun compile(def: RendererDef, ctx: EmitterCompileContext): ParticleRenderer {
            def as SpriteRendererDef
            if (def.columns < 1 || def.rows < 1) ctx.fail("renderer.flipbook", "columns and rows must be ≥ 1")
            if (def.frames > def.columns * def.rows) ctx.fail("renderer.frames", "${def.frames} frames do not fit a ${def.columns}×${def.rows} flipbook")
            return SpriteRenderer(def)
        }
    }
}
