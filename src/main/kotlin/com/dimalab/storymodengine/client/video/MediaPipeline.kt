package com.dimalab.storymodengine.client.video

import java.nio.ByteBuffer
import java.util.concurrent.BlockingQueue
import java.util.concurrent.atomic.AtomicBoolean

enum class FrameLayout { I420, NV12 }

enum class ColorMatrix { BT601, BT709, BT2020 }

class VideoFrame(
    val generation: Int,
    val pts: Double,
    val width: Int,
    val height: Int,
    val layout: FrameLayout,
    val planes: LongArray,
    val strides: IntArray,
    val matrix: ColorMatrix,
    val fullRange: Boolean,
    private val releaser: () -> Unit,
) {
    private val released = AtomicBoolean(false)

    fun release() {
        if (released.compareAndSet(false, true)) releaser()
    }
}

class AudioChunk(
    val generation: Int,
    val mediaStart: Double,
    val mediaDuration: Double,
    val pcm: ByteBuffer,
    val frames: Int,
    val sampleRate: Int,
    val channels: Int,
    private val releaser: () -> Unit,
) {
    private val released = AtomicBoolean(false)

    fun release() {
        if (released.compareAndSet(false, true)) releaser()
    }
}

class ThumbnailImage(val width: Int, val height: Int, val rgba: ByteArray, val at: Double)

interface VideoReader : AutoCloseable {
    val frames: BlockingQueue<VideoFrame>
    val failure: String?
    val endedGeneration: Int
    var skipNonReference: Boolean
    fun start()
    fun seek(target: Double, generation: Int)
}

interface AudioReader : AutoCloseable {
    val chunks: BlockingQueue<AudioChunk>
    val failure: String?
    val endedGeneration: Int
    fun start()
    fun seek(target: Double, generation: Int, tempo: Double)
}

interface MediaBackend {
    val name: String
    fun available(): Boolean
    fun status(): String
    fun probe(resolved: ResolvedSource, label: String): MediaInfo
    fun openVideo(resolved: ResolvedSource, info: MediaInfo): VideoReader?
    fun openAudio(resolved: ResolvedSource, info: MediaInfo, channels: Int): AudioReader?
    fun thumbnail(resolved: ResolvedSource, info: MediaInfo, at: Double, maxWidth: Int, maxHeight: Int): ThumbnailImage?
}

object MediaBackends {

    private val backends = ArrayList<MediaBackend>()

    init {
        backends += com.dimalab.storymodengine.client.video.backend.FfmpegBackend
    }

    fun register(backend: MediaBackend) {
        backends.add(0, backend)
    }

    fun primary(): MediaBackend? = backends.firstOrNull { it.available() }

    fun status(): String = backends.joinToString("; ") { "${it.name}: ${it.status()}" }
}

internal fun drainQueue(queue: BlockingQueue<VideoFrame>) {
    while (true) queue.poll()?.release() ?: return
}

internal fun drainChunks(queue: BlockingQueue<AudioChunk>) {
    while (true) queue.poll()?.release() ?: return
}
