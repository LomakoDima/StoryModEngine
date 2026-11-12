package com.dimalab.storymodengine.client.editor.assetedit.docs

import com.dimalab.storymodengine.client.editor.assetedit.AssetDocument
import com.dimalab.storymodengine.client.editor.assetedit.AssetProperty
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.assets.AssetEntry
import com.dimalab.storymodengine.client.ui.code.CodeBuffer
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.PackType

class ScriptDocument(entry: AssetEntry) : AssetDocument(entry) {

    val buffer = CodeBuffer()
    var packId = ""
        private set
    var savedText = ""
        private set
    var errorCount = 0

    private var draft: String? = null
    private var seeded = false

    override val editable: Boolean get() = true
    override val packType: PackType get() = PackType.SERVER_DATA
    override val saveHint: String get() = "Сохранить и применить сценарий (Ctrl+S)"
    override val startsDirty: Boolean get() = seeded

    var onEdited: (() -> Unit)? = null

    init {
        buffer.onChange = {
            if (!dirty) changed()
            onEdited?.invoke()
        }
    }

    override fun read() {
        draft = drafts.remove(entry.id)
        seeded = draft != null
        val text = draft ?: readSource(entry.id)
        if (seeded || ProjectPack.containsData(entry.id)) packId = ProjectPack.ID
        savedText = if (seeded) "" else text
        buffer.reset(text)
        draft = null
    }

    private fun readSource(id: ResourceLocation): String {
        ProjectPack.readDataBytes(id)?.let { return normalize(String(it, Charsets.UTF_8)) }
        val server = Minecraft.getInstance().singleplayerServer ?: throw IllegalStateException("Сценарий доступен только в одиночной игре")
        val resource = server.resourceManager.getResource(id).orElseThrow { IllegalStateException("Файл не найден") }
        packId = resource.sourcePackId()
        return normalize(resource.open().use { String(it.readAllBytes(), Charsets.UTF_8) })
    }

    private fun normalize(text: String): String = text.replace("\r\n", "\n").replace('\r', '\n').replace("\t", "    ")

    override fun write() {
        val text = buffer.text()
        val existed = ProjectPack.containsData(entry.id)
        ProjectPack.writeDataBytes(entry.id, text.toByteArray(Charsets.UTF_8))
        savedText = text
        seeded = false
        packId = ProjectPack.ID
        if (!existed) com.dimalab.storymodengine.client.editor.assets.AssetIndex.invalidate()
        if (errorCount > 0) {
            com.dimalab.storymodengine.client.editor.ui.EditorNotifications.warning(
                "В сценарии есть ошибки",
                "Ошибок: $errorCount — истории с ошибками не применятся, пока их не исправить",
            )
        }
    }

    override fun properties(): List<AssetProperty> = emptyList()

    override fun info(): List<Pair<String, String>> = listOf(
        "Строк" to buffer.lineCount.toString(),
        "Символов" to buffer.length.toString(),
        "Пак" to packId,
        "Файл" to "data/${entry.id.namespace}/${entry.id.path}",
    )

    companion object {
        private val drafts = HashMap<ResourceLocation, String>()

        fun putDraft(id: ResourceLocation, text: String) {
            drafts[id] = text
        }

        fun hasDraft(id: ResourceLocation): Boolean = drafts.containsKey(id)

        fun draftText(id: ResourceLocation): String? = drafts[id]
    }
}
