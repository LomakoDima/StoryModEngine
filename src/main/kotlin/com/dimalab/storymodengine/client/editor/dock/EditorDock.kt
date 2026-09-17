package com.dimalab.storymodengine.client.editor.dock

import com.dimalab.storymodengine.client.ui.IconOrText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.LocalUiDrag
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiDragOffer
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.clip
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.dragOver
import com.dimalab.storymodengine.client.ui.dragSource
import com.dimalab.storymodengine.client.ui.dropTarget
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.onDrag
import com.dimalab.storymodengine.client.ui.onPress
import com.dimalab.storymodengine.client.ui.onRelease
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.position
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import kotlinx.coroutines.isActive
import net.minecraft.client.Minecraft

class PanelTabDrag(val panelId: String)

const val DOCK_HEADER = 18f
private const val SPLITTER = 4f
private const val COLLAPSED_SIDE = 20f

val EditorChromeColor: Int @Composable get() = withAlpha(LocalUiTheme.current.colors.surface, 0xF2)

@Composable
fun EditorDockView(side: DockSide, modifier: Modifier = Modifier) {
    val dock = EditorLayout.dock(side)
    if (!dock.visible) return
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val window = Minecraft.getInstance().window
    val maxSize = if (side == DockSide.BOTTOM) window.guiScaledHeight * 0.45f else window.guiScaledWidth * 0.45f
    val size = dock.size.coerceIn(MIN_SIZE, maxSize.coerceAtLeast(MIN_SIZE))
    val vertical = side != DockSide.BOTTOM

    val outer = when {
        dock.collapsed && vertical -> Modifier.size(UiLength.Px(COLLAPSED_SIDE), UiLength.Percent(100f))
        dock.collapsed -> Modifier.size(UiLength.Percent(100f), UiLength.Px(DOCK_HEADER))
        vertical -> Modifier.size(UiLength.Px(size + SPLITTER), UiLength.Percent(100f))
        else -> Modifier.size(UiLength.Percent(100f), UiLength.Px(size + SPLITTER))
    }

    Box(
        modifier = outer
            .background(EditorChromeColor)
            .dropTarget(accepts = { it is PanelTabDrag }, onDrop = { payload, _ ->
                EditorLayout.move((payload as PanelTabDrag).panelId, side)
                true
            })
            .dragOver { border(1f, colors.accent, 0f) }
            .then(modifier),
    ) {
        if (dock.collapsed && vertical) {
            Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(2f).gap(2f).alignItems(UiAlign.CENTER, UiAlign.START)) {
                for (id in dock.panels.toList()) {
                    val panel = EditorPanels.get(id) ?: continue
                    Box(
                        modifier = Modifier
                            .size(UiLength.Px(16f), UiLength.Px(16f))
                            .borderRadius(3f)
                            .cursor(UiCursorShape.POINTER)
                            .hovered { background(colors.surfaceHover) }
                            .onClick {
                                dock.active = id
                                dock.collapsed = false
                                EditorLayout.save()
                            },
                    ) {
                        IconOrText(panel.icon, 11f, colors.textMuted, modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER))
                    }
                }
            }
            return@Box
        }

        val contentModifier = when (side) {
            DockSide.LEFT -> Modifier.position(0f, 0f).size(UiLength.Px(size), UiLength.Percent(100f))
            DockSide.RIGHT -> Modifier.position(SPLITTER, 0f).size(UiLength.Px(size), UiLength.Percent(100f))
            DockSide.BOTTOM -> Modifier.position(0f, SPLITTER).size(UiLength.Percent(100f), UiLength.Px(if (dock.collapsed) DOCK_HEADER else size))
        }
        Column(modifier = contentModifier) {
            DockHeader(dock)
            if (!dock.collapsed) {
                val activePanel = dock.active?.let { EditorPanels.get(it) }
                Box(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).clip()) {
                    if (activePanel != null) {
                        key(activePanel.id) {
                            activePanel.content()
                        }
                    }
                }
            }
        }
        if (!dock.collapsed) {
            Splitter(dock, side, size, maxSize)
        }
    }
}

@Composable
private fun DockHeader(dock: DockState) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    Row(
        modifier = Modifier
            .size(UiLength.Percent(100f), UiLength.Px(DOCK_HEADER))
            .padding(2f, 1f)
            .gap(2f)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .background(withAlpha(0xFF000000.toInt(), 0x30)),
    ) {
        Row(modifier = Modifier.grow(1f).gap(2f).clip().alignItems(UiAlign.START, UiAlign.CENTER)) {
            for (id in dock.panels.toList()) {
                val panel = EditorPanels.get(id) ?: continue
                key(id) { DockTab(dock, panel) }
            }
        }
        HeaderButton(if (dock.collapsed) "▸" else "▾") {
            dock.collapsed = !dock.collapsed
            EditorLayout.save()
        }
        dock.active?.let { active ->
            HeaderButton("×") { EditorLayout.close(active) }
        }
    }
}

@Composable
private fun DockTab(dock: DockState, panel: EditorPanel) {
    val colors = LocalUiTheme.current.colors
    val active = dock.active == panel.id
    var badge by remember(panel.id) { mutableStateOf(0) }
    if (panel.badge != null) {
        LaunchedEffect(panel.id) {
            while (isActive) {
                withFrameNanos { }
                val next = panel.badge.invoke()
                if (next != badge) badge = next
            }
        }
    }
    Row(
        modifier = Modifier
            .padding(5f, 2f)
            .gap(3f)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .borderRadius(3f)
            .background(if (active) withAlpha(colors.accent, 0x40) else 0)
            .foreground(if (active) colors.text else colors.textMuted)
            .cursor(UiCursorShape.POINTER)
            .hovered { background(if (active) withAlpha(colors.accent, 0x55) else colors.surfaceHover) }
            .onClick {
                dock.active = panel.id
                dock.collapsed = false
                EditorLayout.save()
            }
            .dragSource { UiDragOffer(PanelTabDrag(panel.id)) { TabPreview(panel) } },
    ) {
        IconOrText(panel.icon, 10f)
        Text(panel.title, modifier = Modifier.textWrap(false))
        if (badge > 0) {
            Box(modifier = Modifier.padding(3f, 0f).borderRadius(4f).background(colors.danger)) {
                Text(badge.coerceAtMost(99).toString(), modifier = Modifier.textWrap(false).fontSize(7f).foreground(colors.onAccent))
            }
        }
    }
}

@Composable
private fun TabPreview(panel: EditorPanel) {
    val colors = LocalUiTheme.current.colors
    Row(modifier = Modifier.padding(6f, 3f).gap(3f).borderRadius(3f).background(colors.surfaceRaised).border(1f, colors.accent, 3f)) {
        IconOrText(panel.icon, 10f)
        Text(panel.title, modifier = Modifier.textWrap(false))
    }
}

@Composable
private fun HeaderButton(glyph: String, onClick: () -> Unit) {
    val colors = LocalUiTheme.current.colors
    Box(
        modifier = Modifier
            .size(UiLength.Px(14f), UiLength.Px(14f))
            .borderRadius(3f)
            .foreground(colors.textMuted)
            .cursor(UiCursorShape.POINTER)
            .hovered { background(colors.surfaceHover).foreground(colors.text) }
            .onClick { onClick() },
    ) {
        Text(glyph, modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).textWrap(false))
    }
}

private class SplitterDrag {
    var startPointer = 0f
    var startSize = 0f
}

@Composable
private fun Splitter(dock: DockState, side: DockSide, size: Float, maxSize: Float) {
    val colors = LocalUiTheme.current.colors
    val drag = remember { SplitterDrag() }
    val placement = when (side) {
        DockSide.LEFT -> Modifier.position(size, 0f).size(UiLength.Px(SPLITTER), UiLength.Percent(100f))
        DockSide.RIGHT -> Modifier.position(0f, 0f).size(UiLength.Px(SPLITTER), UiLength.Percent(100f))
        DockSide.BOTTOM -> Modifier.position(0f, 0f).size(UiLength.Percent(100f), UiLength.Px(SPLITTER))
    }
    Box(
        modifier = placement
            .background(withAlpha(colors.border, 0x80))
            .cursor(UiCursorShape.GRAB)
            .hovered { background(colors.accent) }
            .onPress {
                drag.startPointer = if (side == DockSide.BOTTOM) it.y else it.x
                drag.startSize = size
            }
            .onDrag {
                val pointer = if (side == DockSide.BOTTOM) it.y else it.x
                val delta = pointer - drag.startPointer
                val next = when (side) {
                    DockSide.LEFT -> drag.startSize + delta
                    DockSide.RIGHT, DockSide.BOTTOM -> drag.startSize - delta
                }
                dock.size = next.coerceIn(MIN_SIZE, maxSize.coerceAtLeast(MIN_SIZE))
            }
            .onRelease { EditorLayout.save() },
    )
}

@Composable
fun DockDropZones() {
    val session = LocalUiDrag.current?.session ?: return
    if (session.payload !is PanelTabDrag) return
    val colors = LocalUiTheme.current.colors
    for (side in DockSide.values()) {
        if (EditorLayout.dock(side).visible) continue
        val placement = when (side) {
            DockSide.LEFT -> Modifier.align(UiAlign.START, UiAlign.CENTER).size(UiLength.Px(34f), UiLength.Percent(100f))
            DockSide.RIGHT -> Modifier.align(UiAlign.END, UiAlign.CENTER).size(UiLength.Px(34f), UiLength.Percent(100f))
            DockSide.BOTTOM -> Modifier.align(UiAlign.CENTER, UiAlign.END).size(UiLength.Percent(100f), UiLength.Px(34f))
        }
        Box(
            modifier = placement
                .background(withAlpha(colors.accent, 0x30))
                .border(1f, withAlpha(colors.accent, 0x90), 3f)
                .dragOver { background(withAlpha(colors.accent, 0x70)) }
                .dropTarget(accepts = { it is PanelTabDrag }, onDrop = { payload, _ ->
                    EditorLayout.move((payload as PanelTabDrag).panelId, side)
                    true
                }),
        ) {
            Text(
                when (side) {
                    DockSide.LEFT -> "◀"
                    DockSide.RIGHT -> "▶"
                    DockSide.BOTTOM -> "▼"
                },
                modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).textWrap(false).foreground(colors.text),
            )
        }
    }
}

private const val MIN_SIZE = 90f
