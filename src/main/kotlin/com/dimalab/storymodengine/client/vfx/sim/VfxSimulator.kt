package com.dimalab.storymodengine.client.vfx.sim

import com.dimalab.storymodengine.client.vfx.VfxEngine
import com.dimalab.storymodengine.client.vfx.debug.VfxStats
import com.dimalab.storymodengine.client.vfx.definition.SimulateMode
import com.dimalab.storymodengine.client.vfx.definition.VfxPriority
import com.dimalab.storymodengine.client.vfx.ir.SubEmitterIR
import net.minecraft.client.Minecraft
import java.util.IdentityHashMap
import java.util.SplittableRandom
import kotlin.math.sqrt

object VfxSimulator {

    const val STEP = 1f / 60f
    private const val MAX_STEPS_PER_FRAME = 4
    const val MAX_CHILD_DEPTH = 2
    private const val EVENT_PASSES = 4

    var maxParticles = 40_000
    var totalParticles = 0
        private set
    var spawnedTotal = 0
        private set
    private var captureSink: ((EffectInstance) -> Unit)? = null
    var partial = 0f
        private set

    private val effects = ArrayList<EffectInstance>()
    private val incoming = ArrayList<EffectInstance>()
    private var accumulator = 0f
    private var lastNanos = 0L

    private class QueuedEvent {
        lateinit var effect: EffectInstance
        lateinit var rule: SubEmitterIR
        val source = SpawnSource()
        var count = 0
    }

    private val queue = ArrayList<QueuedEvent>()
    private val eventPool = ArrayList<QueuedEvent>()
    private var queued = 0
    private val eventBudget = IdentityHashMap<SubEmitterIR, IntArray>()

    fun effects(): List<EffectInstance> = effects

    fun rebind(id: net.minecraft.resources.ResourceLocation, compiled: com.dimalab.storymodengine.client.vfx.ir.CompiledEffect): Int {
        var count = 0
        count += rebindList(effects, id, compiled)
        count += rebindList(incoming, id, compiled)
        return count
    }

    fun discard(id: net.minecraft.resources.ResourceLocation): Int {
        var count = 0
        for (list in listOf(effects, incoming)) {
            var i = list.size - 1
            while (i >= 0) {
                val instance = list[i]
                if (instance.effect.id == id) {
                    instance.kill()
                    VfxEngine.onEffectRemoved(instance)
                    list.removeAt(i)
                    count++
                }
                i--
            }
        }
        return count
    }

    private fun rebindList(
        list: MutableList<EffectInstance>,
        id: net.minecraft.resources.ResourceLocation,
        compiled: com.dimalab.storymodengine.client.vfx.ir.CompiledEffect,
    ): Int {
        var count = 0
        for (i in list.indices) {
            val old = list[i]
            if (old.effect.id != id) continue
            val next = EffectInstance(compiled, old.seed, old.originX, old.originY, old.originZ, old.attach, old.depth)
            val table = old.effect.params
            for (index in table.names.indices) {
                val name = table.names[index]
                val slot = compiled.params.slotOf(name)
                if (slot < 0 || compiled.params.kindOf(name) != table.kinds[index]) continue
                val width = if (table.kinds[index] == com.dimalab.storymodengine.client.vfx.definition.ParamKind.COLOR) 4 else 1
                System.arraycopy(old.params, table.slots[index], next.params, slot, width)
            }
            next.target = old.target
            next.cpuOnly = old.cpuOnly
            if (old.lifetimeLimit > 0f) next.lifetimeLimit = (old.lifetimeLimit - old.time).coerceAtLeast(VfxSimulator.STEP)
            if (old.state != EffectState.PLAYING) next.stop(false)
            old.kill()
            VfxEngine.onEffectReplaced(old, next)
            list[i] = next
            count++
        }
        return count
    }

    fun add(instance: EffectInstance) {
        val sink = captureSink
        if (sink != null) sink(instance) else incoming += instance
    }

    fun stepExternal(list: MutableList<EffectInstance>, dt: Float) {
        if (list.isEmpty()) return
        val previous = captureSink
        captureSink = { list += it }
        try {
            eventBudget.clear()
            val size = list.size
            for (i in 0 until size) {
                val effect = list[i]
                effect.distance = 0f
                effect.spawnScale = 1f
                effect.step(dt, this)
            }
            var pass = 0
            while (queued > 0 && pass < EVENT_PASSES) {
                processEvents()
                pass++
            }
            queued = 0
        } finally {
            captureSink = previous
        }
        var i = list.size - 1
        while (i >= 0) {
            val effect = list[i]
            if (!effect.alive) {
                effect.kill()
                VfxEngine.onEffectRemoved(effect)
                list.removeAt(i)
            }
            i--
        }
    }

    fun frame() {
        val minecraft = Minecraft.getInstance()
        val now = System.nanoTime()
        val elapsed = if (lastNanos == 0L) 0f else ((now - lastNanos) / 1.0e9).toFloat().coerceIn(0f, 0.25f)
        lastNanos = now
        if (minecraft.level == null) {
            if (effects.isNotEmpty() || incoming.isNotEmpty()) clear()
            return
        }
        if (minecraft.isPaused) return
        accumulator += elapsed
        var steps = 0
        val start = System.nanoTime()
        while (accumulator >= STEP && steps < MAX_STEPS_PER_FRAME) {
            step(STEP)
            accumulator -= STEP
            steps++
        }
        if (accumulator > STEP) accumulator = STEP
        partial = (accumulator / STEP).coerceIn(0f, 1f)
        if (steps > 0) VfxStats.recordSimulation(System.nanoTime() - start, steps)
    }

    private fun step(dt: Float) {
        if (incoming.isNotEmpty()) {
            effects.addAll(incoming)
            incoming.clear()
        }
        val camera = Minecraft.getInstance().gameRenderer.mainCamera.position
        eventBudget.clear()
        var culled = 0
        for (effect in effects) {
            val dx = effect.posX - camera.x
            val dy = effect.posY - camera.y
            val dz = effect.posZ - camera.z
            effect.distance = sqrt(dx * dx + dy * dy + dz * dz).toFloat()
            val scale = effect.effect.spawnScaleAt(effect.distance)
            effect.spawnScale = if (effect.effect.priority == VfxPriority.CRITICAL) maxOf(scale, 1f) else scale
            if (scale <= 0f) {
                culled++
                if (effect.effect.simulate == SimulateMode.NEAR && effect.particleCount == 0 && effect.distance > effect.effect.cullDistance * 1.5f) {
                    effect.advanceIdle(dt)
                    continue
                }
            }
            effect.step(dt, this)
        }
        VfxStats.distanceCulled = culled
        var pass = 0
        while (queued > 0 && pass < EVENT_PASSES) {
            processEvents()
            pass++
        }
        queued = 0
        var i = effects.size - 1
        while (i >= 0) {
            val effect = effects[i]
            if (!effect.alive) {
                effect.kill()
                VfxEngine.onEffectRemoved(effect)
                effects[i] = effects[effects.size - 1]
                effects.removeAt(effects.size - 1)
            }
            i--
        }
    }

    private fun budgetFraction(priority: VfxPriority): Float = when (priority) {
        VfxPriority.LOW -> 0.75f
        VfxPriority.NORMAL -> 0.9f
        VfxPriority.HIGH -> 1f
        VfxPriority.CRITICAL -> 1.25f
    }

    fun grant(effect: EffectInstance, emitter: EmitterInstance, wanted: Int): Int {
        if (wanted <= 0) return 0
        val globalLimit = (maxParticles * budgetFraction(effect.effect.priority)).toInt()
        val global = globalLimit - totalParticles
        val effectFree = effect.effect.maxParticles - effect.particleCount
        val emitterFree = (emitter.buffer?.free ?: emitter.def.max).coerceAtMost(emitter.def.max - emitter.count)
        val granted = minOf(wanted, global, effectFree, emitterFree).coerceAtLeast(0)
        if (granted < wanted) VfxStats.budgetRejects += wanted - granted
        return granted
    }

    fun particlesSpawned(count: Int) {
        totalParticles += count
        spawnedTotal += count
        VfxStats.spawned += count
    }

    fun particlesKilled(count: Int) {
        totalParticles -= count
        VfxStats.killed += count
    }

    fun onParticlesRemoved(count: Int) {
        if (count > 0) particlesKilled(count)
    }

    fun queueEvent(effect: EffectInstance, rule: SubEmitterIR, source: SpawnSource, rng: SplittableRandom) {
        val used = eventBudget.getOrPut(rule) { IntArray(1) }
        if (used[0] >= rule.limitPerStep) return
        val raw = rule.count.eval(effect.eval, rng).coerceAtLeast(0f)
        var count = raw.toInt()
        if (rng.nextDouble() < raw - count) count++
        count = minOf(count, rule.limitPerStep - used[0])
        if (count <= 0) return
        used[0] += count
        val entry = if (queued < queue.size) queue[queued] else (eventPool.removeLastOrNull() ?: QueuedEvent()).also { queue += it }
        entry.effect = effect
        entry.rule = rule
        entry.source.copyFrom(source)
        entry.source.rule = rule
        entry.count = count
        queued++
    }

    fun flushEvents() {
        var pass = 0
        while (queued > 0 && pass < EVENT_PASSES) {
            processEvents()
            pass++
        }
        queued = 0
        eventBudget.clear()
    }

    private fun processEvents() {
        val total = queued
        val batch = ArrayList<QueuedEvent>(total)
        for (i in 0 until total) batch += queue[i]
        queued = 0
        queue.clear()
        for (entry in batch) {
            val effect = entry.effect
            val rule = entry.rule
            if (!effect.alive) continue
            if (rule.targetEmitter >= 0) {
                val target = effect.emitters[rule.targetEmitter]
                val granted = grant(effect, target, entry.count)
                if (granted > 0) target.spawnFrom(granted, entry.source)
            } else if (rule.effect != null && effect.depth < MAX_CHILD_DEPTH) {
                repeat(entry.count) { VfxEngine.playChild(rule.effect, effect, entry.source.toX, entry.source.toY, entry.source.toZ) }
            }
        }
        eventPool.addAll(batch)
    }

    fun clear() {
        for (effect in effects) {
            effect.kill()
            VfxEngine.onEffectRemoved(effect)
        }
        for (effect in incoming) effect.kill()
        effects.clear()
        incoming.clear()
        queue.clear()
        queued = 0
        totalParticles = 0
        accumulator = 0f
    }
}
