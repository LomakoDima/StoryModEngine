package com.dimalab.storymodengine.client.video.backend

import com.dimalab.storymodengine.client.video.VideoSettings
import com.dimalab.storymodengine.common.logging.EngineLog
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

object FfmpegRuntime {

    enum class State { UNLOADED, LOADING, DOWNLOADING, READY, FAILED }

    private const val RETRY_AFTER_MS = 60_000L

    @Volatile
    var state = State.UNLOADED
        private set

    @Volatile
    var failure: String? = null
        private set

    @Volatile
    var version: String = ""
        private set

    @Volatile
    var platform: String = ""
        private set

    @Volatile
    private var retryable = false

    @Volatile
    private var failedAt = 0L

    private var future: CompletableFuture<Boolean>? = null

    @Synchronized
    fun preload(): CompletableFuture<Boolean> {
        future?.let { existing ->
            if (state != State.FAILED || !retryable || System.currentTimeMillis() - failedAt < RETRY_AFTER_MS) return existing
        }
        state = State.LOADING
        failure = null
        val created = CompletableFuture<Boolean>()
        future = created
        val thread = Thread({
            created.complete(load())
        }, "SME Video Init")
        thread.isDaemon = true
        thread.priority = Thread.NORM_PRIORITY - 1
        thread.start()
        return created
    }

    fun preloadIfInstalled() {
        val thread = Thread({
            val installed = try {
                FfmpegNatives.extract(FfmpegNatives.platform()) != null
            } catch (e: Throwable) {
                false
            }
            if (installed) preload()
        }, "SME Video Probe")
        thread.isDaemon = true
        thread.priority = Thread.NORM_PRIORITY - 1
        thread.start()
    }

    @Synchronized
    fun retry(): CompletableFuture<Boolean> {
        if (state == State.FAILED) failedAt = 0L
        return preload()
    }

    fun ensure(timeoutSeconds: Long = 60): Boolean {
        if (state == State.READY) return true
        return try {
            preload().get(timeoutSeconds, TimeUnit.SECONDS)
        } catch (e: Exception) {
            false
        }
    }

    fun describe(): String = when (state) {
        State.UNLOADED -> "декодер ещё не загружался"
        State.LOADING -> "декодер загружается"
        State.DOWNLOADING -> "скачивание FFmpeg ${megabytes(FfmpegDownload.downloaded)} / ${megabytes(FfmpegDownload.total)} МБ"
        State.READY -> "FFmpeg $version ($platform)"
        State.FAILED -> "декодер недоступен: ${failure ?: "неизвестная ошибка"}"
    }

    private fun megabytes(bytes: Long): String = "%.1f".format(bytes / 1_048_576.0)

    @Volatile
    var nativesFrom: String = ""
        private set

    private val LIBRARIES get() = listOf(
        org.bytedeco.ffmpeg.global.avutil::class.java,
        org.bytedeco.ffmpeg.global.swresample::class.java,
        org.bytedeco.ffmpeg.global.swscale::class.java,
        org.bytedeco.ffmpeg.global.avcodec::class.java,
        org.bytedeco.ffmpeg.global.avformat::class.java,
        org.bytedeco.ffmpeg.global.avfilter::class.java,
    )

    private const val PRELOAD_PATH = "org.bytedeco.javacpp.platform.preloadpath"

    private fun prependProperty(key: String, directory: String) {
        val current = System.getProperty(key).orEmpty()
        if (current.split(java.io.File.pathSeparator).any { it == directory }) return
        System.setProperty(key, if (current.isEmpty()) directory else directory + java.io.File.pathSeparator + current)
    }

    private fun locate(): FfmpegNatives.Extracted {
        FfmpegNatives.extract(platform)?.let { return it }
        if (!FfmpegDownload.supported(platform)) {
            throw FfmpegDownload.DownloadException("FFmpeg is not available for platform $platform")
        }
        if (!VideoSettings.autoDownloadFfmpeg) {
            throw FfmpegDownload.DownloadException("FFmpeg is not installed and automatic download is disabled in the engine settings")
        }
        state = State.DOWNLOADING
        val jar = FfmpegDownload.fetch(platform)
        state = State.LOADING
        return FfmpegNatives.extractFrom(jar, platform)
            ?: throw FfmpegDownload.DownloadException("The downloaded FFmpeg archive has no native libraries for $platform")
    }

    private fun load(): Boolean {
        val started = System.nanoTime()
        val log = EngineLog.channel("Video")
        return try {
            platform = FfmpegNatives.platform()
            val extracted = locate()
            val directory = extracted.directory.toString()
            prependProperty(PRELOAD_PATH, directory)
            prependProperty("java.library.path", directory)
            org.bytedeco.javacpp.Loader.loadProperties(true)
            nativesFrom = "${extracted.source.fileName} -> ${extracted.directory}"
            log.info("FFmpeg native libraries: {} files from {} into {}", extracted.files, extracted.source, extracted.directory)
            val loaded = LIBRARIES.map { org.bytedeco.javacpp.Loader.load(it) }
            log.info("FFmpeg loaded from {}", loaded.firstOrNull() ?: "?")
            org.bytedeco.ffmpeg.global.avutil.av_log_set_level(org.bytedeco.ffmpeg.global.avutil.AV_LOG_QUIET)
            version = org.bytedeco.ffmpeg.global.avutil.av_version_info().string
            retryable = false
            state = State.READY
            log.info("Video decoder ready: FFmpeg {} ({}), loaded in {} ms", version, platform, (System.nanoTime() - started) / 1_000_000)
            true
        } catch (e: Throwable) {
            retryable = e is java.io.IOException
            failure = when (e) {
                is FfmpegDownload.DownloadException -> e.message
                is java.io.IOException -> "FFmpeg download failed: ${e.message ?: e.toString()}"
                is UnsatisfiedLinkError -> "FFmpeg native libraries failed to load for ${platform.ifEmpty { "?" }}: ${e.message}"
                is NoClassDefFoundError -> "JavaCPP/FFmpeg libraries are missing from the build: ${e.message}"
                else -> e.message ?: e.toString()
            }
            failedAt = System.currentTimeMillis()
            state = State.FAILED
            if (retryable) log.warn("Video decoder unavailable: {}", failure) else log.error("Video decoder failed to load: $failure", e)
            false
        }
    }
}
