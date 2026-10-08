package com.dimalab.storymodengine.client.playermodel

import com.dimalab.storymodengine.mixin.client.playermodel.EntityPositionAccessor
import net.minecraft.client.Minecraft
import net.minecraft.util.Mth
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.Pose
import net.minecraft.world.entity.vehicle.Boat
import net.minecraft.world.entity.vehicle.Minecart
import net.minecraft.world.phys.Vec3

object FirstPersonBody {

    private const val SNEAK_OFFSET = 0.27
    private const val VEHICLE_OFFSET = 0.20
    private const val SWIM_UP_OFFSET = 0.60
    private const val SWIM_DOWN_OFFSET = 0.50
    private const val BLOCK_GRACE_MS = 100L

    private var blockedUntil = 0L
    private var rendering = false

    private var savedPosition: Vec3 = Vec3.ZERO
    private var savedXo = 0.0
    private var savedYo = 0.0
    private var savedZo = 0.0
    private var savedXOld = 0.0
    private var savedYOld = 0.0
    private var savedZOld = 0.0
    private var savedBodyRot = 0f
    private var savedBodyRotO = 0f
    private var bodyRotOverridden = false

    @JvmStatic
    fun isRendering(entity: Entity): Boolean = rendering && entity === Minecraft.getInstance().cameraEntity

    @JvmStatic
    fun active(): Boolean {
        val minecraft = Minecraft.getInstance()
        val player = minecraft.player ?: return false
        if (minecraft.cameraEntity !== player || !minecraft.options.cameraType.isFirstPerson) return false
        if (!PlayerModelSettings.enabled || !PlayerModelSettings.firstPerson) return false
        if (player.isSpectator || player.isInvisible || Dodge.isRolling(player)) return false
        val now = System.currentTimeMillis()
        if (player.isSleeping || player.isAutoSpinAttack || player.isFallFlying ||
            (player.getSwimAmount(1f) != 0f && !player.isVisuallySwimming)
        ) {
            blockedUntil = now + BLOCK_GRACE_MS
            return false
        }
        if (now < blockedUntil || player.isScoping) return false
        return PlayerModelRenderer.ready(player)
    }

    @JvmStatic
    fun begin(entity: Entity, partialTick: Float) {
        val living = entity as? LivingEntity ?: return
        val base = PlayerModelSettings.backOffset
        val extra = base - PlayerModelSettings.DEFAULT_BACK_OFFSET
        var yaw = Mth.rotLerp(partialTick, living.yBodyRotO, living.yBodyRot)
        var y = 0.0
        val offset: Double
        bodyRotOverridden = false
        when {
            living.isVisuallySwimming -> {
                savedBodyRot = living.yBodyRot
                savedBodyRotO = living.yBodyRotO
                living.yBodyRot = living.yHeadRot
                living.yBodyRotO = living.yHeadRotO
                bodyRotOverridden = true
                yaw = Mth.rotLerp(partialTick, living.yHeadRotO, living.yHeadRot)
                offset = if (living.xRotO > 0f) SWIM_UP_OFFSET else SWIM_DOWN_OFFSET
                val pitch = Math.toRadians(living.xRotO.toDouble())
                y = if (living.xRotO > 0f && living.isUnderWater) 0.6 * Math.sin(pitch) else 0.01 * -Math.sin(pitch)
            }
            living.isCrouching || living.pose == Pose.CROUCHING -> offset = SNEAK_OFFSET + extra
            living.isPassenger -> {
                val vehicle = living.vehicle
                if (vehicle is LivingEntity && vehicle !is Boat && vehicle !is Minecart) {
                    yaw = riderBodyRot(Mth.rotLerp(partialTick, vehicle.yBodyRotO, vehicle.yBodyRot), living.yRot)
                }
                offset = VEHICLE_OFFSET + extra
            }
            else -> offset = base
        }
        val radians = Math.toRadians(yaw.toDouble())
        val dx = offset * Math.sin(radians)
        val dz = -offset * Math.cos(radians)

        val access = entity as EntityPositionAccessor
        savedPosition = access.`storymodengine$getPosition`()
        savedXo = entity.xo
        savedYo = entity.yo
        savedZo = entity.zo
        savedXOld = entity.xOld
        savedYOld = entity.yOld
        savedZOld = entity.zOld
        access.`storymodengine$setPosition`(savedPosition.add(dx, y, dz))
        entity.xo += dx
        entity.yo += y
        entity.zo += dz
        entity.xOld += dx
        entity.yOld += y
        entity.zOld += dz
        rendering = true
    }

    @JvmStatic
    fun end(entity: Entity) {
        if (!rendering) return
        rendering = false
        (entity as EntityPositionAccessor).`storymodengine$setPosition`(savedPosition)
        entity.xo = savedXo
        entity.yo = savedYo
        entity.zo = savedZo
        entity.xOld = savedXOld
        entity.yOld = savedYOld
        entity.zOld = savedZOld
        if (bodyRotOverridden && entity is LivingEntity) {
            entity.yBodyRot = savedBodyRot
            entity.yBodyRotO = savedBodyRotO
        }
        bodyRotOverridden = false
    }

    private fun riderBodyRot(vehicleBodyRot: Float, riderHeadRot: Float): Float {
        val head = Mth.wrapDegrees(riderHeadRot)
        val diff = Mth.wrapDegrees(head - vehicleBodyRot)
        var body = vehicleBodyRot
        if (Mth.abs(diff) > 50f) body = head - 50f * Math.signum(diff)
        return Mth.wrapDegrees(body)
    }
}
