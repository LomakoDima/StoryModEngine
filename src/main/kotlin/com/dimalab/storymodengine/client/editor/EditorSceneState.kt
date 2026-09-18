package com.dimalab.storymodengine.client.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.common.logging.EngineLog
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraft.client.Minecraft
import net.minecraft.world.entity.Entity
import net.minecraftforge.fml.loading.FMLPaths
import java.nio.file.Files
import java.util.UUID

object EditorSceneState {

    var revision by mutableStateOf(0)
        private set

    private val hidden = HashSet<UUID>()
    private val locked = HashSet<UUID>()
    private val folders = HashMap<UUID, String>()
    private val emptyFolders = LinkedHashSet<String>()
    private var worldKey: String? = null

    private val file get() = FMLPaths.CONFIGDIR.get().resolve("storymodengine").resolve("editor_scene.json")

    private fun currentWorldKey(): String? {
        val minecraft = Minecraft.getInstance()
        if (minecraft.level == null) return null
        minecraft.singleplayerServer?.let { return "sp:" + it.worldData.levelName }
        return minecraft.currentServer?.let { "mp:" + it.ip } ?: "unknown"
    }

    private fun ensureLoaded() {
        val key = currentWorldKey() ?: return
        if (key == worldKey) return
        worldKey = key
        hidden.clear()
        locked.clear()
        folders.clear()
        emptyFolders.clear()
        try {
            if (Files.exists(file)) {
                val root = JsonParser.parseString(Files.readString(file)).asJsonObject
                val world = root.getAsJsonObject(key)
                if (world != null) {
                    world.getAsJsonArray("hidden")?.forEach { runCatching { hidden += UUID.fromString(it.asString) } }
                    world.getAsJsonArray("locked")?.forEach { runCatching { locked += UUID.fromString(it.asString) } }
                    world.getAsJsonObject("folders")?.entrySet()?.forEach { (uuid, path) ->
                        runCatching { folders[UUID.fromString(uuid)] = path.asString }
                    }
                    world.getAsJsonArray("emptyFolders")?.forEach { emptyFolders += it.asString }
                }
            }
        } catch (e: Exception) {
            EngineLog.channel("Editor").warn("Не удалось прочитать editor_scene.json: {}", e.toString())
        }
    }

    private fun save() {
        val key = worldKey ?: return
        try {
            val root = if (Files.exists(file)) JsonParser.parseString(Files.readString(file)).asJsonObject else JsonObject()
            val world = JsonObject()
            world.add("hidden", JsonArray().also { array -> hidden.forEach { array.add(it.toString()) } })
            world.add("locked", JsonArray().also { array -> locked.forEach { array.add(it.toString()) } })
            world.add("folders", JsonObject().also { obj -> folders.forEach { (uuid, path) -> obj.addProperty(uuid.toString(), path) } })
            world.add("emptyFolders", JsonArray().also { array -> emptyFolders.forEach { array.add(it) } })
            root.add(key, world)
            Files.createDirectories(file.parent)
            Files.writeString(file, GsonBuilder().setPrettyPrinting().create().toJson(root))
        } catch (e: Exception) {
            EngineLog.channel("Editor").warn("Не удалось сохранить editor_scene.json: {}", e.toString())
        }
    }

    private fun changed() {
        revision++
        save()
    }

    fun isHidden(entity: Entity): Boolean {
        ensureLoaded()
        return entity.uuid in hidden
    }

    fun isLocked(entity: Entity): Boolean {
        ensureLoaded()
        return entity.uuid in locked
    }

    fun setHidden(entity: Entity, value: Boolean) {
        ensureLoaded()
        if (value) hidden += entity.uuid else hidden -= entity.uuid
        changed()
    }

    fun setLocked(entity: Entity, value: Boolean) {
        ensureLoaded()
        if (value) locked += entity.uuid else locked -= entity.uuid
        changed()
    }

    fun folderOf(entity: Entity): String? {
        ensureLoaded()
        return folders[entity.uuid]
    }

    fun setFolder(entity: Entity, folder: String?) {
        ensureLoaded()
        if (folder.isNullOrBlank()) folders -= entity.uuid else {
            folders[entity.uuid] = folder
            emptyFolders -= folder
        }
        changed()
    }

    fun folderNames(): List<String> {
        ensureLoaded()
        return (folders.values.toSet() + emptyFolders).sorted()
    }

    fun createFolder(): String {
        ensureLoaded()
        val existing = folderNames().toSet()
        var index = 1
        var name = "Папка"
        while (name in existing) {
            index++
            name = "Папка $index"
        }
        emptyFolders += name
        changed()
        return name
    }

    fun renameFolder(from: String, to: String) {
        ensureLoaded()
        val target = to.trim()
        if (target.isEmpty() || target == from) return
        for (key in folders.keys.toList()) {
            if (folders[key] == from) folders[key] = target
        }
        if (emptyFolders.remove(from)) emptyFolders += target
        changed()
    }

    fun deleteFolder(name: String) {
        ensureLoaded()
        folders.entries.removeIf { it.value == name }
        emptyFolders -= name
        changed()
    }
}
