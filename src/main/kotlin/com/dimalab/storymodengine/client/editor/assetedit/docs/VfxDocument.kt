package com.dimalab.storymodengine.client.editor.assetedit.docs

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.AssetDocument
import com.dimalab.storymodengine.client.editor.assetedit.AssetProperty
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxTree
import com.dimalab.storymodengine.client.editor.assets.AssetEntry
import com.dimalab.storymodengine.client.editor.assets.AssetIndex
import com.dimalab.storymodengine.client.vfx.compile.EffectCompiler
import com.dimalab.storymodengine.client.vfx.compile.VfxRegistry
import com.dimalab.storymodengine.client.vfx.definition.VfxJson
import com.dimalab.storymodengine.client.vfx.ir.CompiledEffect
import com.dimalab.storymodengine.client.vfx.format.SmeVfx
import com.dimalab.storymodengine.client.vfx.format.VfxEmbeddedTextures
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation

class VfxDocument(entry: AssetEntry) : AssetDocument(entry), com.dimalab.storymodengine.common.runtime.SmeLiveOwner {

    var root: JsonObject = JsonObject()
        private set
    var packId = ""
        private set
    var compileError by mutableStateOf<String?>(null)
        private set
    var compiled by mutableStateOf<CompiledEffect?>(null)
        private set
    var compileRevision by mutableStateOf(0)
        private set

    val effectId: ResourceLocation = AssetIndex.vfxEffectId(entry) ?: ResourceLocation(entry.id.namespace, entry.id.path)

    val history = com.dimalab.storymodengine.client.editor.assetedit.DocumentHistory()
    private var snapshot: JsonObject = JsonObject()
    var historyRevision by mutableStateOf(0)
        private set

    val mutedEmitters = HashSet<String>()
    val mutedModules = HashSet<String>()
    var solo: String? = null

    override val editable: Boolean get() = error == null
    override val reloadOnSave: Boolean get() = false
    private val container: Boolean = entry.id.path.endsWith(".${SmeVfx.EXTENSION}")

    override val saveHint: String
        get() = "Эффект запишется в sme_vfx/${effectId.path}.${if (container) SmeVfx.EXTENSION else "json"} пакета «${ProjectPack.NAME}»"

    override fun properties(): List<AssetProperty> = emptyList()

    override fun info(): List<Pair<String, String>> = listOf(
        "ID" to effectId.toString(),
        "Пак" to packId,
        "Эмиттеров" to VfxTree.emitterList(root).size.toString(),
        "Параметров" to VfxTree.parameters(root).entrySet().size.toString(),
    )

    var migrated = false
        private set

    override fun read() {
        val manager = Minecraft.getInstance().resourceManager
        val resource = manager.getResource(entry.id).orElseThrow { IllegalStateException("Файл ${entry.id} не найден") }
        packId = resource.sourcePackId()
        root = resource.open().use { stream ->
            val bytes = stream.readBytes()
            if (SmeVfx.isContainer(bytes)) {
                val file = SmeVfx.decode(bytes)
                VfxEmbeddedTextures.put(file.textures)
                file.root
            } else {
                JsonParser.parseString(String(bytes, Charsets.UTF_8)).asJsonObject
            }
        }
        migrated = com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxSubEmitters.migrate(root)
        mutedEmitters.clear()
        mutedModules.clear()
        solo = null
        snapshot = root.deepCopy()
        history.reset()
        historyRevision++
        recompile()
    }

    override fun write() {
        if (container) ProjectPack.write(entry.id, SmeVfx.encode(root)) else ProjectPack.writeJson(entry.id, root)
        val definition = VfxJson.parse(effectId, root.deepCopy())
        VfxRegistry.remember(definition)
        com.dimalab.storymodengine.common.runtime.SmeLiveSession.release(entry.id)
    }

        override val liveTitle: String get() = title

    override fun pullFromDisk() {
        load()
    }

override fun restoreFromDisk() {
        val onDisk = try {
            val manager = Minecraft.getInstance().resourceManager
            val resource = manager.getResource(entry.id).orElse(null)
            resource?.open()?.use { stream ->
                val bytes = stream.readBytes()
                if (SmeVfx.isContainer(bytes)) SmeVfx.decode(bytes).root else JsonParser.parseString(String(bytes, Charsets.UTF_8)).asJsonObject
            }
        } catch (e: Exception) {
            null
        }
        if (onDisk == null) {
            VfxRegistry.restore(effectId)
            return
        }
        VfxRegistry.register(VfxJson.parse(effectId, onDisk))
    }

    fun edited(merge: String? = null) {
        if (snapshot != root) {
            history.record(snapshot, merge)
            snapshot = root.deepCopy()
            historyRevision++
        }
        changed()
        recompile()
    }

    fun undo() {
        val previous = history.undo(root) ?: return
        root = previous
        snapshot = root.deepCopy()
        historyRevision++
        changed()
        recompile()
    }

    fun redo() {
        val next = history.redo(root) ?: return
        root = next
        snapshot = root.deepCopy()
        historyRevision++
        changed()
        recompile()
    }

    fun editedLive() {
        changed()
    }

    fun recompile() {
        val source = VfxTree.previewCopy(root, mutedEmitters, solo, mutedModules)
        try {
            val definition = VfxJson.parse(effectId, source)
            val next = EffectCompiler.compile(definition)
            compiled = next
            VfxRegistry.ensureTextures(next)
            VfxRegistry.publishLive(effectId, next)
            com.dimalab.storymodengine.common.runtime.SmeLiveSession.claim(entry.id, this)
            compileError = null
        } catch (e: Exception) {
            compileError = e.message ?: e.toString()
        }
        compileRevision++
    }

    fun replaceRoot(next: JsonObject) {
        root = next
        edited()
    }

    fun muteEmitter(name: String, value: Boolean) {
        if (value) mutedEmitters += name else mutedEmitters -= name
        recompile()
    }

    fun toggleSolo(name: String) {
        solo = if (solo == name) null else name
        recompile()
    }

    fun muteModule(emitter: String, index: Int, value: Boolean) {
        val key = VfxTree.moduleKey(emitter, index)
        if (value) mutedModules += key else mutedModules -= key
        recompile()
    }

    fun moduleMuted(emitter: String, index: Int): Boolean = mutedModules.contains(VfxTree.moduleKey(emitter, index))
}
