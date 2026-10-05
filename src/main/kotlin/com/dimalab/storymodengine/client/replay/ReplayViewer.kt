package com.dimalab.storymodengine.client.replay

import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation

object ReplayViewer {

    const val OWNER = "viewer"

    private var playback: TakePlayback? = null
    private var tick = 0
    private var loop = false
    var paused = false

    fun play(id: ResourceLocation, loop: Boolean): String {
        stop()
        if (ReplayRecorder.active) return "Сначала остановите запись"
        this.loop = loop
        tick = 0
        paused = false
        playback = TakePlayback(id, OWNER, TakeOptions(environment = false))
        return "Воспроизвожу дубль $id"
    }

    fun stop(): String {
        val current = playback ?: return "Дубль не воспроизводится"
        current.close()
        playback = null
        return "Воспроизведение остановлено"
    }

    fun seek(seconds: Double) {
        val current = playback ?: return
        tick = (seconds * 20).toInt().coerceIn(0, current.durationTicks)
        current.request(tick, false)
    }

    fun beforeTick() {
        val current = playback ?: return
        current.failure?.let {
            notify("Дубль не воспроизводится: $it")
            stop()
            return
        }
        if (!current.ready) return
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
            notify("Дубль закончился")
            return
        }
        current.request(tick, !paused)
    }

    fun status(): String? {
        val current = playback ?: return null
        if (!current.ready) return "Загрузка ${current.id.path.substringAfterLast('/')}"
        return "${current.id.path.substringAfterLast('/').removeSuffix(".smereplay")}  ${ReplayRecorder.format(tick)} / ${ReplayRecorder.format(current.durationTicks)}" +
            if (paused) "  (пауза)" else ""
    }

    private fun notify(message: String) {
        Minecraft.getInstance().player?.displayClientMessage(Component.literal(message), false)
    }
}
