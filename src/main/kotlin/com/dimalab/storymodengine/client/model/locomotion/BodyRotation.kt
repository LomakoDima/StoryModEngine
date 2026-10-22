package com.dimalab.storymodengine.client.model.locomotion

import com.dimalab.storymodengine.api.math.Damping
import com.dimalab.storymodengine.api.math.Numbers
import com.dimalab.storymodengine.client.replay.TakePlayback
import net.minecraft.world.entity.LivingEntity
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

object BodyRotation {

    private const val MOVE_SPEED = 0.6f
    private const val TICK = 0.05f
    private const val SOFT_LIMIT = 50f
    private const val HARD_LIMIT = 90f
    private const val WIDE_TURN = 135f
    private const val SOFT_DELAY_TICKS = 8
    private const val MANTLE_HALF_LIFE = 0.04f
    const val TURN_90_TICKS = 12f
    const val TURN_180_TICKS = 18f

    private class State {
        var body = 0f
        var initialized = false
        var turnFrom = 0f
        var turnAngle = 0f
        var turnTicks = -1f
        var turnLength = TURN_90_TICKS
        var softTicks = 0
    }

    private val states = HashMap<Int, State>()

    @JvmStatic
    fun tick(entity: LivingEntity) {
        if (!entity.level().isClientSide || TakePlayback.isPuppet(entity)) return
        if (!LocomotionConfig.active(entity)) {
            states.remove(entity.id)
            return
        }
        val state = states.getOrPut(entity.id) { State() }
        val mantleYaw = MantleClient.lockedYaw(entity)
        if (mantleYaw != null) {
            if (!state.initialized) state.body = entity.yBodyRot
            state.initialized = true
            state.body = Damping.wrapDegrees(Damping.decayAngle(state.body, mantleYaw, MANTLE_HALF_LIFE, TICK))
            state.turnTicks = -1f
            entity.yBodyRot = state.body
            return
        }
        if (!state.initialized || LocomotionConfig.suspended(entity)) {
            state.body = entity.yBodyRot
            state.initialized = true
            state.turnTicks = -1f
            state.softTicks = 0
            return
        }
        val head = entity.yHeadRot
        val vx = ((entity.x - entity.xo) * 20.0).toFloat()
        val vz = ((entity.z - entity.zo) * 20.0).toFloat()
        val speed = sqrt(vx * vx + vz * vz)
        val mode = LocomotionConfig.rotationMode(entity)
        val moving = speed > MOVE_SPEED

        if (moving || mode == LocomotionClient.AIMING) {
            state.turnTicks = -1f
            state.softTicks = 0
            val target = if (mode == LocomotionClient.VELOCITY && moving) velocityYaw(vx, vz) else head
            val halfLife = when (mode) {
                LocomotionClient.AIMING -> 0.03f
                LocomotionClient.VELOCITY -> 0.07f
                else -> 0.09f
            }
            state.body = Damping.wrapDegrees(Damping.decayAngle(state.body, target, halfLife, TICK))
        } else if (state.turnTicks >= 0f) {
            state.turnTicks += 1f
            val progress = (state.turnTicks / state.turnLength).coerceAtMost(1f)
            state.body = Damping.wrapDegrees(state.turnFrom + state.turnAngle * Numbers.smootherstep(progress))
            if (progress >= 1f) state.turnTicks = -1f
        } else {
            val offset = Damping.wrapDegrees(head - state.body)
            val magnitude = abs(offset)
            state.softTicks = if (magnitude > SOFT_LIMIT) state.softTicks + 1 else 0
            if (magnitude > HARD_LIMIT || state.softTicks > SOFT_DELAY_TICKS) {
                state.turnFrom = state.body
                state.turnAngle = offset
                state.turnLength = if (magnitude >= WIDE_TURN) TURN_180_TICKS else TURN_90_TICKS
                state.turnTicks = 0f
                state.softTicks = 0
            }
        }
        entity.yBodyRot = state.body
    }

    fun velocityYaw(vx: Float, vz: Float): Float = Math.toDegrees(atan2(-vx.toDouble(), vz.toDouble())).toFloat()

    @JvmStatic
    fun turnPhase(entity: LivingEntity, partialTick: Float): Float {
        val state = states[entity.id] ?: return -1f
        if (state.turnTicks < 0f) return -1f
        return ((state.turnTicks + partialTick) / state.turnLength).coerceIn(0f, 1f)
    }

    @JvmStatic
    fun turnAngle(entity: LivingEntity): Float {
        val state = states[entity.id] ?: return 0f
        return if (state.turnTicks < 0f) 0f else state.turnAngle
    }

    @JvmStatic
    fun forget(entityId: Int) {
        states.remove(entityId)
    }

    @JvmStatic
    fun clear() {
        states.clear()
    }
}
