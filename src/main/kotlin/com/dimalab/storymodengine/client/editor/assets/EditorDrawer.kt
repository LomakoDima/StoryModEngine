package com.dimalab.storymodengine.client.editor.assets

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.dock.DockTabs
import com.dimalab.storymodengine.client.editor.dock.EditorLayout
import com.dimalab.storymodengine.client.editor.dock.EditorPanels
import com.dimalab.storymodengine.client.editor.dock.EditorWindows
import com.dimalab.storymodengine.client.ui.AnimatedVisibility
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.IconButton
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.clip
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.onDrag
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.panel
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha

object EditorDrawer {

    const val DEFAULT_PANEL = "console"
    private const val HEADER = 16f

    var panelId by mutableStateOf(DEFAULT_PANEL)
        private set
    var open by mutableStateOf(false)
        private set
    var fraction by mutableStateOf(0.42f)

    val docked: Boolean get() = EditorLayout.isPanelOpen(panelId) && !com.dimalab.storymodengine.client.editor.dock.isStubbed(DockTabs.panel(panelId))

    fun show(id: String = panelId) {
        panelId = id
        if (EditorLayout.isPanelOpen(id) && !com.dimalab.storymodengine.client.editor.dock.isStubbed(DockTabs.panel(id))) {
            EditorLayout.activate(DockTabs.panel(id))
            open = false
            return
        }
        open = true
    }

    fun close() {
        open = false
    }

    fun toggle(id: String = panelId) {
        if (open && panelId == id) close() else show(id)
    }

    fun dockInLayout() {
        open = false
        val tabId = DockTabs.panel(panelId)
        val group = EditorLayout.groupOf(tabId)
        if (group != null && com.dimalab.storymodengine.client.editor.dock.isStubbed(tabId)) {
            EditorLayout.restoreStub(group, tabId)
            return
        }
        EditorLayout.openPanel(panelId)
    }

    fun undock(id: String) {
        panelId = id
        EditorLayout.closePanel(id)
        open = true
    }

    fun hosts(id: String): Boolean = open && panelId == id

    internal fun headerHeight(): Float = HEADER
}

@Composable
fun EditorDrawerLayer() {
    if (!EditorDrawer.open || EditorDrawer.docked) return
    val panel = EditorPanels.get(EditorDrawer.panelId) ?: return
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val area = EditorWindows.screen.height
    if (area < 80f) return
    val height = (area * EditorDrawer.fraction).coerceIn(120f, area - 40f)
    val body = (height - 4f - EditorDrawer.headerHeight()).coerceAtLeast(40f)
    Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
        Box(
            modifier = Modifier
                .size(UiLength.Percent(100f), UiLength.Percent(100f))
                .background(withAlpha(0xFF000000.toInt(), 0x30))
                .onClick { EditorDrawer.close() },
        )
        AnimatedVisibility(
            visible = true,
            slideY = 24f,
            durationMillis = 140L,
            modifier = Modifier.align(UiAlign.START, UiAlign.END).size(UiLength.Percent(100f), UiLength.Px(height)),
        ) {
            Column(
                modifier = Modifier
                    .size(UiLength.Percent(100f), UiLength.Percent(100f))
                    .then(theme.panel(level = 1, floating = true))
                    .clip(),
            ) {
                Box(
                    modifier = Modifier
                        .size(UiLength.Percent(100f), UiLength.Px(4f))
                        .cursor(UiCursorShape.RESIZE_NS)
                        .hovered { background(withAlpha(colors.accent, 0x80)) }
                        .onDrag { event ->
                            EditorDrawer.fraction = (EditorDrawer.fraction - (event.localY - 2f) / area).coerceIn(0.2f, 0.9f)
                        },
                )
                Row(
                    modifier = Modifier
                        .size(UiLength.Percent(100f), UiLength.Px(EditorDrawer.headerHeight()))
                        .padding(UiSpacing.SM, 0f)
                        .gap(UiSpacing.XS)
                        .alignItems(UiAlign.START, UiAlign.CENTER)
                        .background(colors.surface),
                ) {
                    Icon(panel.icon, 10f, colors.textMuted)
                    Text(panel.title, modifier = Modifier.textWrap(false).textStyle(UiTextRole.BODY_STRONG))
                    Box(modifier = Modifier.grow(1f))
                    Box(
                        modifier = Modifier
                            .padding(UiSpacing.XS, 0f)
                            .size(UiLength.Fit, UiLength.Px(theme.metrics.controlHeightSmall))
                            .alignItems(UiAlign.START, UiAlign.CENTER)
                            .cursor(UiCursorShape.POINTER)
                            .hovered { background(colors.surfaceHover) }
                            .onClick { EditorDrawer.dockInLayout() },
                    ) {
                        Row(modifier = Modifier.gap(UiSpacing.XS).alignItems(UiAlign.START, UiAlign.CENTER)) {
                            Icon("dock", 10f, colors.textMuted)
                            Text("Закрепить в раскладке", modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION))
                        }
                    }
                    IconButton("close", { EditorDrawer.close() }, tooltip = "Закрыть")
                }
                Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Px(body)).clip()) {
                    panel.content()
                }
            }
        }
    }
}
