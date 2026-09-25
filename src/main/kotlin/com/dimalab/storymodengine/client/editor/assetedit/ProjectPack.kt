package com.dimalab.storymodengine.client.editor.assetedit

import com.dimalab.storymodengine.client.editor.assets.AssetIndex
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import java.nio.file.Files
import java.nio.file.Path

object ProjectPack {

    const val NAME = "SME Project"
    const val ID = "file/$NAME"

    private val gson = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()

    fun directory(): Path = Minecraft.getInstance().resourcePackDirectory.resolve(NAME)

    fun ensure(): Path {
        val directory = directory()
        Files.createDirectories(directory.resolve("assets"))
        val meta = directory.resolve("pack.mcmeta")
        if (!Files.exists(meta)) {
            val pack = JsonObject()
            pack.addProperty("pack_format", 15)
            pack.addProperty("description", "StoryModEngine: ассеты проекта")
            val root = JsonObject()
            root.add("pack", pack)
            Files.writeString(meta, gson.toJson(root))
        }
        return directory
    }

    fun fileFor(id: ResourceLocation): Path = ensure().resolve("assets").resolve(id.namespace).resolve(id.path)

    fun contains(id: ResourceLocation): Boolean = Files.exists(directory().resolve("assets").resolve(id.namespace).resolve(id.path))

    fun write(id: ResourceLocation, bytes: ByteArray) {
        val file = fileFor(id)
        Files.createDirectories(file.parent)
        Files.write(file, bytes)
    }

    fun writeJson(id: ResourceLocation, json: JsonObject) {
        write(id, gson.toJson(json).toByteArray(Charsets.UTF_8))
    }

    fun readJson(id: ResourceLocation): JsonObject? {
        val file = directory().resolve("assets").resolve(id.namespace).resolve(id.path)
        if (!Files.exists(file)) return null
        return try {
            JsonParser.parseString(Files.readString(file)).asJsonObject
        } catch (e: Exception) {
            null
        }
    }

    fun delete(id: ResourceLocation) {
        Files.deleteIfExists(directory().resolve("assets").resolve(id.namespace).resolve(id.path))
    }

    fun copyIfMissing(id: ResourceLocation) {
        if (contains(id)) return
        val bytes = Minecraft.getInstance().resourceManager.getResource(id).orElse(null)?.open()?.use { it.readAllBytes() } ?: return
        write(id, bytes)
    }

    fun gson() = gson

    fun ensureEnabled() {
        val minecraft = Minecraft.getInstance()
        val repository = minecraft.resourcePackRepository
        if (ID in repository.selectedIds) return
        repository.reload()
        if (repository.addPack(ID)) {
            minecraft.options.updateResourcePacks(repository)
        }
    }

    fun reload(after: () -> Unit = {}) {
        val minecraft = Minecraft.getInstance()
        val repository = minecraft.resourcePackRepository
        repository.reload()
        if (ID !in repository.selectedIds) {
            repository.addPack(ID)
            minecraft.options.updateResourcePacks(repository)
        }
        AssetIndex.invalidate()
        minecraft.reloadResourcePacks().thenRun {
            minecraft.execute {
                AssetDocuments.reloadClean()
                after()
            }
        }
    }
}
