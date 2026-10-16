package com.dimalab.storymodengine.client.editor.cutscene

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.EditorSelection
import com.dimalab.storymodengine.client.editor.dock.EditorLayout
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.IconButton
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.SequencerKeyInspector
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha

object SequencerDetails {

    var ownsDetails by mutableStateOf(false)
        private set

    private var lastToken = ""
    private var lastWorld: List<Int> = emptyList()

    private fun token(): String {
        val controller = CutsceneEditing.session?.timeline ?: return ""
        val keys = controller.selection.joinToString(",") { it.token }
        val clip = controller.selectedClipId.orEmpty()
        return if (clip.isEmpty() && keys.isEmpty()) "" else "$clip|$keys"
    }

    fun hasSelection(): Boolean = token().isNotEmpty()

    fun observe() {
        val token = token()
        if (token != lastToken) {
            lastToken = token
            val owns = token.isNotEmpty()
            if (owns && !ownsDetails) EditorLayout.reveal("properties")
            ownsDetails = owns
        }
        val world = EditorSelection.ids
        if (world != lastWorld) {
            lastWorld = world
            if (world.isNotEmpty()) ownsDetails = false
        }
    }

    fun showSequencer() {
        if (hasSelection()) ownsDetails = true
    }

    fun showWorld() {
        ownsDetails = false
    }

    fun title(): String {
        val session = CutsceneEditing.session ?: return "Секвенсер"
        val clip = session.timeline.selectedClip()
        if (clip != null) return "${clip.first.label}: ${clip.second.label.ifBlank { clip.second.id }}"
        val key = session.timeline.selection.firstOrNull() ?: return "Секвенсер"
        return "Ключ: ${key.property.name}"
    }
}

@Composable
fun SequencerDetailsPanel() {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val session = CutsceneEditing.session ?: return
    session.document.revision
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
        Row(
            modifier = Modifier
                .width(UiLength.Percent(100f))
                .padding(UiSpacing.SM, UiSpacing.XS)
                .gap(UiSpacing.XS)
                .alignItems(UiAlign.START, UiAlign.CENTER)
                .background(colors.surfaceRaised),
        ) {
            Icon("sequencer", theme.metrics.icon, colors.accent)
            Column(modifier = Modifier.grow(1f).gap(0f)) {
                Text(
                    SequencerDetails.title(),
                    modifier = Modifier.width(UiLength.Percent(100f)).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS).textStyle(UiTextRole.BODY_STRONG),
                )
                Text(
                    "Секвенсер · ${session.document.title}",
                    modifier = Modifier.width(UiLength.Percent(100f)).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS).textStyle(UiTextRole.CAPTION, colors.textMuted),
                )
            }
            if (EditorSelection.ids.isNotEmpty()) {
                IconButton("objects", { SequencerDetails.showWorld() }, tooltip = "Показать выбранный объект сцены")
            }
        }
        Column(
            modifier = Modifier
                .width(UiLength.Percent(100f))
                .grow(1f)
                .padding(UiSpacing.SM, UiSpacing.XS)
                .gap(UiSpacing.XS)
                .scrollable(vertical = true),
        ) {
            val clip = session.timeline.selectedClip()
            if (clip != null) {
                CutsceneClipInspector(session, clip.first, clip.second)
            } else {
                SequencerKeyInspector(session.timeline)
            }
        }
    }
}

@Composable
fun SequencerDetailsHint() {
    val colors = LocalUiTheme.current.colors
    if (!SequencerDetails.hasSelection()) return
    Row(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(UiSpacing.SM, UiSpacing.XXS)
            .gap(UiSpacing.XS)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .background(withAlpha(colors.accent, 0x22))
            .cursor(UiCursorShape.POINTER)
            .hovered { background(withAlpha(colors.accent, 0x40)) }
            .onClick { SequencerDetails.showSequencer() },
    ) {
        Icon("sequencer", 9f, colors.accent)
        Text(
            "В секвенсере выбрано: ${SequencerDetails.title()} — показать",
            modifier = Modifier.grow(1f).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS).textStyle(UiTextRole.CAPTION),
        )
    }
}
