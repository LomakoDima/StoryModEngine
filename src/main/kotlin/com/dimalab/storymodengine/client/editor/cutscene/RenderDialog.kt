package com.dimalab.storymodengine.client.editor.cutscene

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.EditorSession
import com.dimalab.storymodengine.client.editor.ui.EditorNotifications
import com.dimalab.storymodengine.client.render.RenderSettings
import com.dimalab.storymodengine.client.render.VideoRenderer
import com.dimalab.storymodengine.client.ui.Button
import com.dimalab.storymodengine.client.ui.Checkbox
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Dialog
import com.dimalab.storymodengine.client.ui.Dropdown
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TextField
import com.dimalab.storymodengine.client.ui.UiButtonVariant
import com.dimalab.storymodengine.client.ui.UiDialogSize
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.width
import net.minecraft.client.Minecraft
import kotlin.math.floor

object RenderDialog {

    var open by mutableStateOf(false)
    var resolution by mutableStateOf("1920x1080")
    var fps by mutableStateOf(30)
    var quality by mutableStateOf("high")
    var encoder by mutableStateOf("auto")
    var audio by mutableStateOf(true)
    var fromPlayhead by mutableStateOf(false)
    var name by mutableStateOf("")

    fun show() {
        val document = CutsceneEditing.document ?: return
        name = document.cutsceneId.path.substringAfterLast('/')
        open = true
    }

    private fun size(): Pair<Int, Int> {
        if (resolution == "window") {
            val window = Minecraft.getInstance().window
            return (window.width / 2 * 2) to (window.height / 2 * 2)
        }
        val (w, h) = resolution.split('x').map { it.toInt() }
        return w to h
    }

    private fun bitRate(width: Int, height: Int): Long {
        val base = width.toLong() * height * fps
        val factor = when (quality) {
            "normal" -> 0.06
            "max" -> 0.25
            else -> 0.12
        }
        return (base * factor).toLong().coerceIn(2_000_000L, 120_000_000L)
    }

    fun start() {
        val document = CutsceneEditing.document ?: return
        val definition = document.compiled
        if (definition == null) {
            EditorNotifications.error("Нельзя отрендерить", document.problem ?: "катсцена не собирается")
            return
        }
        val (width, height) = size()
        val duration = definition.timeline().durationTicks()
        val start = if (fromPlayhead) floor(CutsceneEditing.time() * CutsceneEditing.TICKS_PER_SECOND).toInt().coerceIn(0, duration - 1) else 0
        val settings = RenderSettings(
            width, height, fps, bitRate(width, height),
            encoder.takeIf { it != "auto" }, audio, name.ifBlank { definition.id().path }, start, duration,
        )
        CutsceneEditing.prepareForRender()
        val error = VideoRenderer.start(definition, settings, fromEditor = true)
        if (error != null) {
            EditorNotifications.error("Рендер не начался", error)
            return
        }
        open = false
        EditorSession.closeEditor()
    }
}

@Composable
fun RenderVideoDialog() {
    val colors = LocalUiTheme.current.colors
    val dialog = RenderDialog
    Dialog(
        open = dialog.open,
        onDismiss = { dialog.open = false },
        onConfirm = { dialog.start() },
        title = "Рендер видео",
        confirmText = "Начать рендер",
        size = UiDialogSize.MEDIUM,
    ) {
        Column(modifier = Modifier.gap(UiSpacing.SM).width(UiLength.Percent(100f))) {
            Text("Разрешение", modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted))
            Dropdown(
                options = listOf("window", "1280x720", "1920x1080", "2560x1440", "3840x2160"),
                selected = dialog.resolution,
                onSelect = { dialog.resolution = it },
                label = { value -> if (value == "window") "Как окно" else value.replace('x', '×') },
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
            Text("Кадров в секунду", modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted))
            Dropdown(
                options = listOf("24", "30", "60"),
                selected = dialog.fps.toString(),
                onSelect = { dialog.fps = it.toInt() },
                label = { it },
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
            Text("Качество", modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted))
            Dropdown(
                options = listOf("normal", "high", "max"),
                selected = dialog.quality,
                onSelect = { dialog.quality = it },
                label = { value -> when (value) { "normal" -> "Обычное"; "max" -> "Максимальное"; else -> "Высокое" } },
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
            Text("Кодировщик", modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted))
            Dropdown(
                options = listOf("auto", "h264_nvenc", "h264_mf", "libopenh264"),
                selected = dialog.encoder,
                onSelect = { dialog.encoder = it },
                label = { value ->
                    when (value) {
                        "h264_nvenc" -> "NVIDIA NVENC"
                        "h264_mf" -> "Windows Media Foundation"
                        "libopenh264" -> "OpenH264 (процессор)"
                        else -> "Автоматически"
                    }
                },
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
            Checkbox(dialog.audio, { dialog.audio = it }, label = "Со звуком (сведение после рендера)")
            Checkbox(dialog.fromPlayhead, { dialog.fromPlayhead = it }, label = "С позиции курсора, а не с начала")
            Text("Имя файла", modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted))
            TextField(dialog.name, { dialog.name = it }, modifier = Modifier.width(UiLength.Percent(100f)))
            Text(
                "Видео рендерится покадрово: игра идёт медленнее реального времени, мир на паузе, интерфейс скрыт. " +
                    "Файл: .minecraft/sme_renders. Esc — отмена.",
                modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.textMuted),
            )
            if (VideoRenderer.status.isNotBlank() && !VideoRenderer.active) {
                Text(VideoRenderer.status, modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.text))
            }
            Button("Открыть папку с видео", { VideoRenderer.openFolder() }, variant = UiButtonVariant.GHOST, icon = "folder_open")
        }
    }
}
