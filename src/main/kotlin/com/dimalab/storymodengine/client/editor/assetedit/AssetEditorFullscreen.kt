package com.dimalab.storymodengine.client.editor.assetedit

import androidx.compose.runtime.mutableStateListOf
import com.dimalab.storymodengine.client.editor.dock.DockTabs
import com.dimalab.storymodengine.client.editor.dock.DockTree
import com.dimalab.storymodengine.client.editor.dock.EditorLayout

object AssetEditorFullscreen {

    val SCENE_PANELS: Set<String> = setOf("objects", "properties", "history", "world").map { DockTabs.panel(it) }.toSet()

    private val documents = mutableStateListOf<AssetDocument>()

    val document: AssetDocument?
        get() {
            if (documents.isEmpty()) return null
            for (group in DockTree.groups(EditorLayout.root)) {
                val key = group.active?.let { DockTabs.documentKey(it) } ?: continue
                val candidate = EditorDocuments.document(key) ?: continue
                if (hosts(candidate)) return candidate
            }
            return null
        }

    val active: Boolean get() = document != null

    fun hosts(candidate: AssetDocument): Boolean = documents.any { it === candidate }

    fun open(candidate: AssetDocument) {
        if (!hosts(candidate)) documents.add(candidate)
    }

    fun close() {
        document?.let { forget(it) }
    }

    fun toggle(candidate: AssetDocument) {
        if (hosts(candidate)) forget(candidate) else open(candidate)
    }

    fun forget(candidate: AssetDocument) {
        documents.removeAll { it === candidate }
    }
}
