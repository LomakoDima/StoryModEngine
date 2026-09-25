package com.dimalab.storymodengine.client.editor.assetedit.vfx

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive

object VfxTree {

    fun array(owner: JsonObject, key: String): JsonArray {
        val existing = owner.get(key)
        if (existing != null && existing.isJsonArray) return existing.asJsonArray
        val created = JsonArray()
        owner.add(key, created)
        return created
    }

    fun obj(owner: JsonObject, key: String): JsonObject {
        val existing = owner.get(key)
        if (existing != null && existing.isJsonObject) return existing.asJsonObject
        val created = JsonObject()
        owner.add(key, created)
        return created
    }

    fun objOrNull(owner: JsonObject, key: String): JsonObject? = owner.get(key)?.takeIf { it.isJsonObject }?.asJsonObject

    fun emitters(root: JsonObject): JsonArray = array(root, "emitters")

    fun emitterList(root: JsonObject): List<JsonObject> =
        emitters(root).mapNotNull { it.takeIf { item -> item.isJsonObject }?.asJsonObject }

    fun modules(emitter: JsonObject): JsonArray = array(emitter, "modules")

    fun moduleList(emitter: JsonObject): List<JsonObject> =
        modules(emitter).mapNotNull { it.takeIf { item -> item.isJsonObject }?.asJsonObject }

    fun name(emitter: JsonObject): String = emitter.get("name")?.takeIf { it.isJsonPrimitive }?.asString ?: "emitter"

    fun moduleType(module: JsonObject): String = module.get("type")?.takeIf { it.isJsonPrimitive }?.asString ?: "?"

    fun shape(emitter: JsonObject): JsonObject = obj(emitter, "shape")

    fun init(emitter: JsonObject): JsonObject = obj(emitter, "init")

    fun spawn(emitter: JsonObject): JsonObject = obj(emitter, "spawn")

    fun renderer(emitter: JsonObject): JsonObject = obj(emitter, "renderer")

    fun parameters(root: JsonObject): JsonObject = obj(root, "parameters")

    fun uniqueName(root: JsonObject, base: String): String {
        val used = emitterList(root).map { name(it) }.toSet()
        if (!used.contains(base)) return base
        var index = 2
        while (used.contains("$base$index")) index++
        return "$base$index"
    }

    fun removeAt(array: JsonArray, index: Int) {
        if (index in 0 until array.size()) array.remove(index)
    }

    fun move(array: JsonArray, from: Int, to: Int) {
        if (from == to) return
        val items = ArrayList<JsonElement>(array.size())
        for (i in 0 until array.size()) items += array.get(i)
        if (from !in items.indices) return
        val element = items.removeAt(from)
        items.add(to.coerceIn(0, items.size), element)
        while (array.size() > 0) array.remove(0)
        for (item in items) array.add(item)
    }

    fun number(owner: JsonObject, key: String, fallback: Double): Double {
        val value = owner.get(key) ?: return fallback
        return if (value.isJsonPrimitive && value.asJsonPrimitive.isNumber) value.asDouble else fallback
    }

    fun bool(owner: JsonObject, key: String, fallback: Boolean): Boolean {
        val value = owner.get(key) ?: return fallback
        return if (value.isJsonPrimitive && value.asJsonPrimitive.isBoolean) value.asBoolean else fallback
    }

    fun string(owner: JsonObject, key: String, fallback: String): String {
        val value = owner.get(key) ?: return fallback
        return if (value.isJsonPrimitive && value.asJsonPrimitive.isString) value.asString else fallback
    }

    fun put(owner: JsonObject, key: String, value: JsonElement?) {
        if (value == null) owner.remove(key) else owner.add(key, value)
    }

    fun putNumber(owner: JsonObject, key: String, value: Double) {
        owner.add(key, JsonPrimitive(trim(value)))
    }

    fun trim(value: Double): Number {
        val rounded = Math.round(value * 10000.0) / 10000.0
        return if (rounded == Math.floor(rounded) && Math.abs(rounded) < 1.0e9) rounded.toInt() else rounded
    }

    fun vector(owner: JsonObject, key: String, fallback: FloatArray): FloatArray {
        val value = owner.get(key) ?: return fallback
        if (value.isJsonArray && value.asJsonArray.size() == 3) {
            val array = value.asJsonArray
            return FloatArray(3) { index -> array.get(index).takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asFloat ?: fallback[index] }
        }
        if (value.isJsonPrimitive && value.asJsonPrimitive.isNumber) {
            val single = value.asFloat
            return floatArrayOf(single, single, single)
        }
        return fallback
    }

    fun putVector(owner: JsonObject, key: String, value: FloatArray) {
        val array = JsonArray()
        for (component in value) array.add(trim(component.toDouble()))
        owner.add(key, array)
    }

    fun previewCopy(root: JsonObject, mutedEmitters: Set<String>, solo: String?, mutedModules: Set<String>): JsonObject {
        val copy = root.deepCopy()
        val list = emitters(copy)
        for (index in 0 until list.size()) {
            val emitter = list.get(index).takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val emitterName = name(emitter)
            val visible = if (solo != null) solo == emitterName else !mutedEmitters.contains(emitterName)
            if (!visible) {
                emitter.addProperty("enabled", false)
                continue
            }
            val modules = modules(emitter)
            var moduleIndex = modules.size() - 1
            while (moduleIndex >= 0) {
                if (mutedModules.contains(moduleKey(emitterName, moduleIndex))) modules.remove(moduleIndex)
                moduleIndex--
            }
        }
        return copy
    }

    fun moduleKey(emitter: String, index: Int): String = "$emitter#$index"
}
