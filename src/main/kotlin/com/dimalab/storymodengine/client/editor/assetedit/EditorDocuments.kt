package com.dimalab.storymodengine.client.editor.assetedit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assets.AssetEntry
import com.dimalab.storymodengine.client.editor.dock.DockTabs
import com.dimalab.storymodengine.client.editor.dock.DockZone
import com.dimalab.storymodengine.client.editor.dock.EditorLayout
import com.dimalab.storymodengine.client.ui.Button
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Dialog
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiButtonVariant
import com.dimalab.storymodengine.client.ui.UiDialogSize
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.width

object EditorDocuments {

    var pendingClose by mutableStateOf<String?>(null)

    val open: List<String>
        get() = EditorLayout.groups().flatMap { it.tabs }.mapNotNull { DockTabs.documentKey(it) }

    val floating: List<String>
        get() = EditorLayout.groups()
            .filter { group -> EditorLayout.isFloating(group.tabs.firstOrNull() ?: "") }
            .flatMap { it.tabs }
            .mapNotNull { DockTabs.documentKey(it) }

    var focused: String?
        get() = active
        set(value) {
            if (value != null) EditorLayout.activate(DockTabs.document(value))
        }

    val active: String?
        get() = EditorLayout.focused?.active?.let { DockTabs.documentKey(it) }

    fun commandTarget(): AssetDocument? =
        activeDocument() ?: com.dimalab.storymodengine.client.editor.cutscene.CutsceneEditing.focusedDocument()

    fun document(key: String?): AssetDocument? = key?.let { AssetDocuments.get(it) }

    fun activeDocument(): AssetDocument? = document(active)

    fun openEditor(entry: AssetEntry) {
        if (entry.kind == com.dimalab.storymodengine.client.editor.assets.AssetKind.CUTSCENE) {
            com.dimalab.storymodengine.client.editor.cutscene.CutsceneEditing.open(entry)
            return
        }
        if (!AssetDocuments.supports(entry)) return
        val tabId = DockTabs.document(entry.key)
        if (EditorLayout.isOpen(tabId)) {
            EditorLayout.activate(tabId)
            return
        }
        AssetDocuments.acquire(entry)
        EditorLayout.openTab(tabId, EditorLayout.groupOf(DockTabs.VIEWPORT) ?: EditorLayout.defaultGroup())
        document(entry.key)?.let { AssetEditorFullscreen.open(it) }
    }

    fun openEditorInWindow(entry: AssetEntry) {
        if (entry.kind == com.dimalab.storymodengine.client.editor.assets.AssetKind.CUTSCENE) {
            com.dimalab.storymodengine.client.editor.cutscene.CutsceneEditing.open(entry)
            return
        }
        if (!AssetDocuments.supports(entry)) return
        val tabId = DockTabs.document(entry.key)
        if (!EditorLayout.isOpen(tabId)) AssetDocuments.acquire(entry)
        openInWindow(entry.key)
    }

    fun openInWindow(key: String, x: Float? = null, y: Float? = null) {
        val tabId = DockTabs.document(key)
        if (EditorLayout.isOpen(tabId)) {
            EditorLayout.float(tabId, x, y)
        } else {
            com.dimalab.storymodengine.client.editor.dock.EditorWindows.openWith(tabId, x, y)
            EditorLayout.touched()
        }
    }

    fun dockToTabs(key: String) {
        EditorLayout.dockBack(DockTabs.document(key))
    }

    fun showLevel() {
        EditorLayout.activate(DockTabs.VIEWPORT)
    }

    fun requestClose(key: String) {
        val document = document(key)
        if (document != null && document.dirty) {
            EditorLayout.activate(DockTabs.document(key))
            pendingClose = key
        } else {
            close(key)
        }
    }

    fun close(key: String) {
        if (pendingClose == key) pendingClose = null
        document(key)?.let { AssetEditorFullscreen.forget(it) }
        EditorLayout.closeTab(DockTabs.document(key))
    }

    fun discardAndClose(key: String) {
        document(key)?.revert()
        close(key)
    }

    fun saveAndClose(key: String) {
        document(key)?.save()
        close(key)
    }

    fun closeActive() {
        active?.let { requestClose(it) }
    }

    fun closeAll() {
        for (key in open) {
            if (document(key)?.dirty != true) close(key)
        }
        open.firstOrNull { document(it)?.dirty == true }?.let { requestClose(it) }
    }

    fun cycle(backwards: Boolean) {
        val group = EditorLayout.focused ?: EditorLayout.groupOf(DockTabs.VIEWPORT) ?: return
        val order = group.tabs.toList()
        if (order.isEmpty()) return
        val index = order.indexOf(group.active).coerceAtLeast(0)
        val next = if (backwards) (index - 1 + order.size) % order.size else (index + 1) % order.size
        EditorLayout.activate(order[next])
    }

    fun saveActive() {
        commandTarget()?.save()
    }

    fun splitActive(zone: DockZone) {
        val group = EditorLayout.focused ?: return
        val tabId = group.active ?: return
        EditorLayout.splitGroup(group, tabId, zone)
    }
}

@Composable
fun DocumentCloseDialog() {
    val pending = EditorDocuments.pendingClose ?: return
    val document = EditorDocuments.document(pending)
    if (document == null) {
        EditorDocuments.pendingClose = null
        return
    }
    val colors = LocalUiTheme.current.colors
    Dialog(
        open = true,
        onDismiss = { EditorDocuments.pendingClose = null },
        onConfirm = { EditorDocuments.saveAndClose(pending) },
        title = "Сохранить изменения?",
        confirmText = "Сохранить",
        cancelText = "Отмена",
        size = UiDialogSize.SMALL,
    ) {
        Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.SM)) {
            Text("«${document.title}» изменён.", modifier = Modifier.textStyle(UiTextRole.BODY, colors.text))
            Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.SM).alignItems(UiAlign.END, UiAlign.CENTER)) {
                Button("Не сохранять", onClick = { EditorDocuments.discardAndClose(pending) }, variant = UiButtonVariant.GHOST)
            }
        }
    }
}
