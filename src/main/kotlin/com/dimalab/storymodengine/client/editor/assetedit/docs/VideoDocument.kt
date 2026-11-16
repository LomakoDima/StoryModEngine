package com.dimalab.storymodengine.client.editor.assetedit.docs

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.AssetDocument
import com.dimalab.storymodengine.client.editor.assetedit.AssetProperty
import com.dimalab.storymodengine.client.editor.assets.AssetEntry
import com.dimalab.storymodengine.client.video.MediaBackends
import com.dimalab.storymodengine.client.video.MediaException
import com.dimalab.storymodengine.client.video.MediaInfo
import com.dimalab.storymodengine.client.video.VideoOptions
import com.dimalab.storymodengine.client.video.VideoPlayer
import com.dimalab.storymodengine.client.video.VideoPlayers
import com.dimalab.storymodengine.client.video.VideoSource
import com.dimalab.storymodengine.client.video.VideoSources
import com.dimalab.storymodengine.client.video.backend.FfmpegRuntime
import net.minecraft.client.Minecraft
import java.util.Locale
import java.util.concurrent.CompletableFuture

class VideoDocument(entry: AssetEntry) : AssetDocument(entry) {

    val source = VideoSource.Asset(entry.id)

    var media by mutableStateOf<MediaInfo?>(null)
        private set

    var probeError by mutableStateOf<String?>(null)
        private set

    var packId = ""
        private set

    private var player: VideoPlayer? = null
    private var probeToken = 0

    fun player(): VideoPlayer {
        val current = player
        if (current != null && current.state != VideoPlayer.State.CLOSED) return current
        val created = VideoPlayers.create(source, VideoOptions(owner = VideoPlayers.OWNER_EDITOR, pauseWithGame = false))
        player = created
        return created
    }

    override fun read() {
        player?.close()
        player = null
        media = null
        probeError = null
        packId = Minecraft.getInstance().resourceManager.getResource(entry.id).map { it.sourcePackId() }.orElse("?")
        val token = ++probeToken
        CompletableFuture.supplyAsync({
            val backend = MediaBackends.primary() ?: throw MediaException(MediaBackends.status())
            backend.probe(VideoSources.resolve(source), source.label)
        }, com.dimalab.storymodengine.client.EditorBackground.EXECUTOR).whenComplete { result, error ->
            Minecraft.getInstance().execute {
                if (token != probeToken) return@execute
                if (error != null) {
                    probeError = (error.cause ?: error).message ?: error.toString()
                } else {
                    media = result
                }
                touch()
            }
        }
    }

    override fun properties(): List<AssetProperty> = emptyList()

    override fun info(): List<Pair<String, String>> {
        val lines = ArrayList<Pair<String, String>>()
        val info = media
        if (info == null) {
            lines += "Состояние" to (probeError?.let { "ошибка: $it" } ?: "чтение…")
            lines += "Декодер" to FfmpegRuntime.describe()
            lines += "Пак" to packId
            return lines
        }
        lines += "Длительность" to MediaInfo.formatTime(info.duration, true)
        lines += "Контейнер" to (info.container.substringBefore(',').uppercase(Locale.ROOT).let { if (it == "MOV") "MP4 / MOV" else it })
        lines += "Размер файла" to MediaInfo.formatSize(info.fileSize)
        lines += "Общий битрейт" to MediaInfo.formatBitRate(info.bitRate)
        val video = info.video
        if (video != null) {
            lines += "Разрешение" to "${video.width}×${video.height}" +
                if (video.displayWidth != video.width) " (показ ${video.displayWidth}×${video.displayHeight})" else ""
            lines += "Соотношение сторон" to aspectLabel(video.displayWidth, video.displayHeight, video.rotation)
            lines += "Кадров в секунду" to MediaInfo.formatFps(video.fps)
            lines += "Видеокодек" to video.codecName + (video.profile?.let { " · $it" } ?: "") + (if (video.level > 0) " · уровень ${video.level / 10.0}" else "")
            lines += "Пиксели" to video.pixelFormat
            lines += "Цвет" to "${video.colorSpace}, ${video.colorRange}"
            if (video.rotation != 0) lines += "Поворот" to "${video.rotation}°"
            lines += "Битрейт видео" to MediaInfo.formatBitRate(video.bitRate)
            if (video.frameCount > 0) lines += "Кадров" to video.frameCount.toString()
        } else {
            lines += "Видео" to "нет видеодорожки"
        }
        val audio = info.audio
        if (audio != null) {
            lines += "Аудиокодек" to audio.codecName + (audio.profile?.let { " · $it" } ?: "")
            lines += "Аудио" to "${audio.sampleRate} Гц · ${audio.layout} (${audio.channels} кан.)"
            lines += "Битрейт звука" to MediaInfo.formatBitRate(audio.bitRate)
        } else {
            lines += "Аудио" to "нет звуковой дорожки"
        }
        lines += "Пак" to packId
        return lines
    }

    private fun aspectLabel(width: Int, height: Int, rotation: Int): String {
        val w = if (rotation == 90 || rotation == 270) height else width
        val h = if (rotation == 90 || rotation == 270) width else height
        val divisor = gcd(w, h).coerceAtLeast(1)
        return "${w / divisor}:${h / divisor}" + String.format(Locale.ROOT, " (%.3f)", w.toDouble() / h.coerceAtLeast(1))
    }

    private fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)

    override fun dispose() {
        probeToken++
        player?.close()
        player = null
    }
}
