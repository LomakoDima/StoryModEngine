package com.dimalab.storymodengine.client.model.locomotion

import com.dimalab.storymodengine.client.model.LazyModelLoader
import com.dimalab.storymodengine.client.playermodel.Dodge
import com.dimalab.storymodengine.client.playermodel.PlayerModelRenderer
import com.dimalab.storymodengine.client.playermodel.PlayerModelSettings
import com.dimalab.storymodengine.common.entity.npc.NpcEntity
import com.dimalab.storymodengine.common.model.ModelDefinition
import net.minecraft.client.player.AbstractClientPlayer
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.BowItem
import net.minecraft.world.item.CrossbowItem
import net.minecraft.world.item.SpyglassItem
import net.minecraft.world.item.TridentItem

object LocomotionConfig {

    const val ALS_PROFILE = "storymodengine:als"

    private const val PLAYER_SCALE = 0.9375f
    private const val CROUCH_OFFSET = -0.125f

    fun model(entity: LivingEntity): ModelDefinition? = when (entity) {
        is AbstractClientPlayer -> if (PlayerModelRenderer.handles(entity)) {
            LazyModelLoader.resolveOrRequestByName(if (entity.modelName == "slim") PlayerModelRenderer.SLIM else PlayerModelRenderer.CLASSIC)
        } else null
        is NpcEntity -> entity.modelName().takeIf { it.isNotEmpty() }?.let { LazyModelLoader.resolveOrRequestByName(it) }
        else -> null
    }

    fun hasProfile(entity: LivingEntity): Boolean =
        model(entity)?.metadata()?.humanoid()?.profile() == ALS_PROFILE

    @JvmStatic
    fun enabledFor(entity: LivingEntity): Boolean = PlayerModelSettings.advancedLocomotion && when (entity) {
        is AbstractClientPlayer -> PlayerModelRenderer.handles(entity)
        else -> true
    }

    @JvmStatic
    fun active(entity: LivingEntity): Boolean = enabledFor(entity) && hasProfile(entity)

    fun footIk(entity: LivingEntity): Boolean = entity !is Player || PlayerModelSettings.footIk

    fun renderScale(entity: LivingEntity): Float = when (entity) {
        is Player -> PLAYER_SCALE
        is NpcEntity -> entity.npcScale()
        else -> 1f
    }

    fun renderOffsetY(entity: LivingEntity): Float = if (entity is Player && entity.isCrouching) CROUCH_OFFSET else 0f

    fun suspended(entity: LivingEntity): Boolean =
        entity.isSleeping || entity.isPassenger || entity.isFallFlying || entity.isVisuallySwimming ||
            entity.isAutoSpinAttack || !entity.isAlive || entity.deathTime > 0 ||
            (entity.onClimbable() && !entity.onGround()) || entity.isInWater && !entity.onGround() || Dodge.isRolling(entity)

    fun aiming(entity: LivingEntity): Boolean {
        if (entity.isUsingItem) {
            val item = entity.useItem.item
            if (item is BowItem || item is CrossbowItem || item is TridentItem || item is SpyglassItem) return true
        }
        return CrossbowItem.isCharged(entity.mainHandItem) || CrossbowItem.isCharged(entity.offhandItem)
    }

    fun rotationMode(entity: LivingEntity): Int =
        if (aiming(entity)) LocomotionClient.AIMING else LocomotionClient.selectedMode(entity)
}
