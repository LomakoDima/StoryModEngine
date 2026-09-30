package com.dimalab.storymodengine.client.editor.assetedit.editors

import androidx.compose.runtime.Composable
import com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind
import com.dimalab.storymodengine.client.ui.menu
import com.dimalab.storymodengine.client.ui.UiMenu
import com.dimalab.storymodengine.client.ui.ContextMenuArea
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxObjectTree
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxObjectRow
import com.dimalab.storymodengine.client.editor.assetedit.docs.VfxDocument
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
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.foreground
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
import com.dimalab.storymodengine.client.vfx.definition.VfxAnimatableKind
import com.dimalab.storymodengine.client.vfx.definition.VfxAnimatables
import com.dimalab.storymodengine.client.vfx.definition.VfxNodeKind
import com.dimalab.storymodengine.client.vfx.definition.VfxNodes
import java.util.Locale

@Composable
fun VfxSceneTree(document: VfxDocument, state: VfxEditorState) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val nodes = VfxNodes.walk(document.root)
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).gap(0f).scrollable(vertical = true)) {
        ContextMenuArea(menu = { nodeMenu(document, state, null) }) {
            Row(
                modifier = Modifier
                    .size(UiLength.Percent(100f), UiLength.Px(16f))
                    .padding(UiSpacing.SM, 0f)
                    .gap(UiSpacing.XS)
                    .background(colors.surface)
                    .alignItems(UiAlign.START, UiAlign.CENTER),
            ) {
                Icon("vfx", 9f, colors.accent)
                Text(document.title, modifier = Modifier.grow(1f).textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
                Icon("add", 9f, colors.textMuted)
            }
        }
        for (row in VfxObjectTree.rows(document.root)) {
            val selected = state.selectedObject == row.path
            ContextMenuArea(menu = { nodeMenu(document, state, row) }) {
                Row(
                    modifier = Modifier
                        .size(UiLength.Percent(100f), UiLength.Px(theme.metrics.rowHeight))
                        .padding(UiSpacing.XS + row.depth * 9f, 0f, UiSpacing.XS, 0f)
                        .gap(UiSpacing.XS)
                        .background(if (selected) withAlpha(colors.accent, 0x50) else 0)
                        .cursor(UiCursorShape.POINTER)
                        .hovered { background(if (selected) withAlpha(colors.accent, 0x70) else colors.surfaceHover) }
                        .alignItems(UiAlign.START, UiAlign.CENTER)
                        .onClick {
                            state.selectedObject = row.path
                            if (row.kind == VfxObjectKind.EMITTER) {
                                val id = VfxNodes.emitter(row.name)
                                state.selectedNode = id
                                state.session.touch(id)
                            } else {
                                state.selectedNode = null
                            }
                        },
                ) {
                    Icon(row.kind.icon, 9f, if (selected) colors.text else colors.textMuted)
                    Text(
                        row.name,
                        modifier = Modifier.grow(1f).textOverflow(UiTextOverflow.ELLIPSIS)
                            .foreground(if (selected) colors.text else colors.textMuted),
                    )
                    Text(row.kind.title, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textDisabled))
                }
            }
        }
        for (node in nodes) {
            val active = state.selectedNode == node.id
            val depth = when {
                node.parent == null -> 0
                node.kind == VfxNodeKind.EMITTER -> 1
                else -> 2
            }
            Row(
                modifier = Modifier
                    .size(UiLength.Percent(100f), UiLength.Px(theme.metrics.rowHeight))
                    .padding(UiSpacing.XS + depth * 9f, 0f, UiSpacing.XS, 0f)
                    .gap(UiSpacing.XS)
                    .background(if (active) withAlpha(colors.accent, 0x50) else 0)
                    .cursor(UiCursorShape.POINTER)
                    .hovered { background(if (active) withAlpha(colors.accent, 0x70) else colors.surfaceHover) }
                    .alignItems(UiAlign.START, UiAlign.CENTER)
                    .onClick {
                        state.selectedNode = node.id
                        state.session.touch(node.id)
                        val owner = VfxNodes.emitterOf(node.id)
                        if (owner != null) {
                            val index = nodes.filter { it.kind == VfxNodeKind.EMITTER }.indexOfFirst { it.label == owner }
                            if (index >= 0) state.selectedEmitter = index
                        }
                    },
            ) {
                Icon(node.kind.icon, 9f, if (active) colors.text else colors.textMuted)
                Text(
                    node.label,
                    modifier = Modifier.grow(1f).textOverflow(UiTextOverflow.ELLIPSIS)
                        .foreground(if (active) colors.text else colors.textMuted),
                )
                Text(node.kind.title, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textDisabled))
            }
        }
    }
}

@Composable
fun VfxNodeInspector(document: VfxDocument, state: VfxEditorState) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val selected = state.selectedNode
    val node = selected?.let { VfxNodes.find(document.root, it) }
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).gap(0f).scrollable(vertical = true)) {
        if (node != null) {
            Row(
                modifier = Modifier
                    .size(UiLength.Percent(100f), UiLength.Px(16f))
                    .padding(UiSpacing.SM, 0f)
                    .gap(UiSpacing.XS)
                    .background(colors.surface)
                    .alignItems(UiAlign.START, UiAlign.CENTER),
            ) {
                Icon(node.kind.icon, 9f, colors.accent)
                Text(node.label, modifier = Modifier.textWrap(false).textStyle(UiTextRole.BODY_STRONG))
                Text(node.kind.title, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
            }
            val animatables = VfxAnimatables.forNode(node)
            if (animatables.isNotEmpty()) {
                Text(
                    "АНИМИРУЕМЫЕ СВОЙСТВА",
                    modifier = Modifier.padding(UiSpacing.SM, UiSpacing.XS).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
                )
                for (animatable in animatables) {
                    val pinned = state.session.isPinned(node.id, animatable.property)
                    Row(
                        modifier = Modifier
                            .size(UiLength.Percent(100f), UiLength.Px(theme.metrics.rowHeight))
                            .padding(UiSpacing.SM, 0f)
                            .gap(UiSpacing.XS)
                            .hovered { background(colors.surfaceHover) }
                            .alignItems(UiAlign.START, UiAlign.CENTER),
                    ) {
                        Text(animatable.title, modifier = Modifier.grow(1f).textOverflow(UiTextOverflow.ELLIPSIS))
                        Text(
                            describe(animatable.kind, animatable.read()),
                            modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
                        )
                        IconButton(
                            if (pinned) "keyframe" else "keyframe_add",
                            { state.session.toggle(node.id, animatable.property) },
                            size = 10f,
                            selected = pinned,
                            tooltip = if (pinned) "Убрать из секвенсера" else "Показать в секвенсере",
                        )
                    }
                }
            }
        }
        Box(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f)) {
            VfxStack(document, state)
        }
    }
}

private fun describe(kind: VfxAnimatableKind, values: FloatArray): String = when (kind) {
    VfxAnimatableKind.TOGGLE -> if (values.getOrElse(0) { 0f } >= 0.5f) "вкл" else "выкл"
    VfxAnimatableKind.COLOR -> VfxAnimatables.formatColor(values)
    VfxAnimatableKind.FLOAT -> fmt(values.getOrElse(0) { 0f })
    else -> (0 until 3).joinToString(", ") { fmt(values.getOrElse(it) { 0f }) }
}

private fun fmt(value: Float): String = String.format(Locale.ROOT, "%.2f", value)

private fun nodeMenu(document: VfxDocument, state: VfxEditorState, row: VfxObjectRow?): UiMenu = menu {
    submenu("Добавить узел", image = "add") {
        for (kind in VfxObjectKind.entries) {
            item(kind.title, image = kind.icon) {
                VfxObjectTree.add(document.root, row, kind)
                document.edited()
            }
        }
    }
    if (row != null) {
        separator()
        item("Переименовать", image = "rename") {
            VfxObjectTree.rename(row, VfxObjectTree.uniqueName(document.root, row.name))
            document.edited()
        }
        item("Удалить", image = "delete") {
            VfxObjectTree.remove(row)
            if (state.selectedObject == row.path) state.selectedObject = ""
            document.edited()
        }
    }
}
