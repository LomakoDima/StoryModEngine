package com.dimalab.storymodengine.client.vfx.sim

import com.dimalab.storymodengine.client.vfx.definition.ModuleDef
import com.dimalab.storymodengine.client.vfx.definition.ScalarDef
import com.dimalab.storymodengine.client.vfx.definition.SimulationSpace
import com.dimalab.storymodengine.client.vfx.ir.ScalarIR
import kotlin.math.min

data class SubEmitterDef(
    val target: String,
    val rate: ScalarDef,
    val inherit: Float,
    val burst: Int,
    val maxPerStep: Int,
    val spacing: Float,
) : ModuleDef {
    override val type = "sub_emitter"
}

class SubEmitterModule(
    private val target: String,
    private val rate: ScalarIR,
    private val inherit: Float,
    private val burst: Int,
    private val maxPerStep: Int,
    private val spacing: Float,
) : ParticleModule {

    override val phase = ModulePhase.UPDATE

    private var index = -2
    private var carry = FloatArray(0)
    private var lastX = FloatArray(0)
    private var lastY = FloatArray(0)
    private var lastZ = FloatArray(0)
    private val point = FloatArray(3)

    override fun init(emitter: EmitterInstance, buf: ParticleBuffer, from: Int, to: Int) {
        ensure(buf.capacity)
        for (i in from until to) {
            carry[i] = if (burst > 0) burst.toFloat() else 0f
            lastX[i] = buf.x[i]
            lastY[i] = buf.y[i]
            lastZ[i] = buf.z[i]
        }
    }

    override fun update(emitter: EmitterInstance, buf: ParticleBuffer, dt: Float) {
        val count = buf.count
        if (count == 0) return
        val effect = emitter.effect
        if (index == -2) index = effect.effect.emitters.indexOfFirst { it.name == target }
        if (index < 0) return
        val child = effect.emitters.getOrNull(index) ?: return
        if (child === emitter) return
        ensure(buf.capacity)
        val perSecond = rate.eval(effect.eval, emitter.rng)
        val step = perSecond * dt
        val local = emitter.def.space == SimulationSpace.LOCAL
        val childLocal = child.def.space == SimulationSpace.LOCAL
        val shiftX = if (local == childLocal) 0f else if (childLocal) -effect.offsetX() else effect.offsetX()
        val shiftY = if (local == childLocal) 0f else if (childLocal) -effect.offsetY() else effect.offsetY()
        val shiftZ = if (local == childLocal) 0f else if (childLocal) -effect.offsetZ() else effect.offsetZ()
        for (i in 0 until count) {
            var wanted = 0
            if (step > 0f) {
                carry[i] += step
                wanted = carry[i].toInt()
            } else if (carry[i] >= 1f) {
                wanted = carry[i].toInt()
            }
            if (spacing > 0f) {
                val dx = buf.x[i] - lastX[i]
                val dy = buf.y[i] - lastY[i]
                val dz = buf.z[i] - lastZ[i]
                if (dx * dx + dy * dy + dz * dz < spacing * spacing) {
                    wanted = 0
                } else {
                    lastX[i] = buf.x[i]
                    lastY[i] = buf.y[i]
                    lastZ[i] = buf.z[i]
                }
            }
            if (wanted <= 0) continue
            wanted = min(wanted, maxPerStep)
            carry[i] -= wanted.toFloat()
            val granted = VfxSimulator.grant(effect, child, wanted)
            if (granted <= 0) continue
            point[0] = buf.x[i] + shiftX
            point[1] = buf.y[i] + shiftY
            point[2] = buf.z[i] + shiftZ
            child.spawn(granted, point, buf.vx[i] * inherit, buf.vy[i] * inherit, buf.vz[i] * inherit)
        }
    }

    private fun ensure(capacity: Int) {
        if (carry.size >= capacity) return
        carry = carry.copyOf(capacity)
        lastX = lastX.copyOf(capacity)
        lastY = lastY.copyOf(capacity)
        lastZ = lastZ.copyOf(capacity)
    }
}
