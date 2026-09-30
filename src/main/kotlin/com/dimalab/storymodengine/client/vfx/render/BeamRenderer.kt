package com.dimalab.storymodengine.client.vfx.render

import com.dimalab.storymodengine.client.vfx.compile.EmitterCompileContext
import com.dimalab.storymodengine.client.vfx.definition.CurveKey
import com.dimalab.storymodengine.client.vfx.definition.RendererDef
import com.dimalab.storymodengine.client.vfx.definition.SimulationSpace
import com.dimalab.storymodengine.client.vfx.definition.VfxReader
import com.dimalab.storymodengine.client.vfx.ir.ColorLut
import com.dimalab.storymodengine.client.vfx.ir.FloatLut
import com.dimalab.storymodengine.client.vfx.sim.EmitterInstance
import com.dimalab.storymodengine.client.vfx.sim.ParticleBuffer
import com.dimalab.storymodengine.client.vfx.sim.ValueNoise
import com.mojang.blaze3d.vertex.BufferBuilder
import net.minecraft.client.renderer.LightTexture
import net.minecraft.resources.ResourceLocation
import kotlin.math.floor
import kotlin.math.sqrt

enum class BeamTargetMode { TARGET, VELOCITY, OFFSET }

data class BeamRendererDef(
    val texture: ResourceLocation,
    val mode: BeamTargetMode,
    val offsetX: Float,
    val offsetY: Float,
    val offsetZ: Float,
    val length: Float,
    val segments: Int,
    val width: Float,
    val widthCurve: List<CurveKey>?,
    val alphaCurve: List<CurveKey>?,
    val gradient: List<com.dimalab.storymodengine.client.vfx.definition.GradientKey>?,
    val jitter: Float,
    val jitterSpeed: Float,
    val jitterFrequency: Float,
    val arc: Float,
    val blend: VfxBlend,
    val emissive: Boolean,
    val soft: Float = 0f,
    val glow: Float = 0f,
    val linear: Boolean,
    val columns: Int,
    val rows: Int,
    val frames: Int,
    val fps: Float,
    val tile: Float,
    val scroll: Float,
    val useSize: Boolean,
) : RendererDef {
    override val type: String = "beam"
}

class BeamRenderer(
    private val def: BeamRendererDef,
    private val widthLut: FloatLut?,
    private val alphaLut: FloatLut?,
    private val colorLut: ColorLut?,
) : ParticleRenderer {

    private val request = TextureRequest(def.texture, def.linear)
    private var sprite = VfxSprite(0, 0f, 0f, 0f, 0f)
    private var page = 0
    private var generation = -1
    private val cursor = net.minecraft.core.BlockPos.MutableBlockPos()

    override val textures: List<TextureRequest> = listOf(request)

    override val extent: Float get() = def.length * 2f + def.width * 2f

    override fun bind() {
        sprite = VfxAtlas.sprite(request)
        page = sprite.page
        generation = VfxAtlas.generation
    }

    private fun resolve() {
        if (generation != VfxAtlas.generation) bind()
    }

    override fun render(emitter: EmitterInstance, buf: ParticleBuffer, view: VfxView, batches: VfxBatches) {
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
        var targetX = 0f
        var targetY = 0f
        var targetZ = 0f
        var hasTarget = false
        if (def.mode == BeamTargetMode.TARGET && effect.hasTarget) {
            targetX = ((effect.prevTargetX + (effect.targetX - effect.prevTargetX) * partial) - view.camX).toFloat()
            targetY = ((effect.prevTargetY + (effect.targetY - effect.prevTargetY) * partial) - view.camY).toFloat()
            targetZ = ((effect.prevTargetZ + (effect.targetZ - effect.prevTargetZ) * partial) - view.camZ).toFloat()
            hasTarget = true
        }
        val segments = def.segments
        val sizeCurve = appearance.sizeOverLife
        val colorCurve = appearance.colorOverLife
        val alphaCurve = appearance.alphaOverLife
        val time = effect.time + partial * view.step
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
            val sx = baseX + buf.px[i] + (buf.x[i] - buf.px[i]) * partial
            val sy = baseY + buf.py[i] + (buf.y[i] - buf.py[i]) * partial
            val sz = baseZ + buf.pz[i] + (buf.z[i] - buf.pz[i]) * partial
            var ex: Float
            var ey: Float
            var ez: Float
            when {
                def.mode == BeamTargetMode.TARGET && hasTarget -> {
                    ex = targetX; ey = targetY; ez = targetZ
                }
                def.mode == BeamTargetMode.VELOCITY -> {
                    val vx = buf.vx[i]
                    val vy = buf.vy[i]
                    val vz = buf.vz[i]
                    val speed = sqrt(vx * vx + vy * vy + vz * vz)
                    if (speed < 1e-4f) continue
                    ex = sx + vx / speed * def.length
                    ey = sy + vy / speed * def.length
                    ez = sz + vz / speed * def.length
                }
                else -> {
                    ex = sx + def.offsetX
                    ey = sy + def.offsetY
                    ez = sz + def.offsetZ
                }
            }
            var dx = ex - sx
            var dy = ey - sy
            var dz = ez - sz
            val beamLength = sqrt(dx * dx + dy * dy + dz * dz)
            if (beamLength < 1e-4f) continue
            dx /= beamLength; dy /= beamLength; dz /= beamLength
            var ux = 0f
            var uy = 1f
            var uz = 0f
            if (kotlin.math.abs(dy) > 0.99f) {
                ux = 1f; uy = 0f
            }
            var ax = dy * uz - dz * uy
            var ay = dz * ux - dx * uz
            var az = dx * uy - dy * ux
            val al = sqrt(ax * ax + ay * ay + az * az).coerceAtLeast(1e-5f)
            ax /= al; ay /= al; az /= al
            val bx = dy * az - dz * ay
            val by = dz * ax - dx * az
            val bz = dx * ay - dy * ax
            val seedOffset = buf.seed[i] * 97f
            val frames = def.frames.coerceAtLeast(1)
            val frame = if (frames <= 1) 0 else if (def.fps > 0f) (floor(buf.age[i] * def.fps).toInt() + (buf.seed[i] * frames).toInt()) % frames else (t * frames).toInt().coerceAtMost(frames - 1)
            val columns = def.columns.coerceAtLeast(1)
            val du = (sprite.u1 - sprite.u0) / columns
            val dv = (sprite.v1 - sprite.v0) / def.rows.coerceAtLeast(1)
            val fu0 = sprite.u0 + (frame % columns) * du
            val fv0 = sprite.v0 + (frame / columns) * dv
            val light = if (def.emissive || view.level == null) LightTexture.FULL_BRIGHT else lightAt(buf, i, view.level!!, view.camX + sx, view.camY + sy, view.camZ + sz)
            var prevX = 0f
            var prevY = 0f
            var prevZ = 0f
            var prevSideX = 0f
            var prevSideY = 0f
            var prevSideZ = 0f
            var prevV = 0f
            var prevAlpha = 0f
            var prevR = 0f
            var prevG = 0f
            var prevB = 0f
            for (s in 0..segments) {
                val u = s.toFloat() / segments
                var px = sx + dx * beamLength * u
                var py = sy + dy * beamLength * u
                var pz = sz + dz * beamLength * u
                if (def.jitter > 0f && s in 1 until segments) {
                    val envelope = 1f - kotlin.math.abs(u * 2f - 1f)
                    val n1 = ValueNoise.sample(s * def.jitterFrequency, time * def.jitterSpeed, seedOffset) * 2f - 1f
                    val n2 = ValueNoise.sample(seedOffset, s * def.jitterFrequency, time * def.jitterSpeed + 13f) * 2f - 1f
                    val amount = def.jitter * envelope
                    px += (ax * n1 + bx * n2) * amount
                    py += (ay * n1 + by * n2) * amount
                    pz += (az * n1 + bz * n2) * amount
                }
                if (def.arc != 0f) py -= def.arc * 4f * u * (1f - u)
                val cl = sqrt(px * px + py * py + pz * pz).coerceAtLeast(1e-4f)
                val tcx = -px / cl
                val tcy = -py / cl
                val tcz = -pz / cl
                var sidex = dy * tcz - dz * tcy
                var sidey = dz * tcx - dx * tcz
                var sidez = dx * tcy - dy * tcx
                val sl = sqrt(sidex * sidex + sidey * sidey + sidez * sidez)
                if (sl < 1e-5f) {
                    sidex = ax; sidey = ay; sidez = az
                } else {
                    sidex /= sl; sidey /= sl; sidez /= sl
                }
                val w = def.width * size * (widthLut?.sample(u) ?: 1f) * 0.5f
                sidex *= w; sidey *= w; sidez *= w
                val a = (alpha * (alphaLut?.sample(u) ?: 1f)).coerceIn(0f, 1f)
                var cr = r
                var cg = g
                var cb = b
                if (colorLut != null) {
                    cr *= colorLut.r.sample(u)
                    cg *= colorLut.g.sample(u)
                    cb *= colorLut.b.sample(u)
                }
                val along = if (def.tile > 0f) (u * beamLength / def.tile + time * def.scroll) % 1f else u
                val v = fv0 + dv * along
                if (s > 0) {
                    vertex(builder, prevX - prevSideX, prevY - prevSideY, prevZ - prevSideZ, fu0, prevV, prevR, prevG, prevB, prevAlpha, light)
                    vertex(builder, px - sidex, py - sidey, pz - sidez, fu0, v, cr, cg, cb, a, light)
                    vertex(builder, px + sidex, py + sidey, pz + sidez, fu0 + du, v, cr, cg, cb, a, light)
                    vertex(builder, prevX + prevSideX, prevY + prevSideY, prevZ + prevSideZ, fu0 + du, prevV, prevR, prevG, prevB, prevAlpha, light)
                    quads++
                }
                prevX = px; prevY = py; prevZ = pz
                prevSideX = sidex; prevSideY = sidey; prevSideZ = sidez
                prevV = v
                prevAlpha = a
                prevR = cr; prevG = cg; prevB = cb
            }
        }
        batches.vertices += quads * 4
    }

    private fun lightAt(buf: ParticleBuffer, i: Int, level: net.minecraft.world.level.Level, wx: Double, wy: Double, wz: Double): Int {
        val age = buf.age[i]
        if (buf.lightAge[i] >= 0f && age - buf.lightAge[i] < 0.25f) return buf.light[i]
        cursor.set(floor(wx).toInt(), floor(wy).toInt(), floor(wz).toInt())
        val light = net.minecraft.client.renderer.LevelRenderer.getLightColor(level, cursor)
        buf.light[i] = light
        buf.lightAge[i] = age
        return light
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

    companion object {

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
            var mode = BeamTargetMode.TARGET
            var ox = 0f
            var oy = 0f
            var oz = 0f
            val to = reader.obj.get("to")
            if (to != null && !to.isJsonNull) {
                if (to.isJsonArray) {
                    mode = BeamTargetMode.OFFSET
                    ox = to.asJsonArray[0].asFloat
                    oy = to.asJsonArray[1].asFloat
                    oz = to.asJsonArray[2].asFloat
                } else {
                    mode = reader.enum("to", BeamTargetMode.TARGET)
                }
            }
            return BeamRendererDef(
                texture = texture,
                mode = mode,
                offsetX = ox,
                offsetY = oy,
                offsetZ = oz,
                length = reader.float("length", 16f),
                segments = reader.int("segments", 12).coerceIn(1, 128),
                width = reader.float("width", 0.4f).coerceAtLeast(0f),
                widthCurve = reader.curve("width_over_beam"),
                alphaCurve = reader.curve("alpha_over_beam"),
                gradient = reader.gradient("color_over_beam"),
                jitter = reader.float("jitter", 0f).coerceAtLeast(0f),
                jitterSpeed = reader.float("jitter_speed", 6f),
                jitterFrequency = reader.float("jitter_frequency", 1.3f),
                arc = reader.float("arc", 0f),
                blend = reader.enum("blend", VfxBlend.ADDITIVE),
                emissive = reader.bool("emissive", true),
            soft = reader.float("soft", 0f),
            glow = reader.float("glow", 0f),
                linear = reader.string("filter", "linear") != "nearest",
                columns = columns,
                rows = rows,
                frames = reader.int("frames", columns * rows),
                fps = reader.float("fps", 0f),
                tile = reader.float("tile", 0f).coerceAtLeast(0f),
                scroll = reader.float("scroll", 0f),
                useSize = reader.bool("use_size", true),
            )
        }

        fun compile(def: RendererDef, ctx: EmitterCompileContext): ParticleRenderer {
            def as BeamRendererDef
            if (def.frames > def.columns * def.rows) ctx.fail("renderer.frames", "${def.frames} frames do not fit a ${def.columns}×${def.rows} flipbook")
            return BeamRenderer(def, def.widthCurve?.let { ctx.lut(it) }, def.alphaCurve?.let { ctx.lut(it) }, def.gradient?.let { ctx.gradient(it) })
        }
    }
}
