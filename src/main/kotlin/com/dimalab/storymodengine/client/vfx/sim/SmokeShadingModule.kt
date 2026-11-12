package com.dimalab.storymodengine.client.vfx.sim

import com.dimalab.storymodengine.client.vfx.ir.ScalarIR
import net.minecraft.client.Minecraft
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

class SmokeShadingModule(
    private val ambient: Float,
    private val rim: Float,
    private val sun: Float,
    private val radius: ScalarIR?,
    private val response: Float,
    private val lightX: Float,
    private val lightY: Float,
    private val lightZ: Float,
    private val useLevelSun: Boolean,
    private val normalStrength: Float,
) : ParticleModule {

    override val phase = ModulePhase.UPDATE

    override fun update(emitter: EmitterInstance, buf: ParticleBuffer, dt: Float) {
        val n = buf.count
        if (n == 0) return
        val x = buf.x
        val y = buf.y
        val z = buf.z
        var cx = 0f
        var cy = 0f
        var cz = 0f
        for (i in 0 until n) {
            cx += x[i]; cy += y[i]; cz += z[i]
        }
        val inv = 1f / n
        cx *= inv; cy *= inv; cz *= inv

        var extent = 0f
        for (i in 0 until n) {
            val dx = x[i] - cx
            val dy = y[i] - cy
            val dz = z[i] - cz
            val d2 = dx * dx + dy * dy + dz * dz
            if (d2 > extent) extent = d2
        }
        var spread = sqrt(extent)
        val authored = radius?.eval(emitter.effect.eval, emitter.rng) ?: 0f
        if (authored > 0f) spread = authored
        if (spread < 0.05f) spread = 0.05f

        var lx = lightX
        var ly = lightY
        var lz = lightZ
        if (useLevelSun) {
            val level = Minecraft.getInstance()?.level
            if (level != null) {
                val angle = level.getSunAngle(1f)
                lx = -kotlin.math.sin(angle)
                ly = kotlin.math.cos(angle)
                lz = 0.25f
            }
        }
        val len = sqrt(lx * lx + ly * ly + lz * lz)
        if (len > 1e-4f) {
            lx /= len; ly /= len; lz /= len
        } else {
            lx = 0f; ly = 1f; lz = 0f
        }

        val blend = 1f - exp(-response * dt)
        val shade = buf.shade
        for (i in 0 until n) {
            val dx = x[i] - cx
            val dy = y[i] - cy
            val dz = z[i] - cz
            val dist = sqrt(dx * dx + dy * dy + dz * dz)
            val depth = (dist / spread).coerceIn(0f, 1f)
            var facing = 0f
            if (dist > 1e-4f) {
                val inv = 1f / dist
                val rx = dx * inv
                val ry = dy * inv
                val rz = dz * inv
                facing = rx * lx + ry * ly + rz * lz
                var bx = rx * normalStrength
                var by = ry * normalStrength + (1f - normalStrength)
                var bz = rz * normalStrength
                val blend = sqrt(bx * bx + by * by + bz * bz)
                if (blend > 1e-4f) {
                    bx /= blend; by /= blend; bz /= blend
                } else {
                    bx = 0f; by = 1f; bz = 0f
                }
                buf.nx[i] = bx
                buf.ny[i] = by
                buf.nz[i] = bz
            } else {
                buf.nx[i] = 0f
                buf.ny[i] = 1f
                buf.nz[i] = 0f
            }
            val lit = ambient + rim * depth * depth + sun * facing.coerceAtLeast(0f) * (0.35f + 0.65f * depth)
            val target = lit.coerceIn(0.02f, 2f)
            val current = shade[i]
            shade[i] = if (abs(target - current) < 1e-4f) target else current + (target - current) * blend
        }
    }
}

class CurlNoiseModule(
    private val strength: ScalarIR,
    private val frequency: Float,
    private val speed: Float,
    private val octaves: Int,
) : ParticleModule, com.dimalab.storymodengine.client.vfx.gpu.GpuParticleModule {

    override val phase = ModulePhase.UPDATE

    override val gpuSignature = "curl_noise"
    override val gpuParamCount = 4

    override fun gpuCode(p: com.dimalab.storymodengine.client.vfx.gpu.GpuParams) = """
        if (${p[0]} != 0.0) {
            vec3 cp = vec3(pos.x, pos.y + ${p[1]}, pos.z);
            int oct = int(${p[3]});
            float e = 0.35;
            float p1y = curlPotential(vec3(cp.x, cp.y + e, cp.z), 0.0, ${p[2]}, oct);
            float p2y = curlPotential(vec3(cp.x, cp.y - e, cp.z), 0.0, ${p[2]}, oct);
            float p1z = curlPotential(vec3(cp.x, cp.y, cp.z + e), 71.0, ${p[2]}, oct);
            float p2z = curlPotential(vec3(cp.x, cp.y, cp.z - e), 71.0, ${p[2]}, oct);
            float p1x = curlPotential(vec3(cp.x + e, cp.y, cp.z), 137.0, ${p[2]}, oct);
            float p2x = curlPotential(vec3(cp.x - e, cp.y, cp.z), 137.0, ${p[2]}, oct);
            vec3 curl = vec3((p1y - p2y) - (p1z - p2z), (p1z - p2z) - (p1x - p2x), (p1x - p2x) - (p1y - p2y));
            vel += curl * (${p[0]} / (2.0 * e));
        }
    """.trimIndent()

    override fun gpuParams(emitter: EmitterInstance, dt: Float, out: FloatArray, at: Int) {
        out[at] = strength.eval(emitter.effect.eval, emitter.rng) * dt
        out[at + 1] = emitter.time * speed
        out[at + 2] = frequency
        out[at + 3] = octaves.toFloat()
    }

    private fun potential(x: Float, y: Float, z: Float, offset: Float): Float {
        var total = 0f
        var amp = 1f
        var norm = 0f
        var freq = frequency
        for (o in 0 until octaves) {
            total += ValueNoise.sample(x * freq + offset, y * freq, z * freq + o * 23.1f) * amp
            norm += amp
            amp *= 0.5f
            freq *= 2.09f
        }
        return total / norm
    }

    override fun update(emitter: EmitterInstance, buf: ParticleBuffer, dt: Float) {
        val s = strength.eval(emitter.effect.eval, emitter.rng) * dt
        if (s == 0f) return
        val t = emitter.time * speed
        val e = 0.35f
        for (i in 0 until buf.count) {
            val px = buf.x[i]
            val py = buf.y[i] + t
            val pz = buf.z[i]

            val p1y = potential(px, py + e, pz, 0f)
            val p2y = potential(px, py - e, pz, 0f)
            val p1z = potential(px, py, pz + e, 71f)
            val p2z = potential(px, py, pz - e, 71f)
            val p1x = potential(px + e, py, pz, 137f)
            val p2x = potential(px - e, py, pz, 137f)

            val curlX = (p1y - p2y) - (p1z - p2z)
            val curlY = (p1z - p2z) - (p1x - p2x)
            val curlZ = (p1x - p2x) - (p1y - p2y)

            val scale = s / (2f * e)
            buf.vx[i] += curlX * scale
            buf.vy[i] += curlY * scale
            buf.vz[i] += curlZ * scale
        }
    }
}
