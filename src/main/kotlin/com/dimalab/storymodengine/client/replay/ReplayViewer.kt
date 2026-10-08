package com.dimalab.storymodengine.client.replay

import net.minecraft.client.Minecraft
import net.minecraft.client.player.Input
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import java.util.Locale

object ReplayViewer {

    const val OWNER = "viewer"

    private class ReturnPoint(val dimension: String, val x: Double, val y: Double, val z: Double, val yaw: Float, val pitch: Float)

    private const val WAIT_LIMIT_TICKS = 200

    private var playback: TakePlayback? = null
    private var tick = 0
    private var loop = false
    var paused = false
    private var waiting = 0
    private var started = false
    private var returnPoint: ReturnPoint? = null

    val active: Boolean get() = playback != null

    fun play(id: ResourceLocation, loop: Boolean): String {
        stop()
        if (ReplayRecorder.active) return "Сначала остановите запись"
        this.loop = loop
        tick = 0
        paused = false
        started = false
        waiting = 0
        playback = TakePlayback(id, OWNER, TakeOptions(environment = false))
        return "Воспроизвожу запись $id"
    }

    @JvmOverloads
    fun stop(returnHome: Boolean = true): String {
        val current = playback ?: return "Запись не воспроизводится"
        current.close()
        playback = null
        ReplayCamera.end()
        val point = returnPoint
        returnPoint = null
        if (returnHome && point != null) teleport(point.dimension, point.x, point.y, point.z, point.yaw, point.pitch)
        return "Просмотр остановлен"
    }

    fun seek(seconds: Double) {
        val current = playback ?: return
        tick = (seconds * 20).toInt().coerceIn(0, current.durationTicks)
        current.request(tick, false)
    }

    fun skip(seconds: Double) {
        val current = playback ?: return
        seek((tick / 20.0 + seconds).coerceIn(0.0, current.durationTicks / 20.0))
    }

    fun togglePause() {
        if (playback != null) paused = !paused
    }

    fun cycleCamera() {
        if (started) ReplayCamera.nextMode()
    }

    fun nextTarget() {
        val model = playback?.model ?: return
        if (started) ReplayCamera.nextTarget(model, tick)
    }

    fun captureInput(input: Input) {
        if (started && Minecraft.getInstance().screen == null) ReplayCamera.captureInput(input)
    }

    fun beforeTick() {
        val current = playback ?: return
        current.failure?.let {
            notify("Запись не воспроизводится: $it")
            stop()
            return
        }
        val model = current.model ?: return
        if (!started) {
            if (!arrive(model.header.dimension, model.header.originX, model.header.originY, model.header.originZ)) return
            started = true
            ReplayCamera.reset(model)
            current.request(0, false)
            return
        }
        if (Minecraft.getInstance().isPaused) {
            current.request(tick, false)
            return
        }
        if (!paused) tick++
        if (tick > current.durationTicks) {
            if (loop) {
                tick = 0
                current.request(0, false)
                return
            }
            stop()
            notify("Запись закончилась")
            return
        }
        current.request(tick, !paused)
    }

    private fun arrive(dimension: String, x: Double, y: Double, z: Double): Boolean {
        val minecraft = Minecraft.getInstance()
        val player = minecraft.player ?: return false
        val level = minecraft.level ?: return false
        val here = level.dimension().location().toString()
        val reach = (minecraft.options.renderDistance().get() * 16 * 0.6).coerceAtLeast(48.0)
        val near = here == dimension && player.distanceToSqr(x, player.y, z) <= reach * reach
        if (waiting == 0 && !near) {
            returnPoint = ReturnPoint(here, player.x, player.y, player.z, player.yRot, player.xRot)
            teleport(dimension, x, y, z, player.yRot, player.xRot)
            notify("Переношу к месту записи — после просмотра верну обратно")
        }
        waiting++
        val loaded = here == dimension && level.hasChunk(net.minecraft.core.SectionPos.blockToSectionCoord(x), net.minecraft.core.SectionPos.blockToSectionCoord(z))
        if (loaded && (near || player.distanceToSqr(x, player.y, z) <= reach * reach)) return true
        if (waiting > WAIT_LIMIT_TICKS) {
            notify("Не удалось перенестись к записи (нужны права на /tp) — смотрите с текущего места")
            returnPoint = null
            return true
        }
        return false
    }

    private fun teleport(dimension: String, x: Double, y: Double, z: Double, yaw: Float, pitch: Float) {
        val connection = Minecraft.getInstance().connection ?: return
        val command = String.format(Locale.ROOT, "execute in %s run tp @s %.3f %.3f %.3f %.1f %.1f", dimension, x, y, z, yaw, pitch)
        connection.sendCommand(command)
    }

    fun onRenderFrame(partialTick: Float) {
        val current = playback ?: return
        if (!started) return
        ReplayCamera.frame(current, partialTick)
    }

    fun status(): String? {
        val current = playback ?: return null
        val name = current.id.path.substringAfterLast('/').removeSuffix(".smereplay")
        if (!current.ready) return "Загрузка $name"
        if (!started) return "$name — переход к месту записи…"
        val target = ReplayCamera.focusLabel(current.model) ?: "?"
        return "$name  ${ReplayRecorder.format(tick)} / ${ReplayRecorder.format(current.durationTicks)}" +
            (if (paused) "  (пауза)" else "") +
            "  ·  ${ReplayCamera.mode.title}, $target  ·  V режим · B актёр · WASD/пробел/Shift · K пауза · ←/→ 5 с · F10 стоп"
    }

    val progress: Float get() = playback?.let { if (it.durationTicks > 0) tick.toFloat() / it.durationTicks else 0f } ?: 0f

    private fun notify(message: String) {
        Minecraft.getInstance().player?.displayClientMessage(Component.literal(message), false)
    }
}
