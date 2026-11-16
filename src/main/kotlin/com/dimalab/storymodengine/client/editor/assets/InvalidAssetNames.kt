package com.dimalab.storymodengine.client.editor.assets

import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.ui.EditorNotifications
import com.dimalab.storymodengine.client.editor.ui.NoticeKind
import com.dimalab.storymodengine.common.logging.EngineLog
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile

object InvalidAssetNames {

    private val TOPS = listOf("assets", "data")

    @Volatile
    private var lastReported: Set<String> = emptySet()

    fun scan(root: Path): List<Path> {
        val result = ArrayList<Path>()
        for (top in TOPS) {
            val base = root.resolve(top)
            if (!base.isDirectory()) continue
            Files.walk(base).use { stream ->
                stream.filter { it.isRegularFile() }.forEach { file ->
                    if (!visible(base.relativize(file))) result.add(file)
                }
            }
        }
        return result.sorted()
    }

    fun visible(relative: Path): Boolean {
        if (relative.nameCount < 2) return true
        val namespace = relative.getName(0).toString()
        val path = relative.subpath(1, relative.nameCount).joinToString("/") { it.toString() }
        return ResourceLocation.isValidNamespace(namespace) && ResourceLocation.isValidPath(path)
    }

    fun suggestedName(segment: String): String = ImportRouting.sanitize(segment)

    fun fix(root: Path): Int {
        var renamed = 0
        val log = EngineLog.channel("Editor")
        val invalid = scan(root)
        val invalidSet = invalid.toSet()
        for (file in invalid) {
            val name = file.fileName.toString()
            if (name.endsWith(".mcmeta") && file.resolveSibling(name.removeSuffix(".mcmeta")) in invalidSet) continue
            val top = TOPS.map { root.resolve(it) }.firstOrNull { file.startsWith(it) } ?: continue
            val relative = top.relativize(file)
            val fixed = relative.map { segment ->
                val text = segment.toString()
                if (ResourceLocation.isValidPath(text) && text == text.lowercase()) text else suggestedName(text)
            }
            var target = top
            for (segment in fixed) target = target.resolve(segment)
            target = unique(target)
            try {
                Files.createDirectories(target.parent)
                Files.move(file, target, StandardCopyOption.ATOMIC_MOVE)
                renamed++
                log.info("Renamed {} -> {}", root.relativize(file), root.relativize(target))
                val meta = file.resolveSibling("$name.mcmeta")
                if (meta in invalidSet && Files.exists(meta)) {
                    Files.move(meta, target.resolveSibling(target.fileName.toString() + ".mcmeta"), StandardCopyOption.REPLACE_EXISTING)
                    renamed++
                }
            } catch (e: Exception) {
                log.warn("Could not rename {}: {}", root.relativize(file), e.toString())
            }
        }
        removeEmptyDirectories(root)
        lastReported = emptySet()
        return renamed
    }

    fun checkProject() {
        val root = try {
            ProjectPack.directory()
        } catch (e: Throwable) {
            return
        }
        if (!root.isDirectory()) return
        val invalid = try {
            scan(root)
        } catch (e: Exception) {
            EngineLog.channel("Editor").warn("Could not scan the project for invalid file names: {}", e.toString())
            return
        }
        val names = invalid.map { root.relativize(it).joinToString("/") { part -> part.toString() } }.toSet()
        if (names.isEmpty() || names == lastReported) {
            if (names.isEmpty()) lastReported = emptySet()
            return
        }
        lastReported = names
        EngineLog.channel("Editor").warn("Minecraft ignores {} project file(s) with invalid names: {}", names.size, names.take(10).joinToString(", "))
        Minecraft.getInstance().execute {
            EditorNotifications.action(
                NoticeKind.WARNING,
                "Игра не видит файлов: ${names.size}",
                "В именах заглавные буквы, пробелы или другие недопустимые символы: " +
                    names.take(3).joinToString(", ") { it.substringAfterLast('/') } +
                    (if (names.size > 3) " и ещё ${names.size - 3}" else "") +
                    ". Переименовать их в нижний регистр с «_»? Ссылки на старые имена нужно будет поправить.",
                "Исправить имена",
                durationMillis = 15_000L,
            ) {
                val count = fix(root)
                EditorNotifications.success("Переименовано файлов: $count", "Ресурсы перезагрузятся, и игра их увидит")
                AssetIndex.invalidate()
                Minecraft.getInstance().reloadResourcePacks()
            }
        }
    }

    private fun unique(target: Path): Path {
        if (!Files.exists(target)) return target
        val name = target.fileName.toString()
        val dot = name.indexOf('.').let { if (it <= 0) name.length else it }
        val base = name.substring(0, dot)
        val extension = name.substring(dot)
        var index = 2
        var candidate = target.resolveSibling("${base}_$index$extension")
        while (Files.exists(candidate)) {
            index++
            candidate = target.resolveSibling("${base}_$index$extension")
        }
        return candidate
    }

    private fun removeEmptyDirectories(root: Path) {
        for (top in TOPS) {
            val base = root.resolve(top)
            if (!base.isDirectory()) continue
            Files.walk(base).use { stream -> stream.filter { it.isDirectory() && it != base }.sorted(Comparator.reverseOrder()).toList() }
                .forEach { directory ->
                    try {
                        Files.list(directory).use { entries -> if (!entries.findAny().isPresent) Files.delete(directory) }
                    } catch (e: Exception) {
                        Unit
                    }
                }
        }
    }
}
