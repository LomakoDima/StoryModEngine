package com.dimalab.storymodengine.client.render

import com.dimalab.storymodengine.client.video.VideoSource
import com.dimalab.storymodengine.client.video.VideoSources
import com.dimalab.storymodengine.client.video.backend.FfmpegAudioDecode
import com.dimalab.storymodengine.common.logging.EngineLog
import net.minecraft.resources.ResourceLocation
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class CapturedSound(
    @JvmField val time: Double,
    @JvmField val path: ResourceLocation,
    @JvmField val gain: Float,
    @JvmField val pitch: Float,
    @JvmField val x: Double,
    @JvmField val y: Double,
    @JvmField val z: Double,
    @JvmField val relative: Boolean,
    @JvmField val linear: Boolean,
    @JvmField val maxDistance: Float,
)

class CameraSample(
    @JvmField val time: Double,
    @JvmField val x: Double,
    @JvmField val y: Double,
    @JvmField val z: Double,
    @JvmField val yaw: Float,
)

class VideoAudio(
    @JvmField val source: String,
    @JvmField val start: Double,
    @JvmField val offset: Double,
    @JvmField val duration: Double,
    @JvmField val volume: Float,
    @JvmField val fadeIn: Double,
    @JvmField val fadeOut: Double,
)

object AudioMixdown {

    const val RATE = 48000

    fun mix(duration: Double, sounds: List<CapturedSound>, camera: List<CameraSample>, videos: List<VideoAudio>, progress: (Float) -> Unit): FloatArray {
        val frames = (duration * RATE).toInt().coerceAtLeast(1)
        val out = FloatArray(frames * 2)
        val cache = HashMap<ResourceLocation, FloatArray?>()
        for ((index, sound) in sounds.withIndex()) {
            progress(index / (sounds.size + videos.size).coerceAtLeast(1).toFloat())
            val pcm = cache.getOrPut(sound.path) { decodeResource(sound.path) } ?: continue
            var left = sound.gain
            var right = sound.gain
            if (!sound.relative) {
                val cam = cameraAt(camera, sound.time)
                if (cam != null) {
                    val dx = sound.x - cam.x
                    val dy = sound.y - cam.y
                    val dz = sound.z - cam.z
                    val distance = sqrt(dx * dx + dy * dy + dz * dz)
                    if (sound.linear && sound.maxDistance > 0f) {
                        val attenuation = (1.0 - distance / sound.maxDistance).coerceIn(0.0, 1.0).toFloat()
                        left *= attenuation
                        right *= attenuation
                    }
                    val horizontal = sqrt(dx * dx + dz * dz)
                    if (horizontal > 0.5) {
                        val yaw = Math.toRadians(cam.yaw.toDouble())
                        val rightX = -cos(yaw)
                        val rightZ = -sin(yaw)
                        val pan = ((dx * rightX + dz * rightZ) / horizontal).coerceIn(-1.0, 1.0) * (horizontal / (horizontal + 2.0))
                        val angle = (pan + 1.0) * PI / 4.0
                        left *= (cos(angle) * sqrt(2.0)).toFloat()
                        right *= (sin(angle) * sqrt(2.0)).toFloat()
                    }
                }
            }
            if (left <= 0.0001f && right <= 0.0001f) continue
            place(out, pcm, (sound.time * RATE).toLong(), sound.pitch.toDouble().coerceIn(0.25, 4.0), left, right, 0.0, 0.0)
        }
        for ((index, video) in videos.withIndex()) {
            progress((sounds.size + index) / (sounds.size + videos.size).coerceAtLeast(1).toFloat())
            val pcm = try {
                val source = VideoSource.parse(video.source) ?: continue
                val resolved = VideoSources.resolve(source)
                FfmpegAudioDecode.decode(resolved.path.toString(), RATE, video.offset, video.duration)
            } catch (e: Exception) {
                EngineLog.channel("Render").warn("Video audio {} not mixed: {}", video.source, e.message)
                continue
            }
            place(out, pcm, (video.start * RATE).toLong(), 1.0, video.volume, video.volume, video.fadeIn, video.fadeOut)
        }
        var peak = 0f
        for (value in out) peak = maxOf(peak, kotlin.math.abs(value))
        if (peak > 1f) {
            val scale = 0.98f / peak
            for (i in out.indices) out[i] *= scale
        }
        progress(1f)
        return out
    }

    private fun place(out: FloatArray, pcm: FloatArray, startFrame: Long, step: Double, left: Float, right: Float, fadeIn: Double, fadeOut: Double) {
        val sourceFrames = pcm.size / 2
        if (sourceFrames == 0) return
        val outFrames = out.size / 2
        val produced = (sourceFrames / step).toLong()
        val fadeInFrames = (fadeIn * RATE).toLong()
        val fadeOutFrames = (fadeOut * RATE).toLong()
        var i = 0L
        while (i < produced) {
            val target = startFrame + i
            if (target >= outFrames) break
            if (target >= 0) {
                val position = i * step
                val base = position.toInt()
                val fraction = (position - base).toFloat()
                val next = (base + 1).coerceAtMost(sourceFrames - 1)
                val l = pcm[base * 2] + (pcm[next * 2] - pcm[base * 2]) * fraction
                val r = pcm[base * 2 + 1] + (pcm[next * 2 + 1] - pcm[base * 2 + 1]) * fraction
                var envelope = 1f
                if (fadeInFrames > 0 && i < fadeInFrames) envelope *= i.toFloat() / fadeInFrames
                if (fadeOutFrames > 0 && produced - i < fadeOutFrames) envelope *= (produced - i).toFloat() / fadeOutFrames
                val index = (target * 2).toInt()
                out[index] += l * left * envelope
                out[index + 1] += r * right * envelope
            }
            i++
        }
    }

    private fun decodeResource(path: ResourceLocation): FloatArray? = try {
        val resolved = VideoSources.resolve(VideoSource.Asset(path))
        FfmpegAudioDecode.decode(resolved.path.toString(), RATE)
    } catch (e: Exception) {
        EngineLog.channel("Render").warn("Sound {} not mixed: {}", path, e.message)
        null
    }

    private fun cameraAt(samples: List<CameraSample>, time: Double): CameraSample? {
        if (samples.isEmpty()) return null
        var low = 0
        var high = samples.size - 1
        while (low < high) {
            val mid = (low + high + 1) ushr 1
            if (samples[mid].time <= time) low = mid else high = mid - 1
        }
        return samples[low]
    }
}
