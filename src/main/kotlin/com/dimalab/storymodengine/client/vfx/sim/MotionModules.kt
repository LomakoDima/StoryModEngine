package com.dimalab.storymodengine.client.vfx.sim

import com.dimalab.storymodengine.client.vfx.compile.EmitterCompileContext
import com.dimalab.storymodengine.client.vfx.definition.GradientKey
import com.dimalab.storymodengine.client.vfx.definition.ModuleDef
import com.dimalab.storymodengine.client.vfx.definition.ScalarDef
import com.dimalab.storymodengine.client.vfx.definition.SimulationSpace
import com.dimalab.storymodengine.client.vfx.definition.VectorDef
import com.dimalab.storymodengine.client.vfx.ir.ColorLut
import com.dimalab.storymodengine.client.vfx.ir.ScalarIR
import com.dimalab.storymodengine.client.vfx.ir.VectorIR
import net.minecraft.client.Minecraft
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class FalloffMode { NONE, LINEAR, SMOOTH, INVERSE_SQUARE }
enum class TargetMode { PLAYER, CAMERA, ORIGIN, POINT, ATTACHED }
enum class KillZoneType { BOX, SPHERE, BELOW, ABOVE }

data class VortexDef(val axis: VectorDef, val center: VectorDef, val speed: ScalarDef, val pull: ScalarDef, val lift: ScalarDef, val response: Float) : ModuleDef { override val type = "vortex" }
data class AttractorDef(val point: VectorDef, val strength: ScalarDef, val radius: Float, val falloff: FalloffMode, val killRadius: Float) : ModuleDef { override val type = "attractor" }
data class WindDef(val direction: VectorDef, val strength: ScalarDef, val turbulence: ScalarDef, val gust: Float, val gustFrequency: Float, val response: Float, val rainBoost: Float, val global: Boolean = false) : ModuleDef { override val type = "wind" }
data class WorldWindDef(val strength: ScalarDef, val turbulence: ScalarDef, val response: Float, val weather: Float, val lift: Float) : ModuleDef { override val type = "world_wind" }
data class FollowTargetDef(val target: TargetMode, val point: VectorDef, val height: Float, val speed: ScalarDef, val steer: Float, val arriveRadius: Float, val killOnArrive: Boolean) : ModuleDef { override val type = "follow_target" }
data class SpeedLimitDef(val max: ScalarDef, val min: ScalarDef) : ModuleDef { override val type = "speed_limit" }
data class ColorBySpeedDef(val keys: List<GradientKey>, val minSpeed: Float, val maxSpeed: Float, val alpha: Boolean) : ModuleDef { override val type = "color_by_speed" }
data class KillZoneDef(val zone: KillZoneType, val center: VectorDef, val size: VectorDef, val radius: Float, val height: Float, val inside: Boolean, val world: Boolean) : ModuleDef { override val type = "kill_zone" }
data class OscillateDef(val axis: VectorDef, val amplitude: ScalarDef, val frequency: Float, val randomPhase: Boolean) : ModuleDef { override val type = "oscillate" }
data class FollowEmitterDef(val amount: Float) : ModuleDef { override val type = "follow_emitter" }
data class SpinBySpeedDef(val factor: Float) : ModuleDef { override val type = "spin_by_speed" }

object MotionModules {

    fun register() {
        VfxModules.register(ModuleType("vortex", {
            VortexDef(
                it.vector("axis", VectorDef.of(0f, 1f, 0f)), it.vector("center", VectorDef.ZERO),
                it.scalar("speed", ScalarDef.Constant(3f)), it.scalar("pull", ScalarDef.Constant(0f)), it.scalar("lift", ScalarDef.Constant(0f)),
                it.float("response", 4f),
            )
        }) { def, ctx ->
            def as VortexDef
            VortexModule(ctx.vector(def.axis), ctx.vector(def.center), ctx.scalar(def.speed), ctx.scalar(def.pull), ctx.scalar(def.lift), def.response)
        })
        VfxModules.register(ModuleType("attractor", {
            AttractorDef(
                it.vector("point", VectorDef.ZERO), it.scalar("strength", ScalarDef.Constant(6f)),
                it.float("radius", 0f), it.enum("falloff", FalloffMode.NONE), it.float("kill_radius", 0f),
            )
        }) { def, ctx ->
            def as AttractorDef
            AttractorModule(ctx.vector(def.point), ctx.scalar(def.strength), def.radius, def.falloff, def.killRadius)
        })
        VfxModules.register(ModuleType("wind", {
            WindDef(
                it.vector("direction", VectorDef.of(1f, 0f, 0f)), it.scalar("strength", ScalarDef.Constant(2f)),
                it.scalar("turbulence", ScalarDef.Constant(0f)), it.float("gust", 0.3f), it.float("gust_frequency", 0.35f),
                it.float("response", 1.5f), it.float("rain_boost", 0f), it.bool("global", false),
            )
        }) { def, ctx ->
            def as WindDef
            WindModule(ctx.vector(def.direction), ctx.scalar(def.strength), ctx.scalar(def.turbulence), def.gust, def.gustFrequency, def.response, def.rainBoost, def.global)
        })
        VfxModules.register(ModuleType("world_wind", {
            WorldWindDef(
                it.scalar("strength", ScalarDef.Constant(1f)), it.scalar("turbulence", ScalarDef.Constant(0f)),
                it.float("response", 1.5f), it.float("weather", 0.5f), it.float("lift", 0f),
            )
        }) { def, ctx ->
            def as WorldWindDef
            WorldWindModule(ctx.scalar(def.strength), ctx.scalar(def.turbulence), def.response, def.weather, def.lift)
        })
        EntityCollisionModule.register()
        VfxModules.register(ModuleType("follow_target", {
            FollowTargetDef(
                it.enum("target", TargetMode.PLAYER), it.vector("point", VectorDef.ZERO), it.float("height", 1f),
                it.scalar("speed", ScalarDef.Constant(4f)), it.float("steer", 3f), it.float("arrive_radius", 0.5f), it.bool("kill_on_arrive", false),
            )
        }) { def, ctx ->
            def as FollowTargetDef
            FollowTargetModule(def, ctx.vector(def.point), ctx.scalar(def.speed))
        })
        VfxModules.register(ModuleType("speed_limit", {
            SpeedLimitDef(it.scalar("max", ScalarDef.Constant(5f)), it.scalar("min", ScalarDef.Constant(0f)))
        }) { def, ctx ->
            def as SpeedLimitDef
            SpeedLimitModule(ctx.scalar(def.max), ctx.scalar(def.min))
        })
        VfxModules.register(ModuleType("color_by_speed", {
            ColorBySpeedDef(it.gradient("gradient") ?: it.fail("gradient", "required"), it.float("min_speed", 0f), it.float("max_speed", 5f), it.bool("alpha", false))
        }) { def, ctx ->
            def as ColorBySpeedDef
            ColorBySpeedModule(ctx.gradient(def.keys), def.minSpeed, def.maxSpeed, def.alpha)
        })
        VfxModules.register(ModuleType("kill_zone", {
            KillZoneDef(
                it.enum("zone", KillZoneType.BELOW), it.vector("center", VectorDef.ZERO), it.vector("size", VectorDef.of(4f, 4f, 4f)),
                it.float("radius", 4f), it.float("height", 0f), it.bool("inside", true), it.bool("world", false),
            )
        }) { def, ctx ->
            def as KillZoneDef
            KillZoneModule(def, ctx.vector(def.center), ctx.vector(def.size))
        })
        VfxModules.register(ModuleType("oscillate", {
            OscillateDef(it.vector("axis", VectorDef.of(1f, 0f, 0f)), it.scalar("amplitude", ScalarDef.Constant(0.3f)), it.float("frequency", 1f), it.bool("random_phase", true))
        }) { def, ctx ->
            def as OscillateDef
            OscillateModule(ctx.vector(def.axis), ctx.scalar(def.amplitude), def.frequency, def.randomPhase)
        })
        VfxModules.register(ModuleType("follow_emitter", { FollowEmitterDef(it.float("amount", 1f)) }) { def, ctx ->
            def as FollowEmitterDef
            FollowEmitterModule(def.amount)
        })
        VfxModules.register(ModuleType("spin_by_speed", { SpinBySpeedDef(it.float("factor", 90f)) }) { def, _ ->
            SpinBySpeedModule(Math.toRadians((def as SpinBySpeedDef).factor.toDouble()).toFloat())
        })
    }
}

private fun EmitterInstance.centerX(): Float = if (def.space == SimulationSpace.LOCAL) 0f else effect.offsetX()
private fun EmitterInstance.centerY(): Float = if (def.space == SimulationSpace.LOCAL) 0f else effect.offsetY()
private fun EmitterInstance.centerZ(): Float = if (def.space == SimulationSpace.LOCAL) 0f else effect.offsetZ()

private fun EmitterInstance.rotateYaw(v: FloatArray) {
    val yaw = effect.yawRadians
    if (yaw == 0f) return
    val c = cos(yaw)
    val s = sin(yaw)
    val x = v[0] * c + v[2] * s
    val z = -v[0] * s + v[2] * c
    v[0] = x
    v[2] = z
}

private fun normalize(v: FloatArray): Boolean {
    val len = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
    if (len < 1e-6f) return false
    v[0] /= len; v[1] /= len; v[2] /= len
    return true
}

private fun EmitterInstance.toLocal(worldX: Double, worldY: Double, worldZ: Double, out: FloatArray) {
    val local = def.space == SimulationSpace.LOCAL
    out[0] = (worldX - effect.originX - if (local) effect.offsetX() else 0f).toFloat()
    out[1] = (worldY - effect.originY - if (local) effect.offsetY() else 0f).toFloat()
    out[2] = (worldZ - effect.originZ - if (local) effect.offsetZ() else 0f).toFloat()
}

private class VortexModule(
    val axisIr: VectorIR, val centerIr: VectorIR, val speed: ScalarIR, val pull: ScalarIR, val lift: ScalarIR, val response: Float,
) : ParticleModule, com.dimalab.storymodengine.client.vfx.gpu.GpuParticleModule {
    override val phase = ModulePhase.UPDATE
    private val axis = FloatArray(3)
    private val center = FloatArray(3)

    override val gpuSignature = "vortex"
    override val gpuParamCount = 11
    override fun gpuCode(p: com.dimalab.storymodengine.client.vfx.gpu.GpuParams) = """
        if (${p[10]} > 0.5 && (flags & FLAG_RESTING) == 0u) {
            vec3 ax = vec3(${p[0]}, ${p[1]}, ${p[2]});
            vec3 rv = pos - vec3(${p[3]}, ${p[4]}, ${p[5]});
            float along = dot(rv, ax);
            vec3 pp = rv - ax * along;
            float r = length(pp);
            if (r >= 1.0e-4) {
                vec3 n = pp / r;
                vec3 t = cross(ax, n);
                float delta = (${p[6]} - dot(vel, t)) * ${p[9]};
                vel += t * delta - n * ${p[7]} + ax * ${p[8]};
            }
        }
    """.trimIndent()
    override fun gpuParams(emitter: EmitterInstance, dt: Float, out: FloatArray, at: Int) {
        val eval = emitter.effect.eval
        axisIr.eval(eval, emitter.rng, axis)
        if (!normalize(axis)) {
            out[at + 10] = 0f
            return
        }
        emitter.rotateYaw(axis)
        centerIr.eval(eval, emitter.rng, center)
        emitter.rotateYaw(center)
        out[at] = axis[0]; out[at + 1] = axis[1]; out[at + 2] = axis[2]
        out[at + 3] = emitter.centerX() + center[0]
        out[at + 4] = emitter.centerY() + center[1]
        out[at + 5] = emitter.centerZ() + center[2]
        out[at + 6] = speed.eval(eval, emitter.rng)
        out[at + 7] = pull.eval(eval, emitter.rng) * dt
        out[at + 8] = lift.eval(eval, emitter.rng) * dt
        out[at + 9] = (response * dt).coerceIn(0f, 1f)
        out[at + 10] = 1f
    }

    override fun update(emitter: EmitterInstance, buf: ParticleBuffer, dt: Float) {
        val eval = emitter.effect.eval
        axisIr.eval(eval, emitter.rng, axis)
        if (!normalize(axis)) return
        emitter.rotateYaw(axis)
        centerIr.eval(eval, emitter.rng, center)
        emitter.rotateYaw(center)
        val cx = emitter.centerX() + center[0]
        val cy = emitter.centerY() + center[1]
        val cz = emitter.centerZ() + center[2]
        val tangential = speed.eval(eval, emitter.rng)
        val inward = pull.eval(eval, emitter.rng) * dt
        val up = lift.eval(eval, emitter.rng) * dt
        val k = (response * dt).coerceIn(0f, 1f)
        val ax = axis[0]; val ay = axis[1]; val az = axis[2]
        for (i in 0 until buf.count) {
            if (buf.flags[i] and ParticleBuffer.FLAG_RESTING != 0) continue
            val rx = buf.x[i] - cx
            val ry = buf.y[i] - cy
            val rz = buf.z[i] - cz
            val along = rx * ax + ry * ay + rz * az
            val px = rx - ax * along
            val py = ry - ay * along
            val pz = rz - az * along
            val r = sqrt(px * px + py * py + pz * pz)
            if (r < 1e-4f) continue
            val nx = px / r; val ny = py / r; val nz = pz / r
            val tx = ay * nz - az * ny
            val ty = az * nx - ax * nz
            val tz = ax * ny - ay * nx
            val vt = buf.vx[i] * tx + buf.vy[i] * ty + buf.vz[i] * tz
            val delta = (tangential - vt) * k
            buf.vx[i] += tx * delta - nx * inward + ax * up
            buf.vy[i] += ty * delta - ny * inward + ay * up
            buf.vz[i] += tz * delta - nz * inward + az * up
        }
    }
}

private class AttractorModule(
    val pointIr: VectorIR, val strength: ScalarIR, val radius: Float, val falloff: FalloffMode, val killRadius: Float,
) : ParticleModule, com.dimalab.storymodengine.client.vfx.gpu.GpuParticleModule {
    override val phase = ModulePhase.UPDATE
    private val point = FloatArray(3)

    override val gpuSignature = "attractor"
    override val gpuParamCount = 7
    override fun gpuCode(p: com.dimalab.storymodengine.client.vfx.gpu.GpuParams) = """
        {
            vec3 dv = vec3(${p[0]}, ${p[1]}, ${p[2]}) - pos;
            float d2 = dot(dv, dv);
            if (${p[6]} > 0.0 && d2 < ${p[6]} * ${p[6]}) {
                dead = true;
            } else {
                float d = sqrt(d2);
                float radius = ${p[4]};
                if (d > 1.0e-4 && (radius <= 0.0 || d < radius)) {
                    int falloff = int(${p[5]});
                    float weight = 1.0;
                    if (falloff == 1) {
                        weight = radius > 0.0 ? 1.0 - d / radius : 1.0;
                    } else if (falloff == 2) {
                        float sm = 1.0 - d / radius;
                        weight = radius > 0.0 ? sm * sm * (3.0 - 2.0 * sm) : 1.0;
                    } else if (falloff == 3) {
                        weight = min(1.0 / (d2 + 0.25), 4.0);
                    }
                    vel += dv * (${p[3]} * weight / d);
                    flags &= ~FLAG_RESTING;
                }
            }
        }
    """.trimIndent()
    override fun gpuParams(emitter: EmitterInstance, dt: Float, out: FloatArray, at: Int) {
        pointIr.eval(emitter.effect.eval, emitter.rng, point)
        emitter.rotateYaw(point)
        out[at] = emitter.centerX() + point[0]
        out[at + 1] = emitter.centerY() + point[1]
        out[at + 2] = emitter.centerZ() + point[2]
        out[at + 3] = strength.eval(emitter.effect.eval, emitter.rng) * dt
        out[at + 4] = radius
        out[at + 5] = falloff.ordinal.toFloat()
        out[at + 6] = killRadius
    }

    override fun update(emitter: EmitterInstance, buf: ParticleBuffer, dt: Float) {
        pointIr.eval(emitter.effect.eval, emitter.rng, point)
        emitter.rotateYaw(point)
        val cx = emitter.centerX() + point[0]
        val cy = emitter.centerY() + point[1]
        val cz = emitter.centerZ() + point[2]
        val force = strength.eval(emitter.effect.eval, emitter.rng) * dt
        val kill2 = killRadius * killRadius
        var removed = 0
        var i = buf.count - 1
        while (i >= 0) {
            val dx = cx - buf.x[i]
            val dy = cy - buf.y[i]
            val dz = cz - buf.z[i]
            val d2 = dx * dx + dy * dy + dz * dz
            if (killRadius > 0f && d2 < kill2) {
                buf.remove(i)
                removed++
                i--
                continue
            }
            val d = sqrt(d2)
            if (d > 1e-4f && (radius <= 0f || d < radius)) {
                val weight = when (falloff) {
                    FalloffMode.NONE -> 1f
                    FalloffMode.LINEAR -> if (radius > 0f) 1f - d / radius else 1f
                    FalloffMode.SMOOTH -> if (radius > 0f) (1f - d / radius).let { it * it * (3f - 2f * it) } else 1f
                    FalloffMode.INVERSE_SQUARE -> (1f / (d2 + 0.25f)).coerceAtMost(4f)
                }
                val a = force * weight / d
                buf.vx[i] += dx * a
                buf.vy[i] += dy * a
                buf.vz[i] += dz * a
                buf.flags[i] = buf.flags[i] and ParticleBuffer.FLAG_RESTING.inv()
            }
            i--
        }
        if (removed > 0) VfxSimulator.particlesKilled(removed)
    }
}

private class WindModule(
    val directionIr: VectorIR, val strength: ScalarIR, val turbulence: ScalarIR,
    val gust: Float, val gustFrequency: Float, val response: Float, val rainBoost: Float, val global: Boolean,
) : ParticleModule, com.dimalab.storymodengine.client.vfx.gpu.GpuParticleModule {
    override val phase = ModulePhase.UPDATE
    private val direction = FloatArray(3)

    override val gpuSignature = "wind"
    override val gpuParamCount = 7
    override fun gpuCode(p: com.dimalab.storymodengine.client.vfx.gpu.GpuParams) = """
        if (${p[0]} > 0.5 && (flags & FLAG_RESTING) == 0u) {
            vel.x += (${p[1]} - vel.x) * ${p[4]};
            vel.z += (${p[3]} - vel.z) * ${p[4]};
            vel.y += ${p[2]} * ${p[4]};
            if (${p[5]} != 0.0) {
                float o = seed * 23.0;
                vel.x += (valueNoise(vec3(pos.x * 0.6 + ${p[6]}, o, pos.z * 0.6)) * 2.0 - 1.0) * ${p[5]};
                vel.y += (valueNoise(vec3(o, pos.y * 0.6 + ${p[6]}, 5.0)) * 2.0 - 1.0) * ${p[5]};
                vel.z += (valueNoise(vec3(pos.x * 0.6, o + 9.0, pos.z * 0.6 + ${p[6]})) * 2.0 - 1.0) * ${p[5]};
            }
        }
    """.trimIndent()
    override fun gpuParams(emitter: EmitterInstance, dt: Float, out: FloatArray, at: Int) {
        out[at] = 0f
        val eval = emitter.effect.eval
        if (global) {
            direction[0] = com.dimalab.storymodengine.client.vfx.VfxWind.dirX
            direction[1] = 0f
            direction[2] = com.dimalab.storymodengine.client.vfx.VfxWind.dirZ
        } else {
            directionIr.eval(eval, emitter.rng, direction)
        }
        if (!normalize(direction)) return
        var s = strength.eval(eval, emitter.rng)
        if (global) {
            s *= com.dimalab.storymodengine.client.vfx.VfxWind.strength
            if (s <= 0.001f) return
        }
        if (rainBoost != 0f) {
            val level = Minecraft.getInstance()?.level
            if (level != null) s *= 1f + rainBoost * level.getRainLevel(1f)
        }
        val t = emitter.effect.time
        val target = s * (1f + gust * (ValueNoise.sample(t * gustFrequency, 3.7f, 11.1f) * 2f - 1f))
        out[at] = 1f
        out[at + 1] = direction[0] * target
        out[at + 2] = direction[1] * target
        out[at + 3] = direction[2] * target
        out[at + 4] = (response * dt).coerceIn(0f, 1f)
        out[at + 5] = turbulence.eval(eval, emitter.rng) * dt
        out[at + 6] = t
    }

    override fun update(emitter: EmitterInstance, buf: ParticleBuffer, dt: Float) {
        val eval = emitter.effect.eval
        if (global) {
            direction[0] = com.dimalab.storymodengine.client.vfx.VfxWind.dirX
            direction[1] = 0f
            direction[2] = com.dimalab.storymodengine.client.vfx.VfxWind.dirZ
        } else {
            directionIr.eval(eval, emitter.rng, direction)
        }
        if (!normalize(direction)) return
        var s = strength.eval(eval, emitter.rng)
        if (global) {
            s *= com.dimalab.storymodengine.client.vfx.VfxWind.strength
            if (s <= 0.001f) return
        }
        if (rainBoost != 0f) {
            val level = Minecraft.getInstance()?.level
            if (level != null) s *= 1f + rainBoost * level.getRainLevel(1f)
        }
        val t = emitter.effect.time
        val gustWave = 1f + gust * (ValueNoise.sample(t * gustFrequency, 3.7f, 11.1f) * 2f - 1f)
        val target = s * gustWave
        val tx = direction[0] * target
        val ty = direction[1] * target
        val tz = direction[2] * target
        val k = (response * dt).coerceIn(0f, 1f)
        val turb = turbulence.eval(eval, emitter.rng) * dt
        for (i in 0 until buf.count) {
            if (buf.flags[i] and ParticleBuffer.FLAG_RESTING != 0) continue
            buf.vx[i] += (tx - buf.vx[i]) * k
            buf.vz[i] += (tz - buf.vz[i]) * k
            buf.vy[i] += ty * k
            if (turb != 0f) {
                val o = buf.seed[i] * 23f
                buf.vx[i] += (ValueNoise.sample(buf.x[i] * 0.6f + t, o, buf.z[i] * 0.6f) * 2f - 1f) * turb
                buf.vy[i] += (ValueNoise.sample(o, buf.y[i] * 0.6f + t, 5f) * 2f - 1f) * turb
                buf.vz[i] += (ValueNoise.sample(buf.x[i] * 0.6f, o + 9f, buf.z[i] * 0.6f + t) * 2f - 1f) * turb
            }
        }
    }
}

private class WorldWindModule(
    val strength: ScalarIR, val turbulence: ScalarIR, val response: Float, val weather: Float, val lift: Float,
) : ParticleModule, com.dimalab.storymodengine.client.vfx.gpu.GpuParticleModule {
    override val phase = ModulePhase.UPDATE

    override val gpuSignature = "world_wind"
    override val gpuParamCount = 7
    override fun gpuCode(p: com.dimalab.storymodengine.client.vfx.gpu.GpuParams) = """
        if (${p[0]} > 0.5 && (flags & (FLAG_RESTING | FLAG_STUCK)) == 0u) {
            vel.x += (${p[1]} - vel.x) * ${p[3]};
            vel.z += (${p[2]} - vel.z) * ${p[3]};
            vel.y += ${p[4]};
            if (${p[5]} != 0.0) {
                float o = seed * 23.0;
                vel.x += (valueNoise(vec3(pos.x * 0.5 + ${p[6]}, o, pos.z * 0.5)) * 2.0 - 1.0) * ${p[5]};
                vel.y += (valueNoise(vec3(o, pos.y * 0.5 + ${p[6]}, 5.0)) * 2.0 - 1.0) * ${p[5]};
                vel.z += (valueNoise(vec3(pos.x * 0.5, o + 9.0, pos.z * 0.5 + ${p[6]})) * 2.0 - 1.0) * ${p[5]};
            }
        }
    """.trimIndent()
    override fun gpuParams(emitter: EmitterInstance, dt: Float, out: FloatArray, at: Int) {
        val wind = com.dimalab.storymodengine.client.vfx.VfxWind
        val eval = emitter.effect.eval
        val t = emitter.effect.time
        val target = wind.current(t, weather) * strength.eval(eval, emitter.rng)
        val turb = turbulence.eval(eval, emitter.rng) * dt * (0.4f + target * 0.3f)
        out[at] = if (target <= 0.001f && turb == 0f) 0f else 1f
        out[at + 1] = wind.dirX * target
        out[at + 2] = wind.dirZ * target
        out[at + 3] = (response * dt).coerceIn(0f, 1f)
        out[at + 4] = lift * target * dt
        out[at + 5] = turb
        out[at + 6] = t
    }

    override fun update(emitter: EmitterInstance, buf: ParticleBuffer, dt: Float) {
        val wind = com.dimalab.storymodengine.client.vfx.VfxWind
        val eval = emitter.effect.eval
        val t = emitter.effect.time
        val target = wind.current(t, weather) * strength.eval(eval, emitter.rng)
        val turb = turbulence.eval(eval, emitter.rng) * dt * (0.4f + target * 0.3f)
        if (target <= 0.001f && turb == 0f) return
        val tx = wind.dirX * target
        val tz = wind.dirZ * target
        val k = (response * dt).coerceIn(0f, 1f)
        val up = lift * target * dt
        for (i in 0 until buf.count) {
            if (buf.flags[i] and (ParticleBuffer.FLAG_RESTING or ParticleBuffer.FLAG_STUCK) != 0) continue
            buf.vx[i] += (tx - buf.vx[i]) * k
            buf.vz[i] += (tz - buf.vz[i]) * k
            buf.vy[i] += up
            if (turb != 0f) {
                val o = buf.seed[i] * 23f
                buf.vx[i] += (ValueNoise.sample(buf.x[i] * 0.5f + t, o, buf.z[i] * 0.5f) * 2f - 1f) * turb
                buf.vy[i] += (ValueNoise.sample(o, buf.y[i] * 0.5f + t, 5f) * 2f - 1f) * turb
                buf.vz[i] += (ValueNoise.sample(buf.x[i] * 0.5f, o + 9f, buf.z[i] * 0.5f + t) * 2f - 1f) * turb
            }
        }
    }
}

private class FollowTargetModule(val def: FollowTargetDef, val pointIr: VectorIR, val speed: ScalarIR) : ParticleModule {
    override val phase = ModulePhase.UPDATE
    private val target = FloatArray(3)

    private fun resolve(emitter: EmitterInstance): Boolean {
        val minecraft = Minecraft.getInstance() ?: return false
        when (def.target) {
            TargetMode.PLAYER -> {
                val player = minecraft.player ?: return false
                emitter.toLocal(player.x, player.y + def.height, player.z, target)
            }
            TargetMode.CAMERA -> {
                val camera = minecraft.gameRenderer.mainCamera
                if (!camera.isInitialized) return false
                emitter.toLocal(camera.position.x, camera.position.y - 0.3, camera.position.z, target)
            }
            TargetMode.ATTACHED -> {
                val attach = emitter.effect.attach as? AttachTarget.ToEntity ?: return false
                val entity = minecraft.level?.getEntity(attach.entityId) ?: return false
                emitter.toLocal(entity.x, entity.y + def.height, entity.z, target)
            }
            TargetMode.ORIGIN -> {
                target[0] = emitter.centerX(); target[1] = emitter.centerY() + def.height; target[2] = emitter.centerZ()
            }
            TargetMode.POINT -> {
                pointIr.eval(emitter.effect.eval, emitter.rng, target)
                emitter.rotateYaw(target)
                target[0] += emitter.centerX(); target[1] += emitter.centerY(); target[2] += emitter.centerZ()
            }
        }
        return true
    }

    override fun update(emitter: EmitterInstance, buf: ParticleBuffer, dt: Float) {
        if (!resolve(emitter)) return
        val maxSpeed = speed.eval(emitter.effect.eval, emitter.rng)
        val k = (def.steer * dt).coerceIn(0f, 1f)
        val arrive = def.arriveRadius.coerceAtLeast(0.01f)
        var removed = 0
        var i = buf.count - 1
        while (i >= 0) {
            val dx = target[0] - buf.x[i]
            val dy = target[1] - buf.y[i]
            val dz = target[2] - buf.z[i]
            val d = sqrt(dx * dx + dy * dy + dz * dz)
            if (d < arrive && def.killOnArrive) {
                buf.remove(i)
                removed++
                i--
                continue
            }
            if (d > 1e-4f) {
                val desired = if (d < arrive * 3f) maxSpeed * (d / (arrive * 3f)) else maxSpeed
                buf.vx[i] += (dx / d * desired - buf.vx[i]) * k
                buf.vy[i] += (dy / d * desired - buf.vy[i]) * k
                buf.vz[i] += (dz / d * desired - buf.vz[i]) * k
                buf.flags[i] = buf.flags[i] and ParticleBuffer.FLAG_RESTING.inv()
            }
            i--
        }
        if (removed > 0) VfxSimulator.particlesKilled(removed)
    }
}

private class SpeedLimitModule(val max: ScalarIR, val min: ScalarIR) : ParticleModule, com.dimalab.storymodengine.client.vfx.gpu.GpuParticleModule {
    override val phase = ModulePhase.UPDATE
    override val gpuSignature = "speed_limit"
    override val gpuParamCount = 2
    override fun gpuCode(p: com.dimalab.storymodengine.client.vfx.gpu.GpuParams) = """
        {
            float s2 = dot(vel, vel);
            float hi = ${p[0]};
            float lo = ${p[1]};
            if (s2 > hi * hi && s2 > 1.0e-8) {
                vel *= hi / sqrt(s2);
            } else if (lo > 0.0 && s2 < lo * lo && s2 > 1.0e-8) {
                vel *= lo / sqrt(s2);
            }
        }
    """.trimIndent()
    override fun gpuParams(emitter: EmitterInstance, dt: Float, out: FloatArray, at: Int) {
        out[at] = max.eval(emitter.effect.eval, emitter.rng)
        out[at + 1] = min.eval(emitter.effect.eval, emitter.rng)
    }
    override fun update(emitter: EmitterInstance, buf: ParticleBuffer, dt: Float) {
        val hi = max.eval(emitter.effect.eval, emitter.rng)
        val lo = min.eval(emitter.effect.eval, emitter.rng)
        val hi2 = hi * hi
        val lo2 = lo * lo
        for (i in 0 until buf.count) {
            val s2 = buf.vx[i] * buf.vx[i] + buf.vy[i] * buf.vy[i] + buf.vz[i] * buf.vz[i]
            val scale = when {
                s2 > hi2 && s2 > 1e-8f -> hi / sqrt(s2)
                lo > 0f && s2 < lo2 && s2 > 1e-8f -> lo / sqrt(s2)
                else -> continue
            }
            buf.vx[i] *= scale; buf.vy[i] *= scale; buf.vz[i] *= scale
        }
    }
}

private class ColorBySpeedModule(val lut: ColorLut, val minSpeed: Float, val maxSpeed: Float, val alpha: Boolean) : ParticleModule, com.dimalab.storymodengine.client.vfx.gpu.GpuParticleModule {
    override val phase = ModulePhase.POST
    private val rAt = 3
    private val gAt = rAt + com.dimalab.storymodengine.client.vfx.gpu.GpuLut.size(lut.r)
    private val bAt = gAt + com.dimalab.storymodengine.client.vfx.gpu.GpuLut.size(lut.g)
    private val aAt = bAt + com.dimalab.storymodengine.client.vfx.gpu.GpuLut.size(lut.b)
    override val gpuSignature = "color_by_speed"
    override val gpuParamCount = aAt + com.dimalab.storymodengine.client.vfx.gpu.GpuLut.size(lut.a)
    override fun gpuCode(p: com.dimalab.storymodengine.client.vfx.gpu.GpuParams) = """
        {
            float t = (length(vel) - ${p[0]}) / ${p[1]};
            color.r = lutSample(${p.at(rAt)}, t);
            color.g = lutSample(${p.at(gAt)}, t);
            color.b = lutSample(${p.at(bAt)}, t);
            if (${p[2]} > 0.5) color.a = lutSample(${p.at(aAt)}, t);
        }
    """.trimIndent()
    override fun gpuParams(emitter: EmitterInstance, dt: Float, out: FloatArray, at: Int) {
        out[at] = minSpeed
        out[at + 1] = (maxSpeed - minSpeed).coerceAtLeast(1e-4f)
        out[at + 2] = if (alpha) 1f else 0f
        com.dimalab.storymodengine.client.vfx.gpu.GpuLut.write(lut.r, out, at + rAt)
        com.dimalab.storymodengine.client.vfx.gpu.GpuLut.write(lut.g, out, at + gAt)
        com.dimalab.storymodengine.client.vfx.gpu.GpuLut.write(lut.b, out, at + bAt)
        com.dimalab.storymodengine.client.vfx.gpu.GpuLut.write(lut.a, out, at + aAt)
    }
    override fun update(emitter: EmitterInstance, buf: ParticleBuffer, dt: Float) {
        val span = (maxSpeed - minSpeed).coerceAtLeast(1e-4f)
        for (i in 0 until buf.count) {
            val s = sqrt(buf.vx[i] * buf.vx[i] + buf.vy[i] * buf.vy[i] + buf.vz[i] * buf.vz[i])
            val t = (s - minSpeed) / span
            buf.r[i] = lut.r.sample(t)
            buf.g[i] = lut.g.sample(t)
            buf.b[i] = lut.b.sample(t)
            if (alpha) buf.a[i] = lut.a.sample(t)
        }
    }
}

private class KillZoneModule(val def: KillZoneDef, val centerIr: VectorIR, val sizeIr: VectorIR) : ParticleModule, com.dimalab.storymodengine.client.vfx.gpu.GpuParticleModule {
    override val phase = ModulePhase.POST
    private val center = FloatArray(3)
    private val size = FloatArray(3)
    private val scratch = FloatArray(3)

    override val gpuSignature = "kill_zone"
    override val gpuParamCount = 10
    override fun gpuCode(p: com.dimalab.storymodengine.client.vfx.gpu.GpuParams) = """
        {
            int zone = int(${p[0]});
            bool inside = ${p[1]} > 0.5;
            vec3 c = vec3(${p[2]}, ${p[3]}, ${p[4]});
            bool kill = false;
            if (zone == 0) {
                kill = pos.y < ${p[9]};
            } else if (zone == 1) {
                kill = pos.y > ${p[9]};
            } else if (zone == 2) {
                kill = (abs(pos.x - c.x) <= ${p[5]} && abs(pos.y - c.y) <= ${p[6]} && abs(pos.z - c.z) <= ${p[7]}) == inside;
            } else {
                vec3 d = pos - c;
                kill = (dot(d, d) <= ${p[8]}) == inside;
            }
            if (kill) dead = true;
        }
    """.trimIndent()
    override fun gpuParams(emitter: EmitterInstance, dt: Float, out: FloatArray, at: Int) {
        centerIr.eval(emitter.effect.eval, emitter.rng, center)
        sizeIr.eval(emitter.effect.eval, emitter.rng, size)
        if (def.world) {
            emitter.toLocal(center[0].toDouble(), center[1].toDouble(), center[2].toDouble(), scratch)
            out[at + 2] = scratch[0]; out[at + 3] = scratch[1]; out[at + 4] = scratch[2]
        } else {
            emitter.rotateYaw(center)
            out[at + 2] = emitter.centerX() + center[0]; out[at + 3] = emitter.centerY() + center[1]; out[at + 4] = emitter.centerZ() + center[2]
        }
        out[at + 9] = if (def.world) {
            emitter.toLocal(0.0, def.height.toDouble(), 0.0, scratch)
            scratch[1]
        } else {
            emitter.centerY() + def.height
        }
        out[at] = when (def.zone) {
            KillZoneType.BELOW -> 0f
            KillZoneType.ABOVE -> 1f
            KillZoneType.BOX -> 2f
            KillZoneType.SPHERE -> 3f
        }
        out[at + 1] = if (def.inside) 1f else 0f
        out[at + 5] = size[0] * 0.5f; out[at + 6] = size[1] * 0.5f; out[at + 7] = size[2] * 0.5f
        out[at + 8] = def.radius * def.radius
    }

    override fun update(emitter: EmitterInstance, buf: ParticleBuffer, dt: Float) {
        centerIr.eval(emitter.effect.eval, emitter.rng, center)
        sizeIr.eval(emitter.effect.eval, emitter.rng, size)
        val cx: Float
        val cy: Float
        val cz: Float
        if (def.world) {
            emitter.toLocal(center[0].toDouble(), center[1].toDouble(), center[2].toDouble(), scratch)
            cx = scratch[0]; cy = scratch[1]; cz = scratch[2]
        } else {
            emitter.rotateYaw(center)
            cx = emitter.centerX() + center[0]; cy = emitter.centerY() + center[1]; cz = emitter.centerZ() + center[2]
        }
        val planeY = if (def.world) {
            emitter.toLocal(0.0, def.height.toDouble(), 0.0, scratch)
            scratch[1]
        } else emitter.centerY() + def.height
        val hx = size[0] * 0.5f; val hy = size[1] * 0.5f; val hz = size[2] * 0.5f
        val r2 = def.radius * def.radius
        var removed = 0
        var i = buf.count - 1
        while (i >= 0) {
            val x = buf.x[i]; val y = buf.y[i]; val z = buf.z[i]
            val kill = when (def.zone) {
                KillZoneType.BELOW -> y < planeY
                KillZoneType.ABOVE -> y > planeY
                KillZoneType.BOX -> {
                    val inside = kotlin.math.abs(x - cx) <= hx && kotlin.math.abs(y - cy) <= hy && kotlin.math.abs(z - cz) <= hz
                    inside == def.inside
                }
                KillZoneType.SPHERE -> {
                    val dx = x - cx; val dy = y - cy; val dz = z - cz
                    (dx * dx + dy * dy + dz * dz <= r2) == def.inside
                }
            }
            if (kill) {
                buf.remove(i)
                removed++
            }
            i--
        }
        if (removed > 0) VfxSimulator.particlesKilled(removed)
    }
}

private class OscillateModule(val axisIr: VectorIR, val amplitude: ScalarIR, val frequency: Float, val randomPhase: Boolean) : ParticleModule, com.dimalab.storymodengine.client.vfx.gpu.GpuParticleModule {
    override val phase = ModulePhase.POST
    private val axis = FloatArray(3)

    override val gpuSignature = "oscillate"
    override val gpuParamCount = 8
    override fun gpuCode(p: com.dimalab.storymodengine.client.vfx.gpu.GpuParams) = """
        if (${p[0]} > 0.5) {
            float phase = ${p[6]} > 0.5 ? seed * 6.2831855 : 0.0;
            float shift = (sin(age * ${p[5]} + phase) - sin((age - ${p[7]}) * ${p[5]} + phase)) * ${p[4]};
            pos += vec3(${p[1]}, ${p[2]}, ${p[3]}) * shift;
        }
    """.trimIndent()
    override fun gpuParams(emitter: EmitterInstance, dt: Float, out: FloatArray, at: Int) {
        axisIr.eval(emitter.effect.eval, emitter.rng, axis)
        if (!normalize(axis)) {
            out[at] = 0f
            return
        }
        emitter.rotateYaw(axis)
        out[at] = 1f
        out[at + 1] = axis[0]; out[at + 2] = axis[1]; out[at + 3] = axis[2]
        out[at + 4] = amplitude.eval(emitter.effect.eval, emitter.rng)
        out[at + 5] = (Math.PI * 2.0 * frequency).toFloat()
        out[at + 6] = if (randomPhase) 1f else 0f
        out[at + 7] = dt
    }

    override fun update(emitter: EmitterInstance, buf: ParticleBuffer, dt: Float) {
        axisIr.eval(emitter.effect.eval, emitter.rng, axis)
        if (!normalize(axis)) return
        emitter.rotateYaw(axis)
        val a = amplitude.eval(emitter.effect.eval, emitter.rng)
        val w = (Math.PI * 2.0 * frequency).toFloat()
        for (i in 0 until buf.count) {
            val phase = if (randomPhase) buf.seed[i] * 6.2831855f else 0f
            val now = sin(buf.age[i] * w + phase)
            val before = sin((buf.age[i] - dt) * w + phase)
            val shift = (now - before) * a
            buf.x[i] += axis[0] * shift
            buf.y[i] += axis[1] * shift
            buf.z[i] += axis[2] * shift
        }
    }
}

private class FollowEmitterModule(val amount: Float) : ParticleModule, com.dimalab.storymodengine.client.vfx.gpu.GpuParticleModule {
    override val phase = ModulePhase.POST
    override val gpuSignature = "follow_emitter"
    override val gpuParamCount = 3
    override fun gpuCode(p: com.dimalab.storymodengine.client.vfx.gpu.GpuParams) = "{ vec3 d = vec3(${p[0]}, ${p[1]}, ${p[2]}); pos += d; prev += d; }"
    override fun gpuParams(emitter: EmitterInstance, dt: Float, out: FloatArray, at: Int) {
        val effect = emitter.effect
        val local = emitter.def.space == SimulationSpace.LOCAL
        out[at] = if (local) 0f else ((effect.posX - effect.prevPosX) * amount).toFloat()
        out[at + 1] = if (local) 0f else ((effect.posY - effect.prevPosY) * amount).toFloat()
        out[at + 2] = if (local) 0f else ((effect.posZ - effect.prevPosZ) * amount).toFloat()
    }
    override fun update(emitter: EmitterInstance, buf: ParticleBuffer, dt: Float) {
        if (emitter.def.space == SimulationSpace.LOCAL) return
        val effect = emitter.effect
        val dx = ((effect.posX - effect.prevPosX) * amount).toFloat()
        val dy = ((effect.posY - effect.prevPosY) * amount).toFloat()
        val dz = ((effect.posZ - effect.prevPosZ) * amount).toFloat()
        if (dx == 0f && dy == 0f && dz == 0f) return
        for (i in 0 until buf.count) {
            buf.x[i] += dx; buf.y[i] += dy; buf.z[i] += dz
            buf.px[i] += dx; buf.py[i] += dy; buf.pz[i] += dz
        }
    }
}

private class SpinBySpeedModule(val factor: Float) : ParticleModule, com.dimalab.storymodengine.client.vfx.gpu.GpuParticleModule {
    override val phase = ModulePhase.UPDATE
    override val gpuSignature = "spin_by_speed"
    override val gpuParamCount = 1
    override fun gpuCode(p: com.dimalab.storymodengine.client.vfx.gpu.GpuParams) = "spin = length(vel) * ${p[0]} * (seed > 0.5 ? 1.0 : -1.0);"
    override fun gpuParams(emitter: EmitterInstance, dt: Float, out: FloatArray, at: Int) {
        out[at] = factor
    }
    override fun update(emitter: EmitterInstance, buf: ParticleBuffer, dt: Float) {
        for (i in 0 until buf.count) {
            val s = sqrt(buf.vx[i] * buf.vx[i] + buf.vy[i] * buf.vy[i] + buf.vz[i] * buf.vz[i])
            val direction = if (buf.seed[i] > 0.5f) 1f else -1f
            buf.spin[i] = s * factor * direction
        }
    }
}
