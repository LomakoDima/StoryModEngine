package com.dimalab.storymodengine.client.video

import com.dimalab.storymodengine.common.logging.EngineLog
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraftforge.fml.loading.FMLPaths
import java.nio.file.Files

object VideoSettings {

    private var loaded = false
    private var autoDownloadValue = true

    private val file get() = FMLPaths.CONFIGDIR.get().resolve("storymodengine").resolve("video.json")

    @JvmStatic
    var autoDownloadFfmpeg: Boolean
        @Synchronized get() {
            ensureLoaded()
            return autoDownloadValue
        }
        @Synchronized set(value) {
            ensureLoaded()
            autoDownloadValue = value
            save()
        }

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        try {
            if (!Files.exists(file)) return
            val json = JsonParser.parseString(Files.readString(file)).asJsonObject
            autoDownloadValue = json.get("autoDownloadFfmpeg")?.asBoolean ?: true
        } catch (e: Exception) {
            EngineLog.channel("Video").warn("Could not read video settings: {}", e.toString())
        }
    }

    private fun save() {
        try {
            val json = JsonObject()
            json.addProperty("autoDownloadFfmpeg", autoDownloadValue)
            Files.createDirectories(file.parent)
            Files.writeString(file, GsonBuilder().setPrettyPrinting().create().toJson(json))
        } catch (e: Exception) {
            EngineLog.channel("Video").warn("Could not save video settings: {}", e.toString())
        }
    }
}
