package com.dimalab.storymodengine.client.editor.assets

import com.dimalab.storymodengine.common.logging.EngineLog
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.toasts.SystemToast
import net.minecraft.network.chat.Component
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Locale
import kotlin.io.path.extension
import kotlin.io.path.isDirectory
import kotlin.io.path.nameWithoutExtension

object AssetImport {

    const val PACK_NAME = "SME Project"
    private const val PACK_ID = "file/$PACK_NAME"
    private const val NAMESPACE = "storymodengine"

    fun packDirectory(): Path = Minecraft.getInstance().resourcePackDirectory.resolve(PACK_NAME)

    fun openPackFolder() {
        val directory = ensurePack()
        Util.getPlatform().openFile(directory.toFile())
    }

    private fun ensurePack(): Path {
        val directory = packDirectory()
        Files.createDirectories(directory.resolve("assets").resolve(NAMESPACE))
        val meta = directory.resolve("pack.mcmeta")
        if (!Files.exists(meta)) {
            val pack = JsonObject()
            pack.addProperty("pack_format", 15)
            pack.addProperty("description", "StoryModEngine: импортированные ассеты")
            val root = JsonObject()
            root.add("pack", pack)
            Files.writeString(meta, GsonBuilder().setPrettyPrinting().create().toJson(root))
        }
        return directory
    }

    private fun sanitize(name: String): String {
        val cleaned = name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9_]"), "_").trim('_')
        return cleaned.ifEmpty { "asset" }
    }

    private fun uniqueTarget(directory: Path, base: String, extension: String): Path {
        var candidate = directory.resolve("$base.$extension")
        var index = 2
        while (Files.exists(candidate)) {
            candidate = directory.resolve("${base}_$index.$extension")
            index++
        }
        return candidate
    }

    fun import(paths: List<Path>) {
        val files = paths.flatMap { path ->
            if (path.isDirectory()) Files.walk(path).use { stream -> stream.filter { !it.isDirectory() }.toList() } else listOf(path)
        }
        if (files.isEmpty()) return
        val log = EngineLog.channel("Editor")
        val pack = try {
            ensurePack()
        } catch (e: Exception) {
            log.error("Не удалось создать ресурспак «$PACK_NAME»", e)
            return
        }
        val assets = pack.resolve("assets").resolve(NAMESPACE)
        var imported = 0
        val skipped = ArrayList<String>()
        for (file in files) {
            val extension = file.extension.lowercase(Locale.ROOT)
            try {
                when (extension) {
                    "png" -> {
                        val directory = Files.createDirectories(assets.resolve("textures").resolve("imported"))
                        val target = uniqueTarget(directory, sanitize(file.nameWithoutExtension), "png")
                        Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING)
                        val meta = file.resolveSibling(file.fileName.toString() + ".mcmeta")
                        if (Files.exists(meta)) {
                            Files.copy(meta, target.resolveSibling(target.fileName.toString() + ".mcmeta"), StandardCopyOption.REPLACE_EXISTING)
                        }
                        log.success("Текстура → {}:textures/imported/{}", NAMESPACE, target.fileName)
                        imported++
                    }
                    "ogg" -> {
                        val directory = Files.createDirectories(assets.resolve("sounds").resolve("imported"))
                        val target = uniqueTarget(directory, sanitize(file.nameWithoutExtension), "ogg")
                        Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING)
                        val soundName = target.fileName.toString().removeSuffix(".ogg")
                        registerSound(assets, soundName)
                        log.success("Звук → событие {}:imported.{}", NAMESPACE, soundName)
                        imported++
                    }
                    "glb", "gltf" -> {
                        val directory = Files.createDirectories(assets.resolve("storymodengine").resolve("models"))
                        val target = uniqueTarget(directory, sanitize(file.nameWithoutExtension), extension)
                        Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING)
                        if (extension == "gltf") copyGltfDependencies(file, directory)
                        log.success("Модель → {}", target.fileName.toString().substringBeforeLast('.'))
                        imported++
                    }
                    "mcmeta", "bin" -> Unit
                    else -> skipped += file.fileName.toString()
                }
            } catch (e: Exception) {
                log.error("Не удалось импортировать ${file.fileName}", e)
            }
        }
        if (skipped.isNotEmpty()) {
            log.warn("Не поддерживается (нужны PNG, OGG, GLB, glTF): {}", skipped.joinToString(", "))
        }
        if (imported == 0) return
        val minecraft = Minecraft.getInstance()
        SystemToast.add(
            minecraft.toasts, SystemToast.SystemToastIds.PERIODIC_NOTIFICATION,
            Component.literal("Импортировано файлов: $imported"), Component.literal("Ресурспак «$PACK_NAME», перезагрузка ресурсов…"),
        )
        enablePackAndReload()
    }

    private fun registerSound(assets: Path, soundName: String) {
        val file = assets.resolve("sounds.json")
        val root = if (Files.exists(file)) JsonParser.parseString(Files.readString(file)).asJsonObject else JsonObject()
        val event = JsonObject()
        val sounds = JsonArray()
        sounds.add("$NAMESPACE:imported/$soundName")
        event.add("sounds", sounds)
        root.add("imported.$soundName", event)
        Files.writeString(file, GsonBuilder().setPrettyPrinting().create().toJson(root))
    }

    private fun copyGltfDependencies(source: Path, targetDirectory: Path) {
        val json = JsonParser.parseString(Files.readString(source)).asJsonObject
        val uris = ArrayList<String>()
        for (section in listOf("buffers", "images")) {
            json.getAsJsonArray(section)?.forEach { element ->
                element.asJsonObject.get("uri")?.asString?.let { uris += it }
            }
        }
        for (uri in uris) {
            if (uri.startsWith("data:") || uri.contains("..")) continue
            val dependency = source.resolveSibling(uri)
            if (!Files.exists(dependency)) continue
            val target = targetDirectory.resolve(uri)
            Files.createDirectories(target.parent)
            Files.copy(dependency, target, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun enablePackAndReload() {
        val minecraft = Minecraft.getInstance()
        val repository = minecraft.resourcePackRepository
        repository.reload()
        if (PACK_ID !in repository.selectedIds) {
            repository.addPack(PACK_ID)
            minecraft.options.updateResourcePacks(repository)
        }
        AssetIndex.invalidate()
        minecraft.reloadResourcePacks()
    }
}
