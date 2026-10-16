package com.dimalab.storymodengine.client.editor.props

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.editor.EditorSelection
import com.dimalab.storymodengine.client.editor.panels.outlinerGroup
import com.dimalab.storymodengine.client.editor.panels.outlinerName
import com.dimalab.storymodengine.client.editor.viewport.EditorCamera
import com.dimalab.storymodengine.client.editor.viewport.EditorWorldOps
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.EmptyState
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.IconButton
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import kotlinx.coroutines.isActive
import net.minecraft.world.entity.player.Player

@Composable
fun DetailsPanel() {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val state = remember { DetailsGridState() }
    var revision by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        var last = 0L
        while (isActive) {
            val now = withFrameNanos { it }
            if (now - last < 100_000_000L) continue
            last = now
            revision++
            com.dimalab.storymodengine.client.editor.cutscene.SequencerDetails.observe()
        }
    }

    if (com.dimalab.storymodengine.client.editor.cutscene.SequencerDetails.ownsDetails) {
        com.dimalab.storymodengine.client.editor.cutscene.SequencerDetailsPanel()
        return
    }

    val selection = remember(revision, EditorSelection.ids) {
        EditorSelection.entities().filter { it !is Player }
    }

    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
        com.dimalab.storymodengine.client.editor.cutscene.SequencerDetailsHint()
        if (selection.isEmpty()) {
            EmptyState(
                "Ничего не выбрано",
                "Выберите объект в «Сцене» или кликом во вьюпорте",
                icon = "properties",
            )
            return@Column
        }
        val primary = selection.last()
        Row(
            modifier = Modifier
                .width(UiLength.Percent(100f))
                .padding(UiSpacing.SM, UiSpacing.XS)
                .gap(UiSpacing.XS)
                .alignItems(UiAlign.START, UiAlign.CENTER)
                .background(colors.surfaceRaised),
        ) {
            val group = outlinerGroup(primary)
            Icon(group?.icon ?: "objects", theme.metrics.icon, group?.color ?: colors.accent)
            Text(
                if (selection.size > 1) "Выбрано: ${selection.size}" else outlinerName(primary),
                modifier = Modifier.grow(1f).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS).textStyle(UiTextRole.BODY_STRONG),
            )
            IconButton("focus", { EditorCamera.focus(primary) }, tooltip = "Фокус камеры (F)")
            IconButton(
                "duplicate",
                { EditorWorldOps.duplicate() },
                enabled = EditorWorldOps.canEdit(),
                tooltip = "Дублировать (Ctrl+D)",
            )
            IconButton(
                "delete",
                { EditorWorldOps.delete() },
                enabled = EditorWorldOps.canEdit(),
                tooltip = "Удалить (Del)",
            )
        }
        Box(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f)) {
            val properties = remember(revision, selection) { SmeProperties.of(selection) }
            DetailsGrid(properties, state)
        }
    }
}
