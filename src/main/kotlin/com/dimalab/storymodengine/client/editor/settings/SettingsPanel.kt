package com.dimalab.storymodengine.client.editor.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import com.dimalab.storymodengine.client.editor.props.DetailsGrid
import com.dimalab.storymodengine.client.editor.props.DetailsGridState
import com.dimalab.storymodengine.client.editor.props.SmeProperties
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Divider
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.IconButton
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiRadius
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.clip
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.height
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha

object EditorSettingsPage {

    var open by mutableStateOf(false)

    fun show() {
        EditorSettings.ensureLoaded()
        open = true
    }

    fun close() {
        open = false
    }

    fun toggle() {
        if (open) close() else show()
    }
}

@Composable
fun EditorSettingsPageLayer() {
    if (!EditorSettingsPage.open) return
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val state = remember { DetailsGridState() }
    val properties = EditorSettings.properties()
    val categories = listOf(DetailsGridState.ALL) + SmeProperties.categories(properties)
    Column(
        modifier = Modifier
            .size(UiLength.Percent(100f), UiLength.Percent(100f))
            .background(colors.surface),
    ) {
        Row(
            modifier = Modifier
                .size(UiLength.Percent(100f), UiLength.Px(theme.metrics.controlHeight + UiSpacing.SM))
                .padding(UiSpacing.MD, 0f)
                .gap(UiSpacing.SM)
                .background(colors.surfaceRaised)
                .alignItems(UiAlign.START, UiAlign.CENTER),
        ) {
            Icon("settings", 12f, colors.accent)
            Text("Настройки движка", modifier = Modifier.textWrap(false).textStyle(UiTextRole.SUBTITLE))
            Box(modifier = Modifier.grow(1f))
            IconButton("close", { EditorSettingsPage.close() }, tooltip = "Закрыть (Esc)")
        }
        Divider()
        Row(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).gap(0f)) {
            Column(
                modifier = Modifier
                    .size(UiLength.Px(150f), UiLength.Percent(100f))
                    .padding(UiSpacing.SM, UiSpacing.SM)
                    .gap(UiSpacing.XXS)
                    .background(colors.surfaceSunken),
            ) {
                for (name in categories) {
                    CategoryRow(name, name == state.category) { state.category = name }
                }
            }
            Divider(vertical = true)
            Box(modifier = Modifier.grow(1f).height(UiLength.Percent(100f)).clip()) {
                DetailsGrid(properties, state)
            }
        }
    }
}

@Composable
private fun CategoryRow(title: String, active: Boolean, onClick: () -> Unit) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    Row(
        modifier = Modifier
            .size(UiLength.Percent(100f), UiLength.Px(theme.metrics.rowHeight))
            .padding(UiSpacing.SM, 0f)
            .borderRadius(UiRadius.SM)
            .background(if (active) withAlpha(colors.accent, 0x70) else 0)
            .cursor(UiCursorShape.POINTER)
            .hovered { background(if (active) withAlpha(colors.accent, 0x90) else colors.surfaceHover) }
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .onClick { onClick() },
    ) {
        Text(
            title,
            modifier = Modifier
                .width(UiLength.Percent(100f))
                .textOverflow(UiTextOverflow.ELLIPSIS)
                .foreground(if (active) colors.text else colors.textMuted),
        )
    }
}
