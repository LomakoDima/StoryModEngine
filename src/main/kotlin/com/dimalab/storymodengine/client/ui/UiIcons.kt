package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import com.dimalab.storymodengine.common.logging.EngineLog
import com.google.gson.JsonParser
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation

class UiIconRegion(val atlas: String, val u0: Float, val v0: Float, val u1: Float, val v1: Float)

object UiIcons {

    private class Atlas(val texture: String, val regions: Map<String, UiIconRegion>)

    private val sources = linkedMapOf("storymodengine:textures/gui/editor_icons" to "storymodengine")
    private var atlases: List<Atlas>? = null
    private val filtered = HashSet<String>()

    fun registerAtlas(basePath: String, prefix: String = "") {
        sources[basePath] = prefix
        invalidate()
    }

    @JvmStatic
    fun invalidate() {
        atlases = null
        filtered.clear()
    }

    private fun load(): List<Atlas> {
        atlases?.let { return it }
        val manager = Minecraft.getInstance().resourceManager
        val loaded = ArrayList<Atlas>()
        for ((base, prefix) in sources) {
            val location = ResourceLocation.tryParse(base) ?: continue
            try {
                val resource = manager.getResource(ResourceLocation(location.namespace, location.path + ".json")).orElse(null) ?: continue
                val json = resource.openAsReader().use { JsonParser.parseReader(it).asJsonObject }
                val cell = json.get("cell").asFloat
                val columns = json.get("columns").asInt
                val width = json.get("width").asFloat
                val height = json.get("height").asFloat
                val texture = "${location.namespace}:${location.path}.png"
                val regions = HashMap<String, UiIconRegion>()
                for ((name, element) in json.getAsJsonObject("icons").entrySet()) {
                    val index = element.asInt
                    val x = (index % columns) * cell
                    val y = (index / columns) * cell
                    val key = if (prefix.isEmpty() || prefix == "storymodengine") name else "$prefix:$name"
                    regions[key] = UiIconRegion(texture, x / width, y / height, (x + cell) / width, (y + cell) / height)
                }
                loaded += Atlas(texture, regions)
            } catch (e: Exception) {
                EngineLog.channel("Ui").warn("Icon atlas '{}' could not be read: {}", base, e.toString())
            }
        }
        atlases = loaded
        return loaded
    }

    fun region(name: String): UiIconRegion? {
        for (atlas in load()) {
            atlas.regions[name]?.let { return it }
        }
        return null
    }

    fun has(name: String): Boolean = region(name) != null

    fun names(): List<String> = load().flatMap { it.regions.keys }.sorted()

    internal fun ensureLinear(texture: String) {
        if (!filtered.add(texture)) return
        val location = ResourceLocation.tryParse(texture) ?: return
        Minecraft.getInstance().textureManager.getTexture(location).setFilter(true, false)
    }
}

fun UiCanvas.icon(name: String, x: Float, y: Float, size: Float, color: Int = 0xFFFFFFFF.toInt()): Boolean {
    val region = UiIcons.region(name) ?: return false
    UiIcons.ensureLinear(region.atlas)
    imageRegion(region.atlas, x, y, size, size, region.u0, region.v0, region.u1, region.v1, color)
    return true
}

@Composable
fun Icon(name: String, size: Float = 10f, color: Int? = null, id: String? = null, modifier: Modifier = Modifier) {
    val tint = color ?: LocalUiTheme.current.colors.text
    Canvas(id = id, modifier = Modifier.size(UiLength.Px(size), UiLength.Px(size)).inputTransparent().then(modifier)) {
        if (!icon(name, 0f, 0f, minOf(width, height), tint)) {
            text("?", 0f, 0f, tint, height)
        }
    }
}

@Composable
fun IconOrText(value: String, size: Float = 10f, color: Int? = null, modifier: Modifier = Modifier) {
    if (UiIcons.has(value)) {
        Icon(value, size, color, modifier = modifier)
    } else {
        Text(value, modifier = Modifier.textWrap(false).then(if (color != null) Modifier.foreground(color) else Modifier).then(modifier))
    }
}
