package com.dimalab.storymodengine.client.vfx.sim

import com.dimalab.storymodengine.client.vfx.definition.ModuleDef
import com.dimalab.storymodengine.client.vfx.definition.SimulationSpace
import net.minecraft.client.Minecraft
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.Level
import net.minecraft.world.phys.AABB
import kotlin.math.abs

enum class EntityCollisionMode { BOUNCE, KILL, STOP, STICK }
enum class EntityTargets { LIVING, PLAYERS, ALL }

data class EntityCollisionDef(
    val mode: EntityCollisionMode,
    val bounce: Float,
    val every: Int,
    val targets: EntityTargets,
    val ignoreAttached: Boolean,
    val padding: Float,
    val push: Float,
    val maxRange: Float,
) : ModuleDef { override val type = "entity_collision" }

class EntityCollisionModule(private val def: EntityCollisionDef) : ParticleModule {

    override val phase = ModulePhase.POST
    private var counter = 0
    private val targets = ArrayList<Entity>()
    private val cache = HashMap<Int, Entity?>()

    override fun update(emitter: EmitterInstance, buf: ParticleBuffer, dt: Float) {
        val level = Minecraft.getInstance()?.level ?: return
        val effect = emitter.effect
        val local = emitter.def.space == SimulationSpace.LOCAL
        val ox = effect.originX + if (local) effect.offsetX() else 0f
        val oy = effect.originY + if (local) effect.offsetY() else 0f
        val oz = effect.originZ + if (local) effect.offsetZ() else 0f
        if (def.mode == EntityCollisionMode.STICK) followAnchors(level, buf, ox, oy, oz)
        counter++
        if (counter % def.every != 0 || buf.count == 0) return
        var minX = Double.POSITIVE_INFINITY
        var minY = Double.POSITIVE_INFINITY
        var minZ = Double.POSITIVE_INFINITY
        var maxX = Double.NEGATIVE_INFINITY
        var maxY = Double.NEGATIVE_INFINITY
        var maxZ = Double.NEGATIVE_INFINITY
        for (i in 0 until buf.count) {
            if (buf.flags[i] and ParticleBuffer.FLAG_STUCK != 0) continue
            val x = ox + buf.x[i]
            val y = oy + buf.y[i]
            val z = oz + buf.z[i]
            if (x < minX) minX = x
            if (y < minY) minY = y
            if (z < minZ) minZ = z
            if (x > maxX) maxX = x
            if (y > maxY) maxY = y
            if (z > maxZ) maxZ = z
        }
        if (minX > maxX) return
        val range = def.maxRange.toDouble()
        val cx = effect.originX + effect.offsetX()
        val cy = effect.originY + effect.offsetY()
        val cz = effect.originZ + effect.offsetZ()
        val pad = def.padding.toDouble()
        val area = AABB(
            maxOf(minX, cx - range) - pad, maxOf(minY, cy - range) - pad, maxOf(minZ, cz - range) - pad,
            minOf(maxX, cx + range) + pad, minOf(maxY, cy + range) + pad, minOf(maxZ, cz + range) + pad,
        )
        if (area.minX > area.maxX || area.minY > area.maxY || area.minZ > area.maxZ) return
        val attachedId = (effect.attach as? AttachTarget.ToEntity)?.entityId ?: Int.MIN_VALUE
        targets.clear()
        for (entity in level.getEntities(null as Entity?, area) { accepts(it) }) {
            if (def.ignoreAttached && entity.id == attachedId) continue
            targets += entity
        }
        if (targets.isEmpty()) return
        var removed = 0
        var i = buf.count - 1
        while (i >= 0) {
            if (buf.flags[i] and ParticleBuffer.FLAG_STUCK != 0) {
                i--
                continue
            }
            val wx = ox + buf.x[i]
            val wy = oy + buf.y[i]
            val wz = oz + buf.z[i]
            for (entity in targets) {
                val box = entity.boundingBox
                if (wx < box.minX - pad || wx > box.maxX + pad) continue
                if (wy < box.minY - pad || wy > box.maxY + pad) continue
                if (wz < box.minZ - pad || wz > box.maxZ + pad) continue
                emitter.collided(buf, i)
                when (def.mode) {
                    EntityCollisionMode.KILL -> {
                        buf.remove(i)
                        removed++
                    }
                    EntityCollisionMode.STOP -> {
                        buf.vx[i] = 0f
                        buf.vy[i] = 0f
                        buf.vz[i] = 0f
                        buf.flags[i] = buf.flags[i] or ParticleBuffer.FLAG_RESTING or ParticleBuffer.FLAG_COLLIDED
                    }
                    EntityCollisionMode.STICK -> {
                        buf.anchor[i] = entity.id
                        buf.ax[i] = (wx - entity.x).toFloat()
                        buf.ay[i] = (wy - entity.y).toFloat()
                        buf.az[i] = (wz - entity.z).toFloat()
                        buf.vx[i] = 0f
                        buf.vy[i] = 0f
                        buf.vz[i] = 0f
                        buf.flags[i] = buf.flags[i] or ParticleBuffer.FLAG_STUCK or ParticleBuffer.FLAG_RESTING or ParticleBuffer.FLAG_COLLIDED
                    }
                    EntityCollisionMode.BOUNCE -> bounce(buf, i, wx, wy, wz, box.inflate(pad), entity, ox, oy, oz)
                }
                break
            }
            i--
        }
        if (removed > 0) VfxSimulator.particlesKilled(removed)
    }

    private fun accepts(entity: Entity): Boolean {
        if (entity.isSpectator || !entity.isAlive) return false
        return when (def.targets) {
            EntityTargets.PLAYERS -> entity is Player
            EntityTargets.LIVING -> entity is LivingEntity
            EntityTargets.ALL -> true
        }
    }

    private fun bounce(buf: ParticleBuffer, i: Int, wx: Double, wy: Double, wz: Double, box: AABB, entity: Entity, ox: Double, oy: Double, oz: Double) {
        var best = wx - box.minX
        var axis = 0
        var sign = -1f
        val right = box.maxX - wx
        if (right < best) {
            best = right
            sign = 1f
        }
        val down = wy - box.minY
        if (down < best) {
            best = down
            axis = 1
            sign = -1f
        }
        val up = box.maxY - wy
        if (up < best) {
            best = up
            axis = 1
            sign = 1f
        }
        val back = wz - box.minZ
        if (back < best) {
            best = back
            axis = 2
            sign = -1f
        }
        if (box.maxZ - wz < best) {
            axis = 2
            sign = 1f
        }
        val motion = entity.deltaMovement
        val eps = 0.02
        when (axis) {
            0 -> {
                buf.x[i] = ((if (sign > 0f) box.maxX + eps else box.minX - eps) - ox).toFloat()
                buf.vx[i] = sign * abs(buf.vx[i]) * def.bounce + (motion.x * 20.0 * def.push).toFloat()
            }
            1 -> {
                buf.y[i] = ((if (sign > 0f) box.maxY + eps else box.minY - eps) - oy).toFloat()
                buf.vy[i] = sign * abs(buf.vy[i]) * def.bounce + (motion.y * 20.0 * def.push).toFloat()
            }
            else -> {
                buf.z[i] = ((if (sign > 0f) box.maxZ + eps else box.minZ - eps) - oz).toFloat()
                buf.vz[i] = sign * abs(buf.vz[i]) * def.bounce + (motion.z * 20.0 * def.push).toFloat()
            }
        }
        buf.flags[i] = buf.flags[i] or ParticleBuffer.FLAG_COLLIDED
    }

    private fun followAnchors(level: Level, buf: ParticleBuffer, ox: Double, oy: Double, oz: Double) {
        cache.clear()
        for (i in 0 until buf.count) {
            if (buf.flags[i] and ParticleBuffer.FLAG_STUCK == 0) continue
            val entity = cache.getOrPut(buf.anchor[i]) { level.getEntity(buf.anchor[i])?.takeIf { it.isAlive } }
            if (entity == null) {
                buf.flags[i] = buf.flags[i] and (ParticleBuffer.FLAG_STUCK or ParticleBuffer.FLAG_RESTING).inv()
                continue
            }
            buf.x[i] = (entity.x + buf.ax[i] - ox).toFloat()
            buf.y[i] = (entity.y + buf.ay[i] - oy).toFloat()
            buf.z[i] = (entity.z + buf.az[i] - oz).toFloat()
            buf.vx[i] = 0f
            buf.vy[i] = 0f
            buf.vz[i] = 0f
        }
    }

    companion object {
        fun register() {
            VfxModules.register(ModuleType("entity_collision", {
                EntityCollisionDef(
                    it.enum("mode", EntityCollisionMode.BOUNCE),
                    it.float("bounce", 0.5f),
                    it.int("every", 2).coerceAtLeast(1),
                    it.enum("targets", EntityTargets.LIVING),
                    it.bool("ignore_attached", true),
                    it.float("padding", 0.05f),
                    it.float("push", 1f),
                    it.float("max_range", 24f).coerceIn(1f, 128f),
                )
            }) { def, _ -> EntityCollisionModule(def as EntityCollisionDef) })
        }
    }
}
