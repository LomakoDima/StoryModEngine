package com.dimalab.storymodengine.client.editor.assetedit.audio

import com.dimalab.storymodengine.common.logging.EngineLog
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import org.lwjgl.stb.STBVorbis
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap

class WaveformData(val channels: Int, val sampleRate: Int, val duration: Float, val minPeaks: FloatArray, val maxPeaks: FloatArray)

object OggWaveform {

    private const val BUCKETS = 1024

    private val cache = ConcurrentHashMap<ResourceLocation, WaveformData>()
    private val pending = ConcurrentHashMap.newKeySet<ResourceLocation>()
    private val failed = ConcurrentHashMap.newKeySet<ResourceLocation>()

    fun get(file: ResourceLocation): WaveformData? {
        cache[file]?.let { return it }
        if (file in failed || !pending.add(file)) return null
        val bytes = try {
            Minecraft.getInstance().resourceManager.getResource(file).orElse(null)?.open()?.use { it.readAllBytes() }
        } catch (e: Exception) {
            null
        }
        if (bytes == null) {
            pending.remove(file)
            failed += file
            return null
        }
        CompletableFuture.runAsync({
            try {
                decode(bytes)?.let { cache[file] = it } ?: failed.add(file)
            } catch (e: Throwable) {
                failed += file
                EngineLog.channel("Editor").warn("Could not decode {}: {}", file, e.toString())
            } finally {
                pending.remove(file)
            }
        }, com.dimalab.storymodengine.client.EditorBackground.EXECUTOR)
        return null
    }

    fun invalidate() {
        cache.clear()
        failed.clear()
    }

    private fun decode(bytes: ByteArray): WaveformData? {
        val input = MemoryUtil.memAlloc(bytes.size)
        try {
            input.put(bytes).flip()
            MemoryStack.stackPush().use { stack ->
                val channelsBuffer = stack.mallocInt(1)
                val rateBuffer = stack.mallocInt(1)
                val samples = STBVorbis.stb_vorbis_decode_memory(input, channelsBuffer, rateBuffer) ?: return null
                try {
                    val channels = channelsBuffer.get(0).coerceAtLeast(1)
                    val rate = rateBuffer.get(0).coerceAtLeast(1)
                    val frames = samples.remaining() / channels
                    val minPeaks = FloatArray(BUCKETS)
                    val maxPeaks = FloatArray(BUCKETS)
                    if (frames > 0) {
                        for (bucket in 0 until BUCKETS) {
                            val start = (bucket.toLong() * frames / BUCKETS).toInt()
                            val end = (((bucket + 1).toLong() * frames / BUCKETS).toInt()).coerceAtLeast(start + 1).coerceAtMost(frames)
                            var low = 0f
                            var high = 0f
                            var frame = start
                            val stride = ((end - start) / 256).coerceAtLeast(1)
                            while (frame < end) {
                                var sum = 0f
                                for (channel in 0 until channels) sum += samples.get(frame * channels + channel)
                                val value = sum / channels / 32768f
                                if (value < low) low = value
                                if (value > high) high = value
                                frame += stride
                            }
                            minPeaks[bucket] = low
                            maxPeaks[bucket] = high
                        }
                    }
                    return WaveformData(channels, rate, frames / rate.toFloat(), minPeaks, maxPeaks)
                } finally {
                    MemoryUtil.memFree(samples)
                }
            }
        } finally {
            MemoryUtil.memFree(input)
        }
    }
}
