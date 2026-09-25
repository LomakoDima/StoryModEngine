package com.dimalab.storymodengine.client.editor.history

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.EditorSceneState
import com.dimalab.storymodengine.client.editor.viewport.EditorCamera
import com.dimalab.storymodengine.common.logging.EngineLog
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraft.world.phys.Vec3
import net.minecraftforge.fml.loading.FMLPaths
import java.nio.file.Files

data class CameraBookmark(val position: Vec3, val yaw: Float, val pitch: Float)

object EditorBookmarks {

    private val file get() = FMLPaths.CONFIGDIR.get().resolve("storymodengine").resolve("editor_bookmarks.json")

    private var worldKey: String? = null
    private val slots = HashMap<Int, CameraBookmark>()

    var revision by mutableStateOf(0)
        private set

    private fun ensureLoaded() {
        val key = EditorSceneState.currentWorldKey() ?: return
        if (key == worldKey) return
        worldKey = key
        slots.clear()
        try {
            if (Files.exists(file)) {
                val world = JsonParser.parseString(Files.readString(file)).asJsonObject.getAsJsonObject(key) ?: return
                for ((slot, value) in world.entrySet()) {
                    val obj = value.asJsonObject
                    slots[slot.toInt()] = CameraBookmark(
                        Vec3(obj.get("x").asDouble, obj.get("y").asDouble, obj.get("z").asDouble),
                        obj.get("yaw").asFloat,
                        obj.get("pitch").asFloat,
                    )
                }
            }
        } catch (e: Exception) {
            EngineLog.channel("Editor").warn("Не удалось прочитать editor_bookmarks.json: {}", e.toString())
        }
        revision++
    }

    private fun persist() {
        val key = worldKey ?: return
        try {
            val root = if (Files.exists(file)) JsonParser.parseString(Files.readString(file)).asJsonObject else JsonObject()
            val world = JsonObject()
            for ((slot, bookmark) in slots.toSortedMap()) {
                world.add(slot.toString(), JsonObject().apply {
                    addProperty("x", bookmark.position.x)
                    addProperty("y", bookmark.position.y)
                    addProperty("z", bookmark.position.z)
                    addProperty("yaw", bookmark.yaw)
                    addProperty("pitch", bookmark.pitch)
                })
            }
            root.add(key, world)
            Files.createDirectories(file.parent)
            Files.writeString(file, GsonBuilder().setPrettyPrinting().create().toJson(root))
        } catch (e: Exception) {
            EngineLog.channel("Editor").warn("Не удалось сохранить editor_bookmarks.json: {}", e.toString())
        }
    }

    fun has(slot: Int): Boolean {
        ensureLoaded()
        return slots.containsKey(slot)
    }

    fun save(slot: Int) {
        ensureLoaded()
        val (eye, yaw, pitch) = EditorCamera.pose()
        slots[slot] = CameraBookmark(eye, yaw, pitch)
        persist()
        revision++
        EngineLog.channel("Editor").success("Закладка камеры {} сохранена", slot)
    }

    fun go(slot: Int) {
        ensureLoaded()
        val bookmark = slots[slot]
        if (bookmark == null) {
            EngineLog.channel("Editor").info("Закладка {} пуста — Ctrl+{} сохраняет текущий вид", slot, slot)
            return
        }
        EditorCamera.flyTo(bookmark.position, bookmark.yaw, bookmark.pitch)
    }

    fun clear(slot: Int) {
        ensureLoaded()
        if (slots.remove(slot) != null) {
            persist()
            revision++
        }
    }
}
