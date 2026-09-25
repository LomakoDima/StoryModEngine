package com.dimalab.storymodengine.client.vfx

import com.dimalab.storymodengine.client.vfx.compile.VfxRegistry
import com.dimalab.storymodengine.client.vfx.definition.ParamKind
import com.dimalab.storymodengine.client.vfx.ir.CompiledEffect
import com.dimalab.storymodengine.common.actor.SmeActorEntity
import net.minecraft.client.Minecraft
import net.minecraft.nbt.CompoundTag
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.phys.Vec3

object ActorVfx {

    private class State(val actor: SmeActorEntity, var pulse: Int) {
        var handle: EffectHandle = EffectHandle.NONE
        var compiled: CompiledEffect? = null
        var params = CompoundTag()
        var mode = ""
        var timer = 0.0
    }

    private val states = HashMap<Int, State>()

    @JvmStatic
    fun tick(actor: SmeActorEntity) {
        val state = states[actor.id]?.takeIf { it.actor === actor }
            ?: State(actor, actor.pulseCount()).also { states[actor.id]?.handle?.kill(); states[actor.id] = it }
        val id = ResourceLocation.tryParse(actor.propString("effect"))
        val compiled = id?.let { VfxRegistry.get(it) }
        val props = actor.props()
        val params = props.getCompound("params")
        val mode = props.getString("mode")
        val pulse = actor.pulseCount()
        val pulsed = pulse != state.pulse
        state.pulse = pulse
        if (compiled == null || !props.getBoolean("enabled") || !inRange(actor, props.getDouble("range"))) {
            state.handle.stop()
            state.handle = EffectHandle.NONE
            state.compiled = null
            return
        }
        if (compiled !== state.compiled || mode != state.mode) {
            state.handle.kill()
            state.handle = EffectHandle.NONE
            state.compiled = compiled
            state.mode = mode
            state.timer = 0.0
            state.params = params
            if (mode == "script") return
        }
        if (params != state.params) {
            state.params = params
            applyParams(state.handle, compiled, params)
        }
        when (mode) {
            "interval" -> {
                state.timer -= 0.05
                if (state.timer <= 0.0) {
                    state.timer = props.getDouble("interval")
                    restart(state, compiled, params)
                }
            }
            "script" -> if (pulsed) restart(state, compiled, params)
            else -> if (!state.handle.isAlive) restart(state, compiled, params)
        }
    }

    private fun inRange(actor: SmeActorEntity, range: Double): Boolean {
        val camera = Minecraft.getInstance().gameRenderer.mainCamera
        val eye = if (camera.isInitialized) camera.position else Minecraft.getInstance().player?.eyePosition ?: return false
        return actor.position().distanceToSqr(eye) <= range * range
    }

    private fun restart(state: State, compiled: CompiledEffect, params: CompoundTag) {
        state.handle.stop()
        val values = HashMap<String, Double>()
        for (name in params.allKeys) {
            if (compiled.params.kindOf(name) != null) values[name] = params.getDouble(name)
        }
        state.handle = VfxEngine.playOn(compiled.id, state.actor, Vec3.ZERO, true, values)
    }

    private fun applyParams(handle: EffectHandle, compiled: CompiledEffect, params: CompoundTag) {
        if (!handle.isAlive) return
        val table = compiled.params
        for (index in table.names.indices) {
            val name = table.names[index]
            if (params.contains(name)) {
                val value = params.getDouble(name)
                if (table.kinds[index] == ParamKind.COLOR) handle.setColor(name, value.toLong().toInt()) else handle.setParam(name, value.toFloat())
            } else {
                handle.resetParam(name)
            }
        }
    }

    @JvmStatic
    fun handleOf(actor: SmeActorEntity): EffectHandle? = states[actor.id]?.takeIf { it.actor === actor }?.handle?.takeIf { it.isAlive }

    @JvmStatic
    fun sweep() {
        val level = Minecraft.getInstance().level
        val iterator = states.values.iterator()
        while (iterator.hasNext()) {
            val state = iterator.next()
            if (level == null || state.actor.isRemoved || state.actor.level() !== level) {
                state.handle.stop()
                iterator.remove()
            }
        }
    }

    @JvmStatic
    fun clear() {
        states.values.forEach { it.handle.kill() }
        states.clear()
    }
}
