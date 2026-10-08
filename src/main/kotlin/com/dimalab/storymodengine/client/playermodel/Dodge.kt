package com.dimalab.storymodengine.client.playermodel

import com.dimalab.storymodengine.common.movement.DodgePacket
import com.dimalab.storymodengine.common.movement.DodgeRequestPacket
import com.dimalab.storymodengine.common.network.Network
import net.minecraft.client.Minecraft
import net.minecraft.client.player.LocalPlayer
import net.minecraft.util.Mth
import net.minecraft.world.entity.Entity
import net.minecraft.world.phys.Vec3
import kotlin.math.abs
import kotlin.math.sin

object Dodge {

    const val FORWARD = 0
    const val BACK = 1
    const val LEFT = 2
    const val RIGHT = 3

    private const val DURATION_NANOS = DodgeRequestPacket.DURATION_TICKS * 50_000_000L
    private const val DIVE = 0.18f
    private const val ROLL_END = 0.78f
    private const val SPEED = 0.4
    private const val CAMERA_DROP = 0.95f

    private class Roll(val direction: Int, val start: Long)

    private val rolls = HashMap<Int, Roll>()
    private var localTicks = -1
    private var localDirection = FORWARD
    private var localYaw = 0f
    private var cooldownUntil = 0L

    @JvmStatic
    fun remote(entityId: Int, direction: Int) {
        rolls[entityId] = Roll(direction, System.nanoTime())
    }

    @JvmStatic
    fun tryStart(player: LocalPlayer) {
        val level = player.level()
        if (level.gameTime < cooldownUntil || localTicks >= 0) return
        if (!player.onGround() || player.isPassenger || player.isSpectator || player.isSleeping || player.isFallFlying ||
            player.isSwimming || player.isInWater || player.abilities.flying || player.isUsingItem || player.isCrouching
        ) return
        val forward = player.input.forwardImpulse
        val left = player.input.leftImpulse
        localDirection = when {
            abs(left) > abs(forward) && left > 0f -> LEFT
            abs(left) > abs(forward) && left < 0f -> RIGHT
            forward < 0f -> BACK
            else -> FORWARD
        }
        localYaw = player.yRot
        localTicks = 0
        cooldownUntil = level.gameTime + DodgeRequestPacket.DURATION_TICKS + DodgeRequestPacket.COOLDOWN_TICKS
        player.isSprinting = false
        rolls[player.id] = Roll(localDirection, System.nanoTime())
        Network.sendToServer(DodgeRequestPacket(localDirection))
    }

    @JvmStatic
    fun tick(player: LocalPlayer) {
        if (localTicks < 0) return
        if (localTicks >= DodgeRequestPacket.DURATION_TICKS || player.isInWater || player.isPassenger) {
            localTicks = -1
            return
        }
        val progress = localTicks / DodgeRequestPacket.DURATION_TICKS.toFloat()
        val strength = when {
            progress < 0.7f -> 1.0
            else -> 1.0 - (progress - 0.7) / 0.3 * 0.7
        }
        val direction = worldDirection(localDirection, localYaw)
        val motion = player.deltaMovement
        player.setDeltaMovement(direction.x * SPEED * strength, motion.y, direction.z * SPEED * strength)
        localTicks++
    }

    private fun worldDirection(direction: Int, yaw: Float): Vec3 {
        val radians = yaw * Mth.DEG_TO_RAD
        val forward = Vec3(-Mth.sin(radians).toDouble(), 0.0, Mth.cos(radians).toDouble())
        val left = Vec3(Mth.cos(radians).toDouble(), 0.0, Mth.sin(radians).toDouble())
        return when (direction) {
            BACK -> forward.scale(-1.0)
            LEFT -> left
            RIGHT -> left.scale(-1.0)
            else -> forward
        }
    }

    @JvmStatic
    fun progress(entity: Entity): Float {
        val roll = rolls[entity.id] ?: return 0f
        val value = (System.nanoTime() - roll.start).toFloat() / DURATION_NANOS
        if (value >= 1f) {
            rolls.remove(entity.id)
            return 0f
        }
        return value.coerceAtLeast(0.0001f)
    }

    @JvmStatic
    fun direction(entity: Entity): Float = (rolls[entity.id]?.direction ?: -1).toFloat()

    @JvmStatic
    fun isRolling(entity: Entity): Boolean = progress(entity) > 0f

    private fun ease(t: Float): Float = t * t * (3f - 2f * t)

    private fun rollAmount(progress: Float): Float =
        if (progress >= ROLL_END) 1f else ease(((progress - DIVE) / (ROLL_END - DIVE)).coerceIn(0f, 1f))

    private fun ownFirstPerson(): Pair<Float, Int>? {
        val minecraft = Minecraft.getInstance()
        val player = minecraft.player ?: return null
        if (minecraft.cameraEntity !== player || !minecraft.options.cameraType.isFirstPerson) return null
        val progress = progress(player)
        if (progress <= 0f) return null
        return progress to (rolls[player.id]?.direction ?: FORWARD)
    }

    @JvmStatic
    fun cameraPitch(pitch: Float): Float {
        val (progress, direction) = ownFirstPerson() ?: return pitch
        return when (direction) {
            FORWARD -> pitch + 360f * rollAmount(progress)
            BACK -> pitch - 360f * rollAmount(progress)
            else -> pitch
        }
    }

    @JvmStatic
    fun cameraRoll(roll: Float): Float {
        val (progress, direction) = ownFirstPerson() ?: return roll
        return when (direction) {
            LEFT -> roll - 360f * rollAmount(progress)
            RIGHT -> roll + 360f * rollAmount(progress)
            else -> roll
        }
    }

    @JvmStatic
    fun cameraDrop(): Float {
        val (progress, _) = ownFirstPerson() ?: return 0f
        return CAMERA_DROP * sin(progress * Math.PI).toFloat()
    }

    fun clear() {
        rolls.clear()
        localTicks = -1
    }
}
