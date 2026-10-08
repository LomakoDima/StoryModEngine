package com.dimalab.storymodengine.client.editor.assetedit.editors

import androidx.compose.runtime.Composable
import com.dimalab.storymodengine.client.editor.assetedit.AssetEditorParts
import com.dimalab.storymodengine.client.editor.assetedit.ToolbarButton
import com.dimalab.storymodengine.client.editor.assetedit.docs.ReplayDocument
import com.dimalab.storymodengine.client.editor.cutscene.CutsceneThumbnails
import com.dimalab.storymodengine.client.replay.ReplayCutscenes
import com.dimalab.storymodengine.client.replay.ReplayHud
import com.dimalab.storymodengine.client.replay.ReplayViewer
import com.dimalab.storymodengine.client.ui.Canvas
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.width

fun rememberReplayParts(document: ReplayDocument): AssetEditorParts = AssetEditorParts(
    viewport = { ReplayViewport(document) },
    actions = {
        val playing = ReplayHud.playing != null
        ToolbarButton(if (playing) "stop" else "play", if (playing) "Остановить" else "Смотреть в мире", "Проиграть запись куклами прямо в мире") {
            if (playing) ReplayViewer.stop() else ReplayViewer.play(document.entry.id, false)
        }
        ToolbarButton("cutscene", "Катсцена из записи", "Создать катсцену: запись на дорожке «Записи» и камера-оператор за актёром", enabled = document.summary != null) {
            ReplayCutscenes.openDialog(document.entry.id)
        }
        ToolbarButton("record", "Новая запись", "Записать ещё один дубль") {
            com.dimalab.storymodengine.client.replay.ReplayRecordFlow.open()
        }
    },
)

@Composable
private fun ReplayViewport(document: ReplayDocument) {
    val colors = LocalUiTheme.current.colors
    val summary = document.summary
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(UiSpacing.MD).gap(UiSpacing.SM)) {
        if (summary == null) {
            Text("Запись не читается: ${document.readError ?: "?"}", modifier = Modifier.textStyle(UiTextRole.BODY, colors.danger))
            return@Column
        }
        val png = summary.thumbnail
        if (png != null) {
            Canvas(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f)) {
                val textureId = CutsceneThumbnails.textureId("replay:" + document.entry.id, png)
                var imageWidth = width
                var imageHeight = imageWidth * 9f / 16f
                if (imageHeight > height) {
                    imageHeight = height
                    imageWidth = imageHeight * 16f / 9f
                }
                texture(textureId, (width - imageWidth) / 2f, (height - imageHeight) / 2f, imageWidth, imageHeight)
            }
        }
        Text("Актёры записи", modifier = Modifier.textStyle(UiTextRole.BODY_STRONG, colors.text))
        for (actor in summary.actors.take(24)) {
            val kind = if (actor.player) "игрок" else actor.type.substringAfter(':')
            val span = "${com.dimalab.storymodengine.client.replay.ReplayRecorder.format(actor.spawnTick)}–${com.dimalab.storymodengine.client.replay.ReplayRecorder.format(actor.endTick)}"
            Text("${actor.label} · $kind · $span", modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted))
        }
        if (summary.actors.size > 24) {
            Text("…и ещё ${summary.actors.size - 24}", modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted))
        }
    }
}
