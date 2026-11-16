package com.dimalab.storymodengine.client.video

import com.dimalab.storymodengine.common.logging.EngineLog
import org.lwjgl.openal.AL10
import org.lwjgl.openal.AL11
import org.lwjgl.openal.ALC10
import java.util.ArrayDeque
import java.util.concurrent.BlockingQueue

class VideoAudioOutput(private val positional: Boolean) : AutoCloseable {

    private class Queued(val buffer: Int, val start: Double, val duration: Double, val frames: Int)

    private var source = 0
    private val buffers = IntArray(BUFFER_COUNT)
    private val free = ArrayDeque<Int>()
    private val queued = ArrayDeque<Queued>()
    private var failed = false
    private var lastClock = Double.NaN
    private var gain = -1f

    val active: Boolean get() = source != 0

    fun hasQueued(): Boolean = queued.isNotEmpty()

    private fun ensure(): Boolean {
        if (source != 0) return true
        if (failed) return false
        if (ALC10.alcGetCurrentContext() == 0L) return false
        val created = AL10.alGenSources()
        if (AL10.alGetError() != AL10.AL_NO_ERROR || created == 0) {
            failed = true
            EngineLog.channel("Video").warn("OpenAL did not provide a source for video audio - audio disabled")
            return false
        }
        AL10.alGenBuffers(buffers)
        if (AL10.alGetError() != AL10.AL_NO_ERROR) {
            AL10.alDeleteSources(created)
            failed = true
            return false
        }
        source = created
        free.clear()
        buffers.forEach { free.add(it) }
        AL10.alSourcei(source, AL10.AL_LOOPING, AL10.AL_FALSE)
        if (positional) {
            AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, AL10.AL_FALSE)
            AL10.alSourcef(source, AL10.AL_ROLLOFF_FACTOR, 1f)
            AL10.alSourcef(source, AL10.AL_REFERENCE_DISTANCE, 0f)
        } else {
            AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE)
            AL10.alSource3f(source, AL10.AL_POSITION, 0f, 0f, 0f)
            AL10.alSourcef(source, AL10.AL_ROLLOFF_FACTOR, 0f)
        }
        return true
    }

    fun setGain(value: Float) {
        if (source == 0 || value == gain) return
        gain = value
        AL10.alSourcef(source, AL10.AL_GAIN, value.coerceIn(0f, 1f))
    }

    fun setPosition(x: Double, y: Double, z: Double, range: Float) {
        if (source == 0 || !positional) return
        AL10.alSource3f(source, AL10.AL_POSITION, x.toFloat(), y.toFloat(), z.toFloat())
        AL10.alSourcef(source, AL10.AL_MAX_DISTANCE, range)
    }

    fun pump(chunks: BlockingQueue<AudioChunk>, generation: Int, playing: Boolean) {
        if (!ensure()) {
            while (true) chunks.poll()?.release() ?: break
            return
        }
        recycle()
        while (free.isNotEmpty()) {
            val chunk = chunks.peek() ?: break
            if (chunk.generation != generation) {
                chunks.poll()?.release()
                continue
            }
            chunks.poll()
            val buffer = free.poll()
            val format = if (chunk.channels == 1) AL10.AL_FORMAT_MONO16 else AL10.AL_FORMAT_STEREO16
            AL10.alBufferData(buffer, format, chunk.pcm, chunk.sampleRate)
            AL10.alSourceQueueBuffers(source, buffer)
            queued.add(Queued(buffer, chunk.mediaStart, chunk.mediaDuration, chunk.frames))
            chunk.release()
        }
        val state = AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE)
        if (playing) {
            if (state != AL10.AL_PLAYING && queued.isNotEmpty()) AL10.alSourcePlay(source)
        } else if (state == AL10.AL_PLAYING) {
            AL10.alSourcePause(source)
        }
    }

    private fun recycle() {
        val processed = AL10.alGetSourcei(source, AL10.AL_BUFFERS_PROCESSED)
        repeat(processed) {
            val buffer = AL10.alSourceUnqueueBuffers(source)
            val head = queued.pollFirst()
            if (head != null) lastClock = head.start + head.duration
            free.add(buffer)
        }
    }

    fun clock(): Double {
        if (source == 0) return lastClock
        val head = queued.peekFirst() ?: return lastClock
        val offset = AL10.alGetSourcei(source, AL11.AL_SAMPLE_OFFSET)
        val fraction = if (head.frames > 0) (offset.toDouble() / head.frames).coerceIn(0.0, 1.0) else 0.0
        lastClock = head.start + fraction * head.duration
        return lastClock
    }

    fun flush() {
        lastClock = Double.NaN
        if (source == 0) return
        AL10.alSourceStop(source)
        AL10.alSourcei(source, AL10.AL_BUFFER, 0)
        queued.clear()
        free.clear()
        buffers.forEach { free.add(it) }
        AL10.alGetError()
    }

    fun drained(): Boolean = source == 0 || queued.isEmpty()

    override fun close() {
        if (source == 0) return
        AL10.alSourceStop(source)
        AL10.alSourcei(source, AL10.AL_BUFFER, 0)
        AL10.alDeleteSources(source)
        AL10.alDeleteBuffers(buffers)
        AL10.alGetError()
        source = 0
        queued.clear()
        free.clear()
    }

    companion object {
        const val BUFFER_COUNT = 16
    }
}
