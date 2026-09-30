package com.dimalab.storymodengine.client.vfx.render

import com.dimalab.storymodengine.client.vfx.sim.ParticleBuffer
import net.minecraft.core.BlockPos
import net.minecraft.world.level.Level
import kotlin.math.floor
import kotlin.math.sqrt

object VfxSoftFallback {

    private const val SAMPLES = 4
    private const val REFRESH = 0.08f
    private const val FLOOR = 0.35f
    private const val OCCLUDED = 0.2f

    var enabled = true

    private val cursor = BlockPos.MutableBlockPos()

    fun active(soft: Float): Boolean = enabled && soft > 0f && !VfxParticleShader.usable()

    fun factor(
        buf: ParticleBuffer,
        index: Int,
        level: Level,
        worldX: Double,
        worldY: Double,
        worldZ: Double,
        camX: Double,
        camY: Double,
        camZ: Double,
        distance: Float,
    ): Float {
        val age = buf.age[index]
        if (buf.softAge[index] >= 0f && age - buf.softAge[index] < REFRESH) return buf.soft[index]
        var dirX = worldX - camX
        var dirY = worldY - camY
        var dirZ = worldZ - camZ
        val length = sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ)
        if (length < 1e-4) {
            buf.soft[index] = 1f
            buf.softAge[index] = age
            return 1f
        }
        dirX /= length
        dirY /= length
        dirZ /= length
        var clear = SAMPLES
        for (step in 1..SAMPLES) {
            val reach = distance * step / SAMPLES
            cursor.set(
                floor(worldX + dirX * reach).toInt(),
                floor(worldY + dirY * reach).toInt(),
                floor(worldZ + dirZ * reach).toInt(),
            )
            if (level.getBlockState(cursor).isSolidRender(level, cursor)) {
                clear = step - 1
                break
            }
        }
        cursor.set(floor(worldX).toInt(), floor(worldY).toInt(), floor(worldZ).toInt())
        val value = if (level.getBlockState(cursor).isSolidRender(level, cursor)) {
            OCCLUDED
        } else {
            val reach = clear.toFloat() / SAMPLES
            FLOOR + (1f - FLOOR) * reach * reach * (3f - 2f * reach)
        }
        buf.soft[index] = value
        buf.softAge[index] = age
        return value
    }
}
