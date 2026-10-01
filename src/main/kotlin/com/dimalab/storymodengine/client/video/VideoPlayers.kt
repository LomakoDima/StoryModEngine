package com.dimalab.storymodengine.client.video

import com.dimalab.storymodengine.client.video.backend.FfmpegRuntime
import com.dimalab.storymodengine.common.logging.EngineLog
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

object VideoPlayers {

    const val OWNER_EDITOR = "editor"

    private val players = CopyOnWriteArrayList<VideoPlayer>()
    private val ids = AtomicInteger()

    fun create(source: VideoSource, options: VideoOptions = VideoOptions()): VideoPlayer {
        RenderSystem.assertOnRenderThread()
        val player = VideoPlayer(source, options, ids.incrementAndGet())
        players += player
        player.open()
        return player
    }

    fun all(): List<VideoPlayer> = players

    internal fun forget(player: VideoPlayer) {
        players.remove(player)
    }

    fun frame() {
        for (player in players) {
            try {
                player.update()
            } catch (e: Throwable) {
                EngineLog.channel("Video").error("Ошибка обновления видео {}", player.source, e)
                player.close()
            }
        }
    }

    fun closeOwner(owner: String) {
        players.filter { it.owner == owner }.forEach { it.close() }
    }

    fun closeAll(keepEditor: Boolean) {
        players.filter { !keepEditor || it.owner != OWNER_EDITOR }.forEach { it.close() }
    }

    fun status(): List<String> {
        val lines = ArrayList<String>()
        lines += "Видео: ${FfmpegRuntime.describe()}"
        lines += "Активных плееров: ${players.size}"
        players.forEach { lines += "  " + it.describe() }
        return lines
    }
}

object VideoOverlay {

    private var player: VideoPlayer? = null

    fun show(source: VideoSource) {
        hide()
        player = VideoPlayers.create(source, VideoOptions(owner = "overlay", autoplay = true))
    }

    fun current(): VideoPlayer? = player?.takeIf { it.state != VideoPlayer.State.CLOSED }

    fun hide() {
        player?.close()
        player = null
    }

    fun draw(graphics: GuiGraphics) {
        val active = current() ?: return
        val width = graphics.guiWidth()
        val height = graphics.guiHeight()
        graphics.fill(0, 0, width, height, 0xFF000000.toInt())
        val font = Minecraft.getInstance().font
        if (active.state == VideoPlayer.State.ERROR) {
            graphics.drawCenteredString(font, "Видео не воспроизводится: ${active.error}", width / 2, height / 2, 0xFFFF6B6B.toInt())
            return
        }
        if (!active.texture.ready) {
            graphics.drawCenteredString(font, "Загрузка видео…", width / 2, height / 2, 0xFFB0B0B0.toInt())
            return
        }
        val aspect = active.aspect
        var drawWidth = width.toFloat()
        var drawHeight = drawWidth / aspect
        if (drawHeight > height) {
            drawHeight = height.toFloat()
            drawWidth = drawHeight * aspect
        }
        val x = ((width - drawWidth) / 2f).toInt()
        val y = ((height - drawHeight) / 2f).toInt()
        graphics.blit(active.location, x, y, drawWidth.toInt(), drawHeight.toInt(), 0f, 0f, 1, 1, 1, 1)
        val info = active.info
        val label = MediaInfo.formatTime(active.position(), true) + " / " + MediaInfo.formatTime(info?.duration ?: 0.0) +
            if (active.speed != 1.0) "  ×${active.speed}" else ""
        graphics.drawString(font, label, 6, height - 14, 0xFFE0E0E0.toInt())
    }
}
