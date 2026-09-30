package com.dimalab.storymodengine.client.editor.cutscene

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import kotlin.math.round

object CutsceneConvert {

    private const val TICKS = 20f

    fun toV2(source: JsonObject): JsonObject {
        val root = source.deepCopy()
        root.addProperty("version", 2)
        seconds(root, "duration")
        if (!root.has("origin")) root.add("origin", CutsceneJson.originJson(com.dimalab.storymodengine.common.cinematic.anchor.CutsceneOrigin.IDENTITY))
        val shots = JsonArray()
        for (shot in array(root, "shots")) shots.add(shot(shot))
        root.add("shots", shots)
        for (actor in array(root, "actors")) {
            for (name in listOf("position", "rotation", "visible")) {
                for (key in array(actor, name)) seconds(key, "tick")
            }
        }
        for (subtitle in array(root, "subtitles")) listOf("start", "duration", "fadeIn", "fadeOut").forEach { seconds(subtitle, it) }
        for (sound in array(root, "sounds")) seconds(sound, "tick")
        for (cue in array(root, "vfx")) seconds(cue, "tick")
        for (fade in array(root, "fades")) listOf("start", "duration").forEach { seconds(fade, it) }
        for (trigger in array(root, "triggers")) seconds(trigger, "tick")
        for (marker in array(root, "markers")) seconds(marker, "tick")
        return root
    }

    private fun shot(source: JsonObject): JsonObject {
        val shot = JsonObject()
        shot.addProperty("start", number(source, "start") / TICKS)
        shot.addProperty("duration", number(source, "duration") / TICKS)
        shot.addProperty("transition", (source.get("transition")?.takeIf { it.isJsonPrimitive }?.asString ?: "cut").lowercase())
        if (source.has("transitionTicks")) shot.addProperty("transitionDuration", number(source, "transitionTicks") / TICKS)
        val camera = JsonObject()
        val translation = JsonObject()
        translation.add("x", linear(array(source, "position"), "x", false))
        translation.add("y", linear(array(source, "position"), "y", false))
        translation.add("z", linear(array(source, "position"), "z", false))
        camera.add("translation", translation)
        val rotation = JsonObject()
        rotation.add("pitch", linear(array(source, "rotation"), "pitch", true))
        rotation.add("yaw", linear(array(source, "rotation"), "yaw", true))
        rotation.add("roll", linear(array(source, "roll"), "value", true))
        camera.add("rotation", rotation)
        camera.add("fov", linear(array(source, "fov"), "value", false))
        source.get("lookAt")?.let { camera.add("lookAt", it.deepCopy()) }
        shot.add("camera", camera)
        return shot
    }

    private fun linear(keys: List<JsonObject>, field: String, angle: Boolean): JsonArray {
        val result = JsonArray()
        var previous: Float? = null
        for (key in keys.sortedBy { number(it, "tick") }) {
            if (!key.has(field)) continue
            var value = number(key, field)
            if (angle && previous != null) value += round((previous - value) / 360f) * 360f
            previous = value
            val json = JsonObject()
            json.addProperty("t", number(key, "tick") / TICKS)
            json.addProperty("v", value)
            json.addProperty("i", "linear")
            result.add(json)
        }
        return result
    }

    private fun seconds(owner: JsonObject, key: String) {
        val element = owner.get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber } ?: return
        owner.addProperty(key, element.asFloat / TICKS)
    }

    private fun number(owner: JsonObject, key: String): Float =
        owner.get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asFloat ?: 0f

    private fun array(owner: JsonObject, key: String): List<JsonObject> =
        owner.get(key)?.takeIf { it.isJsonArray }?.asJsonArray
            ?.mapNotNull { element: JsonElement -> element.takeIf { it.isJsonObject }?.asJsonObject }
            ?: emptyList()
}
