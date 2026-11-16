package com.dimalab.storymodengine.client.video.backend

import com.dimalab.storymodengine.common.logging.EngineLog
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

internal object FfmpegDownload {

    class Artifact(val platform: String, val file: String, val url: String, val sha256: String, val size: Long)

    class DownloadException(message: String) : IOException(message)

    private const val INDEX = "/assets/storymodengine/ffmpeg_natives.json"

    @Volatile
    var downloaded = 0L
        private set

    @Volatile
    var total = 0L
        private set

    private val index: JsonObject? by lazy {
        try {
            FfmpegDownload::class.java.getResourceAsStream(INDEX)?.use { stream ->
                JsonParser.parseString(String(stream.readAllBytes(), Charsets.UTF_8)).asJsonObject
            }
        } catch (e: Exception) {
            EngineLog.channel("Video").warn("Could not read the FFmpeg download index: {}", e.toString())
            null
        }
    }

    fun artifact(platform: String): Artifact? {
        val platforms = index?.getAsJsonObject("platforms") ?: return null
        val entry = platforms.getAsJsonObject(platform) ?: return null
        return Artifact(
            platform,
            entry.get("file").asString,
            entry.get("url").asString,
            entry.get("sha256").asString.lowercase(),
            entry.get("size").asLong,
        )
    }

    fun supported(platform: String): Boolean = artifact(platform) != null

    fun directory(): Path {
        val game = try {
            net.minecraftforge.fml.loading.FMLPaths.GAMEDIR.get()
        } catch (e: Throwable) {
            null
        } ?: Paths.get("").toAbsolutePath()
        return game.resolve("sme_cache").resolve("natives").resolve("ffmpeg").resolve("download")
    }

    fun cached(platform: String): Path? {
        val artifact = artifact(platform) ?: return null
        val target = directory().resolve(artifact.file)
        if (!Files.isRegularFile(target)) return null
        if (Files.size(target) != artifact.size) return null
        return target
    }

    fun verified(platform: String): Path? {
        val artifact = artifact(platform) ?: return null
        val target = cached(platform) ?: return null
        return if (sha256(target) == artifact.sha256) target else null
    }

    fun fetch(platform: String): Path {
        val artifact = artifact(platform) ?: throw DownloadException("FFmpeg is not available for platform $platform")
        verified(platform)?.let { return it }
        val log = EngineLog.channel("Video")
        val directory = directory()
        Files.createDirectories(directory)
        val target = directory.resolve(artifact.file)
        val part = directory.resolve(artifact.file + ".part")
        downloaded = 0L
        total = artifact.size
        log.info("Downloading FFmpeg for {} from {} ({} bytes)", platform, artifact.url, artifact.size)
        val started = System.nanoTime()
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            val connection = URI(artifact.url).toURL().openConnection() as HttpURLConnection
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "StoryModEngine")
            try {
                val code = connection.responseCode
                if (code != 200) throw DownloadException("FFmpeg download failed: HTTP $code")
                connection.inputStream.use { input ->
                    Files.newOutputStream(part).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read
                            if (downloaded > artifact.size) throw DownloadException("FFmpeg download is larger than expected")
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            if (downloaded != artifact.size || hash != artifact.sha256) {
                throw DownloadException("FFmpeg download is corrupted (size $downloaded of ${artifact.size}, checksum mismatch)")
            }
            Files.move(part, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            log.info("FFmpeg for {} downloaded in {} ms", platform, (System.nanoTime() - started) / 1_000_000)
            return target
        } finally {
            Files.deleteIfExists(part)
        }
    }

    private fun sha256(path: Path): String {
        val digest = MessageDigest.getInstance("SHA-256")
        Files.newInputStream(path).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
