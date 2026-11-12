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
    val soft: Float = 0f,
    val glow: Float = 0f,
    val linear: Boolean = true,
    val length: Float = 0f,
    val frameBlend: Boolean = false,
    val frameBlendDistance: Float = 48f,
    val castShadow: Boolean = true,
) : RendererDef {
    override val type: String = "sprite"
}

class SpriteRenderer(val def: SpriteRendererDef) : ParticleRenderer {

    private val request = TextureRequest(def.texture, def.linear)
    private var sprite = VfxSprite(0, 0f, 0f, 0f, 0f)
    private var page = 0
    private var generation = -1
    private val cursor = BlockPos.MutableBlockPos()
    private var order = IntArray(0)
    private var depth = FloatArray(0)

    override val textures: List<TextureRequest> = listOf(request)

    override val extent: Float get() = def.length

    fun castsShadow(): Boolean = def.castShadow && def.blend == VfxBlend.ALPHA && !def.emissive

    override fun bind() {
        sprite = VfxAtlas.sprite(request)
        page = sprite.page
        generation = VfxAtlas.generation
    }

    private fun resolve() {
        if (generation != VfxAtlas.generation) bind()
    }

    fun gpuSprite(): VfxSprite {
        resolve()
        return sprite
    }

    override fun render(emitter: EmitterInstance, buf: ParticleBuffer, view: VfxView, batches: VfxBatches) {
        val count = buf.count
        if (count == 0) return
        resolve()
        val lit = emitter.def.shaded
        val entityPath = lit && (VfxShadowPass.active || VfxShaderPath.entityPath(def.blend))
        val builder = batches.builder(page, def.blend, def.soft, def.glow, entityPath)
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
        val softFallback = VfxSoftFallback.active(def.soft) && level != null
        val blending = def.frameBlend && frames > 1 && !VfxShadowPass.active && effect.distance <= def.frameBlendDistance
        val packLit = entityPath && com.dimalab.storymodengine.client.model.IrisCompat.isShaderPackActive()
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
            if (VfxShadowPass.active) alpha *= VfxShadowPass.density
            if (alpha <= 0.004f) continue
            var size = buf.size[i]
            if (sizeCurve != null) size *= sizeCurve.sample(t)
            if (size <= 0.0005f) continue
            val x = baseX + buf.px[i] + (buf.x[i] - buf.px[i]) * partial
            val y = baseY + buf.py[i] + (buf.y[i] - buf.py[i]) * partial
            val z = baseZ + buf.pz[i] + (buf.z[i] - buf.pz[i]) * partial
            val light = if (def.emissive || level == null) LightTexture.FULL_BRIGHT else lightAt(buf, i, level, view.camX + x, view.camY + y, view.camZ + z)
            val shade = if (packLit) 1f else buf.shade[i]
            val columns = def.columns.coerceAtLeast(1)
            val cycling = def.fps > 0f
            var position = 0f
            if (frames > 1) {
                position = if (cycling) {
                    val start = if (def.randomStart) (buf.seed[i] * frames).toInt() else 0
                    buf.age[i] * def.fps + start
                } else {
                    t * frames
                }
            }
            var frameA = 0
            var frameB = 0
            var mix = 0f
            if (frames > 1) {
                if (blending) {
                    val base = floor(position)
                    val f = position - base
                    mix = f * f * (3f - 2f * f)
                    val index = base.toInt()
                    if (cycling) {
                        frameA = Math.floorMod(index, frames)
                        frameB = Math.floorMod(index + 1, frames)
                    } else {
                        frameA = index.coerceIn(0, frames - 1)
                        frameB = (index + 1).coerceAtMost(frames - 1)
                    }
                    if (frameB == frameA) mix = 0f
                } else {
                    frameA = if (cycling) Math.floorMod(position.toInt(), frames) else position.toInt().coerceAtMost(frames - 1)
                    frameB = frameA
                }
            }
            val half = size * 0.5f
            val tall = if (def.length > 0f) def.length * 0.5f else half
            val cr = ((r * shade).coerceIn(0f, 1f) * 255f).toInt()
            val cg = ((g * shade).coerceIn(0f, 1f) * 255f).toInt()
            val cb = ((b * shade).coerceIn(0f, 1f) * 255f).toInt()
            var axX = 0f; var axY = 0f; var axZ = 0f
            var byX = 0f; var byY = 0f; var byZ = 0f
            when (def.align) {
                SpriteAlign.CAMERA -> {
                    val angle = buf.prot[i] + (buf.rot[i] - buf.prot[i]) * partial
                    val c = cos(angle)
                    val s = sin(angle)
                    axX = (view.rightX * c + view.upX * s) * half
                    axY = (view.rightY * c + view.upY * s) * half
                    axZ = (view.rightZ * c + view.upZ * s) * half
                    byX = (-view.rightX * s + view.upX * c) * tall
                    byY = (-view.rightY * s + view.upY * c) * tall
                    byZ = (-view.rightZ * s + view.upZ * c) * tall
                }
                SpriteAlign.VELOCITY -> {
                    val vx = buf.vx[i]
                    val vy = buf.vy[i]
                    val vz = buf.vz[i]
                    val speed = sqrt(vx * vx + vy * vy + vz * vz)
                    if (speed < 1e-4f) {
                        axX = view.rightX * half; axY = view.rightY * half; axZ = view.rightZ * half
                        byX = view.upX * half; byY = view.upY * half; byZ = view.upZ * half
                    } else {
                        val lenCam = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-4f)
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
                        axX = sx * half; axY = sy * half; axZ = sz * half
                        byX = dx * length; byY = dy * length; byZ = dz * length
                    }
                }
                SpriteAlign.HORIZONTAL -> {
                    val angle = buf.prot[i] + (buf.rot[i] - buf.prot[i]) * partial
                    val c = cos(angle) * half
                    val s = sin(angle) * half
                    axX = c; axY = 0f; axZ = s
                    byX = -s; byY = 0f; byZ = c
                }
                SpriteAlign.AXIS -> {
                    val lenCam = sqrt(x * x + z * z).coerceAtLeast(1e-4f)
                    axX = -z / lenCam * half; axY = 0f; axZ = x / lenCam * half
                    byX = 0f; byY = tall; byZ = 0f
                }
            }
            val nx = buf.nx[i]
            val ny = buf.ny[i]
            val nz = buf.nz[i]
            val softDistance = def.soft.coerceAtMost(4f)
            val tessellate = softFallback && VfxSoftFallback.nearGeometry(
                buf, i, level!!, view.camX, view.camY, view.camZ,
                x, y, z, axX, axY, axZ, byX, byY, byZ, softDistance,
            )
            val alphaA = if (mix > 0f) alpha * (1f - mix) else alpha
            if (alphaA > 0.004f) {
                val u0 = sprite.u0 + (frameA % columns) * du
                val v0 = sprite.v0 + (frameA / columns) * dv
                drawn += emit(builder, entityPath, tessellate, level, view, x, y, z, axX, axY, axZ, byX, byY, byZ, u0, v0, u0 + du, v0 + dv, cr, cg, cb, alphaA, light, nx, ny, nz, softDistance)
            }
            if (mix > 0f && frameB != frameA) {
                val alphaB = alpha * mix
                if (alphaB > 0.004f) {
                    val u0 = sprite.u0 + (frameB % columns) * du
                    val v0 = sprite.v0 + (frameB / columns) * dv
                    drawn += emit(builder, entityPath, tessellate, level, view, x, y, z, axX, axY, axZ, byX, byY, byZ, u0, v0, u0 + du, v0 + dv, cr, cg, cb, alphaB, light, nx, ny, nz, softDistance)
                }
            }
        }
        batches.vertices += drawn * 4
    }

    private fun emit(
        builder: com.mojang.blaze3d.vertex.BufferBuilder,
        entity: Boolean,
        tessellate: Boolean,
        level: net.minecraft.world.level.Level?,
        view: VfxView,
        x: Float, y: Float, z: Float,
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float,
        u0: Float, v0: Float, u1: Float, v1: Float,
        r: Int, g: Int, b: Int, alpha: Float,
        light: Int,
        nx: Float, ny: Float, nz: Float,
        softDistance: Float,
    ): Int {
        if (tessellate && level != null) {
            return VfxSoftFallback.grid(
                builder, entity, level, view.camX, view.camY, view.camZ,
                x, y, z, ax, ay, az, bx, by, bz, u0, v0, u1, v1, r, g, b, alpha, light, nx, ny, nz, softDistance,
            )
        }
        VfxVertexWriter.quad(
            builder, entity, x, y, z, ax, ay, az, bx, by, bz,
            u0, v0, u1, v1, r, g, b, (alpha.coerceIn(0f, 1f) * 255f).toInt(), light, nx, ny, nz,
        )
        return 1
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
            if (reader.has("columns")) columns = reader.int("columns", columns)
            if (reader.has("rows")) rows = reader.int("rows", rows)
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
            soft = reader.float("soft", 0f),
            glow = reader.float("glow", 0f),
                linear = reader.string("filter", "linear") != "nearest",
                length = reader.float("length", 0f).coerceAtLeast(0f),
                frameBlend = reader.bool("frame_blend", false),
                frameBlendDistance = reader.float("frame_blend_distance", 48f).coerceAtLeast(0f),
                castShadow = reader.bool("cast_shadow", true),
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
