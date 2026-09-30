package com.dimalab.storymodengine.client.editor.assetedit.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.editor.assetedit.AssetDocument
import com.dimalab.storymodengine.client.editor.assetedit.AssetEditorParts
import com.dimalab.storymodengine.client.editor.assetedit.BigToolButton
import com.dimalab.storymodengine.client.editor.assetedit.HeaderLabel
import com.dimalab.storymodengine.client.editor.assetedit.OverlayText
import com.dimalab.storymodengine.client.editor.assetedit.CommitTextField
import com.dimalab.storymodengine.client.editor.assetedit.NumberInput
import com.dimalab.storymodengine.client.editor.assetedit.ToolbarButton
import com.dimalab.storymodengine.client.editor.assetedit.audio.WaveformData
import com.dimalab.storymodengine.client.editor.assetedit.docs.SoundEventDocument
import com.dimalab.storymodengine.client.editor.assetedit.docs.SoundFileDocument
import com.dimalab.storymodengine.client.editor.assetedit.docs.SoundVariant
import com.dimalab.storymodengine.client.editor.assets.AssetPreviews
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Button
import com.dimalab.storymodengine.client.ui.Canvas
import com.dimalab.storymodengine.client.ui.Checkbox
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.shrink
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Slider
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiButtonVariant
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.height
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import kotlinx.coroutines.isActive
import net.minecraft.resources.ResourceLocation
import java.util.Locale

private class Playhead {
    var startNanos = 0L
    var pitch = 1f
    var key: String? = null
}

private class SoundUi {
    var volume by mutableStateOf(1f)
    var pitch by mutableStateOf(1f)
    var loop by mutableStateOf(false)
    var waveform by mutableStateOf<WaveformData?>(null)
}

@Composable
fun rememberSoundParts(document: AssetDocument): AssetEditorParts {
    val eventDocument = document as? SoundEventDocument
    val fileDocument = document as? SoundFileDocument
    val ui = remember(document) { SoundUi() }
    val playhead = remember(document) { Playhead() }
    val revision = document.revision

    LaunchedEffect(document, revision) {
        while (isActive) {
            withFrameNanos { }
            val next = eventDocument?.waveform() ?: fileDocument?.waveform()
            if (next !== ui.waveform) {
                ui.waveform = next
                if (next != null) document.touch()
            }
            val key = playhead.key
            if (key != null && !AssetPreviews.isPlaying()) {
                if (ui.loop && !key.endsWith("#event")) replay(document, playhead, ui.volume, ui.pitch) else playhead.key = null
            }
        }
    }
    val playing = AssetPreviews.playingKey != null && AssetPreviews.playingKey == playhead.key

    return AssetEditorParts(
        actions = {
            BigToolButton(if (playing) "stop" else "play", if (playing) "Стоп" else if (eventDocument != null) "Вариант" else "Играть", "Прослушать выбранный вариант с текущими настройками", highlight = playing) {
                if (playing) {
                    AssetPreviews.stopSound()
                    playhead.key = null
                } else {
                    replay(document, playhead, ui.volume, ui.pitch)
                }
            }
            if (eventDocument != null) {
                BigToolButton("sound_event", "Событие", "Проиграть сохранённое событие (случайный вариант)") {
                    AssetPreviews.playEvent(document.entry.id, document.entry.key + "#event", ui.volume, ui.pitch)
                    playhead.key = document.entry.key + "#event"
                    playhead.startNanos = System.nanoTime()
                    playhead.pitch = ui.pitch
                }
            }
            BigToolButton("refresh", "Повтор", "Зациклить прослушивание", active = ui.loop) { ui.loop = !ui.loop }
        },
        header = {
            HeaderLabel("Громкость")
            Slider(value = ui.volume, min = 0f, max = 1f, onValueChange = { ui.volume = it }, modifier = Modifier.width(UiLength.Px(80f)))
            Text("${(ui.volume * 100f).toInt()}%", modifier = Modifier.width(UiLength.Px(28f)).shrink(false).textWrap(false).textStyle(UiTextRole.BODY))
            HeaderLabel("Тон")
            Slider(value = ui.pitch, min = 0.5f, max = 2f, step = 0.05f, onValueChange = { ui.pitch = it }, modifier = Modifier.width(UiLength.Px(80f)))
            Text(String.format(Locale.ROOT, "×%.2f", ui.pitch), modifier = Modifier.width(UiLength.Px(32f)).shrink(false).textWrap(false).textStyle(UiTextRole.BODY))
            Box(modifier = Modifier.grow(1f))
            val variantName = eventDocument?.selectedVariant()?.name ?: fileDocument?.soundName()
            if (variantName != null) HeaderLabel(variantName, fixed = false)
        },
        viewport = { Waveform(ui, playhead) },
        bottom = eventDocument?.let { events -> { VariantsTable(events, playhead, ui.volume, ui.pitch) } },
        bottomTitle = "ВАРИАНТЫ (${eventDocument?.variants?.size ?: 0})",
    )
}

@Composable
private fun Waveform(ui: SoundUi, playhead: Playhead) {
    val colors = LocalUiTheme.current.colors
    val wave = ui.waveform
    Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
        Canvas(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
            val ruler = 14f
            rect(0f, 0f, width, ruler, 0xFF1A1D23.toInt())
            val top = ruler + 8f
            val bottomY = height - 8f
            val mid = (top + bottomY) / 2f
            val amplitude = (bottomY - top) / 2f
            rect(0f, mid, width, 1f, 0x30FFFFFF)
            rect(0f, top + amplitude * 0.5f, width, 1f, 0x12FFFFFF)
            rect(0f, bottomY - amplitude * 0.5f, width, 1f, 0x12FFFFFF)
            if (wave == null) {
                text("Декодирование…", 8f, mid - 12f, colors.textMuted)
                return@Canvas
            }
            var peak = 0.0001f
            for (i in wave.maxPeaks.indices) {
                peak = maxOf(peak, wave.maxPeaks[i], -wave.minPeaks[i])
            }
            val gain = 0.95f / peak
            val buckets = wave.maxPeaks.size
            val columns = width.toInt().coerceAtLeast(1)
            val seconds = wave.duration
            val key = playhead.key
            val elapsed = if (key != null && AssetPreviews.playingKey == key) (frameNanos - playhead.startNanos) / 1_000_000_000f * playhead.pitch else -1f
            val headX = if (seconds > 0f && elapsed in 0f..seconds) elapsed / seconds * width else -1f
            for (x in 0 until columns) {
                val start = x * buckets / columns
                val end = ((x + 1) * buckets / columns).coerceAtLeast(start + 1).coerceAtMost(buckets)
                var low = 0f
                var high = 0f
                for (i in start until end) {
                    if (wave.minPeaks[i] < low) low = wave.minPeaks[i]
                    if (wave.maxPeaks[i] > high) high = wave.maxPeaks[i]
                }
                val y0 = mid - (high * gain).coerceAtMost(1f) * amplitude
                val y1 = mid - (low * gain).coerceAtLeast(-1f) * amplitude
                val played = headX >= 0f && x <= headX
                val outer = if (played) 0x70F0B84A else withAlpha(colors.accent, 0x60)
                val inner = if (played) 0xFFF0B84A.toInt() else colors.accentHover
                rect(x.toFloat(), y0, 1f, (y1 - y0).coerceAtLeast(1f), outer)
                val innerTop = mid - (mid - y0) * 0.55f
                val innerBottom = mid + (y1 - mid) * 0.55f
                rect(x.toFloat(), innerTop, 1f, (innerBottom - innerTop).coerceAtLeast(1f), inner)
            }
            if (seconds > 0f) {
                val step = when {
                    seconds > 60f -> 10f
                    seconds > 20f -> 5f
                    seconds > 6f -> 1f
                    seconds > 2f -> 0.5f
                    else -> 0.1f
                }
                var t = 0f
                var index = 0
                while (t <= seconds + 0.0001f) {
                    val x = t / seconds * width
                    val major = index % 2 == 0
                    rect(x, ruler - if (major) 6f else 3f, 1f, if (major) 6f else 3f, 0x80FFFFFF.toInt())
                    if (major) text(formatTime(t), x + 2f, 2f, 0xA0FFFFFF.toInt(), 6f)
                    t += step
                    index++
                }
            }
            if (headX >= 0f) {
                rect(headX - 0.75f, 0f, 1.5f, height, 0xFFF0B84A.toInt())
                rect(headX - 4f, 0f, 8f, 5f, 0xFFF0B84A.toInt(), radius = 2f)
            }
        }
        if (wave != null) {
            OverlayText(
                listOf(
                    "${formatTime(wave.duration)} · ${wave.sampleRate} Гц · ${if (wave.channels == 1) "моно" else "стерео"}",
                    String.format(Locale.ROOT, "Пик: %.1f dB", 20.0 * kotlin.math.log10(maxOf(1e-5, wave.maxPeaks.maxOrNull()?.toDouble() ?: 0.0))),
                ),
                alignEnd = true,
                top = 20f,
            )
        }
    }
}

private fun formatTime(seconds: Float): String =
    if (seconds >= 60f) String.format(Locale.ROOT, "%d:%04.1f", (seconds / 60f).toInt(), seconds % 60f) else String.format(Locale.ROOT, "%.1f с", seconds)

private fun replay(document: AssetDocument, playhead: Playhead, volume: Float, pitch: Float) {
    val key: String
    when (document) {
        is SoundEventDocument -> {
            val variant = document.selectedVariant() ?: return
            key = document.entry.key + "#" + document.selected
            playVariant(document, variant, key, volume, pitch)
            playhead.pitch = pitch * variant.pitch
        }
        is SoundFileDocument -> {
            key = document.entry.key
            AssetPreviews.playFile(document.entry.id, key, volume, pitch)
            playhead.pitch = pitch
        }
        else -> return
    }
    playhead.key = key
    playhead.startNanos = System.nanoTime()
}

private fun playVariant(document: SoundEventDocument, variant: SoundVariant, key: String, volume: Float, pitch: Float) {
    val finalVolume = (volume * variant.volume).coerceIn(0f, 1f)
    val finalPitch = (pitch * variant.pitch).coerceIn(0.5f, 2f)
    if (variant.event) {
        val id = ResourceLocation.tryParse(variant.name) ?: return
        AssetPreviews.playEvent(id, key, finalVolume, finalPitch)
    } else {
        val file = variant.fileId(document.entry.id.namespace) ?: return
        AssetPreviews.playFile(file, key, finalVolume, finalPitch)
    }
}

@Composable
private fun VariantsTable(document: SoundEventDocument, playhead: Playhead, volume: Float, pitch: Float) {
    val colors = LocalUiTheme.current.colors
    val editable = document.editable
    var newName by remember { mutableStateOf("") }
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(4f).gap(2f)) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).padding(2f, 0f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Box(modifier = Modifier.width(UiLength.Px(16f)))
            Header("Файл", 40f)
            Box(modifier = Modifier.grow(1f))
            Header("Громк.", 46f)
            Header("Тон", 46f)
            Header("Вес", 36f)
            Header("Поток", 34f)
            Box(modifier = Modifier.width(UiLength.Px(16f)))
        }
        Column(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).gap(1f).scrollable()) {
            document.variants.forEachIndexed { index, variant ->
                val selected = index == document.selected
                val key = document.entry.key + "#" + index
                val playing = AssetPreviews.playingKey == key
                Row(
                    modifier = Modifier
                        .width(UiLength.Percent(100f))
                        .padding(2f, 1f)
                        .gap(4f)
                        .alignItems(UiAlign.START, UiAlign.CENTER)
                        .borderRadius(3f)
                        .background(if (selected) withAlpha(colors.accent, 0x50) else 0)
                        .cursor(UiCursorShape.POINTER)
                        .hovered { background(if (selected) withAlpha(colors.accent, 0x70) else colors.surfaceHover) }
                        .onClick { document.select(index) },
                ) {
                    Box(
                        modifier = Modifier
                            .padding(3f, 2f)
                            .borderRadius(3f)
                            .background(if (playing) colors.accent else colors.surfaceRaised)
                            .hovered { background(colors.accentHover) }
                            .onClick {
                                document.select(index)
                                if (playing) AssetPreviews.stopSound() else replay(document, playhead, volume, pitch)
                            },
                    ) {
                        Icon(if (playing) "stop" else "play", 7f)
                    }
                    if (variant.event) Icon("link", 8f, colors.textMuted)
                    Text(variant.name, modifier = Modifier.grow(1f).textStyle(UiTextRole.BODY).textOverflow(UiTextOverflow.ELLIPSIS))
                    NumberInput(variant.volume.toDouble(), 2, editable, Modifier.width(UiLength.Px(46f)), min = 0.0, max = 10.0) { value -> document.edit(index) { this.volume = value.toFloat().coerceIn(0f, 10f) } }
                    NumberInput(variant.pitch.toDouble(), 2, editable, Modifier.width(UiLength.Px(46f)), min = 0.01, max = 10.0) { value -> document.edit(index) { this.pitch = value.toFloat().coerceIn(0.01f, 10f) } }
                    NumberInput(variant.weight.toDouble(), 0, editable, Modifier.width(UiLength.Px(36f)), min = 1.0, max = 1000.0) { value -> document.edit(index) { weight = value.toInt().coerceIn(1, 1000) } }
                    Box(modifier = Modifier.width(UiLength.Px(34f))) {
                        Checkbox(variant.stream, { value -> if (editable) document.edit(index) { stream = value } }, enabled = editable)
                    }
                    Box(
                        modifier = Modifier
                            .padding(3f, 2f)
                            .borderRadius(3f)
                            .hovered { background(withAlpha(colors.danger, 0xC0)) }
                            .cursor(if (editable) UiCursorShape.POINTER else UiCursorShape.NOT_ALLOWED)
                .onClick { if (editable) document.removeVariant(index) },
                    ) {
                        Icon("delete", 8f, colors.textMuted)
                    }
                }
            }
        }
        if (editable) {
            Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                CommitTextField(newName, true, Modifier.grow(1f)) { newName = it }
                Text("без sounds/ и .ogg", modifier = Modifier.shrink(false).textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
                Button("+ Вариант", {
                    val name = newName.trim()
                    if (name.isNotEmpty()) {
                        document.addVariant(name)
                        newName = ""
                    }
                }, enabled = newName.isNotBlank(), variant = UiButtonVariant.SECONDARY)
            }
        }
    }
}

@Composable
private fun Header(text: String, width: Float) {
    val colors = LocalUiTheme.current.colors
    Text(text, modifier = Modifier.width(UiLength.Px(width)).textStyle(UiTextRole.CAPTION).textWrap(false).foreground(colors.textMuted))
}
