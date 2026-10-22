package com.dimalab.storymodengine.client.model.locomotion

import com.dimalab.storymodengine.client.playermodel.PlayerModelSettings
import net.minecraft.client.Minecraft
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player

object LocomotionClient {

    const val WALK = 0
    const val RUN = 1
    const val SPRINT = 2

    const val LOOKING = 0
    const val VELOCITY = 1
    const val AIMING = 2

    private const val NPC_WALK_SPEED = 3.0f

    private val remoteGaits = HashMap<Int, Int>()
    private val remoteModes = HashMap<Int, Int>()

    @JvmStatic
    var walkToggled = false

    @JvmStatic
    fun applyRemote(entityId: Int, gait: Int, mode: Int) {
        remoteGaits[entityId] = gait
        remoteModes[entityId] = mode
    }

    @JvmStatic
    fun remoteGait(entityId: Int): Int = remoteGaits[entityId] ?: RUN

    @JvmStatic
    fun remoteMode(entityId: Int): Int = remoteModes[entityId] ?: LOOKING

    fun gait(entity: LivingEntity, speed: Float): Int {
        if (entity.isSprinting) return SPRINT
        if (entity is Player) {
            return if (entity === Minecraft.getInstance().player) {
                if (walkToggled) WALK else RUN
            } else {
                remoteGaits[entity.id] ?: RUN
            }
        }
        return if (speed < NPC_WALK_SPEED) WALK else RUN
    }

    fun selectedMode(entity: LivingEntity): Int {
        if (entity is Player) {
            return if (entity === Minecraft.getInstance().player) PlayerModelSettings.rotationMode else remoteModes[entity.id] ?: LOOKING
        }
        return VELOCITY
    }

    @JvmStatic
    fun forget(entityId: Int) {
        remoteGaits.remove(entityId)
        remoteModes.remove(entityId)
    }

    @JvmStatic
    fun clear() {
        remoteGaits.clear()
        remoteModes.clear()
        walkToggled = false
    }
}
