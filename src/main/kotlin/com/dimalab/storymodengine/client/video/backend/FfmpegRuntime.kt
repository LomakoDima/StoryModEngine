package com.dimalab.storymodengine.client.video.backend

import com.dimalab.storymodengine.common.logging.EngineLog
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

object FfmpegRuntime {

    enum class State { UNLOADED, LOADING, READY, FAILED }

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

    private var future: CompletableFuture<Boolean>? = null

    @Synchronized
    fun preload(): CompletableFuture<Boolean> {
        future?.let { return it }
        state = State.LOADING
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

    fun ensure(timeoutSeconds: Long = 60): Boolean {
        if (state == State.READY) return true
        if (state == State.FAILED) return false
        return try {
            preload().get(timeoutSeconds, TimeUnit.SECONDS)
        } catch (e: Exception) {
            false
        }
    }

    fun describe(): String = when (state) {
        State.UNLOADED -> "декодер ещё не загружался"
        State.LOADING -> "декодер загружается"
        State.READY -> "FFmpeg $version ($platform)"
        State.FAILED -> "декодер недоступен: ${failure ?: "неизвестная ошибка"}"
    }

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

    private fun load(): Boolean {
        val started = System.nanoTime()
        val log = EngineLog.channel("Video")
        return try {
            if (System.getProperty("org.bytedeco.javacpp.pathsFirst") == null) System.setProperty("org.bytedeco.javacpp.pathsFirst", "true")
            platform = org.bytedeco.javacpp.Loader.getPlatform()
            val extracted = FfmpegNatives.extract(platform)
            if (extracted != null) {
                val directory = extracted.directory.toString()
                prependProperty(PRELOAD_PATH, directory)
                prependProperty("java.library.path", directory)
                org.bytedeco.javacpp.Loader.loadProperties(true)
                nativesFrom = "${extracted.source.fileName} → ${extracted.directory}"
                log.info("Нативные библиотеки FFmpeg: {} файлов из {} в {}", extracted.files, extracted.source, extracted.directory)
                val loaded = LIBRARIES.map { org.bytedeco.javacpp.Loader.load(it) }
                log.info("FFmpeg загружен из {}", loaded.firstOrNull() ?: "?")
            } else {
                nativesFrom = "ресурсы JavaCPP"
                log.warn("Нативные библиотеки FFmpeg для {} не найдены в jar-файлах, пробую стандартный загрузчик JavaCPP", platform)
                for (library in LIBRARIES) org.bytedeco.javacpp.Loader.load(library)
            }
            org.bytedeco.ffmpeg.global.avutil.av_log_set_level(org.bytedeco.ffmpeg.global.avutil.AV_LOG_QUIET)
            version = org.bytedeco.ffmpeg.global.avutil.av_version_info().string
            state = State.READY
            log.info("Видеодекодер готов: FFmpeg {} ({}), загрузка {} мс", version, platform, (System.nanoTime() - started) / 1_000_000)
            true
        } catch (e: Throwable) {
            failure = when (e) {
                is UnsatisfiedLinkError -> "не загрузились нативные библиотеки FFmpeg для ${platform.ifEmpty { "?" }}: ${e.message}"
                is NoClassDefFoundError -> "библиотеки JavaCPP/FFmpeg не найдены в сборке: ${e.message}"
                else -> e.message ?: e.toString()
            }
            state = State.FAILED
            log.error("Видеодекодер не загрузился: $failure", e)
            false
        }
    }
}
