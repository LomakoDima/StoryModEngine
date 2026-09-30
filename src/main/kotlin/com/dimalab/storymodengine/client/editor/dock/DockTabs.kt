package com.dimalab.storymodengine.client.editor.dock

import androidx.compose.runtime.Composable
import com.dimalab.storymodengine.client.editor.assetedit.AssetEditorHost
import com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments
import com.dimalab.storymodengine.client.editor.viewport.EditorViewportArea

class DockTabInfo(
    val title: String,
    val icon: String,
    val dirty: Boolean = false,
    val closable: Boolean = true,
    val opaque: Boolean = true,
    val floatable: Boolean = true,
    val collapsible: Boolean = true,
    val menu: Boolean = true,
    val badge: (() -> Int)? = null,
    val content: @Composable () -> Unit,
)

object DockTabs {

    const val VIEWPORT = "view:level"
    private const val PANEL = "panel:"
    private const val DOCUMENT = "doc:"

    fun panel(id: String): String = PANEL + id

    fun document(key: String): String = DOCUMENT + key

    fun isPanel(tabId: String): Boolean = tabId.startsWith(PANEL)

    fun isDocument(tabId: String): Boolean = tabId.startsWith(DOCUMENT)

    fun panelId(tabId: String): String? = if (isPanel(tabId)) tabId.removePrefix(PANEL) else null

    fun documentKey(tabId: String): String? = if (isDocument(tabId)) tabId.removePrefix(DOCUMENT) else null

    fun exists(tabId: String): Boolean = when {
        tabId == VIEWPORT -> true
        isPanel(tabId) -> EditorPanels.get(tabId.removePrefix(PANEL)) != null
        isDocument(tabId) -> EditorDocuments.document(tabId.removePrefix(DOCUMENT)) != null
        else -> false
    }

    fun resolve(tabId: String): DockTabInfo? {
        if (tabId == VIEWPORT) {
            return DockTabInfo(
                "Уровень",
                "home",
                closable = false,
                opaque = false,
                floatable = false,
                collapsible = false,
                menu = false,
            ) { EditorViewportArea() }
        }
        val panelId = panelId(tabId)
        if (panelId != null) {
            val panel = EditorPanels.get(panelId) ?: return null
            return DockTabInfo(panel.title, panel.icon, badge = panel.badge) { panel.content() }
        }
        val key = documentKey(tabId) ?: return null
        val document = EditorDocuments.document(key) ?: return null
        return DockTabInfo(document.title, document.icon, dirty = document.dirty) {
            if (com.dimalab.storymodengine.client.editor.assetedit.AssetEditorFullscreen.hosts(document)) {
                com.dimalab.storymodengine.client.editor.assetedit.FullscreenPlaceholder(document)
            } else {
                AssetEditorHost(document)
            }
        }
    }
}
