package com.dimalab.storymodengine.client.render

import com.dimalab.storymodengine.client.cinematic.ClientCutscenePlayer
import com.dimalab.storymodengine.client.replay.CutsceneCast
import com.dimalab.storymodengine.client.replay.CutsceneTakes
import com.dimalab.storymodengine.client.replay.ReplayRecorder
import com.dimalab.storymodengine.client.replay.TakeLibrary
import com.dimalab.storymodengine.client.ui.hud.HudSuppression
import com.dimalab.storymodengine.client.video.CutsceneVideo
import com.dimalab.storymodengine.client.video.backend.EncoderSettings
import com.dimalab.storymodengine.client.video.backend.FfmpegEncoder
import com.dimalab.storymodengine.client.video.backend.FfmpegRuntime
import com.dimalab.storymodengine.common.cinematic.CutsceneDefinition
import com.dimalab.storymodengine.common.logging.EngineLog
import com.dimalab.storymodengine.mixin.client.render.WindowAccessor
import com.mojang.blaze3d.platform.GlStateManager
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import net.minecraft.sounds.SoundSource
import net.minecraftforge.client.event.sound.PlaySoundSourceEvent
import org.lwjgl.glfw.GLFW
import org.lwjgl.openal.AL10
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL15
import org.lwjgl.opengl.GL21
import org.lwjgl.opengl.GL30
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class RenderSettings(
    @JvmField val width: Int,
    @JvmField val height: Int,
    @JvmField val fps: Int,
    @JvmField val bitRate: Long,
    @JvmField val encoder: String?,
    @JvmField val audio: Boolean,
    @JvmField val name: String,
    @JvmField val startTick: Int,
    @JvmField val endTick: Int,
)

object VideoRenderer {

    enum class Phase { IDLE, PREPARE, RENDER, FINISH }

    private const val WARMUP_TICKS = 2
    private const val HOLD_LIMIT_NANOS = 3_000_000_000L
    private const val PREPARE_LIMIT_NANOS = 20_000_000_000L
    private const val SUPPRESSION_OWNER = "video_render"
    private val CINEMATIC_HUDS = setOf("storymodengine:cinematic", "storymodengine:subtitles", "storymodengine:cutscene_video")

    private class Pending(val index: Long, val buffer: ByteBuffer)

    @JvmStatic
    var phase = Phase.IDLE
        private set

    var status = ""
        private set
    var lastOutput: Path? = null
        private set

    private var definition: CutsceneDefinition? = null
    private var settings: RenderSettings? = null
    private var output: Path? = null
    private var encoder: FfmpegEncoder? = null
    private var encoderThread: Thread? = null
    private val queue = ArrayBlockingQueue<Pending>(4)
    private val pool = ConcurrentLinkedQueue<ByteBuffer>()
    private val failure = AtomicReference<String?>(null)
    private var takeLoads: List<CompletableFuture<*>> = emptyList()
    private var prepareStarted = 0L
    private var holdStarted = 0L
    private var totalFrames = 0L
    private var captured = 0L
    private var captureStartTime = 0.0
    private var pbo = IntArray(0)
    private var pboFrames = LongArray(2) { -1L }
    private var pboWidth = 0
    private var pboHeight = 0
    private var savedWidth = 0
    private var savedHeight = 0
    private var resized = false
    private var reopenEditor = false
    private var cancelRequested = false
    private val sounds = ArrayList<CapturedSound>()
    private val camera = ArrayList<CameraSample>()
    private var started = 0L

    val active: Boolean get() = phase == Phase.PREPARE || phase == Phase.RENDER

    val progress: Float get() = if (totalFrames <= 0) 0f else (captured.toFloat() / totalFrames).coerceIn(0f, 1f)

    @JvmStatic
    fun hidesHud(id: String): Boolean = active && id !in CINEMATIC_HUDS

    fun start(definition: CutsceneDefinition, settings: RenderSettings, fromEditor: Boolean): String? {
        val minecraft = Minecraft.getInstance()
        if (phase != Phase.IDLE) return "Рендер уже идёт"
        if (minecraft.level == null || minecraft.player == null) return "Нужен открытый мир"
        if (ReplayRecorder.active) return "Остановите запись дубля"
        if (FfmpegRuntime.state != FfmpegRuntime.State.READY && !FfmpegRuntime.ensure(5)) return "FFmpeg недоступен: ${FfmpegRuntime.describe()}"
        if (settings.endTick <= settings.startTick) return "Пустой диапазон"
        val folder = minecraft.gameDirectory.toPath().resolve("sme_renders")
        Files.createDirectories(folder)
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
        val name = settings.name.lowercase().replace(Regex("[^a-z0-9_.-]"), "_").ifBlank { "cutscene" }
        output = folder.resolve("$name-$stamp.mp4")
        this.definition = definition
        this.settings = settings
        failure.set(null)
        cancelRequested = false
        sounds.clear()
        camera.clear()
        captured = 0
        totalFrames = Math.ceil((settings.endTick - settings.startTick - WARMUP_TICKS).coerceAtLeast(1) / 20.0 * settings.fps).toLong()
        val loads = ArrayList<CompletableFuture<*>>()
        for (clip in definition.timeline().takes().clips()) {
            TakeLibrary.parse(clip.take())?.let { loads += TakeLibrary.load(it) }
        }
        for (actor in definition.timeline().cast().actors) {
            actor.link?.let { link -> TakeLibrary.parse(link.take)?.let { loads += TakeLibrary.load(it) } }
        }
        takeLoads = loads
        reopenEditor = fromEditor
        prepareStarted = System.nanoTime()
        started = prepareStarted
        status = "Подготовка…"
        phase = Phase.PREPARE
        EngineLog.channel("Render").info("Render {}: {}x{} {} fps, frames {}, file {}", definition.id(), settings.width, settings.height, settings.fps, totalFrames, output)
        return null
    }

    fun cancel() {
        if (active) cancelRequested = true
    }

    fun onRenderStart() {
        when (phase) {
            Phase.PREPARE -> prepare()
            Phase.RENDER -> {
                AL10.alListenerf(AL10.AL_GAIN, 0f)
                if (cancelRequested) abort("Рендер отменён")
                failure.get()?.let { abort("Ошибка кодирования: $it") }
            }
            else -> Unit
        }
    }

    private fun prepare() {
        val minecraft = Minecraft.getInstance()
        if (cancelRequested) {
            abort("Рендер отменён")
            return
        }
        if (minecraft.screen != null) {
            minecraft.setScreen(null)
            return
        }
        val waiting = takeLoads.any { !it.isDone }
        if (waiting && System.nanoTime() - prepareStarted < PREPARE_LIMIT_NANOS) return
        val current = settings ?: return
        val def = definition ?: return
        try {
            resize(current.width, current.height)
            val target = minecraft.mainRenderTarget
            pboWidth = target.width
            pboHeight = target.height
            if (pboWidth != current.width || pboHeight != current.height) throw IllegalStateException("кадр ${pboWidth}x$pboHeight вместо ${current.width}x${current.height}")
            encoder = FfmpegEncoder(EncoderSettings(output.toString(), current.width, current.height, current.fps, current.bitRate, current.encoder, current.audio))
            startEncoderThread()
            createPbos()
        } catch (e: Exception) {
            EngineLog.channel("Render").error("Render did not start", e)
            abort("Рендер не начался: ${e.message}")
            return
        }
        HudSuppression.hideAllExcept(SUPPRESSION_OWNER, emptyList())
        RenderClock.freezeServer = true
        ClientCutscenePlayer.playDefinition(def, current.startTick)
        RenderClock.begin(current.fps, WARMUP_TICKS)
        holdStarted = 0L
        phase = Phase.RENDER
        status = "Рендер (${encoder?.encoderName})"
        EngineLog.channel("Render").info("Encoder: {}", encoder?.encoderName)
    }

    fun onRenderEnd() {
        if (phase != Phase.RENDER) return
        val minecraft = Minecraft.getInstance()
        if (ClientCutscenePlayer.currentTick() < 0) {
            finishVideo()
            return
        }
        if (RenderClock.warming) return
        val target = minecraft.mainRenderTarget
        if (target.width != pboWidth || target.height != pboHeight) {
            abort("Рендер остановлен: размер окна изменился во время рендера")
            return
        }
        val advanced = !RenderClock.holding
        if (advanced) {
            if (captured == 0L) captureStartTime = ClientCutscenePlayer.renderTime().toDouble()
            capture(captured)
            val time = captured / settings!!.fps.toDouble()
            val cam = minecraft.gameRenderer.mainCamera
            camera += CameraSample(time, cam.position.x, cam.position.y, cam.position.z, cam.yRot)
            captured++
            if (captured >= totalFrames) {
                finishVideo()
                return
            }
        }
        val lagging = !CutsceneTakes.ready() || !CutsceneCast.ready() || CutsceneVideo.lagging()
        if (lagging) {
            if (holdStarted == 0L) holdStarted = System.nanoTime()
            RenderClock.holding = System.nanoTime() - holdStarted < HOLD_LIMIT_NANOS
        } else {
            holdStarted = 0L
            RenderClock.holding = false
        }
        drawProgress(minecraft)
    }

    fun onSound(event: PlaySoundSourceEvent) {
        if (phase != Phase.RENDER || RenderClock.warming) return
        val instance = event.sound
        val sound = instance.sound ?: return
        val options = Minecraft.getInstance().options
        val gain = (instance.volume.coerceIn(0f, 1f)) * options.getSoundSourceVolume(instance.source) *
            (if (instance.source == SoundSource.MASTER) 1f else options.getSoundSourceVolume(SoundSource.MASTER))
        val time = (captured / settings!!.fps.toDouble())
        val linear = instance.attenuation == net.minecraft.client.resources.sounds.SoundInstance.Attenuation.LINEAR
        val distance = maxOf(instance.volume, 1f) * sound.attenuationDistance
        sounds += CapturedSound(time, sound.path, gain, instance.pitch, instance.x, instance.y, instance.z, instance.isRelative, linear, distance)
    }

    private fun capture(index: Long) {
        val target = Minecraft.getInstance().mainRenderTarget
        val slot = (index % 2).toInt()
        val previousRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING)
        val previousPack = GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING)
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, target.frameBufferId)
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 4)
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pbo[slot])
        GL11.glReadPixels(0, 0, pboWidth, pboHeight, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, 0L)
        pboFrames[slot] = index
        val other = 1 - slot
        if (pboFrames[other] >= 0) drain(other)
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, previousPack)
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, previousRead)
    }

    private fun drain(slot: Int) {
        val frame = pboFrames[slot]
        if (frame < 0) return
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pbo[slot])
        val mapped = GL30.glMapBufferRange(GL21.GL_PIXEL_PACK_BUFFER, 0, pboWidth.toLong() * pboHeight * 4, GL30.GL_MAP_READ_BIT)
        if (mapped != null) {
            val buffer = pool.poll()?.takeIf { it.capacity() == pboWidth * pboHeight * 4 } ?: ByteBuffer.allocateDirect(pboWidth * pboHeight * 4)
            buffer.clear()
            val row = pboWidth * 4
            for (y in pboHeight - 1 downTo 0) {
                val slice = mapped.duplicate()
                slice.position(y * row).limit(y * row + row)
                buffer.put(slice)
            }
            buffer.flip()
            GL15.glUnmapBuffer(GL21.GL_PIXEL_PACK_BUFFER)
            if (!queue.offer(Pending(frame, buffer), 30, TimeUnit.SECONDS)) failure.compareAndSet(null, "кодировщик не успевает")
        }
        pboFrames[slot] = -1
    }

    private fun createPbos() {
        pbo = IntArray(2) { GL15.glGenBuffers() }
        val previous = GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING)
        for (id in pbo) {
            GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, id)
            GL15.glBufferData(GL21.GL_PIXEL_PACK_BUFFER, pboWidth.toLong() * pboHeight * 4, GL15.GL_STREAM_READ)
        }
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, previous)
        pboFrames = LongArray(2) { -1L }
    }

    private fun deletePbos() {
        for (id in pbo) GL15.glDeleteBuffers(id)
        pbo = IntArray(0)
    }

    private fun startEncoderThread() {
        queue.clear()
        val thread = Thread({
            val writer = encoder ?: return@Thread
            while (true) {
                val next = try {
                    queue.poll(100, TimeUnit.MILLISECONDS)
                } catch (e: InterruptedException) {
                    return@Thread
                }
                if (next == null) {
                    if (phase != Phase.RENDER) return@Thread
                    continue
                }
                if (next.index < 0) return@Thread
                try {
                    if (failure.get() == null) writer.writeVideo(next.buffer, next.index)
                } catch (e: Exception) {
                    failure.compareAndSet(null, e.message ?: e.toString())
                }
                pool.offer(next.buffer)
            }
        }, "SME Video Encode")
        thread.isDaemon = true
        thread.start()
        encoderThread = thread
    }

    private fun finishVideo() {
        val minecraft = Minecraft.getInstance()
        for (slot in 0..1) {
            val ordered = pboFrames.withIndex().filter { it.value >= 0 }.sortedBy { it.value }
            ordered.firstOrNull()?.let { drain(it.index) }
        }
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0)
        queue.put(Pending(-1, ByteBuffer.allocate(0)))
        val def = definition
        val current = settings
        val capturedSounds = ArrayList(sounds)
        val cameraSamples = ArrayList(camera)
        val frames = captured
        restore()
        phase = Phase.FINISH
        status = "Сведение звука и запись файла…"
        val writer = encoder
        val path = output
        val thread = encoderThread
        val startTime = captureStartTime
        Thread({
            try {
                thread?.join(60_000)
                if (writer == null || def == null || current == null) throw IllegalStateException("рендер прерван")
                failure.get()?.let { throw IllegalStateException(it) }
                if (current.audio) {
                    val duration = frames / current.fps.toDouble()
                    val videos = def.timeline().video().clips().mapNotNull { clip ->
                        val start = clip.startTick() / 20.0 - startTime
                        if (start + clip.durationTicks() / 20.0 <= 0.0 || start >= duration) null else VideoAudio(
                            clip.video(), start, clip.offset(), clip.durationTicks() / 20.0, clip.volume(),
                            clip.fadeInTicks() / 20.0, clip.fadeOutTicks() / 20.0,
                        )
                    }
                    val pcm = AudioMixdown.mix(duration, capturedSounds, cameraSamples, videos) { value ->
                        status = "Сведение звука ${(value * 100).toInt()}%"
                    }
                    writer.writeAudio(pcm)
                }
                writer.finish()
                writer.close()
                val seconds = (System.nanoTime() - started) / 1e9
                Minecraft.getInstance().execute {
                    lastOutput = path
                    done("Видео готово: ${path?.fileName} (${frames} кадров, ${"%.0f".format(seconds)} с)")
                }
                EngineLog.channel("Render").info("Video {} ready: {} frames, sounds {}", path, frames, capturedSounds.size)
            } catch (e: Exception) {
                runCatching { writer?.close() }
                path?.let { runCatching { Files.deleteIfExists(it) } }
                EngineLog.channel("Render").error("Render not finished", e)
                Minecraft.getInstance().execute { done("Рендер не удался: ${e.message}") }
            }
        }, "SME Video Finish").apply { isDaemon = true }.start()
        if (reopenEditor) minecraft.execute { com.dimalab.storymodengine.client.editor.EditorEntry.open() }
    }

    private fun abort(message: String) {
        val writerThread = encoderThread
        restore()
        queue.clear()
        queue.offer(Pending(-1, ByteBuffer.allocate(0)))
        val writer = encoder
        val path = output
        Thread({
            writerThread?.join(10_000)
            runCatching { writer?.close() }
            path?.let { runCatching { Files.deleteIfExists(it) } }
        }, "SME Video Abort").apply { isDaemon = true }.start()
        if (reopenEditor) Minecraft.getInstance().execute { com.dimalab.storymodengine.client.editor.EditorEntry.open() }
        done(message)
    }

    private fun restore() {
        val minecraft = Minecraft.getInstance()
        RenderClock.end()
        RenderClock.freezeServer = false
        ClientCutscenePlayer.stopAny()
        HudSuppression.release(SUPPRESSION_OWNER)
        if (pbo.isNotEmpty()) deletePbos()
        if (resized) {
            val window = minecraft.window
            (window as WindowAccessor).`sme$setFramebufferWidth`(savedWidth)
            (window as WindowAccessor).`sme$setFramebufferHeight`(savedHeight)
            resized = false
            minecraft.resizeDisplay()
        }
        minecraft.soundManager.updateSourceVolume(SoundSource.MASTER, minecraft.options.getSoundSourceVolume(SoundSource.MASTER))
    }

    private fun resize(width: Int, height: Int) {
        val minecraft = Minecraft.getInstance()
        val window = minecraft.window
        if (window.width == width && window.height == height) return
        val w = IntArray(1)
        val h = IntArray(1)
        GLFW.glfwGetFramebufferSize(window.window, w, h)
        savedWidth = w[0]
        savedHeight = h[0]
        (window as WindowAccessor).`sme$setFramebufferWidth`(width)
        (window as WindowAccessor).`sme$setFramebufferHeight`(height)
        resized = true
        minecraft.resizeDisplay()
    }

    private fun done(message: String) {
        phase = Phase.IDLE
        status = message
        encoder = null
        encoderThread = null
        definition = null
        Minecraft.getInstance().player?.displayClientMessage(Component.literal(message), false)
        com.dimalab.storymodengine.client.editor.ui.EditorNotifications.info("Рендер видео", message)
    }

    fun openFolder() {
        val folder = Minecraft.getInstance().gameDirectory.toPath().resolve("sme_renders")
        Files.createDirectories(folder)
        Util.getPlatform().openFile(folder.toFile())
    }

    private fun drawProgress(minecraft: Minecraft) {
        val graphics = GuiGraphics(minecraft, minecraft.renderBuffers().bufferSource())
        val text = "Рендер ${(progress * 100).toInt()}%  ·  кадр $captured / $totalFrames  ·  Esc — отмена" +
            if (RenderClock.holding) "  ·  ждём загрузку" else ""
        RenderSystem.disableDepthTest()
        graphics.fill(4, 4, 12 + minecraft.font.width(text), 18, 0xC0000000.toInt())
        graphics.drawString(minecraft.font, text, 8, 7, 0xFFFFFFFF.toInt(), false)
        graphics.flush()
    }
}
