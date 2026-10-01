package com.dimalab.storymodengine.client.editor.assetedit.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.editor.assetedit.AssetEditorParts
import com.dimalab.storymodengine.client.editor.assetedit.BigToolButton
import com.dimalab.storymodengine.client.editor.assetedit.HeaderLabel
import com.dimalab.storymodengine.client.editor.assetedit.NumberInput
import com.dimalab.storymodengine.client.editor.assetedit.OverlayText
import com.dimalab.storymodengine.client.editor.assetedit.ToolbarButton
import com.dimalab.storymodengine.client.editor.assetedit.docs.VideoDocument
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Canvas
import com.dimalab.storymodengine.client.ui.Dropdown
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiImageFit
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.VideoView
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.height
import com.dimalab.storymodengine.client.ui.onDrag
import com.dimalab.storymodengine.client.ui.onPress
import com.dimalab.storymodengine.client.ui.onRelease
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.shrink
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.client.video.MediaInfo
import com.dimalab.storymodengine.client.video.VideoPlayer
import kotlinx.coroutines.isActive
import java.util.Locale

private val SPEEDS = listOf(0.25, 0.5, 0.75, 1.0, 1.25, 1.5, 2.0, 4.0)

private class VideoUi {
    var position by mutableStateOf(0.0)
    var duration by mutableStateOf(0.0)
    var state by mutableStateOf(VideoPlayer.State.OPENING)
    var error by mutableStateOf<String?>(null)
    var dropped by mutableStateOf(0L)
    var scrubbing = false
    var resumeAfterScrub = false
}

@Composable
fun rememberVideoParts(document: VideoDocument): AssetEditorParts {
    val player = remember(document, document.revision) { document.player() }
    val ui = remember(player) { VideoUi() }
    LaunchedEffect(player) {
        while (isActive) {
            withFrameNanos { }
            val position = player.position()
            if (!ui.scrubbing && kotlin.math.abs(position - ui.position) > 0.0005) ui.position = position
            if (player.duration != ui.duration) ui.duration = player.duration
            if (player.state != ui.state) ui.state = player.state
            if (player.error != ui.error) ui.error = player.error
            if (player.droppedFrames != ui.dropped) ui.dropped = player.droppedFrames
        }
    }
    var volume by remember(player) { mutableStateOf(player.volume) }
    var muted by remember(player) { mutableStateOf(player.muted) }
    var loop by remember(player) { mutableStateOf(player.loop) }
    var speed by remember(player) { mutableStateOf(player.speed) }
    val playing = ui.state == VideoPlayer.State.PLAYING

    return AssetEditorParts(
        actions = {
            BigToolButton(if (playing) "pause" else "play", if (playing) "Пауза" else "Играть", "Воспроизведение / пауза", enabled = ui.duration > 0.0, highlight = playing) {
                player.toggle()
            }
            BigToolButton("stop", "Стоп", "Остановить и вернуться в начало", enabled = ui.duration > 0.0) { player.stop() }
            BigToolButton("loop", "Повтор", "Зациклить воспроизведение", active = loop) {
                loop = !loop
                player.loop = loop
            }
        },
        header = {
            ToolbarButton(if (muted || volume <= 0f) "volume_off" else "volume", null, if (muted) "Включить звук" else "Выключить звук", active = muted) {
                muted = !muted
                player.muted = muted
            }
            HeaderLabel("Громкость")
            NumberInput(
                value = (volume * 100f).toDouble(),
                decimals = 0,
                enabled = true,
                modifier = Modifier.width(UiLength.Px(52f)),
                min = 0.0,
                max = 100.0,
            ) { value ->
                volume = (value / 100.0).toFloat().coerceIn(0f, 1f)
                player.volume = volume
            }
            HeaderLabel("Скорость")
            Dropdown(
                options = SPEEDS,
                selected = SPEEDS.minByOrNull { kotlin.math.abs(it - speed) },
                onSelect = { value ->
                    speed = value
                    player.speed = value
                },
                label = { value -> formatSpeed(value) },
                modifier = Modifier.width(UiLength.Px(72f)),
            )
            Box(modifier = Modifier.grow(1f))
            HeaderLabel(MediaInfo.formatTime(ui.position, true) + " / " + MediaInfo.formatTime(ui.duration, true), fixed = false)
        },
        viewport = {
            Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
                VideoView(player, fit = UiImageFit.CONTAIN, modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)))
                val overlay = ArrayList<String>()
                when (ui.state) {
                    VideoPlayer.State.OPENING -> overlay += "Открытие…"
                    VideoPlayer.State.ERROR -> overlay += "Ошибка: ${ui.error ?: "неизвестно"}"
                    VideoPlayer.State.ENDED -> overlay += "Конец"
                    else -> Unit
                }
                if (ui.dropped > 0) overlay += "Пропущено кадров: ${ui.dropped}"
                if (overlay.isNotEmpty()) OverlayText(overlay)
            }
        },
        bottom = { Transport(player, ui) },
        bottomTitle = "ВОСПРОИЗВЕДЕНИЕ",
    )
}

@Composable
private fun Transport(player: VideoPlayer, ui: VideoUi) {
    val colors = LocalUiTheme.current.colors
    Row(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(6f, 4f).gap(6f).alignItems(UiAlign.START, UiAlign.CENTER)) {
        ToolbarButton("jump_start", null, "В начало", enabled = ui.duration > 0.0) { player.seek(0.0) }
        ToolbarButton("step_back", null, "Кадр назад", enabled = ui.duration > 0.0) { player.stepFrame(-1) }
        ToolbarButton("step_forward", null, "Кадр вперёд", enabled = ui.duration > 0.0) { player.stepFrame(1) }
        ToolbarButton("jump_end", null, "В конец", enabled = ui.duration > 0.0) { player.seek((ui.duration - 0.05).coerceAtLeast(0.0)) }
        Text(
            MediaInfo.formatTime(ui.position, true),
            modifier = Modifier.width(UiLength.Px(58f)).shrink(false).textWrap(false).textStyle(UiTextRole.BODY),
        )
        Canvas(
            modifier = Modifier
                .grow(1f)
                .height(UiLength.Px(22f))
                .cursor(UiCursorShape.POINTER)
                .onPress { event -> beginScrub(player, ui, event.localX / event.width.coerceAtLeast(1f)) }
                .onDrag { event -> scrub(player, ui, event.localX / event.width.coerceAtLeast(1f)) }
                .onRelease { endScrub(player, ui) },
        ) {
            val track = 4f
            val center = height / 2f
            rect(0f, center - track / 2f, width, track, withAlpha(colors.border, 0xC0), radius = 2f)
            val fraction = if (ui.duration > 0.0) (ui.position / ui.duration).toFloat().coerceIn(0f, 1f) else 0f
            rect(0f, center - track / 2f, width * fraction, track, colors.accent, radius = 2f)
            if (ui.duration > 0.0) {
                val step = tickStep(ui.duration, width)
                var t = step
                while (t < ui.duration) {
                    val x = (t / ui.duration).toFloat() * width
                    rect(x, center + track, 1f, 3f, withAlpha(colors.textMuted, 0x80))
                    t += step
                }
            }
            val knob = if (hovered || ui.scrubbing) 7f else 5f
            rect(width * fraction - knob, center - knob, knob * 2f, knob * 2f, 0xFFFFFFFF.toInt(), radius = knob)
            if (hovered && ui.duration > 0.0) {
                rect(pointerX, 1f, 1f, height - 2f, withAlpha(0xFFFFFFFF.toInt(), 0x60))
            }
        }
        Text(
            MediaInfo.formatTime(ui.duration, true),
            modifier = Modifier.width(UiLength.Px(58f)).shrink(false).textWrap(false).textStyle(UiTextRole.BODY),
        )
    }
}

private fun beginScrub(player: VideoPlayer, ui: VideoUi, fraction: Float) {
    if (ui.duration <= 0.0) return
    ui.scrubbing = true
    ui.resumeAfterScrub = player.playing
    player.pause()
    scrub(player, ui, fraction)
}

private fun scrub(player: VideoPlayer, ui: VideoUi, fraction: Float) {
    if (!ui.scrubbing || ui.duration <= 0.0) return
    val target = fraction.coerceIn(0f, 1f) * ui.duration
    ui.position = target
    player.seek(target)
}

private fun endScrub(player: VideoPlayer, ui: VideoUi) {
    if (!ui.scrubbing) return
    ui.scrubbing = false
    if (ui.resumeAfterScrub) player.play()
}

private fun tickStep(duration: Double, width: Float): Double {
    val candidates = doubleArrayOf(1.0, 5.0, 10.0, 15.0, 30.0, 60.0, 300.0, 600.0)
    return candidates.firstOrNull { width * (it / duration) >= 24f } ?: 600.0
}

private fun formatSpeed(value: Double): String =
    if (value == Math.floor(value)) "×${value.toInt()}" else String.format(Locale.ROOT, "×%.2f", value).trimEnd('0').trimEnd('.')
