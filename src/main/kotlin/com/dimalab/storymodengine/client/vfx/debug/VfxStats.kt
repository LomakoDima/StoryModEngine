package com.dimalab.storymodengine.client.vfx.debug

import com.dimalab.storymodengine.client.vfx.compile.VfxRegistry
import com.dimalab.storymodengine.client.vfx.render.VfxAtlas
import com.dimalab.storymodengine.client.vfx.sim.VfxSimulator
import com.mojang.blaze3d.vertex.PoseStack
import net.minecraft.client.Camera
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.LevelRenderer
import net.minecraft.client.renderer.RenderType
import java.util.Locale

object VfxStats {

    var spawned = 0L
    var killed = 0L
    var budgetRejects = 0L
    var distanceCulled = 0
    var frustumCulled = 0
        private set
    var drawCalls = 0
        private set
    var vertices = 0
        private set
    var spawnedPerSecond = 0L
        private set
    var killedPerSecond = 0L
        private set
    var rejectsPerSecond = 0L
        private set
    var simMillis = 0.0
        private set
    var renderMillis = 0.0
        private set
    var peakParticles = 0
        private set

    private var frameSimNanos = 0L
    private var frameRenderNanos = 0L

    fun takeFrameTimes(): Pair<Long, Long> {
        val result = frameSimNanos to frameRenderNanos
        frameSimNanos = 0
        frameRenderNanos = 0
        return result
    }

    private var windowStart = 0L
    private var spawnedMark = 0L
    private var killedMark = 0L
    private var rejectsMark = 0L
    private var simNanos = 0L
    private var simFrames = 0
    private var renderNanos = 0L
    private var renderFrames = 0

    fun recordSimulation(nanos: Long, steps: Int) {
        frameSimNanos += nanos
        simNanos += nanos
        simFrames++
        peakParticles = maxOf(peakParticles, VfxSimulator.totalParticles)
        roll()
    }

    fun recordRender(nanos: Long, calls: Int, vertexCount: Int, culled: Int) {
        frameRenderNanos += nanos
        renderNanos += nanos
        renderFrames++
        drawCalls = calls
        vertices = vertexCount
        frustumCulled = culled
    }

    private fun roll() {
        val now = System.nanoTime()
        if (windowStart == 0L) windowStart = now
        if (now - windowStart < 1_000_000_000L) return
        spawnedPerSecond = spawned - spawnedMark
        killedPerSecond = killed - killedMark
        rejectsPerSecond = budgetRejects - rejectsMark
        spawnedMark = spawned
        killedMark = killed
        rejectsMark = budgetRejects
        simMillis = if (simFrames == 0) 0.0 else simNanos / simFrames / 1.0e6
        renderMillis = if (renderFrames == 0) 0.0 else renderNanos / renderFrames / 1.0e6
        simNanos = 0
        simFrames = 0
        renderNanos = 0
        renderFrames = 0
        windowStart = now
    }

    fun lines(): List<String> {
        val effects = VfxSimulator.effects()
        val emitters = effects.sumOf { effect -> effect.emitters.count { !it.finished } }
        return listOf(
            "SME VFX",
            String.format(Locale.ROOT, "effects %d · emitters %d · particles %d / %d (peak %d)", effects.size, emitters, VfxSimulator.totalParticles, VfxSimulator.maxParticles, peakParticles),
            String.format(Locale.ROOT, "spawned %d/s · killed %d/s · budget rejects %d/s", spawnedPerSecond, killedPerSecond, rejectsPerSecond),
            String.format(Locale.ROOT, "batches %d · vertices %d", drawCalls, vertices),
            String.format(Locale.ROOT, "culled: distance %d · frustum %d", distanceCulled, frustumCulled),
            String.format(Locale.ROOT, "sim %.2f ms/frame · render %.2f ms/frame", simMillis, renderMillis),
            String.format(Locale.ROOT, "defs %d (%d errors) · atlas pages %d", VfxRegistry.count(), VfxRegistry.errors().size, VfxAtlas.pages.size),
        ) + com.dimalab.storymodengine.client.vfx.gpu.GpuVfx.lines()
    }

    fun backendLines(): List<String> {
        val out = ArrayList<String>()
        for (effect in VfxSimulator.effects()) {
            for (emitter in effect.emitters) {
                if (emitter.backendReason.isEmpty()) continue
                val backend = if (emitter.gpu != null) "GPU" else "CPU"
                out += "  ${effect.effect.id} / ${emitter.def.name}: $backend (${emitter.backendReason}) · ~${emitter.count}"
                if (out.size >= 12) return out
            }
        }
        return out
    }
}

object VfxDebug {

    var enabled = false

    fun toggle(): Boolean {
        enabled = !enabled
        return enabled
    }

    fun drawOverlay(graphics: GuiGraphics) {
        if (!enabled) return
        val font = Minecraft.getInstance().font
        val lines = VfxStats.lines()
        val width = lines.maxOf { font.width(it) } + 8
        val x = graphics.guiWidth() - width - 4
        graphics.fill(x, 4, x + width, 8 + lines.size * 10, 0xA0101418.toInt())
        lines.forEachIndexed { index, line ->
            graphics.drawString(font, line, x + 4, 7 + index * 10, if (index == 0) 0xFFF0A63A.toInt() else 0xFFE3E8F0.toInt(), false)
        }
    }

    fun drawBounds(poseStack: PoseStack, camera: Camera) {
        if (!enabled) return
        val buffers = Minecraft.getInstance().renderBuffers().bufferSource()
        val lines = buffers.getBuffer(RenderType.lines())
        val cam = camera.position
        for (effect in VfxSimulator.effects()) {
            val culled = effect.frustumCulled || effect.spawnScale <= 0f
            LevelRenderer.renderLineBox(
                poseStack, lines,
                effect.originX + effect.boundsMinX - cam.x, effect.originY + effect.boundsMinY - cam.y, effect.originZ + effect.boundsMinZ - cam.z,
                effect.originX + effect.boundsMaxX - cam.x, effect.originY + effect.boundsMaxY - cam.y, effect.originZ + effect.boundsMaxZ - cam.z,
                if (culled) 1f else 0.4f, if (culled) 0.3f else 0.9f, 0.4f, 1f,
            )
        }
        buffers.endBatch(RenderType.lines())
    }
}
