package com.dimalab.storymodengine.client.ui.text.font

import com.dimalab.storymodengine.client.ui.render.UiTexturedBatch
import com.dimalab.storymodengine.common.logging.EngineLog
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import java.nio.file.Path

object UiFonts {

    const val VANILLA_ID = "minecraft:default"
    private const val DEFAULT_ID = VANILLA_ID
    const val ENGINE_FONT = "storymodengine:noto_sans"

    @JvmStatic
    var defaultFamily: String = ENGINE_FONT
    private const val DEFAULT_CHARSET = "latin+cyrillic+punctuation"
    private const val UPLOADS_PER_FRAME = 64

    private val vanilla = Array(4) { index -> VanillaFontFace(bold = index and 1 != 0, italic = index and 2 != 0) }

    private class Family(val files: Map<Style, Pair<StbFontFile, UiGlyphAtlas>>) {
        val faces = HashMap<Int, UiFontFace>()
    }

    private enum class Style(val key: String) { REGULAR("regular"), BOLD("bold"), ITALIC("italic"), BOLD_ITALIC("bold_italic") }

    private val families = HashMap<String, Family?>()

    @JvmStatic
    fun face(family: String?, bold: Boolean, italic: Boolean): UiFontFace {
        val index = (if (bold) 1 else 0) or (if (italic) 2 else 0)
        val resolved = family ?: defaultFamily
        if (resolved == DEFAULT_ID || !UiTexturedBatch.isAvailable()) {
            return vanilla[index]
        }
        val loaded = families.getOrPut(resolved) { load(resolved) } ?: return vanilla[index]
        return loaded.faces.getOrPut(index) { faceOf(loaded, bold, italic) }
    }

    private fun faceOf(family: Family, bold: Boolean, italic: Boolean): UiFontFace {
        val wanted = when {
            bold && italic -> Style.BOLD_ITALIC
            bold -> Style.BOLD
            italic -> Style.ITALIC
            else -> Style.REGULAR
        }
        val fallbacks = when (wanted) {
            Style.BOLD_ITALIC -> listOf(Style.BOLD_ITALIC, Style.BOLD, Style.ITALIC, Style.REGULAR)
            Style.BOLD -> listOf(Style.BOLD, Style.REGULAR)
            Style.ITALIC -> listOf(Style.ITALIC, Style.REGULAR)
            Style.REGULAR -> listOf(Style.REGULAR)
        }
        val chosen = fallbacks.first { family.files.containsKey(it) }
        val (file, atlas) = family.files.getValue(chosen)
        val fileBold = chosen == Style.BOLD || chosen == Style.BOLD_ITALIC
        val fileItalic = chosen == Style.ITALIC || chosen == Style.BOLD_ITALIC
        return MsdfFontFace(
            file, atlas, syntheticBold = bold && !fileBold, syntheticItalic = italic && !fileItalic,
            fallback = vanilla[(if (bold) 1 else 0) or (if (italic) 2 else 0)],
        )
    }

    private fun load(family: String): Family? {
        val id = ResourceLocation.tryParse(family)
        if (id == null) {
            EngineLog.channel("Ui").warn("Font '{}' is not a valid resource location; using the vanilla font", family)
            return null
        }
        val resources = Minecraft.getInstance().resourceManager
        val definitionId = ResourceLocation(id.namespace, "sme_fonts/${id.path}.json")
        val definition: JsonObject? = resources.getResource(definitionId).orElse(null)?.let { resource ->
            try {
                resource.openAsReader().use { JsonParser.parseReader(it).asJsonObject }
            } catch (e: Exception) {
                EngineLog.channel("Ui").warn("Font definition {} is not valid JSON: {}", definitionId, e.toString())
                null
            }
        }

        val sources = LinkedHashMap<Style, ResourceLocation>()
        if (definition != null) {
            for (style in Style.values()) {
                val value = definition.get(style.key)?.takeIf { it.isJsonPrimitive }?.asString ?: continue
                ResourceLocation.tryParse(value)?.let { sources[style] = it }
            }
        } else {
            val ttf = ResourceLocation(id.namespace, "fonts/${id.path}.ttf")
            val otf = ResourceLocation(id.namespace, "fonts/${id.path}.otf")
            sources[Style.REGULAR] = if (resources.getResource(ttf).isPresent) ttf else otf
        }
        if (Style.REGULAR !in sources) {
            EngineLog.channel("Ui").warn("Font '{}' has no regular style; using the vanilla font", family)
            return null
        }
        val charset = parseCharset(definition?.get("charset")?.takeIf { it.isJsonPrimitive }?.asString ?: DEFAULT_CHARSET)

        val files = LinkedHashMap<Style, Pair<StbFontFile, UiGlyphAtlas>>()
        for ((style, location) in sources) {
            val bytes = resources.getResource(location).orElse(null)?.open()?.use { it.readAllBytes() }
            if (bytes == null) {
                EngineLog.channel("Ui").warn("Font '{}': {} not found", family, location)
                continue
            }
            val file = StbFontFile.open(bytes)
            if (file == null) {
                EngineLog.channel("Ui").warn("Font '{}': {} is not a TrueType/OpenType font stb can read", family, location)
                continue
            }
            val atlas = UiGlyphAtlas("$family/${style.key}", file)
            atlas.prebake(charset)
            files[style] = file to atlas
        }
        if (Style.REGULAR !in files) {
            files.values.forEach { (file, atlas) -> atlas.close(); file.close() }
            return null
        }
        EngineLog.channel("Ui").info("Loaded font '{}' ({})", family, files.keys.joinToString { it.key })
        return Family(files)
    }

    @JvmStatic
    fun pump() {
        var budget = UPLOADS_PER_FRAME
        for (family in families.values) {
            if (family == null) continue
            for ((_, atlas) in family.files.values) {
                budget -= atlas.pump(budget)
                if (budget <= 0) return
            }
        }
    }

    @JvmStatic
    fun reload() {
        for (family in families.values) {
            family?.files?.values?.forEach { (file, atlas) ->
                atlas.close()
                file.close()
            }
        }
        families.clear()
    }

    @JvmStatic
    fun dump(family: String, directory: Path): List<Path> {
        face(family, bold = false, italic = false)
        val loaded = families[family] ?: return emptyList()
        return loaded.files.values.flatMap { (_, atlas) -> atlas.dump(directory) }
    }

    private fun parseCharset(specification: String): IntArray {
        val codePoints = LinkedHashSet<Int>()
        fun range(from: Int, to: Int) {
            for (codePoint in from..to) codePoints += codePoint
        }
        for (part in specification.split('+').map { it.trim().lowercase() }) {
            when {
                part == "latin" -> range(0x20, 0x7E)
                part == "latin-ext" -> range(0xA0, 0x24F)
                part == "cyrillic" -> { range(0x400, 0x45F); range(0x490, 0x491) }
                part == "greek" -> range(0x370, 0x3FF)
                part == "punctuation" -> { range(0x2010, 0x2027); range(0x2030, 0x203A); range(0xAB, 0xAB); range(0xBB, 0xBB); range(0x2116, 0x2116) }
                part.startsWith("u+") -> {
                    val bounds = part.split('-').map { it.removePrefix("u+").toIntOrNull(16) }
                    val from = bounds.getOrNull(0)
                    val to = bounds.getOrNull(1) ?: from
                    if (from != null && to != null && to >= from && to - from < 0x10000) range(from, to)
                }
            }
        }
        return codePoints.toIntArray()
    }
}
