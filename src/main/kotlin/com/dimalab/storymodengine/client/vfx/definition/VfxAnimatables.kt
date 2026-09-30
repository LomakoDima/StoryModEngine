package com.dimalab.storymodengine.client.vfx.definition

import com.google.gson.JsonArray
import com.google.gson.JsonObject

enum class VfxAnimatableKind(val channels: Int) {
    TOGGLE(1),
    FLOAT(1),
    VEC3(3),
    ROTATION(3),
    COLOR(4),
}

class VfxAnimatable(
    val property: String,
    val title: String,
    val kind: VfxAnimatableKind,
    val owner: String? = null,
    val min: Float = Float.NEGATIVE_INFINITY,
    val max: Float = Float.POSITIVE_INFINITY,
    val read: () -> FloatArray,
) {
    val label: String get() = if (owner == null) title else "$owner · $title"
}

object VfxAnimatables {

    fun forNode(node: VfxNode): List<VfxAnimatable> = when (node.kind) {
        VfxNodeKind.EFFECT -> effect(node.json)
        VfxNodeKind.EMITTER -> emitter(node.json)
        VfxNodeKind.SPAWN -> spawn(node.json)
        VfxNodeKind.SHAPE -> shape(node.json)
        VfxNodeKind.INIT -> init(node.json)
        VfxNodeKind.MODULE -> module(node.json)
        VfxNodeKind.RENDERER -> renderer(node.json)
    }

    fun of(node: VfxNode, property: String): VfxAnimatable? = forNode(node).firstOrNull { it.property == property }

    private fun effect(json: JsonObject): List<VfxAnimatable> {
        val parameters = json.get("parameters")?.takeIf { it.isJsonObject }?.asJsonObject ?: return emptyList()
        val list = ArrayList<VfxAnimatable>()
        for ((name, value) in parameters.entrySet()) {
            if (value.isJsonPrimitive && value.asJsonPrimitive.isString) {
                list += color("param.$name", name, "Параметры") { colorOf(json, "parameters.$name") }
            } else {
                list += scalar("param.$name", name, "Параметры") { number(parameters, name, 0f) }
            }
        }
        return list
    }

    private fun emitter(json: JsonObject): List<VfxAnimatable> = listOf(
        toggle("enabled", "Включён") { bool(json, "enabled", true) },
        scalar("delay", "Задержка", min = 0f) { number(json, "delay", 0f) },
        scalar("duration", "Длительность", min = 0f) { number(json, "duration", 1f) },
        scalar("max", "Лимит частиц", min = 0f) { number(json, "max", 500f) },
    )

    private fun spawn(json: JsonObject): List<VfxAnimatable> = listOf(
        scalar("rate", "Частиц в секунду", min = 0f) { number(json, "rate", 0f) },
    )

    private fun shape(json: JsonObject): List<VfxAnimatable> = listOf(
        scalar("radius", "Радиус", min = 0f) { number(json, "radius", 0f) },
        scalar("angle", "Угол", min = 0f, max = 180f) { number(json, "angle", 25f) },
        scalar("length", "Длина", min = 0f) { number(json, "length", 0f) },
        vector("size", "Размер") { vec(json, "size", 1f) },
        vector("offset", "Смещение") { vec(json, "offset", 0f) },
        rotation("rotation", "Поворот") { floatArrayOf(number(json, "pitch", 0f)[0], number(json, "yaw", 0f)[0], 0f) },
    )

    private fun init(json: JsonObject): List<VfxAnimatable> = listOf(
        scalar("lifetime", "Время жизни", min = 0f) { number(json, "lifetime", 1f) },
        scalar("size", "Размер", min = 0f) { number(json, "size", 0.25f) },
        scalar("rotation", "Поворот") { number(json, "rotation", 0f) },
        scalar("alpha", "Прозрачность", min = 0f, max = 1f) { number(json, "alpha", 1f) },
        color("color", "Цвет") { colorOf(json, "color") },
    )

    private fun renderer(json: JsonObject): List<VfxAnimatable> = listOf(
        color("color", "Цвет") { colorOf(json, "color") },
        scalar("stretch", "Растяжение") { number(json, "stretch", 0f) },
    )

    private fun module(json: JsonObject): List<VfxAnimatable> {
        val list = ArrayList<VfxAnimatable>()
        for ((name, value) in json.entrySet()) {
            if (name == "type" || name == "curve" || name == "gradient") continue
            when {
                value.isJsonPrimitive && value.asJsonPrimitive.isBoolean ->
                    list += toggle(name, name) { bool(json, name, false) }
                value.isJsonPrimitive && value.asJsonPrimitive.isNumber ->
                    list += scalar(name, name) { number(json, name, 0f) }
                value.isJsonPrimitive && value.asJsonPrimitive.isString && value.asString.startsWith("#") ->
                    list += color(name, name) { colorOf(json, name) }
                value.isJsonArray && value.asJsonArray.size() == 3 && value.asJsonArray.all { it.isJsonPrimitive } ->
                    list += vector(name, name) { vec(json, name, 0f) }
            }
        }
        return list
    }

    private fun toggle(property: String, title: String, owner: String? = null, read: () -> FloatArray) =
        VfxAnimatable(property, title, VfxAnimatableKind.TOGGLE, owner, 0f, 1f, read)

    private fun scalar(
        property: String,
        title: String,
        owner: String? = null,
        min: Float = Float.NEGATIVE_INFINITY,
        max: Float = Float.POSITIVE_INFINITY,
        read: () -> FloatArray,
    ) = VfxAnimatable(property, title, VfxAnimatableKind.FLOAT, owner, min, max, read)

    private fun vector(property: String, title: String, owner: String? = null, read: () -> FloatArray) =
        VfxAnimatable(property, title, VfxAnimatableKind.VEC3, owner, read = read)

    private fun rotation(property: String, title: String, owner: String? = null, read: () -> FloatArray) =
        VfxAnimatable(property, title, VfxAnimatableKind.ROTATION, owner, read = read)

    private fun color(property: String, title: String, owner: String? = null, read: () -> FloatArray) =
        VfxAnimatable(property, title, VfxAnimatableKind.COLOR, owner, 0f, 1f, read)

    private fun number(owner: JsonObject, key: String, fallback: Float): FloatArray {
        val value = owner.get(key) ?: return floatArrayOf(fallback)
        if (value.isJsonPrimitive && value.asJsonPrimitive.isNumber) return floatArrayOf(value.asFloat)
        if (value.isJsonArray) {
            val array = value.asJsonArray
            if (array.size() >= 1 && array.get(0).isJsonPrimitive) return floatArrayOf(array.get(0).asFloat)
        }
        return floatArrayOf(fallback)
    }

    private fun bool(owner: JsonObject, key: String, fallback: Boolean): FloatArray {
        val value = owner.get(key) ?: return floatArrayOf(if (fallback) 1f else 0f)
        if (value.isJsonPrimitive && value.asJsonPrimitive.isBoolean) return floatArrayOf(if (value.asBoolean) 1f else 0f)
        return floatArrayOf(if (fallback) 1f else 0f)
    }

    private fun vec(owner: JsonObject, key: String, fallback: Float): FloatArray {
        val value = owner.get(key)
        if (value != null && value.isJsonArray) {
            val array: JsonArray = value.asJsonArray
            return FloatArray(3) { index ->
                array.get(index)?.takeIf { it.isJsonPrimitive }?.asFloat ?: fallback
            }
        }
        if (value != null && value.isJsonPrimitive && value.asJsonPrimitive.isNumber) {
            val single = value.asFloat
            return floatArrayOf(single, single, single)
        }
        return floatArrayOf(fallback, fallback, fallback)
    }

    private fun colorOf(owner: JsonObject, key: String): FloatArray {
        val path = key.split('.')
        var current: JsonObject? = owner
        for (segment in path.dropLast(1)) {
            current = current?.get(segment)?.takeIf { it.isJsonObject }?.asJsonObject
        }
        val value = current?.get(path.last())
        val text = value?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
            ?: return floatArrayOf(1f, 1f, 1f, 1f)
        return parseColor(text)
    }

    fun parseColor(text: String): FloatArray {
        val hex = text.removePrefix("#")
        val value = hex.toLongOrNull(16) ?: return floatArrayOf(1f, 1f, 1f, 1f)
        return when (hex.length) {
            6 -> floatArrayOf(
                ((value shr 16) and 0xFF) / 255f,
                ((value shr 8) and 0xFF) / 255f,
                (value and 0xFF) / 255f,
                1f,
            )
            8 -> floatArrayOf(
                ((value shr 16) and 0xFF) / 255f,
                ((value shr 8) and 0xFF) / 255f,
                (value and 0xFF) / 255f,
                ((value shr 24) and 0xFF) / 255f,
            )
            else -> floatArrayOf(1f, 1f, 1f, 1f)
        }
    }

    fun formatColor(channels: FloatArray): String {
        fun byte(index: Int, fallback: Float): Int =
            ((channels.getOrElse(index) { fallback }).coerceIn(0f, 1f) * 255f).toInt()
        return String.format("#%02X%02X%02X%02X", byte(3, 1f), byte(0, 1f), byte(1, 1f), byte(2, 1f))
    }
}
