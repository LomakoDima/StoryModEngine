package com.dimalab.storymodengine.client.video.backend

import com.dimalab.storymodengine.common.StoryModEngine
import com.dimalab.storymodengine.common.logging.EngineLog
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.zip.ZipFile

internal object FfmpegNatives {

    class Extracted(val directory: Path, val source: Path, val files: Int)

    @Volatile
    private var configured = false

    @Synchronized
    fun configureJavacpp() {
        if (configured) return
        if (System.getProperty("org.bytedeco.javacpp.pathsFirst") == null) System.setProperty("org.bytedeco.javacpp.pathsFirst", "true")
        if (System.getProperty("org.bytedeco.javacpp.cachedir") == null) {
            val cache = javacppCacheDir()
            try {
                Files.createDirectories(cache)
                System.setProperty("org.bytedeco.javacpp.cachedir", cache.toString())
            } catch (e: Exception) {
                EngineLog.channel("Video").warn("Could not create the JavaCPP cache {}: {}", cache, e.toString())
            }
        }
        configured = true
    }

    fun platform(): String {
        configureJavacpp()
        return org.bytedeco.javacpp.Loader.getPlatform()
    }

    fun extract(platform: String): Extracted? {
        val prefix = "org/bytedeco/ffmpeg/$platform/"
        for (candidate in candidates()) {
            val found = try {
                ZipFile(candidate.toFile()).use { zip -> unpack(zip, prefix, platform, candidate) }
            } catch (e: Exception) {
                EngineLog.channel("Video").warn("Could not read {} while looking for FFmpeg: {}", candidate, e.toString())
                null
            }
            if (found != null) return found
        }
        return null
    }

    fun extractFrom(jar: Path, platform: String): Extracted? =
        ZipFile(jar.toFile()).use { zip -> unpack(zip, "org/bytedeco/ffmpeg/$platform/", platform, jar) }

    private fun unpack(zip: ZipFile, prefix: String, platform: String, source: Path): Extracted? {
        val entries = zip.entries().asSequence()
            .filter { !it.isDirectory && it.name.startsWith(prefix) && it.name.indexOf('/', prefix.length) < 0 }
            .filter { isNative(it.name.substring(prefix.length)) }
            .sortedBy { it.name }
            .toList()
        if (entries.isEmpty()) return null
        val digest = MessageDigest.getInstance("SHA-1")
        for (entry in entries) digest.update("${entry.name}|${entry.size}|${entry.crc};".toByteArray())
        val hash = digest.digest().joinToString("") { "%02x".format(it) }.take(10)
        val directory = cacheRoot().resolve("$platform-$hash")
        Files.createDirectories(directory)
        for (entry in entries) {
            val target = directory.resolve(entry.name.substring(prefix.length))
            if (Files.isRegularFile(target) && Files.size(target) == entry.size) continue
            val temp = Files.createTempFile(directory, "part-", ".tmp")
            try {
                zip.getInputStream(entry).use { input -> Files.copy(input, temp, StandardCopyOption.REPLACE_EXISTING) }
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING)
            } finally {
                Files.deleteIfExists(temp)
            }
        }
        return Extracted(directory, source, entries.size)
    }

    private fun isNative(name: String): Boolean =
        name.endsWith(".dll") || name.endsWith(".dylib") || name.endsWith(".so") || name.contains(".so.")

    private fun nativesRoot(): Path {
        val game = try {
            net.minecraftforge.fml.loading.FMLPaths.GAMEDIR.get()
        } catch (e: Throwable) {
            null
        } ?: Paths.get("").toAbsolutePath()
        return game.resolve("sme_cache").resolve("natives")
    }

    private fun cacheRoot(): Path = nativesRoot().resolve("ffmpeg")

    fun javacppCacheDir(): Path = nativesRoot().resolve("javacpp")

    private fun candidates(): List<Path> {
        val result = LinkedHashSet<Path>()
        fun add(value: String?) {
            if (value.isNullOrBlank()) return
            try {
                val path = Paths.get(value.trim())
                if (Files.isRegularFile(path) && path.fileName.toString().endsWith(".jar")) result.add(path.toAbsolutePath().normalize())
            } catch (e: Exception) {
                return
            }
        }
        try {
            val file = net.minecraftforge.fml.loading.FMLLoader.getLoadingModList()?.getModFileById(StoryModEngine.MODID)?.file?.filePath
            if (file != null) add(file.toString())
        } catch (e: Throwable) {
            Unit
        }
        try {
            FfmpegDownload.verified(platform())?.let { add(it.toString()) }
        } catch (e: Throwable) {
            Unit
        }
        System.getProperty("legacyClassPath.file")?.let { listing ->
            try {
                Files.readAllLines(Paths.get(listing)).forEach { add(it) }
            } catch (e: Exception) {
                Unit
            }
        }
        System.getProperty("legacyClassPath")?.split(File.pathSeparator)?.forEach { add(it) }
        System.getProperty("java.class.path")?.split(File.pathSeparator)?.forEach { add(it) }
        for (type in listOf(FfmpegNatives::class.java, org.bytedeco.javacpp.Loader::class.java)) {
            try {
                val location = type.protectionDomain?.codeSource?.location ?: continue
                if (location.protocol == "file") add(Paths.get(location.toURI()).toString())
            } catch (e: Throwable) {
                Unit
            }
        }
        return result.sortedByDescending { it.fileName.toString().contains("ffmpeg") }
    }
}
