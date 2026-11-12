package com.dimalab.storymodengine.client.vfx.preview

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.vfx.ir.CompiledEffect
import com.dimalab.storymodengine.client.vfx.sim.EffectInstance
import com.dimalab.storymodengine.client.vfx.sim.VfxSimulator
import java.util.concurrent.ThreadLocalRandom

class EmitterStats {
    var name = ""
    var particles = 0
    var peak = 0
    var max = 0
    var spawnPerSecond = 0f
    var screenCoverage = 0f
    var muted = false
}

class VfxPreviewScene {

    var compiled: CompiledEffect? = null
        private set
    val instances = ArrayList<EffectInstance>()

    var seed = 0x5EEDL
    var playing by androidx.compose.runtime.mutableStateOf(true)
    var loop by androidx.compose.runtime.mutableStateOf(true)
    var speed = 1f
    var time = 0f
        private set
    var duration = 5f
    var originX = 0.0
    var originY = 0.0
    var originZ = 0.0

    var simulationMillis = 0f
        private set
    var peakParticles = 0
        private set
    val emitterStats = ArrayList<EmitterStats>()
    private val muted = HashSet<String>()
    private var soloed: String? = null

    private var accumulator = 0f
    private var lastNanos = 0L
    private var spawnedBefore = 0
    private var spawnWindow = 0f
    private var spawnSamples = 0

    val particleCount: Int get() = instances.sumOf { it.particleCount }

    val partial: Float get() = (accumulator / VfxSimulator.STEP).coerceIn(0f, 1f)

    fun setEffect(effect: CompiledEffect?) {
        val resume = time
        compiled = effect
        duration = effect?.let { estimateDuration(it) } ?: 5f
        if (effect != null && resume > VfxSimulator.STEP) seek(resume.coerceAtMost(MAX_RESUME_SECONDS)) else restart(false)
    }

    fun restart(newSeed: Boolean) {
        if (newSeed) seed = ThreadLocalRandom.current().nextLong()
        rebuild()
    }

    fun mute(name: String, value: Boolean) {
        if (value) muted += name else muted -= name
    }

    fun isMuted(name: String): Boolean = muted.contains(name)

    fun solo(name: String?) {
        soloed = name
    }

    fun soloed(): String? = soloed

    fun visible(name: String): Boolean {
        val solo = soloed
        if (solo != null) return solo == name
        return !muted.contains(name)
    }

    private fun rebuild() {
        dispose()
        val effect = compiled ?: return
        val instance = EffectInstance(effect, seed, originX, originY, originZ, null, 0)
        instance.cpuOnly = true
        instances += instance
        time = 0f
        accumulator = 0f
        peakParticles = 0
        lastNanos = 0L
        spawnedBefore = VfxSimulator.spawnedTotal
        spawnWindow = 0f
        spawnSamples = 0
    }

    fun moveTo(x: Double, y: Double, z: Double) {
        if (originX == x && originY == y && originZ == z) return
        originX = x
        originY = y
        originZ = z
        rebuild()
    }

    fun frame() {
        val now = System.nanoTime()
        val elapsed = if (lastNanos == 0L) 0f else ((now - lastNanos) / 1.0e9).toFloat().coerceIn(0f, 0.25f)
        lastNanos = now
        if (compiled == null) return
        if (!playing) {
            refreshStats(0f)
            return
        }
        accumulator += elapsed * speed.coerceIn(0.01f, 4f)
        var steps = 0
        var nanos = 0L
        while (accumulator >= VfxSimulator.STEP && steps < MAX_STEPS_PER_FRAME) {
            val start = System.nanoTime()
            advanceOnce()
            nanos += System.nanoTime() - start
            accumulator -= VfxSimulator.STEP
            steps++
        }
        if (accumulator > VfxSimulator.STEP) accumulator = VfxSimulator.STEP
        if (steps > 0) simulationMillis = (nanos / steps / 1.0e6).toFloat()
        if (loop && time >= duration) {
            rebuild()
            return
        }
        if (!loop && instances.isNotEmpty() && instances.all { !it.alive }) playing = false
        refreshStats(elapsed)
    }

    fun stepOnce() {
        if (compiled == null) return
        playing = false
        advanceOnce()
        refreshStats(0f)
    }

    fun seek(target: Float) {
        val effect = compiled ?: return
        val clamped = target.coerceIn(0f, MAX_SEEK_SECONDS)
        rebuild()
        val steps = (clamped / VfxSimulator.STEP).toInt().coerceAtMost(MAX_SEEK_STEPS)
        val start = System.nanoTime()
        for (i in 0 until steps) advanceOnce()
        if (steps > 0) simulationMillis = ((System.nanoTime() - start) / steps / 1.0e6).toFloat()
        accumulator = 0f
        refreshStats(0f)
        if (effect.emitters.isEmpty()) return
    }

    private fun advanceOnce() {
        VfxSimulator.stepExternal(instances, VfxSimulator.STEP)
        time += VfxSimulator.STEP
        val count = particleCount
        if (count > peakParticles) peakParticles = count
    }

    private fun refreshStats(elapsed: Float) {
        val effect = compiled
        if (effect == null) {
            emitterStats.clear()
            return
        }
        while (emitterStats.size < effect.emitters.size) emitterStats += EmitterStats()
        while (emitterStats.size > effect.emitters.size) emitterStats.removeAt(emitterStats.size - 1)
        for (index in effect.emitters.indices) {
            val def = effect.emitters[index]
            val stats = emitterStats[index]
            stats.name = def.name
            stats.max = def.max
            stats.muted = !visible(def.name)
            var live = 0
            for (instance in instances) {
                val emitter = instance.emitters.getOrNull(index) ?: continue
                live += emitter.count
            }
            if (live > stats.peak) stats.peak = live
            stats.particles = live
        }
        spawnWindow += elapsed
        spawnSamples++
        if (spawnWindow >= 0.5f) {
            val spawned = VfxSimulator.spawnedTotal - spawnedBefore
            val perSecond = spawned / spawnWindow
            var total = 0
            for (stats in emitterStats) total += stats.particles
            for (stats in emitterStats) {
                stats.spawnPerSecond = if (total > 0) perSecond * stats.particles / total else 0f
            }
            spawnedBefore = VfxSimulator.spawnedTotal
            spawnWindow = 0f
            spawnSamples = 0
        }
    }

    fun dispose() {
        for (instance in instances) instance.kill()
        instances.clear()
    }

    companion object {
        const val MAX_SEEK_SECONDS = 30f
        const val MAX_RESUME_SECONDS = 5f
        const val MAX_SEEK_STEPS = 1800
        private const val MAX_STEPS_PER_FRAME = 6

        fun estimateDuration(effect: CompiledEffect): Float {
            var longest = 0f
            for (emitter in effect.emitters) {
                val bursts = emitter.bursts.maxOfOrNull { it.time + it.interval * (it.cycles - 1) } ?: 0f
                val cycles = if (emitter.loop && emitter.loopCount > 0) emitter.loopCount else 1
                val span = emitter.delayMax + maxOf(emitter.duration * cycles, bursts) + 2f
                if (span > longest) longest = span
            }
            return longest.coerceIn(1f, 20f)
        }
    }
}
