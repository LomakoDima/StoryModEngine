package com.dimalab.storymodengine.client.editor.assetedit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiRadius
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width

object AssetEditorFullscreen {

    var document by mutableStateOf<AssetDocument?>(null)
        private set

    val active: Boolean get() = document != null

    fun hosts(candidate: AssetDocument): Boolean = document === candidate

    fun open(candidate: AssetDocument) {
        document = candidate
    }

    fun close() {
        document = null
    }

    fun toggle(candidate: AssetDocument) {
        if (hosts(candidate)) close() else open(candidate)
    }

    fun forget(candidate: AssetDocument) {
        if (hosts(candidate)) close()
    }
}

@Composable
fun AssetEditorFullscreenLayer() {
    val document = AssetEditorFullscreen.document ?: return
    val colors = LocalUiTheme.current.colors
    Column(
        modifier = Modifier
            .size(UiLength.Percent(100f), UiLength.Percent(100f))
            .gap(0f)
            .background(0xFF0B0D11.toInt()),
    ) {
        Row(
            modifier = Modifier
                .width(UiLength.Percent(100f))
                .padding(UiSpacing.SM, UiSpacing.XXS)
                .gap(UiSpacing.SM)
                .alignItems(UiAlign.START, UiAlign.CENTER)
                .background(HeaderBackground),
        ) {
            Row(
                modifier = Modifier
                    .padding(UiSpacing.XS, UiSpacing.XXS)
                    .gap(UiSpacing.XS)
                    .alignItems(UiAlign.START, UiAlign.CENTER)
                    .borderRadius(UiRadius.SM)
                    .cursor(UiCursorShape.POINTER)
                    .hovered { background(colors.surfaceHover) }
                    .onClick { AssetEditorFullscreen.close() },
            ) {
                Icon("step_back", 10f, colors.accent)
                Text("Назад в редактор", modifier = Modifier.textWrap(false))
            }
            Text(
                "Esc — вернуться · документ открыт во весь экран",
                modifier = Modifier.grow(1f).textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
            )
            Icon(document.icon, 11f, colors.accentHover)
            Text(document.title, modifier = Modifier.textWrap(false).textStyle(UiTextRole.BODY_STRONG))
        }
        Box(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f)) {
            AssetEditorHost(document)
        }
    }
}

@Composable
fun FullscreenPlaceholder(document: AssetDocument) {
    val colors = LocalUiTheme.current.colors
    Column(
        modifier = Modifier
            .size(UiLength.Percent(100f), UiLength.Percent(100f))
            .gap(UiSpacing.XS)
            .padding(UiSpacing.LG)
            .background(PanelBackground),
    ) {
        Box(modifier = Modifier.grow(1f))
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XS).alignItems(UiAlign.CENTER, UiAlign.CENTER)) {
            Icon("fullscreen", 12f, colors.textMuted)
            Text("Документ открыт во весь экран", modifier = Modifier.textWrap(false).foreground(colors.textMuted))
        }
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XS).alignItems(UiAlign.CENTER, UiAlign.CENTER)) {
            Row(
                modifier = Modifier
                    .padding(UiSpacing.SM, UiSpacing.XXS)
                    .gap(UiSpacing.XS)
                    .alignItems(UiAlign.START, UiAlign.CENTER)
                    .borderRadius(UiRadius.SM)
                    .background(colors.surfaceHover)
                    .cursor(UiCursorShape.POINTER)
                    .hovered { background(colors.accentSubtle) }
                    .onClick { AssetEditorFullscreen.close() },
            ) {
                Icon("collapse", 10f, colors.accent)
                Text("Вернуть во вкладку", modifier = Modifier.textWrap(false))
            }
        }
        Box(modifier = Modifier.grow(1f))
    }
}
