package com.dimalab.storymodengine.client.vfx.sim

import com.dimalab.storymodengine.client.vfx.compile.EmitterCompileContext
import com.dimalab.storymodengine.client.vfx.definition.CurveKey
import com.dimalab.storymodengine.client.vfx.definition.GradientKey
import com.dimalab.storymodengine.client.vfx.definition.ModuleDef
import com.dimalab.storymodengine.client.vfx.definition.ScalarDef
import com.dimalab.storymodengine.client.vfx.definition.SimulationSpace
import com.dimalab.storymodengine.client.vfx.definition.VectorDef
import com.dimalab.storymodengine.client.vfx.definition.VfxReader
import com.dimalab.storymodengine.client.vfx.ir.ScalarIR
import com.dimalab.storymodengine.client.vfx.ir.VectorIR
import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sqrt

enum class ModulePhase { INIT, UPDATE, POST }

interface ParticleModule {
    val phase: ModulePhase
    fun init(emitter: EmitterInstance, buf: ParticleBuffer, from: Int, to: Int) {}
    fun update(emitter: EmitterInstance, buf: ParticleBuffer, dt: Float) {}
}

class ModuleType(
    val name: String,
    val parse: (VfxReader) -> ModuleDef,
    val compile: (ModuleDef, EmitterCompileContext) -> ParticleModule?,
)

object VfxModules {

    private val types = LinkedHashMap<String, ModuleType>()

    fun register(type: ModuleType) {
        types[type.name] = type
    }

    fun get(name: String): ModuleType? = types[name]

    fun names(): Collection<String> = types.keys

    init {
        register(ModuleType("sub_emitter", {
            SubEmitterDef(
                it.stringOrNull("emitter") ?: it.fail("emitter", "a sub emitter needs the name of the target emitter"),
                it.scalar("rate", ScalarDef.Constant(0f)),
                it.float("inherit", 0f),
                it.int("burst", 0),
                it.int("max_per_step", 4).coerceIn(1, 64),
                it.float("spacing", 0f).coerceAtLeast(0f),
            )
        }) { def, ctx ->
            def as SubEmitterDef
            SubEmitterModule(def.target, ctx.scalar(def.rate), def.inherit, def.burst, def.maxPerStep, def.spacing)
        })
        register(ModuleType("gravity", { GravityDef(it.scalar("strength", ScalarDef.Constant(9.8f))) }) { def, ctx ->
            GravityModule(ctx.scalar((def as GravityDef).strength))
        })
        register(ModuleType("acceleration", { AccelerationDef(it.vector("value", VectorDef.ZERO)) }) { def, ctx ->
            AccelerationModule(ctx.vector((def as AccelerationDef).value))
        })
        register(ModuleType("drag", { DragDef(it.scalar("amount", ScalarDef.Constant(1f))) }) { def, ctx ->
            DragModule(ctx.scalar((def as DragDef).amount))
        })
        register(ModuleType("orbit", {
            OrbitDef(it.scalar("speed", ScalarDef.Constant(2f)), it.scalar("radius", ScalarDef.Constant(-1f)), it.float("pull", 2f))
        }) { def, ctx ->
            def as OrbitDef
            OrbitModule(ctx.scalar(def.speed), ctx.scalar(def.radius), def.pull)
        })
        register(ModuleType("noise", {
            NoiseDef(it.scalar("strength", ScalarDef.Constant(1f)), it.float("frequency", 0.8f), it.float("speed", 0.6f))
        }) { def, ctx ->
            def as NoiseDef
            NoiseModule(ctx.scalar(def.strength), def.frequency, def.speed)
        })
        register(ModuleType("curl_noise", {
            CurlNoiseDef(
                it.scalar("strength", ScalarDef.Constant(1f)),
                it.float("frequency", 0.4f),
                it.float("speed", 0.3f),
                it.int("octaves", 2).coerceIn(1, 4),
            )
        }) { def, ctx ->
            def as CurlNoiseDef
            CurlNoiseModule(ctx.scalar(def.strength), def.frequency, def.speed, def.octaves)
        })
        register(ModuleType("smoke_shading", {
            SmokeShadingDef(
                it.float("ambient", 0.35f),
                it.float("rim", 0.5f),
                it.float("sun", 0.45f),
                it.scalarOrNull("radius"),
                it.float("response", 6f),
                it.floats("light"),
                it.float("normal_strength", 0.5f).coerceIn(0f, 1f),
            )
        }) { def, ctx ->
            def as SmokeShadingDef
            ctx.markShaded()
            val hasLight = def.light.size >= 3
            SmokeShadingModule(
                def.ambient, def.rim, def.sun, def.radius?.let { ctx.scalar(it) }, def.response,
                if (hasLight) def.light[0] else 0f,
                if (hasLight) def.light[1] else 1f,
                if (hasLight) def.light[2] else 0f,
                !hasLight,
                def.normalStrength,
            )
        })
        register(ModuleType("rotation", {
            RotationDef(it.scalarOrNull("angle"), it.scalarOrNull("speed"), it.bool("random_direction", false))
        }) { def, ctx ->
            def as RotationDef
            RotationModule(def.angle?.let { ctx.scalar(it) }, def.speed?.let { ctx.scalar(it) }, def.randomDirection)
        })
        register(ModuleType("collision", {
            CollisionDef(
                it.enum("mode", CollisionMode.BOUNCE), it.float("bounce", 0.4f), it.float("friction", 0.7f),
                it.int("every", 1).coerceAtLeast(1),
            )
        }) { def, ctx ->
            ctx.markCollision()
            CollisionModule(def as CollisionDef)
        })
        register(ModuleType("color_by_height", {
            ColorByHeightDef(
                it.color("from", com.dimalab.storymodengine.client.vfx.definition.ColorDef.WHITE),
                it.color("to", com.dimalab.storymodengine.client.vfx.definition.ColorDef.WHITE),
                it.scalar("height", ScalarDef.Constant(1f)),
                it.float("offset", 0f),
            )
        }) { def, ctx ->
            def as ColorByHeightDef
            ColorByHeightModule(ctx.color(def.from), ctx.color(def.to), ctx.scalar(def.height), def.offset)
        })
        register(ModuleType("size_over_life", { CurveModuleDef("size_over_life", it.curve("curve") ?: it.fail("curve", "required")) }) { def, ctx ->
            ctx.sizeOverLife = ctx.lut((def as CurveModuleDef).keys)
            null
        })
        register(ModuleType("alpha_over_life", { CurveModuleDef("alpha_over_life", it.curve("curve") ?: it.fail("curve", "required")) }) { def, ctx ->
            ctx.alphaOverLife = ctx.lut((def as CurveModuleDef).keys)
            null
        })
        register(ModuleType("velocity_over_life", { CurveModuleDef("velocity_over_life", it.curve("curve") ?: it.fail("curve", "required")) }) { def, ctx ->
            ctx.speedOverLife = ctx.lut((def as CurveModuleDef).keys)
            null
        })
        register(ModuleType("color_over_life", { GradientModuleDef(it.gradient("gradient") ?: it.fail("gradient", "required")) }) { def, ctx ->
            ctx.colorOverLife = ctx.gradient((def as GradientModuleDef).keys)
            null
        })
        MotionModules.register()
    }
}

data class GravityDef(val strength: ScalarDef) : ModuleDef { override val type = "gravity" }
data class AccelerationDef(val value: VectorDef) : ModuleDef { override val type = "acceleration" }
data class DragDef(val amount: ScalarDef) : ModuleDef { override val type = "drag" }
data class OrbitDef(val speed: ScalarDef, val radius: ScalarDef, val pull: Float) : ModuleDef { override val type = "orbit" }
data class NoiseDef(val strength: ScalarDef, val frequency: Float, val speed: Float) : ModuleDef { override val type = "noise" }
data class CurlNoiseDef(val strength: ScalarDef, val frequency: Float, val speed: Float, val octaves: Int) : ModuleDef { override val type = "curl_noise" }
data class SmokeShadingDef(
    val ambient: Float,
    val rim: Float,
    val sun: Float,
    val radius: ScalarDef?,
    val response: Float,
    val light: FloatArray,
    val normalStrength: Float,
) : ModuleDef {
    override val type = "smoke_shading"
}
data class RotationDef(val angle: ScalarDef?, val speed: ScalarDef?, val randomDirection: Boolean) : ModuleDef { override val type = "rotation" }
enum class CollisionMode { BOUNCE, STOP, KILL }
data class CollisionDef(val mode: CollisionMode, val bounce: Float, val friction: Float, val every: Int) : ModuleDef { override val type = "collision" }
data class ColorByHeightDef(
    val from: com.dimalab.storymodengine.client.vfx.definition.ColorDef,
    val to: com.dimalab.storymodengine.client.vfx.definition.ColorDef,
    val height: ScalarDef,
    val offset: Float,
) : ModuleDef { override val type = "color_by_height" }
data class CurveModuleDef(override val type: String, val keys: List<CurveKey>) : ModuleDef
data class GradientModuleDef(val keys: List<GradientKey>) : ModuleDef { override val type = "color_over_life" }

private class GravityModule(val strength: ScalarIR) : ParticleModule, com.dimalab.storymodengine.client.vfx.gpu.GpuParticleModule {
    override val phase = ModulePhase.UPDATE
    override val gpuSignature = "gravity"
    override val gpuParamCount = 1
    override fun gpuCode(p: com.dimalab.storymodengine.client.vfx.gpu.GpuParams) = "if ((flags & FLAG_RESTING) == 0u) vel.y -= ${p[0]};"
    override fun gpuParams(emitter: EmitterInstance, dt: Float, out: FloatArray, at: Int) {
        out[at] = strength.eval(emitter.effect.eval, emitter.rng) * dt
    }
    override fun update(emitter: EmitterInstance, buf: ParticleBuffer, dt: Float) {
        val g = strength.eval(emitter.effect.eval, emitter.rng) * dt
        val vy = buf.vy
        val flags = buf.flags
        for (i in 0 until buf.count) if (flags[i] and ParticleBuffer.FLAG_RESTING == 0) vy[i] -= g
    }
}

private class AccelerationModule(val value: VectorIR) : ParticleModule, com.dimalab.storymodengine.client.vfx.gpu.GpuParticleModule {
    override val phase = ModulePhase.UPDATE
    private val a = FloatArray(3)
    override val gpuSignature = "acceleration"
    override val gpuParamCount = 3
    override fun gpuCode(p: com.dimalab.storymodengine.client.vfx.gpu.GpuParams) = "if ((flags & FLAG_RESTING) == 0u) vel += vec3(${p[0]}, ${p[1]}, ${p[2]});"
    override fun gpuParams(emitter: EmitterInstance, dt: Float, out: FloatArray, at: Int) {
        value.eval(emitter.effect.eval, emitter.rng, a)
        out[at] = a[0] * dt; out[at + 1] = a[1] * dt; out[at + 2] = a[2] * dt
    }
    override fun update(emitter: EmitterInstance, buf: ParticleBuffer, dt: Float) {
        value.eval(emitter.effect.eval, emitter.rng, a)
        val ax = a[0] * dt
        val ay = a[1] * dt
        val az = a[2] * dt
        val flags = buf.flags
        for (i in 0 until buf.count) {
            if (flags[i] and ParticleBuffer.FLAG_RESTING != 0) continue
            buf.vx[i] += ax; buf.vy[i] += ay; buf.vz[i] += az
        }
    }
}

private class DragModule(val amount: ScalarIR) : ParticleModule, com.dimalab.storymodengine.client.vfx.gpu.GpuParticleModule {
    override val phase = ModulePhase.UPDATE
    override val gpuSignature = "drag"
    override val gpuParamCount = 1
    override fun gpuCode(p: com.dimalab.storymodengine.client.vfx.gpu.GpuParams) = "vel *= ${p[0]};"
    override fun gpuParams(emitter: EmitterInstance, dt: Float, out: FloatArray, at: Int) {
        out[at] = exp(-amount.eval(emitter.effect.eval, emitter.rng) * dt)
    }
    override fun update(emitter: EmitterInstance, buf: ParticleBuffer, dt: Float) {
        val k = exp(-amount.eval(emitter.effect.eval, emitter.rng) * dt)
        for (i in 0 until buf.count) {
            buf.vx[i] *= k; buf.vy[i] *= k; buf.vz[i] *= k
        }
    }
}

private class OrbitModule(val speed: ScalarIR, val radius: ScalarIR, val pull: Float) : ParticleModule, com.dimalab.storymodengine.client.vfx.gpu.GpuParticleModule {
    override val phase = ModulePhase.UPDATE
    override val gpuSignature = "orbit"
    override val gpuParamCount = 5
    override fun gpuCode(p: com.dimalab.storymodengine.client.vfx.gpu.GpuParams) = """
        {
            float rx = pos.x - ${p[0]};
            float rz = pos.z - ${p[1]};
            float r = sqrt(rx * rx + rz * rz);
            if (r >= 1.0e-4) {
                float nx = rx / r;
                float nz = rz / r;
                float radial = ${p[3]} >= 0.0 ? (${p[3]} - r) * ${p[4]} : 0.0;
                float side = (seed > 0.5 || ${p[2]} >= 0.0) ? 1.0 : -1.0;
                vel.x = -nz * ${p[2]} * side + nx * radial;
                vel.z = nx * ${p[2]} * side + nz * radial;
            }
        }
    """.trimIndent()
    override fun gpuParams(emitter: EmitterInstance, dt: Float, out: FloatArray, at: Int) {
        val effect = emitter.effect
        val local = emitter.def.space == SimulationSpace.LOCAL
        out[at] = if (local) 0f else effect.offsetX()
        out[at + 1] = if (local) 0f else effect.offsetZ()
        out[at + 2] = speed.eval(effect.eval, emitter.rng)
        out[at + 3] = radius.eval(effect.eval, emitter.rng)
        out[at + 4] = pull
    }
    override fun update(emitter: EmitterInstance, buf: ParticleBuffer, dt: Float) {
        val effect = emitter.effect
        val local = emitter.def.space == SimulationSpace.LOCAL
        val cx = if (local) 0f else effect.offsetX()
        val cz = if (local) 0f else effect.offsetZ()
        val tangential = speed.eval(effect.eval, emitter.rng)
        val target = radius.eval(effect.eval, emitter.rng)
        for (i in 0 until buf.count) {
            val rx = buf.x[i] - cx
            val rz = buf.z[i] - cz
            val r = sqrt(rx * rx + rz * rz)
            if (r < 1e-4f) continue
            val nx = rx / r
            val nz = rz / r
            val radial = if (target >= 0f) (target - r) * pull else 0f
            val side = if (buf.seed[i] > 0.5f || tangential >= 0f) 1f else -1f
            buf.vx[i] = -nz * tangential * side + nx * radial
            buf.vz[i] = nx * tangential * side + nz * radial
        }
    }
}

private class NoiseModule(val strength: ScalarIR, val frequency: Float, val speed: Float) : ParticleModule, com.dimalab.storymodengine.client.vfx.gpu.GpuParticleModule {
    override val phase = ModulePhase.UPDATE
    override val gpuSignature = "noise"
    override val gpuParamCount = 3
    override fun gpuCode(p: com.dimalab.storymodengine.client.vfx.gpu.GpuParams) = """
        {
            vec3 f = pos * ${p[2]};
            float o = seed * 17.0;
            vel.x += (valueNoise(vec3(f.x + ${p[1]}, f.y, f.z + o)) * 2.0 - 1.0) * ${p[0]};
            vel.y += (valueNoise(vec3(f.x + 31.0, f.y + ${p[1]}, f.z + o)) * 2.0 - 1.0) * ${p[0]};
            vel.z += (valueNoise(vec3(f.x + o, f.y + 57.0, f.z + ${p[1]})) * 2.0 - 1.0) * ${p[0]};
        }
    """.trimIndent()
    override fun gpuParams(emitter: EmitterInstance, dt: Float, out: FloatArray, at: Int) {
        out[at] = strength.eval(emitter.effect.eval, emitter.rng) * dt
        out[at + 1] = emitter.time * speed
        out[at + 2] = frequency
    }
    override fun update(emitter: EmitterInstance, buf: ParticleBuffer, dt: Float) {
        val s = strength.eval(emitter.effect.eval, emitter.rng) * dt
        val t = emitter.time * speed
        for (i in 0 until buf.count) {
            val fx = buf.x[i] * frequency
            val fy = buf.y[i] * frequency
            val fz = buf.z[i] * frequency
            val o = buf.seed[i] * 17f
            buf.vx[i] += (ValueNoise.sample(fx + t, fy, fz + o) * 2f - 1f) * s
            buf.vy[i] += (ValueNoise.sample(fx + 31f, fy + t, fz + o) * 2f - 1f) * s
            buf.vz[i] += (ValueNoise.sample(fx + o, fy + 57f, fz + t) * 2f - 1f) * s
        }
    }
}

private class RotationModule(val angle: ScalarIR?, val speed: ScalarIR?, val randomDirection: Boolean) : ParticleModule {
    override val phase = ModulePhase.INIT
    override fun init(emitter: EmitterInstance, buf: ParticleBuffer, from: Int, to: Int) {
        val eval = emitter.effect.eval
        for (i in from until to) {
            angle?.let {
                val a = Math.toRadians(it.eval(eval, emitter.rng).toDouble()).toFloat()
                buf.rot[i] = a
                buf.prot[i] = a
            }
            speed?.let {
                var s = Math.toRadians(it.eval(eval, emitter.rng).toDouble()).toFloat()
                if (randomDirection && emitter.rng.nextBoolean()) s = -s
                buf.spin[i] = s
            }
        }
    }
}

private class CollisionModule(val def: CollisionDef) : ParticleModule, com.dimalab.storymodengine.client.vfx.gpu.GpuParticleModule {
    override val phase = ModulePhase.POST
    override val gpuSignature = "collision"
    override val gpuParamCount = 3
    override val usesDepth = true
    override fun gpuCode(p: com.dimalab.storymodengine.client.vfx.gpu.GpuParams) = "depthCollide(pos, prev, vel, flags, dead, int(${p[0]}), ${p[1]}, ${p[2]});"
    override fun gpuParams(emitter: EmitterInstance, dt: Float, out: FloatArray, at: Int) {
        out[at] = def.mode.ordinal.toFloat()
        out[at + 1] = def.bounce
        out[at + 2] = def.friction
    }
    private val cursor = BlockPos.MutableBlockPos()
    private var counter = 0

    override fun update(emitter: EmitterInstance, buf: ParticleBuffer, dt: Float) {
        counter++
        if (counter % def.every != 0) return
        val level = Minecraft.getInstance()?.level ?: return
        val effect = emitter.effect
        val local = emitter.def.space == SimulationSpace.LOCAL
        val ox = effect.originX + if (local) effect.offsetX() else 0f
        val oy = effect.originY + if (local) effect.offsetY() else 0f
        val oz = effect.originZ + if (local) effect.offsetZ() else 0f
        var removed = 0
        var i = buf.count - 1
        while (i >= 0) {
            if (buf.flags[i] and ParticleBuffer.FLAG_RESTING != 0) {
                i--
                continue
            }
            val wx = ox + buf.x[i]
            val wy = oy + buf.y[i]
            val wz = oz + buf.z[i]
            if (solid(level, wx, wy, wz)) {
                emitter.collided(buf, i)
                when (def.mode) {
                    CollisionMode.KILL -> {
                        buf.remove(i)
                        removed++
                    }
                    CollisionMode.STOP -> {
                        buf.x[i] = buf.px[i]; buf.y[i] = buf.py[i]; buf.z[i] = buf.pz[i]
                        buf.vx[i] = 0f; buf.vy[i] = 0f; buf.vz[i] = 0f
                        buf.flags[i] = buf.flags[i] or ParticleBuffer.FLAG_RESTING or ParticleBuffer.FLAG_COLLIDED
                    }
                    CollisionMode.BOUNCE -> bounce(level, buf, i, ox, oy, oz)
                }
            }
            i--
        }
        if (removed > 0) VfxSimulator.particlesKilled(removed)
    }

    private fun bounce(level: net.minecraft.world.level.Level, buf: ParticleBuffer, i: Int, ox: Double, oy: Double, oz: Double) {
        val hitY = solid(level, ox + buf.px[i], oy + buf.y[i], oz + buf.pz[i])
        val hitX = solid(level, ox + buf.x[i], oy + buf.py[i], oz + buf.pz[i])
        val hitZ = solid(level, ox + buf.px[i], oy + buf.py[i], oz + buf.z[i])
        buf.flags[i] = buf.flags[i] or ParticleBuffer.FLAG_COLLIDED
        if (hitY || (!hitX && !hitZ)) {
            buf.y[i] = buf.py[i]
            buf.vy[i] = -buf.vy[i] * def.bounce
            buf.vx[i] *= def.friction
            buf.vz[i] *= def.friction
        }
        if (hitX) {
            buf.x[i] = buf.px[i]
            buf.vx[i] = -buf.vx[i] * def.bounce
        }
        if (hitZ) {
            buf.z[i] = buf.pz[i]
            buf.vz[i] = -buf.vz[i] * def.bounce
        }
        if (abs(buf.vy[i]) < 0.35f && hitY) {
            val speed = buf.vx[i] * buf.vx[i] + buf.vz[i] * buf.vz[i]
            buf.vy[i] = 0f
            if (speed < 0.02f) {
                buf.vx[i] = 0f
                buf.vz[i] = 0f
                buf.flags[i] = buf.flags[i] or ParticleBuffer.FLAG_RESTING
            }
        }
    }

    private fun solid(level: net.minecraft.world.level.Level, x: Double, y: Double, z: Double): Boolean {
        cursor.set(floor(x).toInt(), floor(y).toInt(), floor(z).toInt())
        val state = level.getBlockState(cursor)
        if (state.isAir) return false
        if (state.isCollisionShapeFullBlock(level, cursor)) return true
        val shape = state.getCollisionShape(level, cursor)
        if (shape.isEmpty) return false
        val lx = x - cursor.x
        val ly = y - cursor.y
        val lz = z - cursor.z
        for (box in shape.toAabbs()) {
            if (lx >= box.minX && lx <= box.maxX && ly >= box.minY && ly <= box.maxY && lz >= box.minZ && lz <= box.maxZ) return true
        }
        return false
    }
}

private class ColorByHeightModule(
    val lowColor: com.dimalab.storymodengine.client.vfx.ir.ColorIR,
    val highColor: com.dimalab.storymodengine.client.vfx.ir.ColorIR,
    val height: ScalarIR,
    val offset: Float,
) : ParticleModule {
    override val phase = ModulePhase.INIT
    private val low = FloatArray(4)
    private val high = FloatArray(4)

    override fun init(emitter: EmitterInstance, buf: ParticleBuffer, from: Int, to: Int) {
        val effect = emitter.effect
        lowColor.eval(effect.eval, emitter.rng, low)
        highColor.eval(effect.eval, emitter.rng, high)
        val h = height.eval(effect.eval, emitter.rng).coerceAtLeast(1e-3f)
        val base = (if (emitter.def.space == SimulationSpace.LOCAL) 0f else effect.offsetY()) + offset
        for (i in from until to) {
            val t = ((buf.y[i] - base) / h).coerceIn(0f, 1f)
            buf.r[i] *= low[0] + (high[0] - low[0]) * t
            buf.g[i] *= low[1] + (high[1] - low[1]) * t
            buf.b[i] *= low[2] + (high[2] - low[2]) * t
            buf.a[i] *= low[3] + (high[3] - low[3]) * t
        }
    }
}

object ValueNoise {

    private fun hash(x: Int, y: Int, z: Int): Float {
        var h = x * 374761393 + y * 668265263 + z * 1274126177
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0xFFFF) / 65535f
    }

    private fun smooth(t: Float) = t * t * (3f - 2f * t)

    fun sample(x: Float, y: Float, z: Float): Float {
        val xi = floor(x).toInt()
        val yi = floor(y).toInt()
        val zi = floor(z).toInt()
        val tx = smooth(x - xi)
        val ty = smooth(y - yi)
        val tz = smooth(z - zi)
        fun l(a: Float, b: Float, t: Float) = a + (b - a) * t
        val c00 = l(hash(xi, yi, zi), hash(xi + 1, yi, zi), tx)
        val c10 = l(hash(xi, yi + 1, zi), hash(xi + 1, yi + 1, zi), tx)
        val c01 = l(hash(xi, yi, zi + 1), hash(xi + 1, yi, zi + 1), tx)
        val c11 = l(hash(xi, yi + 1, zi + 1), hash(xi + 1, yi + 1, zi + 1), tx)
        return l(l(c00, c10, ty), l(c01, c11, ty), tz)
    }
}
