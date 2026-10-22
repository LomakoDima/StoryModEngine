package com.dimalab.storymodengine.client.model.locomotion

import net.minecraft.world.entity.Entity
import net.minecraft.world.level.ClipContext
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec3

fun interface GroundSampler {

    fun probe(x: Double, z: Double, fromY: Double, toY: Double): Double
}

class LevelGround : GroundSampler {

    @JvmField var entity: Entity? = null

    override fun probe(x: Double, z: Double, fromY: Double, toY: Double): Double {
        val source = entity ?: return Double.NaN
        val hit = source.level().clip(ClipContext(Vec3(x, fromY, z), Vec3(x, toY, z), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, source))
        return if (hit.type == HitResult.Type.BLOCK) hit.location.y else Double.NaN
    }
}
