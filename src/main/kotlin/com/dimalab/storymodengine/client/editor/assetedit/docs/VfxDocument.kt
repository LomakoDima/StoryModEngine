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
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation

class VfxDocument(entry: AssetEntry) : AssetDocument(entry) {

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

    val mutedEmitters = HashSet<String>()
    val mutedModules = HashSet<String>()
    var solo: String? = null

    override val editable: Boolean get() = error == null
    override val reloadOnSave: Boolean get() = false
    override val saveHint: String get() = "Эффект запишется в sme_vfx/${effectId.path}.json пакета «${ProjectPack.NAME}»"

    override fun properties(): List<AssetProperty> = emptyList()

    override fun info(): List<Pair<String, String>> = listOf(
        "ID" to effectId.toString(),
        "Пак" to packId,
        "Эмиттеров" to VfxTree.emitterList(root).size.toString(),
        "Параметров" to VfxTree.parameters(root).entrySet().size.toString(),
    )

    override fun read() {
        val manager = Minecraft.getInstance().resourceManager
        val resource = manager.getResource(entry.id).orElseThrow { IllegalStateException("Файл ${entry.id} не найден") }
        packId = resource.sourcePackId()
        root = resource.open().use { JsonParser.parseReader(it.reader(Charsets.UTF_8)).asJsonObject }
        mutedEmitters.clear()
        mutedModules.clear()
        solo = null
        recompile()
    }

    override fun write() {
        ProjectPack.writeJson(entry.id, root)
        val definition = VfxJson.parse(effectId, root.deepCopy())
        VfxRegistry.register(definition)
    }

    fun edited() {
        changed()
        recompile()
    }

    fun recompile() {
        val source = VfxTree.previewCopy(root, mutedEmitters, solo, mutedModules)
        try {
            val definition = VfxJson.parse(effectId, source)
            compiled = EffectCompiler.compile(definition)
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
