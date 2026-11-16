package com.dimalab.storymodengine.client.editor.assets

import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.ui.EditorNotifications
import com.dimalab.storymodengine.common.logging.EngineLog
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraft.Util
import net.minecraft.resources.ResourceLocation
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Locale
import kotlin.io.path.extension
import kotlin.io.path.isDirectory
import kotlin.io.path.nameWithoutExtension

data class ImportTarget(val top: String, val namespace: String, val directory: String)

object ImportRouting {

    private val JSON_AREAS = listOf("sme_vfx", "sme_postfx", "sme_layouts", "sme_prefabs", "lang", "models", "blockstates", "particles", "font", "atlases")

    fun folderLocation(folderKey: String): Pair<String, String>? {
        if (folderKey.startsWith("ns:")) {
            val rest = folderKey.removePrefix("ns:")
            val namespace = rest.substringBefore('/')
            val path = if (rest.contains('/')) rest.substringAfter('/') else ""
            return namespace to path
        }
        val parts = folderKey.split('/')
        if (parts.size < 2) return null
        val namespace = parts[1]
        val sub = parts.drop(2).joinToString("/")
        val base = when (parts[0]) {
            AssetIndex.SCRIPTS_KEY -> "data:storymodengine/stories"
            "cutscenes" -> "data:storymodengine/cutscenes"
            "replays" -> "replays"
            "videos" -> "videos"
            "vfx" -> "sme_vfx"
            else -> return null
        }
        return namespace to (if (sub.isEmpty()) base else "$base/$sub")
    }

    fun route(folderKey: String, fileName: String, defaultNamespace: String): ImportTarget? {
        val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val location = folderLocation(folderKey)
        val namespace = location?.first ?: defaultNamespace
        val folder = location?.second ?: ""
        val dataFolder = folder.startsWith("data:")
        val folderPath = folder.removePrefix("data:")
        fun assets(defaultDir: String, accepts: (String) -> Boolean) =
            ImportTarget("assets", namespace, if (!dataFolder && accepts(folderPath)) folderPath else defaultDir)
        fun data(defaultDir: String, accepts: (String) -> Boolean) =
            ImportTarget("data", namespace, if (dataFolder && accepts(folderPath)) folderPath else defaultDir)
        return when (extension) {
            "png" -> assets("textures/imported") { it.startsWith("textures") }
            "ogg" -> assets("sounds/imported") { it.startsWith("sounds") }
            "glb", "gltf" -> assets("storymodengine/models") { it.startsWith("storymodengine/models") }
            "mp4", "m4v", "mov" -> assets("videos") { it.startsWith("videos") }
            "ttf", "otf" -> assets("fonts") { it.startsWith("fonts") || it.startsWith("font") }
            "smevfx" -> assets("sme_vfx") { it.startsWith("sme_vfx") }
            "smereplay" -> assets("replays") { it.startsWith("replays") }
            "sme" -> data("storymodengine/stories") { it.startsWith("storymodengine/stories") }
            "smecutscene" -> data("storymodengine/cutscenes") { it.startsWith("storymodengine/cutscenes") }
            "nbt" -> data("structures") { it.startsWith("structures") }
            "json" -> if (!dataFolder && JSON_AREAS.any { folderPath == it || folderPath.startsWith("$it/") }) ImportTarget("assets", namespace, folderPath) else null
            else -> null
        }
    }

    fun sanitize(name: String): String {
        val cleaned = name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9_.-]"), "_").trim('_')
        return cleaned.ifEmpty { "asset" }
    }
}

object AssetImport {

    const val PACK_NAME = ProjectPack.NAME

    fun packDirectory(): Path = ProjectPack.directory()

    fun openPackFolder() {
        Util.getPlatform().openFile(ProjectPack.ensure().toFile())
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

    fun import(paths: List<Path>, folderKey: String = ContentBrowserNavigation.dropTarget()) {
        val files = paths.flatMap { path ->
            if (path.isDirectory()) Files.walk(path).use { stream -> stream.filter { !it.isDirectory() }.toList() } else listOf(path)
        }
        if (files.isEmpty()) return
        val log = EngineLog.channel("Editor")
        val root = try {
            ProjectPack.ensure()
        } catch (e: Exception) {
            log.error("Could not create resource pack '$PACK_NAME'", e)
            return
        }
        val defaultNamespace = com.dimalab.storymodengine.client.editor.settings.EditorSettings.projectNamespace
        val imported = ArrayList<Path>()
        val skipped = ArrayList<String>()
        var reveal: ResourceLocation? = null
        for (file in files) {
            val extension = file.extension.lowercase(Locale.ROOT)
            if (extension == "mcmeta" || extension == "bin") continue
            val target = ImportRouting.route(folderKey, file.fileName.toString(), defaultNamespace)
            if (target == null) {
                skipped += file.fileName.toString()
                continue
            }
            try {
                val directory = Files.createDirectories(root.resolve(target.top).resolve(target.namespace).resolve(target.directory))
                val copied = uniqueTarget(directory, ImportRouting.sanitize(file.nameWithoutExtension), extension)
                Files.copy(file, copied, StandardCopyOption.REPLACE_EXISTING)
                imported.add(copied)
                if (extension == "png") {
                    val meta = file.resolveSibling(file.fileName.toString() + ".mcmeta")
                    if (Files.exists(meta)) {
                        val metaTarget = copied.resolveSibling(copied.fileName.toString() + ".mcmeta")
                        Files.copy(meta, metaTarget, StandardCopyOption.REPLACE_EXISTING)
                        imported.add(metaTarget)
                    }
                }
                if (extension == "gltf") imported.addAll(copyGltfDependencies(file, copied, directory))
                if (extension == "ogg") imported.addAll(registerSound(root.resolve("assets").resolve(target.namespace), target, copied))
                if (reveal == null) {
                    val relative = root.resolve(target.top).resolve(target.namespace).relativize(copied).joinToString("/") { it.toString() }
                    reveal = ResourceLocation.tryParse(target.namespace + ":" + relative)
                }
            } catch (e: Exception) {
                log.error("Could not import ${file.fileName}", e)
            }
        }
        if (skipped.isNotEmpty()) {
            log.warn("Not supported: {}", skipped.joinToString(", "))
            EditorNotifications.warning("Пропущено: ${skipped.size}", skipped.joinToString(limit = 4))
        }
        if (imported.isEmpty()) return
        for (path in imported) {
            com.dimalab.storymodengine.client.runtime.SmeProjectWatcher.toChange(root, path, false)?.let {
                com.dimalab.storymodengine.common.runtime.SmeRuntime.notify(it)
            }
        }
        AssetIndex.invalidate()
        AssetIndex.ensureBuilt()
        reveal?.let { ContentBrowserNavigation.revealWhenIndexed(it) }
        val main = imported.count { !it.fileName.toString().endsWith(".mcmeta") && it.fileName.toString() != "sounds.json" }
        EditorNotifications.success("Импортировано: $main", "без перезагрузки — применяется на лету")
    }

    private fun registerSound(assets: Path, target: ImportTarget, copied: Path): List<Path> {
        val file = assets.resolve("sounds.json")
        val root = if (Files.exists(file)) JsonParser.parseString(Files.readString(file)).asJsonObject else JsonObject()
        val relative = target.directory.removePrefix("sounds").trim('/')
        val soundName = copied.fileName.toString().removeSuffix(".ogg")
        val soundPath = if (relative.isEmpty()) soundName else "$relative/$soundName"
        val event = JsonObject()
        val sounds = JsonArray()
        sounds.add("${target.namespace}:$soundPath")
        event.add("sounds", sounds)
        root.add(soundPath.replace('/', '.'), event)
        Files.writeString(file, GsonBuilder().setPrettyPrinting().create().toJson(root))
        return listOf(file)
    }

    private fun copyGltfDependencies(source: Path, copiedGltf: Path, targetDirectory: Path): List<Path> {
        val json = JsonParser.parseString(Files.readString(source)).asJsonObject
        val copied = ArrayList<Path>()
        var rewritten = false
        for (section in listOf("buffers", "images")) {
            json.getAsJsonArray(section)?.forEach { element ->
                val entry = element.asJsonObject
                val uri = entry.get("uri")?.asString ?: return@forEach
                if (uri.startsWith("data:")) return@forEach
                val decoded = try {
                    java.net.URLDecoder.decode(uri.replace("+", "%2B"), Charsets.UTF_8)
                } catch (e: IllegalArgumentException) {
                    uri
                }
                if (decoded.contains("..")) return@forEach
                val dependency = source.resolveSibling(decoded)
                if (!Files.exists(dependency)) return@forEach
                val cleaned = decoded.replace('\\', '/').split('/').filter { it.isNotEmpty() }.joinToString("/") { ImportRouting.sanitize(it) }
                val target = targetDirectory.resolve(cleaned)
                Files.createDirectories(target.parent)
                Files.copy(dependency, target, StandardCopyOption.REPLACE_EXISTING)
                copied.add(target)
                if (cleaned != uri) {
                    entry.addProperty("uri", cleaned)
                    rewritten = true
                }
            }
        }
        if (rewritten) Files.writeString(copiedGltf, json.toString())
        return copied
    }
}
