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

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        try {
            if (!Files.exists(file)) return
            val json = JsonParser.parseString(Files.readString(file)).asJsonObject
            enabledValue = json.get("enabled")?.asBoolean ?: true
            firstPersonValue = json.get("firstPerson")?.asBoolean ?: true
            backOffsetValue = (json.get("backOffset")?.asDouble ?: DEFAULT_BACK_OFFSET).coerceIn(0.0, 1.0)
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
            Files.createDirectories(file.parent)
            Files.writeString(file, GsonBuilder().setPrettyPrinting().create().toJson(json))
        } catch (e: Exception) {
            EngineLog.channel("PlayerModel").warn("Не удалось сохранить настройки модели игрока: {}", e.toString())
        }
    }
}
