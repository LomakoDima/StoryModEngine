package com.dimalab.storymodengine.client.vfx

import com.dimalab.storymodengine.client.model.ModelPoses
import com.dimalab.storymodengine.client.vfx.compile.VfxRegistry
import com.dimalab.storymodengine.client.vfx.definition.ParamKind
import com.dimalab.storymodengine.client.vfx.sim.AttachTarget
import com.dimalab.storymodengine.client.vfx.sim.EffectInstance
import com.dimalab.storymodengine.client.vfx.sim.VfxSimulator
import com.dimalab.storymodengine.common.logging.EngineLog
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.entity.Entity
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import java.util.concurrent.ThreadLocalRandom

class EffectHandle internal constructor(private val origin: EffectInstance?) {

    internal val instance: EffectInstance? get() = VfxEngine.resolve(origin)

    val isAlive: Boolean get() = instance?.alive == true

    val particleCount: Int get() = instance?.particleCount ?: 0

    fun setParam(name: String, value: Float): EffectHandle {
        instance?.let { if (!it.setParam(name, value)) VfxEngine.warnParam(it.effect.id, name) }
        return this
    }

    fun setColor(name: String, argb: Int): EffectHandle {
        instance?.let { if (!it.setColor(name, argb)) VfxEngine.warnParam(it.effect.id, name) }
        return this
    }

    fun param(name: String): Float = instance?.param(name) ?: 0f

    fun resetParam(name: String): EffectHandle {
        instance?.let { effect ->
            val table = effect.effect.params
            val index = table.indexOf(name)
            if (index >= 0) {
                val width = if (table.kinds[index] == ParamKind.COLOR) 4 else 1
                System.arraycopy(table.defaults, table.slots[index], effect.params, table.slots[index], width)
            }
        }
        return this
    }

    fun bounds(): AABB? = instance?.takeIf { it.alive }?.let {
        AABB(
            it.originX + it.boundsMinX, it.originY + it.boundsMinY, it.originZ + it.boundsMinZ,
            it.originX + it.boundsMaxX, it.originY + it.boundsMaxY, it.originZ + it.boundsMaxZ,
        )
    }

    fun moveTo(x: Double, y: Double, z: Double): EffectHandle {
        instance?.moveTo(x, y, z)
        return this
    }

    fun targetEntity(entity: Entity, bone: String? = null): EffectHandle {
        instance?.target = AttachTarget.ToEntity(entity.id, 0f, 0f, 0f, false, bone?.takeIf { it.isNotEmpty() })
        return this
    }

    fun targetPoint(x: Double, y: Double, z: Double): EffectHandle {
        instance?.target = AttachTarget.ToPoint(x, y, z)
        return this
    }

    fun stopAfter(seconds: Float): EffectHandle {
        instance?.lifetimeLimit = seconds.coerceAtLeast(0f)
        return this
    }

    fun stop() {
        instance?.stop(false)
    }

    fun kill() {
        instance?.stop(true)
    }

    companion object {
        @JvmField
        val NONE = EffectHandle(null)
    }
}

object VfxEngine {

    private val networked = HashMap<Int, EffectInstance>()
    private val warnedIds = HashSet<ResourceLocation>()
    private val warnedParams = HashSet<String>()

    @JvmStatic
    fun play(id: String, position: Vec3): EffectHandle =
        ResourceLocation.tryParse(id)?.let { play(it, position.x, position.y, position.z) } ?: EffectHandle.NONE

    @JvmStatic
    @JvmOverloads
    fun play(id: ResourceLocation, x: Double, y: Double, z: Double, params: Map<String, Double> = emptyMap(), seed: Long = ThreadLocalRandom.current().nextLong()): EffectHandle {
        val instance = spawn(id, x, y, z, null, params, seed, 0) ?: return EffectHandle.NONE
        return EffectHandle(instance)
    }

    @JvmStatic
    @JvmOverloads
    fun playOn(
        id: ResourceLocation,
        entity: Entity,
        offset: Vec3 = Vec3.ZERO,
        followYaw: Boolean = true,
        params: Map<String, Double> = emptyMap(),
        bone: String? = null,
    ): EffectHandle {
        val attach = AttachTarget.ToEntity(entity.id, offset.x.toFloat(), offset.y.toFloat(), offset.z.toFloat(), followYaw, bone?.takeIf { it.isNotEmpty() })
        val start = startPosition(entity, bone, offset)
        val instance = spawn(id, start.x, start.y, start.z, attach, params, ThreadLocalRandom.current().nextLong(), 0)
            ?: return EffectHandle.NONE
        return EffectHandle(instance)
    }

    @JvmStatic
    fun playAtBone(id: ResourceLocation, entity: Entity, bone: String?, follow: Boolean, offset: Vec3, params: Map<String, Double>): EffectHandle {
        if (follow) return playOn(id, entity, offset, true, params, bone)
        val start = startPosition(entity, bone, offset)
        return play(id, start.x, start.y, start.z, params)
    }

    @JvmStatic
    @JvmOverloads
    fun playBeam(
        id: ResourceLocation,
        from: Entity,
        to: Entity,
        fromBone: String? = null,
        toBone: String? = null,
        params: Map<String, Double> = emptyMap(),
    ): EffectHandle {
        val handle = playOn(id, from, Vec3(0.0, if (fromBone.isNullOrEmpty()) from.bbHeight * 0.6 else 0.0, 0.0), false, params, fromBone)
        handle.instance?.target = AttachTarget.ToEntity(to.id, 0f, 0f, 0f, false, toBone?.takeIf { it.isNotEmpty() })
        return handle
    }

    @JvmStatic
    fun playBeam(id: ResourceLocation, from: Vec3, to: Vec3, params: Map<String, Double> = emptyMap()): EffectHandle {
        val handle = play(id, from.x, from.y, from.z, params)
        handle.instance?.target = AttachTarget.ToPoint(to.x, to.y, to.z)
        return handle
    }

    private fun startPosition(entity: Entity, bone: String?, offset: Vec3): Vec3 {
        if (!bone.isNullOrEmpty()) {
            val out = org.joml.Vector3d()
            if (ModelPoses.boneWorld(entity.id, bone, out)) return Vec3(out.x + offset.x, out.y + offset.y, out.z + offset.z)
        }
        return Vec3(entity.x + offset.x, entity.y + offset.y, entity.z + offset.z)
    }

    private fun spawn(id: ResourceLocation, x: Double, y: Double, z: Double, attach: AttachTarget?, params: Map<String, Double>, seed: Long, depth: Int): EffectInstance? {
        if (Minecraft.getInstance().level == null) return null
        val compiled = VfxRegistry.get(id)
        if (compiled == null) {
            if (warnedIds.add(id)) {
                val error = VfxRegistry.errors()[id]
                EngineLog.channel("Vfx").warn("Unknown VFX '{}'{}", id, if (error != null) " — it failed to compile: $error" else "")
            }
            return null
        }
        val instance = EffectInstance(compiled, seed, x, y, z, attach, depth)
        for ((name, value) in params) applyParam(instance, name, value)
        VfxSimulator.add(instance)
        return instance
    }

    private fun applyParam(instance: EffectInstance, name: String, value: Double) {
        val ok = when (instance.effect.params.kindOf(name)) {
            ParamKind.COLOR -> instance.setColor(name, value.toLong().toInt())
            ParamKind.FLOAT -> instance.setParam(name, value.toFloat())
            null -> false
        }
        if (!ok) warnParam(instance.effect.id, name)
    }

    internal fun warnParam(id: ResourceLocation, name: String) {
        if (warnedParams.add("$id#$name")) EngineLog.channel("Vfx").warn("VFX '{}' has no parameter '{}'", id, name)
    }

    fun playChild(id: ResourceLocation, parent: EffectInstance, x: Float, y: Float, z: Float) {
        val params = HashMap<String, Double>()
        spawn(id, parent.originX + x, parent.originY + y, parent.originZ + z, null, params, parent.seed * 31 + x.toBits(), parent.depth + 1)?.let { child ->
            for (index in parent.effect.params.names.indices) {
                val name = parent.effect.params.names[index]
                val slot = parent.effect.params.slots[index]
                val targetSlot = child.effect.params.slotOf(name)
                if (targetSlot < 0 || child.effect.params.kindOf(name) != parent.effect.params.kinds[index]) continue
                val width = if (parent.effect.params.kinds[index] == ParamKind.COLOR) 4 else 1
                System.arraycopy(parent.params, slot, child.params, targetSlot, width)
            }
        }
    }

    fun onEffectRemoved(effect: EffectInstance) {
        if (effect.netId >= 0) networked.remove(effect.netId, effect)
    }

    private val replacements = java.util.WeakHashMap<EffectInstance, EffectInstance>()

    fun onEffectReplaced(old: EffectInstance, next: EffectInstance) {
        if (old === next) return
        replacements[old] = next
        if (old.netId >= 0) {
            next.netId = old.netId
            networked[old.netId] = next
        }
    }

    internal fun resolve(origin: EffectInstance?): EffectInstance? {
        val start = origin ?: return null
        var current = start
        while (true) current = replacements[current] ?: break
        if (current !== start) {
            var step = start
            while (step !== current) {
                val next = replacements[step] ?: break
                replacements[step] = current
                step = next
            }
        }
        return current
    }

    fun clear() {
        VfxSimulator.clear()
        networked.clear()
    }

    fun activeEffects(): List<EffectInstance> = VfxSimulator.effects()

    @JvmStatic
    fun onNetPlay(
        netId: Int, effect: String, x: Double, y: Double, z: Double,
        entityId: Int, offsetX: Float, offsetY: Float, offsetZ: Float, followYaw: Boolean,
        seed: Long, params: Map<String, Double>, bone: String,
        targetEntityId: Int, targetBone: String, hasTargetPoint: Boolean, targetX: Double, targetY: Double, targetZ: Double,
    ) {
        val id = ResourceLocation.tryParse(effect) ?: return
        val boneName = bone.takeIf { it.isNotEmpty() }
        val attach = if (entityId >= 0) AttachTarget.ToEntity(entityId, offsetX, offsetY, offsetZ, followYaw, boneName) else null
        val entity = if (entityId >= 0) Minecraft.getInstance().level?.getEntity(entityId) else null
        val start = if (entity != null) startPosition(entity, boneName, Vec3(offsetX.toDouble(), offsetY.toDouble(), offsetZ.toDouble())) else Vec3(x, y, z)
        val instance = spawn(id, start.x, start.y, start.z, attach, params, seed, 0) ?: return
        instance.target = when {
            targetEntityId >= 0 -> AttachTarget.ToEntity(targetEntityId, 0f, 0f, 0f, false, targetBone.takeIf { it.isNotEmpty() })
            hasTargetPoint -> AttachTarget.ToPoint(targetX, targetY, targetZ)
            else -> null
        }
        instance.netId = netId
        networked.put(netId, instance)?.stop(false)
    }

    @JvmStatic
    fun onNetParam(netId: Int, name: String, value: Double) {
        val instance = networked[netId] ?: return
        applyParam(instance, name, value)
    }

    @JvmStatic
    fun onNetStop(netId: Int, immediate: Boolean) {
        if (netId < 0) {
            if (immediate) clear() else VfxSimulator.effects().forEach { it.stop(false) }
            return
        }
        networked.remove(netId)?.stop(immediate)
    }
}
