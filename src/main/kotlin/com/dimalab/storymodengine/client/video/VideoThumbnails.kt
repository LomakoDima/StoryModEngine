package com.dimalab.storymodengine.client.video

import com.dimalab.storymodengine.common.logging.EngineLog
import com.mojang.blaze3d.platform.NativeImage
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.texture.DynamicTexture
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

object VideoThumbnails {

    private const val WIDTH = 320
    private const val HEIGHT = 180

    private class Entry(@Volatile var info: MediaInfo? = null, @Volatile var image: NativeImage? = null, @Volatile var failed: String? = null) {
        var texture: DynamicTexture? = null
    }

    private val entries = ConcurrentHashMap<String, Entry>()
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "SME Video Thumbnails").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
        }
    }

    fun textureId(source: VideoSource): Int? {
        val entry = request(source)
        entry.texture?.let { return it.id }
        val image = entry.image ?: return null
        entry.image = null
        val texture = DynamicTexture(image)
        texture.setFilter(true, false)
        entry.texture = texture
        return texture.id
    }

    fun info(source: VideoSource): MediaInfo? = request(source).info

    fun failure(source: VideoSource): String? = entries[source.key]?.failed

    fun invalidate() {
        val old = entries.values.toList()
        entries.clear()
        Minecraft.getInstance().execute {
            for (entry in old) {
                entry.texture?.close()
                entry.image?.close()
            }
        }
    }

    private fun request(source: VideoSource): Entry {
        entries[source.key]?.let { return it }
        val created = Entry()
        if (entries.putIfAbsent(source.key, created) != null) return entries[source.key]!!
        executor.execute { generate(source, created) }
        return created
    }

    private fun generate(source: VideoSource, entry: Entry) {
        try {
            val backend = MediaBackends.primary() ?: throw MediaException(MediaBackends.status())
            val resolved = VideoSources.resolve(source)
            val info = backend.probe(resolved, source.label)
            entry.info = info
            val cached = cacheFile(resolved)
            if (Files.isRegularFile(cached)) {
                entry.image = Files.newInputStream(cached).use { NativeImage.read(it) }
                return
            }
            val thumbnail = backend.thumbnail(resolved, info, info.duration * 0.1, WIDTH, HEIGHT) ?: return
            val image = NativeImage(NativeImage.Format.RGBA, thumbnail.width, thumbnail.height, false)
            for (y in 0 until thumbnail.height) {
                for (x in 0 until thumbnail.width) {
                    val i = (y * thumbnail.width + x) * 4
                    val r = thumbnail.rgba[i].toInt() and 0xFF
                    val g = thumbnail.rgba[i + 1].toInt() and 0xFF
                    val b = thumbnail.rgba[i + 2].toInt() and 0xFF
                    image.setPixelRGBA(x, y, (0xFF shl 24) or (b shl 16) or (g shl 8) or r)
                }
            }
            try {
                Files.createDirectories(cached.parent)
                image.writeToFile(cached)
            } catch (e: Exception) {
                EngineLog.channel("Video").warn("Миниатюра {} не сохранилась в кэш: {}", source, e.message)
            }
            entry.image = image
        } catch (e: Throwable) {
            entry.failed = e.message ?: e.toString()
        }
    }

    private fun cacheFile(resolved: ResolvedSource): Path {
        val key = resolved.path.toAbsolutePath().normalize().toString() + "|" + resolved.size + "|" + Files.getLastModifiedTime(resolved.path).toMillis()
        val digest = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        return VideoSources.cacheRoot().resolve("thumbnails").resolve("$digest.png")
    }
}
