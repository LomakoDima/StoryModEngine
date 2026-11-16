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
        Files.createDirectories(directory.resolve("data"))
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
        val temp = Files.createTempFile(file.parent, ".sme-write-", ".tmp")
        try {
            Files.write(temp, bytes)
            try {
                Files.move(temp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
            } catch (e: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(temp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temp)
        }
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

    fun dataRoot(): Path = ensure().resolve("data")

    fun dataFileFor(id: ResourceLocation): Path = dataRoot().resolve(id.namespace).resolve(id.path)

    fun containsData(id: ResourceLocation): Boolean = Files.exists(directory().resolve("data").resolve(id.namespace).resolve(id.path))

    fun writeData(id: ResourceLocation, json: JsonObject) {
        val file = dataFileFor(id)
        Files.createDirectories(file.parent)
        Files.write(file, gson.toJson(json).toByteArray(Charsets.UTF_8))
    }

    fun readData(id: ResourceLocation): JsonObject? {
        val file = directory().resolve("data").resolve(id.namespace).resolve(id.path)
        if (!Files.exists(file)) return null
        return try {
            JsonParser.parseString(Files.readString(file)).asJsonObject
        } catch (e: Exception) {
            null
        }
    }

    fun deleteData(id: ResourceLocation) {
        Files.deleteIfExists(directory().resolve("data").resolve(id.namespace).resolve(id.path))
    }

    fun writeDataBytes(id: ResourceLocation, bytes: ByteArray) {
        val file = dataFileFor(id)
        Files.createDirectories(file.parent)
        Files.write(file, bytes)
    }

    fun readDataBytes(id: ResourceLocation): ByteArray? {
        val file = directory().resolve("data").resolve(id.namespace).resolve(id.path)
        if (!Files.exists(file)) return null
        return try {
            Files.readAllBytes(file)
        } catch (e: Exception) {
            null
        }
    }

    fun listData(folder: String): List<ResourceLocation> = listData(folder, listOf(".json"))

    fun listData(folder: String, extensions: List<String>): List<ResourceLocation> {
        val root = directory().resolve("data")
        if (!Files.exists(root)) return emptyList()
        val out = ArrayList<ResourceLocation>()
        try {
            Files.newDirectoryStream(root).use { namespaces ->
                for (namespace in namespaces) {
                    if (!Files.isDirectory(namespace)) continue
                    val base = namespace.resolve(folder)
                    if (!Files.exists(base)) continue
                    Files.walk(base).use { stream ->
                        stream.filter { path -> Files.isRegularFile(path) && extensions.any { path.toString().endsWith(it) } }.forEach { file ->
                            val relative = namespace.relativize(file).joinToString("/") { part -> part.toString() }
                            ResourceLocation.tryParse(namespace.fileName.toString() + ":" + relative)?.let { out += it }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            return out
        }
        return out
    }

    fun listAssets(folder: String): List<ResourceLocation> {
        val root = directory().resolve("assets")
        if (!Files.exists(root)) return emptyList()
        val out = ArrayList<ResourceLocation>()
        try {
            Files.newDirectoryStream(root).use { namespaces ->
                for (namespace in namespaces) {
                    if (!Files.isDirectory(namespace)) continue
                    val base = namespace.resolve(folder)
                    if (!Files.exists(base)) continue
                    Files.walk(base).use { stream ->
                        stream.filter { path -> Files.isRegularFile(path) && path.toString().endsWith(".json") }.forEach { file ->
                            val relative = namespace.relativize(file).joinToString("/") { part -> part.toString() }
                            ResourceLocation.tryParse(namespace.fileName.toString() + ":" + relative)?.let { out += it }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            return out
        }
        return out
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
        if (selectSilently()) com.dimalab.storymodengine.client.runtime.SmeResourceReloader.refresh()
    }

    fun selectSilently(): Boolean {
        val minecraft = Minecraft.getInstance()
        val repository = minecraft.resourcePackRepository
        if (ID in repository.selectedIds) return false
        if (!Files.exists(directory())) return false
        repository.reload()
        if (!repository.addPack(ID)) return false
        val options = minecraft.options
        if (ID !in options.resourcePacks) {
            options.resourcePacks.add(ID)
            options.save()
        }
        return true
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
