package com.dimalab.storymodengine.client.editor.assetedit.docs

import com.dimalab.storymodengine.client.editor.assetedit.AssetDocument
import com.dimalab.storymodengine.client.editor.assetedit.AssetProperty
import com.dimalab.storymodengine.client.editor.assets.AssetEntry
import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import net.minecraft.client.Minecraft
import java.util.Locale

class TextDocument(entry: AssetEntry) : AssetDocument(entry) {

    var lines: List<String> = emptyList()
        private set
    var binary = false
        private set
    var size = 0
        private set
    var packId = ""
        private set
    var prettyLines: List<String>? = null
        private set
    var langEntries: List<Pair<String, String>> = emptyList()
        private set

    val extension: String get() = entry.id.path.substringAfterLast('.', "").lowercase(Locale.ROOT)
    val isJson: Boolean get() = extension == "json" || extension == "mcmeta"

    override fun read() {
        val resource = Minecraft.getInstance().resourceManager.getResource(entry.id).orElseThrow { IllegalStateException("Файл не найден") }
        packId = resource.sourcePackId()
        val bytes = resource.open().use { it.readAllBytes() }
        size = bytes.size
        binary = extension !in EXTENSIONS || bytes.take(4096).any { it == 0.toByte() }
        prettyLines = null
        langEntries = emptyList()
        if (binary) {
            lines = emptyList()
            return
        }
        val text = String(bytes, Charsets.UTF_8).replace("\r\n", "\n").replace('\t', ' ').let { if (it.length > MAX_CHARS) it.substring(0, MAX_CHARS) else it }
        lines = text.split('\n')
        if (isJson) {
            try {
                val element = JsonParser.parseString(text)
                prettyLines = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(element).split('\n')
                if (entry.id.path.startsWith("lang/") && element.isJsonObject) {
                    langEntries = element.asJsonObject.entrySet().map { it.key to (if (it.value.isJsonPrimitive) it.value.asString else it.value.toString()) }
                }
            } catch (e: Exception) {
                prettyLines = null
            }
        }
    }

    override fun properties(): List<AssetProperty> = emptyList()

    override fun info(): List<Pair<String, String>> {
        val lines = ArrayList<Pair<String, String>>()
        lines += "Размер" to formatSize(size)
        if (!binary) lines += "Строк" to this.lines.size.toString()
        if (langEntries.isNotEmpty()) lines += "Ключей" to langEntries.size.toString()
        lines += "Формат" to if (binary) "двоичный (.$extension)" else ".$extension"
        lines += "Пак" to packId
        return lines
    }

    private fun formatSize(bytes: Int): String = when {
        bytes >= 1 shl 20 -> String.format(Locale.ROOT, "%.1f МБ", bytes / 1048576f)
        bytes >= 1 shl 10 -> String.format(Locale.ROOT, "%.1f КБ", bytes / 1024f)
        else -> "$bytes Б"
    }

    companion object {
        val EXTENSIONS = setOf("json", "mcmeta", "txt", "fsh", "vsh", "glsl", "properties", "sme", "lang", "md", "csv", "smemeta", "gltf")
        private const val MAX_CHARS = 2_000_000
    }
}
