package com.dimalab.storymodengine.client.postfx

import com.dimalab.storymodengine.common.logging.EngineLog
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation

enum class PostFxCurve {
    HOLD, FADE_IN, FADE_OUT, IN_OUT, PULSE;

    fun at(progress: Float): Float {
        val t = progress.coerceIn(0f, 1f)
        return when (this) {
            HOLD -> 1f
            FADE_IN -> t
            FADE_OUT -> 1f - t
            IN_OUT -> {
                val edge = 0.25f
                when {
                    t < edge -> t / edge
                    t > 1f - edge -> (1f - t) / edge
                    else -> 1f
                }
            }
            PULSE -> {
                val wave = kotlin.math.sin(t * Math.PI.toFloat() * 8f)
                (0.45f + 0.55f * wave).coerceIn(0f, 1f) * (1f - t * 0.35f)
            }
        }
    }
}

class PostFxLayer(
    val effect: String,
    val strength: Float,
    val curve: PostFxCurve,
    val params: Map<String, FloatArray>,
    val priority: Int,
)

class PostFxPreset(
    val id: ResourceLocation,
    val title: String,
    val duration: Float,
    val loop: Boolean,
    val layers: List<PostFxLayer>,
    val hideHud: Boolean? = null,
) {
    val endless: Boolean get() = duration <= 0f
}

object PostFxPresets {

    private val presets = LinkedHashMap<String, PostFxPreset>()

    fun all(): List<PostFxPreset> = presets.values.toList()

    fun of(id: String): PostFxPreset? {
        presets[id]?.let { return it }
        if (!id.contains(':')) return presets["storymodengine:$id"]
        return null
    }

    fun rescan() {
        val manager = Minecraft.getInstance().resourceManager ?: return
        presets.clear()
        val files = try {
            manager.listResources("sme_postfx") { it.path.endsWith(".json") }
        } catch (e: Exception) {
            EngineLog.channel("PostFx").warn("Не удалось перебрать пресеты: {}", e.toString())
            return
        }
        for (file in files.keys.sortedBy { it.toString() }) {
            val name = file.path.removePrefix("sme_postfx/").removeSuffix(".json")
            val id = ResourceLocation(file.namespace, name)
            val parsed = read(manager, file, id) ?: continue
            presets[id.toString()] = parsed
        }
        EngineLog.channel("PostFx").info("Пресетов постобработки загружено: {}", presets.size)
    }

    private fun read(
        manager: net.minecraft.server.packs.resources.ResourceManager,
        file: ResourceLocation,
        id: ResourceLocation,
    ): PostFxPreset? {
        val resource = manager.getResource(file).orElse(null) ?: return null
        val json = try {
            resource.open().use { JsonParser.parseString(String(it.readAllBytes(), Charsets.UTF_8)).asJsonObject }
        } catch (e: Exception) {
            EngineLog.channel("PostFx").warn("Пресет {} не разобран: {}", file, e.toString())
            return null
        }
        val layers = ArrayList<PostFxLayer>()
        val array = json.get("layers")?.takeIf { it.isJsonArray }?.asJsonArray
        if (array == null) {
            EngineLog.channel("PostFx").warn("Пресет {}: нет списка layers", file)
            return null
        }
        for (element in array) {
            val layer = element.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val effectId = string(layer, "effect") ?: continue
            val effect = PostFxRegistry.of(effectId)
            if (effect == null) {
                EngineLog.channel("PostFx").warn("Пресет {}: эффект «{}» не найден, слой пропущен", file, effectId)
                continue
            }
            layers += PostFxLayer(
                effectId,
                number(layer, "strength", 1.0).toFloat().coerceIn(0f, 1f),
                curveOf(string(layer, "curve")),
                params(effect, layer.get("params")?.takeIf { it.isJsonObject }?.asJsonObject),
                number(layer, "priority", 0.0).toInt(),
            )
        }
        if (layers.isEmpty()) {
            EngineLog.channel("PostFx").warn("Пресет {}: ни одного рабочего слоя", file)
            return null
        }
        return PostFxPreset(
            id,
            string(json, "title") ?: id.path,
            number(json, "duration", 0.0).toFloat(),
            json.get("loop")?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false,
            layers,
            json.get("hideHud")?.takeIf { it.isJsonPrimitive }?.asBoolean,
        )
    }

    private fun params(effect: PostFxEffect, block: JsonObject?): Map<String, FloatArray> {
        if (block == null) return emptyMap()
        val values = LinkedHashMap<String, FloatArray>()
        for (param in effect.params) {
            val element = block.get(param.key) ?: continue
            val value = when {
                element.isJsonPrimitive && element.asJsonPrimitive.isString ->
                    parseHex(element.asString)?.let { rgba(it) }
                element.isJsonPrimitive && element.asJsonPrimitive.isNumber -> floatArrayOf(element.asFloat)
                element.isJsonArray -> {
                    val array = element.asJsonArray
                    FloatArray(array.size()) { array.get(it).asFloat }
                }
                else -> null
            } ?: continue
            values[param.key] = value
        }
        return values
    }

    private fun parseHex(raw: String): Int? {
        val hex = raw.removePrefix("#")
        val value = hex.toLongOrNull(16) ?: return null
        return when (hex.length) {
            3 -> {
                val r = (value shr 8 and 0xF).toInt() * 17
                val g = (value shr 4 and 0xF).toInt() * 17
                val b = (value and 0xF).toInt() * 17
                (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
            6 -> (0xFF000000L or value).toInt()
            8 -> value.toInt()
            else -> null
        }
    }

    private fun rgba(argb: Int): FloatArray = floatArrayOf(
        (argb shr 16 and 0xFF) / 255f,
        (argb shr 8 and 0xFF) / 255f,
        (argb and 0xFF) / 255f,
        (argb ushr 24 and 0xFF) / 255f,
    )

    private fun curveOf(raw: String?): PostFxCurve {
        val name = raw?.uppercase()?.replace('-', '_') ?: return PostFxCurve.HOLD
        return runCatching { PostFxCurve.valueOf(name) }.getOrDefault(PostFxCurve.HOLD)
    }

    private fun string(owner: JsonObject, key: String): String? =
        owner.get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString

    private fun number(owner: JsonObject, key: String, fallback: Double): Double =
        owner.get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asDouble ?: fallback
}
