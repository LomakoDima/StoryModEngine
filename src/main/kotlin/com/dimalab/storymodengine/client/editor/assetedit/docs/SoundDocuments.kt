package com.dimalab.storymodengine.client.editor.assetedit.docs

import com.dimalab.storymodengine.client.editor.assetedit.AssetDocument
import com.dimalab.storymodengine.client.editor.assetedit.AssetProperty
import com.dimalab.storymodengine.client.editor.assetedit.AssetPropertyType
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.assetedit.audio.OggWaveform
import com.dimalab.storymodengine.client.editor.assetedit.audio.WaveformData
import com.dimalab.storymodengine.client.editor.assets.AssetEntry
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import java.util.Locale

class SoundVariant(
    var name: String,
    var volume: Float = 1f,
    var pitch: Float = 1f,
    var weight: Int = 1,
    var stream: Boolean = false,
    var attenuation: Int = 16,
    var event: Boolean = false,
    var preload: Boolean = false,
) {
    fun copy() = SoundVariant(name, volume, pitch, weight, stream, attenuation, event, preload)

    fun fileId(namespace: String): ResourceLocation? {
        if (event) return null
        val location = ResourceLocation.tryParse(if (name.contains(':')) name else "$namespace:$name") ?: return null
        return ResourceLocation(location.namespace, "sounds/${location.path}.ogg")
    }

    fun toJson(): JsonElement {
        val defaults = volume == 1f && pitch == 1f && weight == 1 && !stream && attenuation == 16 && !event && !preload
        if (defaults) return com.google.gson.JsonPrimitive(name)
        val json = JsonObject()
        json.addProperty("name", name)
        if (volume != 1f) json.addProperty("volume", volume)
        if (pitch != 1f) json.addProperty("pitch", pitch)
        if (weight != 1) json.addProperty("weight", weight)
        if (stream) json.addProperty("stream", true)
        if (attenuation != 16) json.addProperty("attenuation_distance", attenuation)
        if (event) json.addProperty("type", "event")
        if (preload) json.addProperty("preload", true)
        return json
    }

    companion object {
        fun parse(element: JsonElement): SoundVariant? {
            if (element.isJsonPrimitive) return SoundVariant(element.asString)
            val json = element.asJsonObject
            val name = json.get("name")?.asString ?: return null
            return SoundVariant(
                name,
                json.get("volume")?.asFloat ?: 1f,
                json.get("pitch")?.asFloat ?: 1f,
                json.get("weight")?.asInt ?: 1,
                json.get("stream")?.asBoolean ?: false,
                json.get("attenuation_distance")?.asInt ?: 16,
                json.get("type")?.asString == "event",
                json.get("preload")?.asBoolean ?: false,
            )
        }
    }
}

class SoundEventDocument(entry: AssetEntry) : AssetDocument(entry) {

    val variants = ArrayList<SoundVariant>()
    var subtitle = ""
        private set
    var replace = false
        private set
    var sources = ""
        private set
    var selected = 0
        private set

    private val soundsId: ResourceLocation get() = ResourceLocation(entry.id.namespace, "sounds.json")

    override val editable: Boolean get() = error == null
    override val saveHint: String get() = "Событие будет записано в sounds.json пакета «${ProjectPack.NAME}» с replace: true"

    override fun read() {
        variants.clear()
        subtitle = ""
        replace = false
        val packs = ArrayList<String>()
        val stack = Minecraft.getInstance().resourceManager.getResourceStack(soundsId)
        for (resource in stack) {
            val root = try {
                resource.open().use { JsonParser.parseReader(it.reader(Charsets.UTF_8)).asJsonObject }
            } catch (e: Exception) {
                continue
            }
            val event = root.getAsJsonObject(entry.id.path) ?: continue
            packs += resource.sourcePackId()
            val replaces = event.get("replace")?.asBoolean ?: false
            if (replaces) variants.clear()
            replace = replaces
            event.get("subtitle")?.asString?.let { subtitle = it }
            event.getAsJsonArray("sounds")?.forEach { element -> SoundVariant.parse(element)?.let { variants += it } }
        }
        sources = packs.joinToString(", ")
        selected = selected.coerceIn(0, (variants.size - 1).coerceAtLeast(0))
    }

    override fun write() {
        val root = ProjectPack.readJson(soundsId) ?: JsonObject()
        val event = JsonObject()
        event.addProperty("replace", true)
        if (subtitle.isNotBlank()) event.addProperty("subtitle", subtitle)
        val sounds = JsonArray()
        variants.forEach { sounds.add(it.toJson()) }
        event.add("sounds", sounds)
        root.add(entry.id.path, event)
        ProjectPack.writeJson(soundsId, root)
    }

    fun select(index: Int) {
        selected = index.coerceIn(0, (variants.size - 1).coerceAtLeast(0))
        touch()
    }

    fun selectedVariant(): SoundVariant? = variants.getOrNull(selected)

    fun edit(index: Int, block: SoundVariant.() -> Unit) {
        variants.getOrNull(index)?.block() ?: return
        changed()
    }

    fun addVariant(name: String) {
        variants += SoundVariant(name)
        selected = variants.lastIndex
        changed()
    }

    fun removeVariant(index: Int) {
        if (index !in variants.indices) return
        variants.removeAt(index)
        selected = selected.coerceIn(0, (variants.size - 1).coerceAtLeast(0))
        changed()
    }

    fun setSubtitle(value: String) {
        subtitle = value
        changed()
    }

    fun waveform(): WaveformData? {
        val file = selectedVariant()?.fileId(entry.id.namespace) ?: return null
        return OggWaveform.get(file)
    }

    override fun properties(): List<AssetProperty> {
        val list = ArrayList<AssetProperty>()
        list += AssetProperty("subtitle", "Субтитр", "Событие", AssetPropertyType.STRING, { subtitle }, { setSubtitle(it as String) }, compact = true, hint = "ключ перевода, например subtitles.block.bell.use")
        variants.forEachIndexed { index, variant ->
            val group = "Вариант ${index + 1}"
            val compact = index == selected
            list += AssetProperty("v$index.name", "Файл", group, AssetPropertyType.STRING, { variant.name }, { value -> edit(index) { name = value as String } })
            list += AssetProperty("v$index.volume", "Громкость", group, AssetPropertyType.FLOAT, { variant.volume }, { value -> edit(index) { volume = (value as Number).toFloat() } }, min = 0.0, max = 10.0, compact = compact)
            list += AssetProperty("v$index.pitch", "Тон", group, AssetPropertyType.FLOAT, { variant.pitch }, { value -> edit(index) { pitch = (value as Number).toFloat() } }, min = 0.01, max = 10.0, compact = compact)
            list += AssetProperty("v$index.weight", "Вес", group, AssetPropertyType.INT, { variant.weight }, { value -> edit(index) { weight = (value as Number).toInt() } }, min = 1.0, max = 1000.0)
            list += AssetProperty("v$index.stream", "Потоковый", group, AssetPropertyType.BOOL, { variant.stream }, { value -> edit(index) { stream = value as Boolean } })
            list += AssetProperty("v$index.attenuation", "Дальность", group, AssetPropertyType.INT, { variant.attenuation }, { value -> edit(index) { attenuation = (value as Number).toInt() } }, min = 1.0, max = 256.0)
            list += AssetProperty("v$index.type", "Тип", group, AssetPropertyType.CHOICE, { if (variant.event) "event" else "file" }, { value -> edit(index) { event = value == "event" } }, choices = listOf("file", "event"), choiceLabel = { if (it == "event") "Событие" else "Файл" })
        }
        return list
    }

    override fun info(): List<Pair<String, String>> {
        val lines = ArrayList<Pair<String, String>>()
        lines += "Вариантов" to variants.size.toString()
        lines += "Вес" to variants.sumOf { it.weight }.toString()
        if (sources.isNotEmpty()) lines += "Источники" to sources
        waveform()?.let { lines += "Длина" to String.format(Locale.ROOT, "%.2f с", it.duration) }
        return lines
    }
}

class SoundFileDocument(entry: AssetEntry) : AssetDocument(entry) {

    var packId = ""
        private set

    override fun read() {
        packId = Minecraft.getInstance().resourceManager.getResource(entry.id).map { it.sourcePackId() }.orElse("?")
    }

    fun waveform(): WaveformData? = OggWaveform.get(entry.id)

    fun soundName(): String = "${entry.id.namespace}:${entry.id.path.removePrefix("sounds/").removeSuffix(".ogg")}"

    override fun properties(): List<AssetProperty> = emptyList()

    override fun info(): List<Pair<String, String>> {
        val lines = ArrayList<Pair<String, String>>()
        lines += "Имя в sounds.json" to soundName()
        val wave = waveform()
        if (wave != null) {
            lines += "Каналы" to if (wave.channels == 1) "моно" else "стерео (${wave.channels})"
            lines += "Частота" to "${wave.sampleRate} Гц"
            lines += "Длина" to String.format(Locale.ROOT, "%.2f с", wave.duration)
            if (wave.channels > 1) lines += "Внимание" to "стерео не затухает с расстоянием"
        } else {
            lines += "Длина" to "анализ…"
        }
        lines += "Пак" to packId
        return lines
    }
}
