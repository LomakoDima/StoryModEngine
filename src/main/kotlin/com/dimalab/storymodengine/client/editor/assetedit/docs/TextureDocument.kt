package com.dimalab.storymodengine.client.editor.assetedit.docs

import com.dimalab.storymodengine.client.editor.assetedit.AssetDocument
import com.dimalab.storymodengine.client.editor.assetedit.AssetProperty
import com.dimalab.storymodengine.client.editor.assetedit.AssetPropertyType
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.assets.AssetEntry
import com.dimalab.storymodengine.client.editor.assets.TextureInfo
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.mojang.blaze3d.platform.NativeImage
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation

class TextureFrame(var index: Int, var time: Int?)

class TextureDocument(entry: AssetEntry) : AssetDocument(entry) {

    var width = 0
        private set
    var height = 0
        private set
    var packId = ""
        private set
    private var image: NativeImage? = null

    var animated = false
        private set
    var frameTime = 1
        private set
    var interpolate = false
        private set
    var frameWidth = 0
        private set
    var frameHeight = 0
        private set
    val frames = ArrayList<TextureFrame>()
    private var extraMeta: JsonObject? = null

    override val editable: Boolean get() = error == null && width > 0
    override val saveHint: String
        get() = if (entry.packId == ProjectPack.ID) "Сохранится в «${ProjectPack.NAME}»" else "Сохранится как переопределение в «${ProjectPack.NAME}» (PNG будет скопирован)"

    private val metaId: ResourceLocation get() = ResourceLocation(entry.id.namespace, entry.id.path + ".mcmeta")

    override fun read() {
        image?.close()
        image = null
        val manager = Minecraft.getInstance().resourceManager
        val resource = manager.getResource(entry.id).orElseThrow { IllegalStateException("Файл не найден") }
        packId = resource.sourcePackId()
        val loaded = resource.open().use { NativeImage.read(it) }
        image = loaded
        width = loaded.width
        height = loaded.height
        frames.clear()
        extraMeta = null
        animated = false
        frameTime = 1
        interpolate = false
        frameWidth = 0
        frameHeight = 0
        val meta = manager.getResource(metaId).orElse(null) ?: return
        val root = meta.open().use { JsonParser.parseReader(it.reader(Charsets.UTF_8)).asJsonObject }
        val animation = root.getAsJsonObject("animation")
        root.remove("animation")
        extraMeta = root.takeIf { it.size() > 0 }
        if (animation == null) return
        animated = true
        frameTime = animation.get("frametime")?.asInt?.coerceAtLeast(1) ?: 1
        interpolate = animation.get("interpolate")?.asBoolean ?: false
        frameWidth = animation.get("width")?.asInt ?: 0
        frameHeight = animation.get("height")?.asInt ?: 0
        animation.getAsJsonArray("frames")?.forEach { element ->
            if (element.isJsonPrimitive) {
                frames += TextureFrame(element.asInt, null)
            } else {
                val frame = element.asJsonObject
                frames += TextureFrame(frame.get("index").asInt, frame.get("time")?.asInt)
            }
        }
    }

    override fun write() {
        ProjectPack.copyIfMissing(entry.id)
        val root = extraMeta?.deepCopy() ?: JsonObject()
        if (animated) {
            val animation = JsonObject()
            animation.addProperty("frametime", frameTime)
            if (interpolate) animation.addProperty("interpolate", true)
            if (frameWidth > 0) animation.addProperty("width", frameWidth)
            if (frameHeight > 0) animation.addProperty("height", frameHeight)
            if (frames.isNotEmpty()) {
                val array = JsonArray()
                for (frame in frames) {
                    val time = frame.time
                    if (time == null) {
                        array.add(frame.index)
                    } else {
                        val item = JsonObject()
                        item.addProperty("index", frame.index)
                        item.addProperty("time", time)
                        array.add(item)
                    }
                }
                animation.add("frames", array)
            }
            root.add("animation", animation)
        }
        if (root.size() == 0) {
            ProjectPack.delete(metaId)
        } else {
            ProjectPack.writeJson(metaId, root)
        }
    }

    override fun dispose() {
        image?.close()
        image = null
    }

    fun effectiveFrameWidth(): Int = when {
        !animated -> width
        frameWidth > 0 -> frameWidth
        frameHeight > 0 -> width
        else -> minOf(width, height)
    }

    fun effectiveFrameHeight(): Int = when {
        !animated -> height
        frameHeight > 0 -> frameHeight
        frameWidth > 0 -> height
        else -> minOf(width, height)
    }

    fun frameCount(): Int {
        val fw = effectiveFrameWidth().coerceAtLeast(1)
        val fh = effectiveFrameHeight().coerceAtLeast(1)
        return ((width / fw) * (height / fh)).coerceAtLeast(1)
    }

    fun sequence(): List<Pair<Int, Int>> {
        if (!animated) return listOf(0 to 1)
        val list = if (frames.isEmpty()) (0 until frameCount()).map { it to frameTime } else frames.map { it.index to (it.time ?: frameTime) }
        return list.map { (index, time) -> index.coerceIn(0, frameCount() - 1) to time.coerceAtLeast(1) }
    }

    fun previewInfo(): TextureInfo = TextureInfo(width, height, effectiveFrameWidth(), effectiveFrameHeight(), sequence(), interpolate)

    fun pixel(x: Int, y: Int): Int? {
        val source = image ?: return null
        if (x < 0 || y < 0 || x >= width || y >= height) return null
        val abgr = source.getPixelRGBA(x, y)
        val a = abgr ushr 24 and 0xFF
        val b = abgr ushr 16 and 0xFF
        val g = abgr ushr 8 and 0xFF
        val r = abgr and 0xFF
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun setAnimated(value: Boolean) {
        if (animated == value) return
        animated = value
        if (value && frameTime < 1) frameTime = 1
        com.dimalab.storymodengine.common.logging.EngineLog.channel("Editor").info(
            "Texture {} ({}x{}): animation {}, frame {}x{}, frames {}",
            entry.id, width, height, if (value) "on" else "off", effectiveFrameWidth(), effectiveFrameHeight(), frameCount(),
        )
        changed()
    }

    fun setFrameTime(value: Int) {
        frameTime = value.coerceIn(1, 10_000)
        changed()
    }

    fun setInterpolate(value: Boolean) {
        interpolate = value
        changed()
    }

    fun setFrameSize(w: Int, h: Int) {
        frameWidth = w.coerceAtLeast(0)
        frameHeight = h.coerceAtLeast(0)
        changed()
    }

    fun materializeFrames() {
        if (frames.isEmpty()) {
            for (i in 0 until frameCount()) frames += TextureFrame(i, null)
        }
    }

    fun setFrameTimeAt(position: Int, time: Int?) {
        materializeFrames()
        frames.getOrNull(position)?.time = time?.coerceIn(1, 10_000)
        changed()
    }

    fun moveFrame(from: Int, to: Int) {
        materializeFrames()
        if (from !in frames.indices || to !in frames.indices || from == to) return
        val frame = frames.removeAt(from)
        frames.add(to, frame)
        changed()
    }

    fun duplicateFrame(position: Int) {
        materializeFrames()
        val frame = frames.getOrNull(position) ?: return
        frames.add(position + 1, TextureFrame(frame.index, frame.time))
        changed()
    }

    fun removeFrame(position: Int) {
        materializeFrames()
        if (frames.size <= 1 || position !in frames.indices) return
        frames.removeAt(position)
        changed()
    }

    fun resetFrames() {
        frames.clear()
        changed()
    }

    private fun framesText(): String =
        frames.joinToString(", ") { frame -> frame.time?.let { "${frame.index}:$it" } ?: frame.index.toString() }

    private fun parseFrames(text: String) {
        val parsed = ArrayList<TextureFrame>()
        for (part in text.split(',', ' ', ';').map { it.trim() }.filter { it.isNotEmpty() }) {
            val index = part.substringBefore(':').toIntOrNull() ?: continue
            val time = part.substringAfter(':', "").toIntOrNull()
            parsed += TextureFrame(index.coerceAtLeast(0), time)
        }
        frames.clear()
        frames.addAll(parsed)
        changed()
    }

    override fun properties(): List<AssetProperty> {
        val list = ArrayList<AssetProperty>()
        list += AssetProperty("animated", "Анимация", "Анимация", AssetPropertyType.BOOL, { animated }, { setAnimated(it as Boolean) }, compact = true)
        if (animated) {
            list += AssetProperty("frametime", "Кадр, тиков", "Анимация", AssetPropertyType.INT, { frameTime }, { setFrameTime((it as Number).toInt()) }, min = 1.0, max = 10_000.0, compact = true)
            list += AssetProperty("interpolate", "Интерполяция", "Анимация", AssetPropertyType.BOOL, { interpolate }, { setInterpolate(it as Boolean) }, compact = true)
            list += AssetProperty("frameWidth", "Ширина кадра", "Анимация", AssetPropertyType.INT, { frameWidth }, { setFrameSize((it as Number).toInt(), frameHeight) }, min = 0.0, max = 8192.0, hint = "0 — авто")
            list += AssetProperty("frameHeight", "Высота кадра", "Анимация", AssetPropertyType.INT, { frameHeight }, { setFrameSize(frameWidth, (it as Number).toInt()) }, min = 0.0, max = 8192.0, hint = "0 — авто")
            list += AssetProperty("frames", "Порядок", "Анимация", AssetPropertyType.STRING, { framesText() }, { parseFrames(it as String) }, hint = "индекс или индекс:тики через запятую; пусто — все кадры по порядку")
        }
        return list
    }

    override fun info(): List<Pair<String, String>> {
        val lines = ArrayList<Pair<String, String>>()
        lines += "Размер" to "${width}×$height"
        if (animated) {
            val sequence = sequence()
            lines += "Кадр" to "${effectiveFrameWidth()}×${effectiveFrameHeight()}"
            lines += "Кадров" to "${frameCount()} (в цикле ${sequence.size})"
            lines += "Длина" to String.format(java.util.Locale.ROOT, "%.2f с", sequence.sumOf { it.second } / 20f)
        }
        lines += "Пак" to packId
        return lines
    }
}
