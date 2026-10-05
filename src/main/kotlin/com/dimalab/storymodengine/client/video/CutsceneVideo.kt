package com.dimalab.storymodengine.client.video

import com.dimalab.storymodengine.common.cinematic.track.VideoTrack
import com.dimalab.storymodengine.client.ui.UiCanvas
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.client.gui.GuiGraphics

object CutsceneVideo {

    private const val OWNER = "cutscene"
    private const val PREROLL_TICKS = 20
    private const val PLAY_DRIFT = 0.25
    private const val SCRUB_DRIFT = 0.02

    private class Active(var clip: VideoTrack.Clip, val player: VideoPlayer) {
        var opacity = 0f
        var visible = false
    }

    private val active = LinkedHashMap<String, Active>()

    @JvmStatic
    @JvmOverloads
    fun apply(track: VideoTrack?, tick: Int, partialTick: Float, playing: Boolean, speed: Float = 1f) {
        if (track == null || track.isEmpty) {
            clear()
            return
        }
        val wanted = LinkedHashMap<String, VideoTrack.Clip>()
        val counts = HashMap<String, Int>()
        for (clip in track.clips()) {
            if (tick < clip.startTick() - PREROLL_TICKS || tick >= clip.endTick()) continue
            val index = counts.merge(clip.video(), 1, Int::plus)!!
            wanted["${clip.video()}#$index"] = clip
        }
        val iterator = active.entries.iterator()
        while (iterator.hasNext()) {
            val (key, state) = iterator.next()
            if (key !in wanted || state.player.state == VideoPlayer.State.CLOSED) {
                state.player.close()
                iterator.remove()
            }
        }
        for ((key, clip) in wanted) {
            val existing = active[key]
            val state = if (existing != null) {
                existing.clip = clip
                existing
            } else {
                val source = VideoSource.parse(clip.video()) ?: continue
                Active(clip, VideoPlayers.create(source, VideoOptions(owner = OWNER, startAt = clip.offset(), pauseWithGame = false)))
                    .also { active[key] = it }
            }
            drive(state, tick, partialTick, playing, speed)
        }
    }

    private fun drive(state: Active, tick: Int, partialTick: Float, playing: Boolean, speed: Float) {
        val clip = state.clip
        val player = state.player
        player.volume = clip.volume()
        val started = clip.isActiveAt(tick)
        state.visible = started
        state.opacity = if (started) clip.opacityAt(tick, partialTick) else 0f
        if (player.info == null) return
        if (!started) {
            if (player.playing) player.pause()
            if (kotlin.math.abs(player.position() - clip.offset()) > SCRUB_DRIFT) player.seek(clip.offset())
            return
        }
        val expected = clip.mediaTime(tick, partialTick).coerceIn(0.0, player.duration)
        if (com.dimalab.storymodengine.client.render.RenderClock.active) {
            player.muted = true
            if (player.externalClock.isNaN() || kotlin.math.abs(player.externalClock - expected) > 1.0 || expected < player.externalClock) {
                player.externalClock = expected
                player.seek(expected)
            }
            player.externalClock = expected
            if (!player.playing && player.state != VideoPlayer.State.ENDED) player.play()
            return
        }
        if (!player.externalClock.isNaN()) {
            player.externalClock = Double.NaN
            player.muted = false
        }
        val drift = kotlin.math.abs(player.position() - expected)
        if (playing) {
            player.speed = speed.toDouble()
            if (drift > PLAY_DRIFT) player.seek(expected)
            if (!player.playing && player.state != VideoPlayer.State.ENDED && expected < player.duration) player.play()
        } else {
            if (player.playing) player.pause()
            if (drift > SCRUB_DRIFT) player.seek(expected)
        }
    }

    @JvmStatic
    fun lagging(): Boolean = active.values.any { state ->
        state.visible && state.player.state != VideoPlayer.State.ERROR && state.player.lagging(state.player.position())
    }

    @JvmStatic
    fun clear() {
        active.values.forEach { it.player.close() }
        active.clear()
    }

    @JvmStatic
    fun isActive(): Boolean = active.values.any { it.visible }

    private class Placement(val x: Float, val y: Float, val w: Float, val h: Float, val u0: Float, val v0: Float, val u1: Float, val v1: Float, val letterbox: Boolean)

    private fun place(fit: String, aspect: Float, width: Float, height: Float): Placement {
        val boxAspect = width / height
        return when (fit) {
            "fill" -> Placement(0f, 0f, width, height, 0f, 0f, 1f, 1f, false)
            "cover" -> if (boxAspect > aspect) {
                val visible = aspect / boxAspect
                val v0 = (1f - visible) / 2f
                Placement(0f, 0f, width, height, 0f, v0, 1f, v0 + visible, false)
            } else {
                val visible = boxAspect / aspect
                val u0 = (1f - visible) / 2f
                Placement(0f, 0f, width, height, u0, 0f, u0 + visible, 1f, false)
            }
            else -> {
                var drawWidth = width
                var drawHeight = width / aspect
                if (drawHeight > height) {
                    drawHeight = height
                    drawWidth = height * aspect
                }
                Placement((width - drawWidth) / 2f, (height - drawHeight) / 2f, drawWidth, drawHeight, 0f, 0f, 1f, 1f, true)
            }
        }
    }

    fun draw(canvas: UiCanvas) {
        val width = canvas.width
        val height = canvas.height
        if (width <= 0f || height <= 0f) return
        for (state in active.values) {
            if (!state.visible || state.opacity <= 0.003f) continue
            val player = state.player
            val alpha = (state.opacity * 255).toInt().coerceIn(0, 255) shl 24
            if (!player.texture.ready) {
                canvas.rect(0f, 0f, width, height, alpha)
                continue
            }
            val placement = place(state.clip.fit(), player.aspect, width, height)
            if (placement.letterbox) canvas.rect(0f, 0f, width, height, alpha)
            canvas.imageRegion(
                player.location.toString(), placement.x, placement.y, placement.w, placement.h,
                placement.u0, placement.v0, placement.u1, placement.v1, alpha or 0xFFFFFF,
            )
        }
    }

    @JvmStatic
    fun drawGui(graphics: GuiGraphics, left: Int, top: Int, right: Int, bottom: Int) {
        val width = (right - left).toFloat()
        val height = (bottom - top).toFloat()
        if (width <= 0f || height <= 0f) return
        for (state in active.values) {
            if (!state.visible || state.opacity <= 0.003f) continue
            val player = state.player
            val alpha = (state.opacity * 255).toInt().coerceIn(0, 255) shl 24
            if (!player.texture.ready) {
                graphics.fill(left, top, right, bottom, alpha)
                continue
            }
            val placement = place(state.clip.fit(), player.aspect, width, height)
            if (placement.letterbox) graphics.fill(left, top, right, bottom, alpha)
            RenderSystem.enableBlend()
            graphics.setColor(1f, 1f, 1f, state.opacity)
            graphics.blit(
                player.location,
                left + placement.x.toInt(), top + placement.y.toInt(), placement.w.toInt(), placement.h.toInt(),
                placement.u0 * UV_SCALE, placement.v0 * UV_SCALE,
                ((placement.u1 - placement.u0) * UV_SCALE).toInt(), ((placement.v1 - placement.v0) * UV_SCALE).toInt(),
                UV_SCALE.toInt(), UV_SCALE.toInt(),
            )
            graphics.setColor(1f, 1f, 1f, 1f)
            RenderSystem.disableBlend()
        }
    }

    private const val UV_SCALE = 10000f
}
