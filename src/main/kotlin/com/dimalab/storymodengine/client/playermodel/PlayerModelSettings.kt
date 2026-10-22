package com.dimalab.storymodengine.client.playermodel

import com.dimalab.storymodengine.common.logging.EngineLog
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraftforge.fml.loading.FMLPaths
import java.nio.file.Files

object PlayerModelSettings {

    const val DEFAULT_BACK_OFFSET = 0.25

    private var loaded = false

    private var enabledValue = true
    private var firstPersonValue = true
    private var backOffsetValue = DEFAULT_BACK_OFFSET
    private var advancedLocomotionValue = false
    private var rotationModeValue = 0
    private var footIkValue = true

    private val file get() = FMLPaths.CONFIGDIR.get().resolve("storymodengine").resolve("player_model.json")

    @JvmStatic
    var enabled: Boolean
        get() {
            ensureLoaded()
            return enabledValue
        }
        set(value) {
            ensureLoaded()
            enabledValue = value
            save()
        }

    @JvmStatic
    var firstPerson: Boolean
        get() {
            ensureLoaded()
            return firstPersonValue
        }
        set(value) {
            ensureLoaded()
            firstPersonValue = value
            save()
        }

    @JvmStatic
    var backOffset: Double
        get() {
            ensureLoaded()
            return backOffsetValue
        }
        set(value) {
            ensureLoaded()
            backOffsetValue = value.coerceIn(0.0, 1.0)
            save()
        }

    @JvmStatic
    var advancedLocomotion: Boolean
        get() {
            ensureLoaded()
            return advancedLocomotionValue
        }
        set(value) {
            ensureLoaded()
            advancedLocomotionValue = value
            save()
        }

    @JvmStatic
    var rotationMode: Int
        get() {
            ensureLoaded()
            return rotationModeValue
        }
        set(value) {
            ensureLoaded()
            rotationModeValue = value.coerceIn(0, 1)
            save()
        }

    @JvmStatic
    var footIk: Boolean
        get() {
            ensureLoaded()
            return footIkValue
        }
        set(value) {
            ensureLoaded()
            footIkValue = value
            save()
        }

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        try {
            if (!Files.exists(file)) return
            val json = JsonParser.parseString(Files.readString(file)).asJsonObject
            enabledValue = json.get("enabled")?.asBoolean ?: true
            firstPersonValue = json.get("firstPerson")?.asBoolean ?: true
            backOffsetValue = (json.get("backOffset")?.asDouble ?: DEFAULT_BACK_OFFSET).coerceIn(0.0, 1.0)
            advancedLocomotionValue = json.get("advancedLocomotion")?.asBoolean ?: false
            rotationModeValue = (json.get("rotationMode")?.asInt ?: 0).coerceIn(0, 1)
            footIkValue = json.get("footIk")?.asBoolean ?: true
        } catch (e: Exception) {
            EngineLog.channel("PlayerModel").warn("Не удалось прочитать настройки модели игрока: {}", e.toString())
        }
    }

    private fun save() {
        try {
            val json = JsonObject()
            json.addProperty("enabled", enabledValue)
            json.addProperty("firstPerson", firstPersonValue)
            json.addProperty("backOffset", backOffsetValue)
            json.addProperty("advancedLocomotion", advancedLocomotionValue)
            json.addProperty("rotationMode", rotationModeValue)
            json.addProperty("footIk", footIkValue)
            Files.createDirectories(file.parent)
            Files.writeString(file, GsonBuilder().setPrettyPrinting().create().toJson(json))
        } catch (e: Exception) {
            EngineLog.channel("PlayerModel").warn("Не удалось сохранить настройки модели игрока: {}", e.toString())
        }
    }
}
