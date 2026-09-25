package com.dimalab.storymodengine.client.vfx.debug

import com.dimalab.storymodengine.client.vfx.EffectHandle
import com.dimalab.storymodengine.client.vfx.VfxEngine
import com.dimalab.storymodengine.client.vfx.compile.VfxRegistry
import com.dimalab.storymodengine.client.vfx.sim.VfxSimulator
import com.dimalab.storymodengine.common.logging.EngineLog
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import java.nio.file.Files
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object VfxBenchmark {

    class Result(
        val id: ResourceLocation,
        val instances: Int,
        val avgParticles: Double,
        val peakParticles: Int,
        val simMillis: Double,
        val renderMillis: Double,
        val frameMillis: Double,
        val rejects: Long,
    ) {
        val microsPerParticle: Double get() = if (avgParticles < 1.0) 0.0 else (simMillis + renderMillis) * 1000.0 / avgParticles
    }

    private const val WARMUP_SECONDS = 1.0

    private val queue = ArrayDeque<ResourceLocation>()
    private val results = ArrayList<Result>()
    private val handles = ArrayList<EffectHandle>()
    private val positions = ArrayList<DoubleArray>()
    private var current: ResourceLocation? = null
    private var instances = 1
    private var seconds = 4.0
    private var startedAt = 0L
    private var lastFrame = 0L
    private var frames = 0
    private var particleSum = 0L
    private var peak = 0
    private var simNanos = 0L
    private var renderNanos = 0L
    private var frameNanos = 0L
    private var rejectsAtStart = 0L

    val running: Boolean get() = current != null

    fun start(ids: List<ResourceLocation>, count: Int, duration: Double) {
        stop(false)
        queue.clear()
        queue.addAll(ids.filter { VfxRegistry.get(it) != null })
        results.clear()
        instances = count.coerceIn(1, 400)
        seconds = duration.coerceIn(1.0, 60.0)
        if (queue.isEmpty()) {
            say("Нет эффектов для замера")
            return
        }
        say(String.format(Locale.ROOT, "Замер VFX: %d эфф. × %d экз. × %.0f с (+%.0f с прогрев). Не двигайте камеру.", queue.size, instances, seconds, WARMUP_SECONDS))
        next()
    }

    fun stop(report: Boolean = true) {
        handles.forEach { it.kill() }
        handles.clear()
        current = null
        queue.clear()
        if (report && results.isNotEmpty()) report()
    }

    private fun next() {
        handles.forEach { it.kill() }
        handles.clear()
        val id = queue.removeFirstOrNull()
        if (id == null) {
            current = null
            report()
            return
        }
        current = id
        layout()
        for (position in positions) handles += VfxEngine.play(id, position[0], position[1], position[2])
        startedAt = System.nanoTime()
        lastFrame = startedAt
        frames = 0
        particleSum = 0
        peak = 0
        simNanos = 0
        renderNanos = 0
        frameNanos = 0
        rejectsAtStart = VfxStats.budgetRejects
        VfxStats.takeFrameTimes()
    }

    private fun layout() {
        positions.clear()
        val player = Minecraft.getInstance().player ?: return
        val yaw = Math.toRadians(player.yRot.toDouble())
        val forwardX = -sin(yaw)
        val forwardZ = cos(yaw)
        val rightX = -forwardZ
        val rightZ = forwardX
        val side = ceil(sqrt(instances.toDouble())).toInt()
        val spacing = 4.0
        val centerX = player.x + forwardX * (8.0 + side * spacing * 0.5)
        val centerZ = player.z + forwardZ * (8.0 + side * spacing * 0.5)
        for (index in 0 until instances) {
            val column = index % side - (side - 1) / 2.0
            val row = index / side - (side - 1) / 2.0
            positions += doubleArrayOf(
                centerX + rightX * column * spacing + forwardX * row * spacing,
                player.y,
                centerZ + rightZ * column * spacing + forwardZ * row * spacing,
            )
        }
    }

    fun frame() {
        val id = current ?: return
        if (Minecraft.getInstance().level == null) {
            stop(false)
            return
        }
        val now = System.nanoTime()
        val (sim, render) = VfxStats.takeFrameTimes()
        val elapsed = (now - startedAt) / 1.0e9
        for (i in handles.indices) {
            if (!handles[i].isAlive) {
                val position = positions[i]
                handles[i] = VfxEngine.play(id, position[0], position[1], position[2])
            }
        }
        if (elapsed >= WARMUP_SECONDS) {
            frames++
            val particles = VfxSimulator.totalParticles
            particleSum += particles
            if (particles > peak) peak = particles
            simNanos += sim
            renderNanos += render
            frameNanos += now - lastFrame
        } else {
            rejectsAtStart = VfxStats.budgetRejects
        }
        lastFrame = now
        if (elapsed >= WARMUP_SECONDS + seconds) {
            val n = frames.coerceAtLeast(1)
            results += Result(
                id, instances, particleSum.toDouble() / n, peak,
                simNanos / n / 1.0e6, renderNanos / n / 1.0e6, frameNanos / n / 1.0e6,
                VfxStats.budgetRejects - rejectsAtStart,
            )
            next()
        }
    }

    private fun report() {
        if (results.isEmpty()) return
        say("Итоги замера VFX (среднее за кадр):")
        for (r in results.sortedByDescending { it.simMillis + it.renderMillis }) {
            say(String.format(
                Locale.ROOT, "%s ×%d: %.0f част. (пик %d) · sim %.2f мс · render %.2f мс · кадр %.1f мс%s",
                r.id.path, r.instances, r.avgParticles, r.peakParticles, r.simMillis, r.renderMillis, r.frameMillis,
                if (r.rejects > 0) " · отказы бюджета ${r.rejects}" else "",
            ))
        }
        val file = Minecraft.getInstance().gameDirectory.toPath().resolve("sme_debug").resolve("vfx_bench.csv")
        try {
            Files.createDirectories(file.parent)
            val lines = ArrayList<String>()
            lines += "effect,instances,avg_particles,peak_particles,sim_ms,render_ms,frame_ms,us_per_particle,budget_rejects"
            for (r in results) {
                lines += String.format(
                    Locale.ROOT, "%s,%d,%.1f,%d,%.4f,%.4f,%.3f,%.4f,%d",
                    r.id, r.instances, r.avgParticles, r.peakParticles, r.simMillis, r.renderMillis, r.frameMillis, r.microsPerParticle, r.rejects,
                )
            }
            Files.write(file, lines)
            say("Таблица: $file")
            EngineLog.channel("Vfx").info("VFX benchmark written to {}:\n{}", file, lines.joinToString("\n"))
        } catch (e: Exception) {
            EngineLog.channel("Vfx").warn("Could not write the VFX benchmark: {}", e.toString())
        }
    }

    private fun say(message: String) {
        Minecraft.getInstance().player?.displayClientMessage(Component.literal(message), false)
    }
}
