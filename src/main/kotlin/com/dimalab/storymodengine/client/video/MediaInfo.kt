package com.dimalab.storymodengine.client.video

import java.util.Locale

class VideoTrackInfo(
    val codec: String,
    val codecName: String,
    val profile: String?,
    val level: Int,
    val width: Int,
    val height: Int,
    val displayWidth: Int,
    val displayHeight: Int,
    val fps: Double,
    val pixelFormat: String,
    val colorSpace: String,
    val colorRange: String,
    val rotation: Int,
    val bitRate: Long,
    val frameCount: Long,
)

class AudioTrackInfo(
    val codec: String,
    val codecName: String,
    val profile: String?,
    val sampleRate: Int,
    val channels: Int,
    val layout: String,
    val bitRate: Long,
)

class MediaInfo(
    val source: String,
    val container: String,
    val duration: Double,
    val bitRate: Long,
    val fileSize: Long,
    val video: VideoTrackInfo?,
    val audio: AudioTrackInfo?,
) {
    val aspect: Float
        get() = video?.let { it.displayWidth.toFloat() / it.displayHeight.coerceAtLeast(1) } ?: (16f / 9f)

    fun summary(): String = buildString {
        append(formatTime(duration))
        video?.let { append(" · ").append(it.displayWidth).append('×').append(it.displayHeight).append(" · ").append(formatFps(it.fps)).append(" fps · ").append(it.codecName) }
        audio?.let { append(" · ").append(it.codecName).append(' ').append(it.sampleRate / 1000.0).append(" кГц") }
    }

    companion object {
        fun formatTime(seconds: Double, fraction: Boolean = false): String {
            val safe = if (seconds.isFinite()) seconds.coerceAtLeast(0.0) else 0.0
            val total = safe.toLong()
            val hours = total / 3600
            val minutes = (total / 60) % 60
            val secs = total % 60
            val base = if (hours > 0) String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, secs) else String.format(Locale.ROOT, "%d:%02d", minutes, secs)
            if (!fraction) return base
            val hundredths = ((safe - total) * 100).toInt().coerceIn(0, 99)
            return base + String.format(Locale.ROOT, ".%02d", hundredths)
        }

        fun formatFps(fps: Double): String =
            if (fps <= 0.0) "?" else String.format(Locale.ROOT, if (kotlin.math.abs(fps - Math.round(fps)) < 0.005) "%.0f" else "%.3f", fps)

        fun formatBitRate(bits: Long): String = when {
            bits <= 0 -> "—"
            bits >= 1_000_000 -> String.format(Locale.ROOT, "%.1f Мбит/с", bits / 1_000_000.0)
            else -> String.format(Locale.ROOT, "%d кбит/с", bits / 1000)
        }

        fun formatSize(bytes: Long): String = when {
            bytes <= 0 -> "—"
            bytes >= 1L shl 30 -> String.format(Locale.ROOT, "%.2f ГБ", bytes / (1L shl 30).toDouble())
            bytes >= 1L shl 20 -> String.format(Locale.ROOT, "%.1f МБ", bytes / (1L shl 20).toDouble())
            else -> String.format(Locale.ROOT, "%d КБ", bytes / 1024)
        }
    }
}

class MediaException(message: String) : RuntimeException(message)
