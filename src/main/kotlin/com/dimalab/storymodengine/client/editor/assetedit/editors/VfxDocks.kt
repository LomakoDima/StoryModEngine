package com.dimalab.storymodengine.client.editor.assetedit.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.CommitTextField
import com.dimalab.storymodengine.client.editor.assetedit.docs.VfxDocument
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxObjectRow
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxObjectTree
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxTemplateImport
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxTemplates
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxTree
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Checkbox
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.ContextMenu
import com.dimalab.storymodengine.client.ui.ContextMenuArea
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.IconButton
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiMenu
import com.dimalab.storymodengine.client.ui.UiPoint
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.focusable
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.menu
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.onKeyInput
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.client.vfx.definition.VfxNodes
import com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind
import org.lwjgl.glfw.GLFW

private val SUB_COLOR = 0xFFB07CE8.toInt()

@Composable
fun VfxSceneTree(document: VfxDocument, state: VfxEditorState) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    @Suppress("UNUSED_VARIABLE") val revision = document.revision
    val rows = VfxObjectTree.rows(document.root)
    val selectedRow = rows.firstOrNull { it.path == state.selectedObject }
    var addAt by remember { mutableStateOf<UiPoint?>(null) }
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).gap(0f)) {
        Row(
            modifier = Modifier
                .width(UiLength.Percent(100f))
                .padding(UiSpacing.SM, UiSpacing.XS)
                .gap(UiSpacing.XS)
                .background(colors.surface)
                .alignItems(UiAlign.START, UiAlign.CENTER),
        ) {
            Row(
                modifier = Modifier
                    .padding(6f, 2f)
                    .gap(3f)
                    .alignItems(UiAlign.START, UiAlign.CENTER)
                    .background(colors.accent)
                    .border(1f, colors.accent, 3f)
                    .cursor(UiCursorShape.POINTER)
                    .hovered { background(colors.accentHover) }
                    .onClick { event -> addAt = UiPoint(event.x, event.y) },
            ) {
                Icon("add", 8f, colors.onAccent)
                Text("Добавить", modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.onAccent))
            }
            Box(modifier = Modifier.grow(1f))
            IconButton("duplicate", { selectedRow?.let { duplicateRow(document, state, it) } }, enabled = selectedRow != null, size = 9f, tooltip = "Дублировать (Ctrl+D)")
            IconButton("rename", { selectedRow?.let { state.renamingObject = it.path } }, enabled = selectedRow != null, size = 9f, tooltip = "Переименовать (F2)")
            IconButton("delete", { selectedRow?.let { deleteRow(document, state, it) } }, enabled = selectedRow != null, size = 9f, tooltip = "Удалить (Delete)")
        }
        ContextMenu(addAt, onDismiss = { addAt = null }, menu = addMenu(document, state, selectedRow) { addAt = null })
        val effectSelected = selectedRow == null
        Row(
            modifier = Modifier
                .size(UiLength.Percent(100f), UiLength.Px(theme.metrics.rowHeight))
                .padding(UiSpacing.XS, 0f)
                .gap(UiSpacing.XS)
                .background(if (effectSelected) withAlpha(colors.accent, 0x50) else 0)
                .cursor(UiCursorShape.POINTER)
                .hovered { background(if (effectSelected) withAlpha(colors.accent, 0x70) else colors.surfaceHover) }
                .alignItems(UiAlign.START, UiAlign.CENTER)
                .onClick {
                    state.selectedObject = ""
                    state.selectedNode = null
                },
        ) {
            Icon("vfx", 9f, colors.accent)
            Text(document.title, modifier = Modifier.grow(1f).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS).textStyle(UiTextRole.BODY_STRONG))
            Text("Эффект", modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textDisabled))
        }
        Column(
            modifier = Modifier
                .width(UiLength.Percent(100f))
                .grow(1f)
                .gap(0f)
                .scrollable(vertical = true)
                .focusable()
                .onKeyInput { event ->
                    val row = selectedRow ?: return@onKeyInput false
                    when {
                        event.key == GLFW.GLFW_KEY_DELETE -> {
                            deleteRow(document, state, row)
                            true
                        }
                        event.key == GLFW.GLFW_KEY_F2 -> {
                            state.renamingObject = row.path
                            true
                        }
                        event.key == GLFW.GLFW_KEY_D && event.isControl -> {
                            duplicateRow(document, state, row)
                            true
                        }
                        else -> false
                    }
                },
        ) {
            if (rows.isEmpty()) {
                Column(modifier = Modifier.width(UiLength.Percent(100f)).padding(UiSpacing.SM).gap(UiSpacing.XS)) {
                    Text("Эффект пуст", modifier = Modifier.textStyle(UiTextRole.BODY_STRONG))
                    Text("Добавьте эмиттер частиц или начните с готового шаблона.", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
                    SmallButton("+ Эмиттер") { addEmitter(document, state) }
                    for (template in VfxTemplates.all) {
                        SmallButton("Шаблон: ${template.title}") { importTemplate(document, state, template.build()) }
                    }
                }
            }
            for (entry in com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxSubTree.arrange(document.root, rows)) {
                val row = entry.row
                val selected = state.selectedObject == row.path
                val enabled = VfxTree.bool(row.json, "enabled", true)
                ContextMenuArea(menu = { rowMenu(document, state, row) }) {
                    Row(
                        modifier = Modifier
                            .size(UiLength.Percent(100f), UiLength.Px(theme.metrics.rowHeight))
                            .padding(UiSpacing.XS + entry.depth * 10f, 0f, UiSpacing.XS, 0f)
                            .gap(UiSpacing.XS)
                            .background(if (selected) withAlpha(colors.accent, 0x50) else 0)
                            .cursor(UiCursorShape.POINTER)
                            .hovered { background(if (selected) withAlpha(colors.accent, 0x70) else colors.surfaceHover) }
                            .alignItems(UiAlign.START, UiAlign.CENTER)
                            .onClick { event ->
                                selectRow(document, state, row)
                                if (event.clickCount >= 2) state.renamingObject = row.path
                            },
                    ) {
                        Checkbox(enabled, { value ->
                            row.json.addProperty("enabled", value)
                            document.edited()
                        })
                        if (entry.badge != null && entry.depth > row.depth) Icon("chevron_right", 7f, withAlpha(SUB_COLOR, 0xC0))
                        Icon(row.kind.icon, 9f, if (!enabled) colors.textDisabled else if (entry.badge != null) SUB_COLOR else colors.text)
                        if (state.renamingObject == row.path) {
                            Box(modifier = Modifier.grow(1f)) {
                                CommitTextField(row.name, true) { value ->
                                    state.renamingObject = ""
                                    renameObject(document, state, row, value)
                                }
                            }
                        } else {
                            Text(
                                row.name,
                                modifier = Modifier.grow(1f).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS)
                                    .foreground(if (!enabled) colors.textDisabled else if (selected) colors.text else colors.textMuted),
                            )
                        }
                        Text(entry.badge ?: row.kind.title, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(if (entry.badge != null) withAlpha(SUB_COLOR, 0xD0) else colors.textDisabled))
                    }
                }
            }
        }
    }
}

@Composable
fun VfxNodeInspector(document: VfxDocument, state: VfxEditorState) {
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).gap(0f).scrollable(vertical = true)) {
        VfxStack(document, state)
    }
}

internal fun selectRow(document: VfxDocument, state: VfxEditorState, row: VfxObjectRow) {
    state.selectedObject = row.path
    if (row.kind == VfxObjectKind.EMITTER) {
        val emitters = VfxTree.emitterList(document.root)
        val index = emitters.indexOfFirst { it === row.json }
        if (index >= 0) state.selectedEmitter = index
        state.selectedNode = VfxNodes.emitter(row.name)
    } else {
        state.selectedNode = null
    }
}

private fun selectByName(document: VfxDocument, state: VfxEditorState, name: String) {
    VfxObjectTree.rows(document.root).firstOrNull { it.name == name }?.let { selectRow(document, state, it) }
}

private fun addMenu(document: VfxDocument, state: VfxEditorState, selected: VfxObjectRow?, close: () -> Unit): UiMenu = menu {
    item("Эмиттер частиц", image = VfxObjectKind.EMITTER.icon) {
        close()
        addEmitter(document, state)
    }
    separator()
    for (kind in VfxObjectKind.entries) {
        if (kind == VfxObjectKind.EMITTER) continue
        item(kind.title, image = kind.icon) {
            close()
            val parent = selected?.takeIf { it.kind == VfxObjectKind.GROUP }
            val name = VfxObjectTree.add(document.root, parent, kind)
            document.edited()
            selectByName(document, state, name)
        }
    }
    separator()
    submenu("Из шаблона", image = "vfx") {
        for (template in VfxTemplates.all) {
            item(template.title, image = template.icon) {
                close()
                importTemplate(document, state, template.build())
            }
        }
    }
}

private fun rowMenu(document: VfxDocument, state: VfxEditorState, row: VfxObjectRow): UiMenu = menu {
    item("Переименовать", image = "rename", shortcut = "F2") { state.renamingObject = row.path }
    item("Дублировать", image = "duplicate", shortcut = "Ctrl+D") { duplicateRow(document, state, row) }
    item(if (VfxTree.bool(row.json, "enabled", true)) "Выключить" else "Включить", image = "eye") {
        row.json.addProperty("enabled", !VfxTree.bool(row.json, "enabled", true))
        document.edited()
    }
    separator()
    item("Удалить", image = "delete", shortcut = "Delete") { deleteRow(document, state, row) }
}

private fun importTemplate(document: VfxDocument, state: VfxEditorState, template: com.google.gson.JsonObject) {
    val names = VfxTemplateImport.insert(document.root, template)
    document.edited()
    names.firstOrNull()?.let { selectByName(document, state, it) }
}

private fun duplicateRow(document: VfxDocument, state: VfxEditorState, row: VfxObjectRow) {
    val name = VfxObjectTree.duplicate(document.root, row)
    document.edited()
    selectByName(document, state, name)
}

private fun deleteRow(document: VfxDocument, state: VfxEditorState, row: VfxObjectRow) {
    VfxObjectTree.removeEverywhere(document.root, row)
    state.selectedObject = ""
    state.selectedNode = null
    state.selectedEmitter = 0
    document.edited()
}

private fun renameObject(document: VfxDocument, state: VfxEditorState, row: VfxObjectRow, value: String) {
    val old = row.name
    val name = VfxObjectTree.renameEverywhere(document.root, row, value)
    if (name == old) return
    if (row.kind == VfxObjectKind.EMITTER) {
        if (document.mutedEmitters.remove(old)) document.mutedEmitters += name
        if (document.solo == old) document.solo = name
        if (state.selectedNode != null) state.selectedNode = VfxNodes.rename(state.selectedNode!!, old, name)
    }
    if (state.selectedObject == row.path) state.selectedObject = row.path.substring(0, row.path.lastIndexOf(':') + 1) + name
    document.edited()
}
