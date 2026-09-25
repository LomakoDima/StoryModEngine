package com.dimalab.storymodengine.client.editor.assetedit

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.docs.ItemBlockDocument
import com.dimalab.storymodengine.client.editor.assetedit.docs.ModelDocument
import com.dimalab.storymodengine.client.editor.assetedit.docs.SoundEventDocument
import com.dimalab.storymodengine.client.editor.assetedit.docs.SoundFileDocument
import com.dimalab.storymodengine.client.editor.assetedit.docs.TextDocument
import com.dimalab.storymodengine.client.editor.assetedit.docs.TextureDocument
import com.dimalab.storymodengine.client.editor.assetedit.docs.VfxDocument
import com.dimalab.storymodengine.client.editor.assets.AssetEntry
import com.dimalab.storymodengine.client.editor.assets.AssetKind
import com.dimalab.storymodengine.common.logging.EngineLog

enum class AssetPropertyType { INT, FLOAT, BOOL, CHOICE, STRING, TEXT }

class AssetProperty(
    val key: String,
    val label: String,
    val group: String,
    val type: AssetPropertyType,
    val get: () -> Any?,
    val set: ((Any?) -> Unit)? = null,
    val min: Double = Double.NEGATIVE_INFINITY,
    val max: Double = Double.POSITIVE_INFINITY,
    val choices: List<String> = emptyList(),
    val choiceLabel: (String) -> String = { it },
    val compact: Boolean = false,
    val hint: String? = null,
) {
    val readOnly: Boolean get() = set == null
}

abstract class AssetDocument(val entry: AssetEntry) {

    var revision by mutableStateOf(0)
        private set
    var dirty by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        protected set
    var saving by mutableStateOf(false)
        private set

    open val title: String get() = entry.name
    open val icon: String get() = entry.kind.icon
    open val editable: Boolean get() = false
    open val saveHint: String? get() = null
    open val reloadOnSave: Boolean get() = true

    abstract fun properties(): List<AssetProperty>

    open fun info(): List<Pair<String, String>> = emptyList()

    protected abstract fun read()

    protected open fun write() {
    }

    fun load() {
        try {
            error = null
            read()
        } catch (e: Exception) {
            error = e.message ?: e.toString()
            EngineLog.channel("Editor").warn("Не удалось открыть {}: {}", entry.id, e.toString())
        }
        dirty = false
        revision++
    }

    fun save() {
        if (!editable || !dirty || saving) return
        try {
            write()
            dirty = false
            revision++
            EngineLog.channel("Editor").success("Сохранено: {} → «{}»", entry.id, ProjectPack.NAME)
            if (reloadOnSave) {
                saving = true
                ProjectPack.reload { saving = false }
            }
        } catch (e: Exception) {
            saving = false
            EngineLog.channel("Editor").error("Не удалось сохранить ${entry.id}", e)
        }
    }

    fun revert() {
        load()
    }

    protected fun changed() {
        dirty = true
        revision++
    }

    fun touch() {
        revision++
    }

    open fun dispose() {
    }
}

object AssetDocuments {

    private val documents = mutableStateMapOf<String, AssetDocument>()
    private val holders = HashMap<String, Int>()

    fun supports(entry: AssetEntry): Boolean = when (entry.kind) {
        AssetKind.OTHER -> entry.id.path.substringAfterLast('.') in TextDocument.EXTENSIONS
        AssetKind.PREFAB -> false
        else -> true
    }

    fun get(key: String): AssetDocument? = documents[key]

    fun acquire(entry: AssetEntry): AssetDocument {
        holders[entry.key] = (holders[entry.key] ?: 0) + 1
        return documents.getOrPut(entry.key) { create(entry).also { it.load() } }
    }

    fun release(key: String) {
        val count = (holders[key] ?: 0) - 1
        if (count > 0) {
            holders[key] = count
            return
        }
        holders.remove(key)
        val document = documents[key] ?: return
        if (document.dirty) return
        documents.remove(key)
        document.dispose()
    }

    fun dirtyDocuments(): List<AssetDocument> = documents.values.filter { it.dirty }

    fun reloadClean() {
        for (document in documents.values) {
            if (!document.dirty) document.load()
        }
    }

    private fun create(entry: AssetEntry): AssetDocument = when (entry.kind) {
        AssetKind.TEXTURE -> TextureDocument(entry)
        AssetKind.SOUND_EVENT -> SoundEventDocument(entry)
        AssetKind.SOUND_FILE -> SoundFileDocument(entry)
        AssetKind.MODEL -> ModelDocument(entry)
        AssetKind.VFX -> VfxDocument(entry)
        AssetKind.ITEM, AssetKind.BLOCK -> ItemBlockDocument(entry)
        else -> TextDocument(entry)
    }
}
