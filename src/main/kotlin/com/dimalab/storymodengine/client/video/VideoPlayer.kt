package com.dimalab.storymodengine.client.video

import com.dimalab.storymodengine.common.logging.EngineLog
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundSource

class VideoOptions(
    val owner: String = "runtime",
    val autoplay: Boolean = false,
    val loop: Boolean = false,
    val volume: Float = 1f,
    val speed: Double = 1.0,
    val positional: Boolean = false,
    val category: SoundSource = SoundSource.MASTER,
    val pauseWithGame: Boolean = true,
    val startAt: Double = 0.0,
    val muted: Boolean = false,
)

class VideoPlayer internal constructor(val source: VideoSource, options: VideoOptions, val id: Int) : AutoCloseable {

    enum class State { OPENING, READY, PLAYING, PAUSED, ENDED, ERROR, CLOSED }

    val owner: String = options.owner

    @Volatile
    var state: State = State.OPENING
        private set

    @Volatile
    var error: String? = null
        private set

    @Volatile
    var info: MediaInfo? = null
        private set

    val location: ResourceLocation = ResourceLocation("storymodengine", "video/player_$id")

    val texture = VideoTexture(location)

    var loop: Boolean = options.loop
    var volume: Float = options.volume
    var muted: Boolean = options.muted
    var category: SoundSource = options.category
    var pauseWithGame: Boolean = options.pauseWithGame
    var onEnded: (() -> Unit)? = null

    var speed: Double = options.speed.coerceIn(MIN_SPEED, MAX_SPEED)
        set(value) {
            val clamped = value.coerceIn(MIN_SPEED, MAX_SPEED)
            if (clamped == field) return
            val position = position()
            field = clamped
            retempo(position)
        }

    val playing: Boolean get() = state == State.PLAYING

    val duration: Double get() = info?.duration ?: 0.0

    val aspect: Float get() = info?.let { media ->
        val video = media.video ?: return@let 16f / 9f
        val swapped = video.rotation == 90 || video.rotation == 270
        if (swapped) video.displayHeight.toFloat() / video.displayWidth.coerceAtLeast(1) else media.aspect
    } ?: (16f / 9f)

    var droppedFrames = 0L
        private set
    var shownFrames = 0L
        private set

    private val positional = options.positional
    private val startAt = options.startAt
    private var wantPlay = options.autoplay
    private var resolved: ResolvedSource? = null
    private var videoReader: VideoReader? = null
    private var audioReader: AudioReader? = null
    private var audioOut: VideoAudioOutput? = null
    private var videoGeneration = 0
    private var audioGeneration = 0
    private var audioActive = false
    private var holdPosition = Double.NaN
    private var pausedPosition = 0.0
    private var anchorMedia = 0.0
    private var anchorNanos = 0L
    private var awaitingFrame = true
    private var frozenByGame = false
    private var lastShownPts = Double.NaN
    private var dropWindowStart = 0L
    private var dropWindowCount = 0
    private var calmSince = 0L
    private var posX = 0.0
    private var posY = 0.0
    private var posZ = 0.0
    private var range = 16f

    internal fun open() {
        Minecraft.getInstance().textureManager.register(location, texture)
        val thread = Thread({
            try {
                val backend = MediaBackends.primary() ?: throw MediaException(MediaBackends.status())
                val source = VideoSources.resolve(this.source)
                val media = backend.probe(source, this.source.label)
                val video = backend.openVideo(source, media)
                val audio = try {
                    backend.openAudio(source, media, if (positional) 1 else 2)
                } catch (e: Exception) {
                    EngineLog.channel("Video").warn("Звук {} не открылся: {}", this.source, e.message)
                    null
                }
                Minecraft.getInstance().execute { opened(source, media, video, audio) }
            } catch (e: Throwable) {
                val message = e.message ?: e.toString()
                Minecraft.getInstance().execute { fail(message) }
            }
        }, "SME Video Open")
        thread.isDaemon = true
        thread.start()
    }

    private fun opened(source: ResolvedSource, media: MediaInfo, video: VideoReader?, audio: AudioReader?) {
        if (state == State.CLOSED) {
            closeReaders(video, audio)
            return
        }
        resolved = source
        info = media
        videoReader = video
        audioReader = audio
        if (audio != null) audioOut = VideoAudioOutput(positional)
        video?.start()
        audio?.start()
        state = State.READY
        seek(startAt.coerceIn(0.0, media.duration.coerceAtLeast(0.0)))
        if (wantPlay) play() else state = State.READY
        EngineLog.channel("Video").info("Видео открыто: {} — {}", this.source, media.summary())
    }

    private fun fail(message: String) {
        if (state == State.CLOSED) return
        error = message
        state = State.ERROR
        closeReaders(videoReader, audioReader)
        videoReader = null
        audioReader = null
        audioOut?.close()
        audioOut = null
        EngineLog.channel("Video").warn("Видео {} не воспроизводится: {}", source, message)
    }

    fun play() {
        wantPlay = true
        when (state) {
            State.READY, State.PAUSED -> {
                anchorMedia = pausedPosition
                anchorNanos = System.nanoTime()
                state = State.PLAYING
            }
            State.ENDED -> {
                seek(0.0)
                anchorMedia = 0.0
                anchorNanos = System.nanoTime()
                state = State.PLAYING
            }
            else -> Unit
        }
    }

    fun pause() {
        wantPlay = false
        if (state == State.PLAYING) {
            pausedPosition = position()
            state = State.PAUSED
        }
    }

    fun toggle() {
        if (state == State.PLAYING) pause() else play()
    }

    fun stop() {
        pause()
        seek(0.0)
        if (state == State.ENDED) state = State.PAUSED
    }

    fun seek(target: Double) {
        val media = info ?: return
        val clamped = target.coerceIn(0.0, media.duration.coerceAtLeast(0.0))
        videoGeneration++
        audioGeneration++
        videoReader?.seek(clamped, videoGeneration)
        audioReader?.seek(clamped, audioGeneration, speed)
        audioOut?.flush()
        audioActive = audioReader != null
        holdPosition = clamped
        pausedPosition = clamped
        anchorMedia = clamped
        anchorNanos = System.nanoTime()
        awaitingFrame = true
        if (state == State.ENDED) state = State.PAUSED
    }

    fun stepFrame(direction: Int) {
        val fps = info?.video?.fps?.takeIf { it > 0 } ?: 30.0
        pause()
        val base = if (lastShownPts.isNaN()) pausedPosition else lastShownPts
        seek(base + direction / fps + 0.001)
    }

    private fun retempo(position: Double) {
        val reader = audioReader ?: run {
            anchorMedia = position
            anchorNanos = System.nanoTime()
            return
        }
        audioGeneration++
        reader.seek(position, audioGeneration, speed)
        audioOut?.flush()
        audioActive = true
        holdPosition = position
        pausedPosition = position
        anchorMedia = position
        anchorNanos = System.nanoTime()
    }

    var externalClock = Double.NaN

    fun lagging(time: Double): Boolean {
        val media = info ?: return state == State.OPENING
        val video = videoReader ?: return false
        if (videoDone(video)) return false
        val frame = 1.0 / (media.video?.fps?.takeIf { it > 0 } ?: 30.0)
        val target = time.coerceAtMost(media.duration - frame)
        return lastShownPts.isNaN() || lastShownPts < target - frame * 1.5
    }

    fun position(): Double {
        val media = info ?: return 0.0
        if (!externalClock.isNaN() && state == State.PLAYING) return externalClock.coerceIn(0.0, media.duration)
        if (state != State.PLAYING || frozenByGame) return pausedPosition
        if (!holdPosition.isNaN()) return holdPosition
        if (audioActive) {
            val clock = audioOut?.clock() ?: Double.NaN
            if (!clock.isNaN()) return clock.coerceAtMost(media.duration)
            return pausedPosition
        }
        return (anchorMedia + (System.nanoTime() - anchorNanos) / 1_000_000_000.0 * speed).coerceAtMost(media.duration)
    }

    fun setWorldPosition(x: Double, y: Double, z: Double, range: Float) {
        posX = x
        posY = y
        posZ = z
        this.range = range
    }

    internal fun update() {
        val media = info ?: return
        if (state == State.CLOSED || state == State.ERROR || state == State.OPENING) return
        val video = videoReader
        val audio = audioReader
        (video?.failure ?: audio?.failure)?.let { failure ->
            fail(failure)
            return
        }
        updateGamePause()
        val effectivePlaying = state == State.PLAYING && !frozenByGame
        val out = audioOut
        if (audio != null && out != null) {
            out.pump(audio.chunks, audioGeneration, effectivePlaying && audioActive)
            out.setGain(gain())
            if (positional) out.setPosition(posX, posY, posZ, range)
            if (!holdPosition.isNaN() && (out.hasQueued() || audioDone(audio, out))) {
                if (out.hasQueued()) holdPosition = Double.NaN
            }
            if (audioActive && audioDone(audio, out)) {
                val last = out.clock().takeIf { !it.isNaN() } ?: pausedPosition
                audioActive = false
                holdPosition = Double.NaN
                anchorMedia = last
                anchorNanos = System.nanoTime()
            }
        } else if (!holdPosition.isNaN()) {
            holdPosition = Double.NaN
            anchorMedia = pausedPosition
            anchorNanos = System.nanoTime()
        }
        if (video != null) presentFrame(video, effectivePlaying)
        if (state == State.PLAYING && videoDone(video) && (audio == null || out == null || audioDone(audio, out))) finish(media)
    }

    private fun presentFrame(video: VideoReader, effectivePlaying: Boolean) {
        val clock = position()
        var pick: VideoFrame? = null
        while (true) {
            val next = video.frames.peek() ?: break
            if (next.generation != videoGeneration) {
                video.frames.poll()?.release()
                continue
            }
            if (awaitingFrame || (effectivePlaying && next.pts <= clock + FRAME_EPSILON)) {
                video.frames.poll()
                if (pick != null) {
                    pick.release()
                    droppedFrames++
                    noteDrop()
                }
                pick = next
                awaitingFrame = false
                if (!effectivePlaying) break
                continue
            }
            break
        }
        val frame = pick ?: run {
            relaxSkipping(video)
            return
        }
        val media = info?.video
        texture.upload(frame, media?.rotation ?: 0, media?.displayWidth ?: frame.width, media?.displayHeight ?: frame.height)
        lastShownPts = frame.pts
        shownFrames++
        frame.release()
        if (dropWindowCount > 0) video.skipNonReference = dropWindowCount > SKIP_THRESHOLD
    }

    private fun noteDrop() {
        val now = System.nanoTime()
        if (now - dropWindowStart > 1_000_000_000L) {
            dropWindowStart = now
            dropWindowCount = 0
        }
        dropWindowCount++
        calmSince = now
    }

    private fun relaxSkipping(video: VideoReader) {
        if (video.skipNonReference && System.nanoTime() - calmSince > 3_000_000_000L) {
            video.skipNonReference = false
            dropWindowCount = 0
        }
    }

    private fun videoDone(video: VideoReader?): Boolean {
        if (video == null) return true
        if (video.endedGeneration != videoGeneration) return false
        return video.frames.none { it.generation == videoGeneration }
    }

    private fun audioDone(audio: AudioReader, out: VideoAudioOutput): Boolean =
        audio.endedGeneration == audioGeneration && audio.chunks.none { it.generation == audioGeneration } && out.drained()

    private fun finish(media: MediaInfo) {
        if (loop && media.duration > 0.0) {
            seek(0.0)
            anchorMedia = 0.0
            anchorNanos = System.nanoTime()
            return
        }
        pausedPosition = media.duration
        state = State.ENDED
        wantPlay = false
        onEnded?.invoke()
    }

    private fun updateGamePause() {
        val paused = pauseWithGame && Minecraft.getInstance().isPaused
        if (paused == frozenByGame) return
        if (paused) {
            pausedPosition = position()
            frozenByGame = true
        } else {
            frozenByGame = false
            anchorMedia = pausedPosition
            anchorNanos = System.nanoTime()
        }
    }

    private fun gain(): Float {
        if (muted) return 0f
        val options = Minecraft.getInstance().options
        var value = volume * options.getSoundSourceVolume(SoundSource.MASTER)
        if (category != SoundSource.MASTER) value *= options.getSoundSourceVolume(category)
        return value
    }

    fun describe(): String = buildString {
        append('#').append(id).append(' ').append(source.label).append(" [").append(owner).append("] ")
        append(state.name.lowercase())
        info?.let { append(' ').append(MediaInfo.formatTime(position(), true)).append(" / ").append(MediaInfo.formatTime(it.duration)) }
        append(" · кадры ").append(shownFrames).append(", пропущено ").append(droppedFrames)
        videoReader?.let { append(" · очередь ").append(it.frames.size) }
        audioReader?.let { append(" · звук ").append(it.chunks.size) }
        if (speed != 1.0) append(" · ×").append(speed)
        error?.let { append(" · ошибка: ").append(it) }
    }

    override fun close() {
        if (state == State.CLOSED) return
        state = State.CLOSED
        VideoPlayers.forget(this)
        closeReaders(videoReader, audioReader)
        videoReader = null
        audioReader = null
        val out = audioOut
        audioOut = null
        val release = Runnable {
            out?.close()
            Minecraft.getInstance().textureManager.release(location)
        }
        if (RenderSystem.isOnRenderThread()) release.run() else RenderSystem.recordRenderCall { release.run() }
    }

    private fun closeReaders(video: VideoReader?, audio: AudioReader?) {
        if (video == null && audio == null) return
        val thread = Thread({
            try {
                video?.close()
            } finally {
                audio?.close()
            }
        }, "SME Video Close")
        thread.isDaemon = true
        thread.start()
    }

    companion object {
        const val MIN_SPEED = 0.25
        const val MAX_SPEED = 4.0
        private const val FRAME_EPSILON = 0.004
        private const val SKIP_THRESHOLD = 6
    }
}
