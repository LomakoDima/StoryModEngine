package com.dimalab.storymodengine.client.editor.assetedit.recipe

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.AssetDocuments
import com.dimalab.storymodengine.client.editor.assetedit.docs.RecipeDocument
import com.dimalab.storymodengine.client.editor.assets.AssetEntry

object RecipeWorkspace {

    private val cards = mutableStateListOf<AssetEntry>()

    var selected by mutableStateOf<String?>(null)
        private set

    var scale by mutableStateOf(2f)

    val entries: List<AssetEntry> get() = cards

    fun add(entry: AssetEntry) {
        if (cards.none { it.key == entry.key }) {
            AssetDocuments.acquire(entry)
            cards += entry
        }
        selected = entry.key
    }

    fun remove(key: String) {
        val index = cards.indexOfFirst { it.key == key }
        if (index < 0) return
        document(key)?.takeIf { it.draft }?.let { RecipeDrafts.remove(it.entry.id) }
        cards.removeAt(index)
        AssetDocuments.release(key)
        if (selected == key) {
            selected = cards.getOrNull(index.coerceAtMost(cards.size - 1))?.key
        }
    }

    fun select(key: String) {
        selected = key
    }

    fun document(key: String): RecipeDocument? = AssetDocuments.get(key) as? RecipeDocument

    fun selectedDocument(): RecipeDocument? = selected?.let { document(it) }

    fun contains(key: String): Boolean = cards.any { it.key == key }
}
