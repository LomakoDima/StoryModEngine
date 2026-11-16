package com.dimalab.storymodengine.client.video

import com.dimalab.storymodengine.common.logging.EngineLog
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

sealed class VideoSource {

    abstract val key: String

    abstract val label: String

    class FilePath(val path: Path) : VideoSource() {
        override val key: String = "file:" + path.toAbsolutePath().normalize()
        override val label: String = path.fileName?.toString() ?: path.toString()
    }

    class Asset(val location: ResourceLocation) : VideoSource() {
        override val key: String = "asset:$location"
        override val label: String = location.toString()
    }

    override fun equals(other: Any?): Boolean = other is VideoSource && other.key == key

    override fun hashCode(): Int = key.hashCode()

    override fun toString(): String = label

    companion object {
        val EXTENSIONS = setOf("mp4", "m4v", "mov")

        fun parse(raw: String): VideoSource? {
            val text = raw.trim().removeSurrounding("\"")
            if (text.isEmpty()) return null
            val looksLikePath = text.startsWith("/") || text.startsWith("\\") || (text.length > 2 && text[1] == ':' && (text[2] == '/' || text[2] == '\\'))
            if (looksLikePath) {
                return try {
                    FilePath(Paths.get(text))
                } catch (e: Exception) {
                    null
                }
            }
            val location = ResourceLocation.tryParse(if (text.contains(':')) text else "storymodengine:$text") ?: return null
            return Asset(location)
        }

        fun isVideoPath(path: String): Boolean = path.substringAfterLast('.', "").lowercase() in EXTENSIONS
    }
}

class ResolvedSource(val path: Path, val size: Long, val cached: Boolean)

object VideoSources {

    private val lock = Any()

    fun cacheRoot(): Path = Minecraft.getInstance().gameDirectory.toPath().resolve("sme_cache")

    fun assetIds(): List<ResourceLocation> = try {
        Minecraft.getInstance().resourceManager.listResources("videos") { VideoSource.isVideoPath(it.path) }.keys.sortedBy { it.toString() }
    } catch (e: Exception) {
        emptyList()
    }

    fun resolve(source: VideoSource): ResolvedSource = when (source) {
        is VideoSource.FilePath -> {
            if (!Files.isRegularFile(source.path)) throw MediaException("файл не найден: ${source.path}")
            ResolvedSource(source.path, Files.size(source.path), false)
        }
        is VideoSource.Asset -> resolveAsset(source.location)
    }

    private fun resolveAsset(location: ResourceLocation): ResolvedSource {
        val resource = Minecraft.getInstance().resourceManager.getResource(location).orElse(null)
            ?: throw MediaException("ассет не найден: $location")
        directPath(resource.source(), location)?.let { path ->
            if (Files.isRegularFile(path)) return ResolvedSource(path, Files.size(path), false)
        }
        return extract(location, resource)
    }

    private fun directPath(pack: net.minecraft.server.packs.PackResources, location: ResourceLocation): Path? {
        val root = when (pack) {
            is net.minecraft.server.packs.PathPackResources ->
                (pack as com.dimalab.storymodengine.mixin.client.PathPackResourcesAccessor).`sme$root`()
            is net.minecraftforge.resource.PathPackResources -> pack.source
            else -> null
        } ?: return null
        if (root.fileSystem != java.nio.file.FileSystems.getDefault()) return null
        return root.resolve("assets").resolve(location.namespace).resolve(location.path)
    }

    private val extracted = HashMap<String, ResolvedSource>()

    fun invalidate() {
        synchronized(lock) { extracted.clear() }
    }

    private fun extract(location: ResourceLocation, resource: net.minecraft.server.packs.resources.Resource): ResolvedSource {
        val key = resource.sourcePackId() + "|" + location
        synchronized(lock) {
            extracted[key]?.let { if (Files.isRegularFile(it.path)) return it }
            val folder = cacheRoot().resolve("video")
            val digest = MessageDigest.getInstance("SHA-1").digest(key.toByteArray())
            val name = digest.joinToString("") { "%02x".format(it) } + "." + location.path.substringAfterLast('.', "mp4")
            val target = folder.resolve(name)
            Files.createDirectories(folder)
            val temporary = folder.resolve("$name.part")
            resource.open().use { input -> Files.copy(input, temporary, StandardCopyOption.REPLACE_EXISTING) }
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING)
            val resolved = ResolvedSource(target, Files.size(target), true)
            extracted[key] = resolved
            EngineLog.channel("Video").info("Video {} extracted from the pack to cache ({})", location, MediaInfo.formatSize(resolved.size))
            return resolved
        }
    }
}
