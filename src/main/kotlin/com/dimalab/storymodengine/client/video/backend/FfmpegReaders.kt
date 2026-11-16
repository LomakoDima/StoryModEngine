package com.dimalab.storymodengine.client.video.backend

import com.dimalab.storymodengine.client.video.AudioChunk
import com.dimalab.storymodengine.client.video.AudioReader
import com.dimalab.storymodengine.client.video.ColorMatrix
import com.dimalab.storymodengine.client.video.FrameLayout
import com.dimalab.storymodengine.client.video.MediaException
import com.dimalab.storymodengine.client.video.VideoFrame
import com.dimalab.storymodengine.client.video.VideoReader
import com.dimalab.storymodengine.client.video.drainChunks
import com.dimalab.storymodengine.client.video.drainQueue
import com.dimalab.storymodengine.common.logging.EngineLog
import org.bytedeco.ffmpeg.avcodec.AVCodecContext
import org.bytedeco.ffmpeg.avcodec.AVPacket
import org.bytedeco.ffmpeg.avfilter.AVFilterContext
import org.bytedeco.ffmpeg.avfilter.AVFilterGraph
import org.bytedeco.ffmpeg.avformat.AVStream
import org.bytedeco.ffmpeg.avutil.AVChannelLayout
import org.bytedeco.ffmpeg.avutil.AVFrame
import org.bytedeco.ffmpeg.global.avcodec
import org.bytedeco.ffmpeg.global.avfilter
import org.bytedeco.ffmpeg.global.avformat
import org.bytedeco.ffmpeg.global.avutil
import org.bytedeco.ffmpeg.global.swresample
import org.bytedeco.ffmpeg.global.swscale
import org.bytedeco.ffmpeg.swresample.SwrContext
import org.bytedeco.ffmpeg.swscale.SwsContext
import org.bytedeco.javacpp.BytePointer
import org.bytedeco.javacpp.PointerPointer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.BlockingQueue
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.locks.LockSupport

private class SeekRequest(val target: Double, val generation: Int, val tempo: Double)

private abstract class FfmpegReaderThread(name: String) : Thread(name) {

    @Volatile
    protected var closed = false

    @Volatile
    var failureText: String? = null
        protected set

    @Volatile
    var ended: Int = -1
        protected set

    protected val pending = AtomicReference<SeekRequest?>()

    init {
        isDaemon = true
        priority = NORM_PRIORITY - 1
    }

    protected fun requestSeek(request: SeekRequest) {
        pending.set(request)
        LockSupport.unpark(this)
    }

    protected fun idle() {
        LockSupport.parkNanos(this, 20_000_000L)
    }

    protected fun interruptedByCommand(): Boolean = closed || pending.get() != null

    fun shutdown() {
        closed = true
        LockSupport.unpark(this)
        join(2000)
        if (isAlive) EngineLog.channel("Video").warn("Thread {} did not finish within 2 s", name)
    }

    final override fun run() {
        try {
            body()
        } catch (e: Throwable) {
            failureText = e.message ?: e.toString()
            EngineLog.channel("Video").error("Error in thread {}: {}", name, failureText, e)
        } finally {
            cleanup()
        }
    }

    protected abstract fun body()

    protected abstract fun cleanup()
}

internal class FfmpegVideoReader(private val path: String) : VideoReader {

    override val frames: BlockingQueue<VideoFrame> = ArrayBlockingQueue(CAPACITY)

    @Volatile
    override var skipNonReference: Boolean = false

    private val worker = Worker()

    override val failure: String? get() = worker.failureText

    override val endedGeneration: Int get() = worker.ended

    override fun start() {
        worker.start()
    }

    override fun seek(target: Double, generation: Int) {
        worker.seek(SeekRequest(target, generation, 1.0))
    }

    override fun close() {
        worker.shutdown()
        drainQueue(frames)
    }

    private inner class Worker : FfmpegReaderThread("SME Video Decode") {

        private var input: FfmpegInput? = null
        private var packet: AVPacket? = null
        private var frame: AVFrame? = null
        private var scaler: SwsContext? = null
        private val convertedPool = ConcurrentLinkedQueue<AVFrame>()
        private var appliedSkip = false

        fun seek(request: SeekRequest) = requestSeek(request)

        override fun body() {
            val opened = FfmpegInput.open(path)
            input = opened
            val stream = opened.openDecoder(avutil.AVMEDIA_TYPE_VIDEO, threads = 0) ?: throw MediaException("в файле нет видеодорожки")
            val codec = opened.codec!!
            val decodedPacket = avcodec.av_packet_alloc()
            packet = decodedPacket
            val decoded = avutil.av_frame_alloc()
            frame = decoded
            var generation = -1
            var dropBefore = Double.NEGATIVE_INFINITY
            var emitted = true
            var fallback: AVFrame? = null
            var eof = false
            while (!closed) {
                val request = pending.getAndSet(null)
                if (request != null) {
                    generation = request.generation
                    dropBefore = request.target - HALF_FRAME
                    emitted = false
                    fallback?.let { avutil.av_frame_free(it) }
                    fallback = null
                    eof = false
                    ended = -1
                    drainStale(generation)
                    val timestamp = opened.toStreamTime(stream, request.target.coerceAtLeast(0.0))
                    avformat.av_seek_frame(opened.format, stream.index(), timestamp, avformat.AVSEEK_FLAG_BACKWARD)
                    avcodec.avcodec_flush_buffers(codec)
                }
                if (generation < 0 || eof) {
                    idle()
                    continue
                }
                applySkip(codec)
                val read = avformat.av_read_frame(opened.format, decodedPacket)
                if (read < 0) {
                    avcodec.avcodec_send_packet(codec, null)
                } else {
                    if (decodedPacket.stream_index() != stream.index()) {
                        avcodec.av_packet_unref(decodedPacket)
                        continue
                    }
                    var sent = avcodec.avcodec_send_packet(codec, decodedPacket)
                    if (sent == avutil.AVERROR_EAGAIN()) {
                        if (!receive(codec, stream, opened, decoded, generation, dropBefore) { emitted = true }) {
                            avcodec.av_packet_unref(decodedPacket)
                            continue
                        }
                        sent = avcodec.avcodec_send_packet(codec, decodedPacket)
                    }
                    avcodec.av_packet_unref(decodedPacket)
                }
                var lastDropped: AVFrame? = null
                val completed = receive(codec, stream, opened, decoded, generation, dropBefore, onDrop = { dropped ->
                    lastDropped?.let { avutil.av_frame_free(it) }
                    lastDropped = avutil.av_frame_clone(dropped)
                }) { emitted = true }
                lastDropped?.let { candidate ->
                    fallback?.let { avutil.av_frame_free(it) }
                    fallback = candidate
                }
                if (!completed) continue
                if (read < 0) {
                    if (!emitted) {
                        fallback?.let { last ->
                            val pts = opened.seconds(stream, last.best_effort_timestamp())
                            offerFrame(wrap(last, generation, if (pts.isNaN()) 0.0 else pts))
                            fallback = null
                            emitted = true
                        }
                    }
                    eof = true
                    ended = generation
                }
            }
            fallback?.let { avutil.av_frame_free(it) }
        }

        private fun applySkip(codec: AVCodecContext) {
            val wanted = skipNonReference
            if (wanted == appliedSkip) return
            appliedSkip = wanted
            codec.skip_frame(if (wanted) avcodec.AVDISCARD_NONREF else avcodec.AVDISCARD_DEFAULT)
        }

        private fun receive(
            codec: AVCodecContext,
            stream: AVStream,
            opened: FfmpegInput,
            decoded: AVFrame,
            generation: Int,
            dropBefore: Double,
            onDrop: ((AVFrame) -> Unit)? = null,
            onEmit: () -> Unit,
        ): Boolean {
            while (true) {
                val result = avcodec.avcodec_receive_frame(codec, decoded)
                if (result != 0) return true
                val pts = opened.seconds(stream, decoded.best_effort_timestamp())
                if (!pts.isNaN() && pts < dropBefore) {
                    onDrop?.invoke(decoded)
                    avutil.av_frame_unref(decoded)
                    continue
                }
                val video = convert(decoded, generation, if (pts.isNaN()) 0.0 else pts)
                avutil.av_frame_unref(decoded)
                if (!offerFrame(video)) return false
                onEmit()
            }
        }

        private fun offerFrame(video: VideoFrame): Boolean {
            while (!frames.offer(video, 20, TimeUnit.MILLISECONDS)) {
                if (interruptedByCommand()) {
                    video.release()
                    return false
                }
            }
            return true
        }

        private fun drainStale(generation: Int) {
            val keep = ArrayList<VideoFrame>()
            while (true) {
                val next = frames.poll() ?: break
                if (next.generation == generation) keep += next else next.release()
            }
            keep.forEach { frames.offer(it) }
        }

        private fun convert(source: AVFrame, generation: Int, pts: Double): VideoFrame {
            val format = source.format()
            if (format == avutil.AV_PIX_FMT_YUV420P || format == avutil.AV_PIX_FMT_YUVJ420P || format == avutil.AV_PIX_FMT_NV12) {
                return wrap(avutil.av_frame_clone(source), generation, pts)
            }
            val target = convertedPool.poll()?.takeIf { it.width() == source.width() && it.height() == source.height() }
                ?: allocateConverted(source.width(), source.height())
            scaler = swscale.sws_getCachedContext(
                scaler, source.width(), source.height(), format,
                source.width(), source.height(), avutil.AV_PIX_FMT_YUV420P,
                swscale.SWS_BILINEAR, null, null, null as DoubleArray?,
            )
            swscale.sws_scale_frame(scaler, target, source)
            target.colorspace(source.colorspace())
            target.color_range(source.color_range())
            return wrap(target, generation, pts) { convertedPool.offer(target) }
        }

        private fun allocateConverted(width: Int, height: Int): AVFrame {
            val created = avutil.av_frame_alloc()
            created.format(avutil.AV_PIX_FMT_YUV420P)
            created.width(width)
            created.height(height)
            if (avutil.av_frame_get_buffer(created, 32) < 0) throw MediaException("не хватило памяти на кадр")
            return created
        }

        private fun wrap(owned: AVFrame, generation: Int, pts: Double, recycle: (() -> Unit)? = null): VideoFrame {
            val format = owned.format()
            val layout = if (format == avutil.AV_PIX_FMT_NV12) FrameLayout.NV12 else FrameLayout.I420
            val planeCount = if (layout == FrameLayout.NV12) 2 else 3
            val planes = LongArray(planeCount) { owned.data(it).address() }
            val strides = IntArray(planeCount) { owned.linesize(it) }
            val matrix = when (owned.colorspace()) {
                avutil.AVCOL_SPC_BT709 -> ColorMatrix.BT709
                avutil.AVCOL_SPC_BT470BG, avutil.AVCOL_SPC_SMPTE170M -> ColorMatrix.BT601
                avutil.AVCOL_SPC_BT2020_NCL, avutil.AVCOL_SPC_BT2020_CL -> ColorMatrix.BT2020
                else -> if (owned.height() >= 720) ColorMatrix.BT709 else ColorMatrix.BT601
            }
            val full = owned.color_range() == avutil.AVCOL_RANGE_JPEG || format == avutil.AV_PIX_FMT_YUVJ420P
            return VideoFrame(generation, pts, owned.width(), owned.height(), layout, planes, strides, matrix, full) {
                if (recycle != null) {
                    if (closed) avutil.av_frame_free(owned) else recycle()
                } else {
                    avutil.av_frame_free(owned)
                }
            }
        }

        override fun cleanup() {
            packet?.let { avcodec.av_packet_free(it) }
            frame?.let { avutil.av_frame_free(it) }
            scaler?.let { swscale.sws_freeContext(it) }
            while (true) convertedPool.poll()?.let { avutil.av_frame_free(it) } ?: break
            input?.close()
            packet = null
            frame = null
            scaler = null
            input = null
        }
    }

    companion object {
        const val CAPACITY = 6
        private const val HALF_FRAME = 0.008
    }
}

internal class FfmpegAudioReader(private val path: String, private val outputChannels: Int) : AudioReader {

    override val chunks: BlockingQueue<AudioChunk> = ArrayBlockingQueue(CAPACITY)

    private val worker = Worker()

    override val failure: String? get() = worker.failureText

    override val endedGeneration: Int get() = worker.ended

    override fun start() {
        worker.start()
    }

    override fun seek(target: Double, generation: Int, tempo: Double) {
        worker.seek(SeekRequest(target, generation, tempo))
    }

    override fun close() {
        worker.shutdown()
        drainChunks(chunks)
    }

    private inner class Worker : FfmpegReaderThread("SME Video Audio") {

        private var input: FfmpegInput? = null
        private var packet: AVPacket? = null
        private var frame: AVFrame? = null
        private var resampler: SwrContext? = null
        private var resamplerKey = ""
        private var graph: AVFilterGraph? = null
        private var graphSource: AVFilterContext? = null
        private var graphSink: AVFilterContext? = null
        private var tempoIn: AVFrame? = null
        private var tempoOut: AVFrame? = null
        private val outLayout = AVChannelLayout()
        private val pool = ConcurrentLinkedQueue<ByteBuffer>()

        private var generation = -1
        private var tempo = 1.0
        private var trimUntil = Double.NEGATIVE_INFINITY
        private var mediaCursor = Double.NaN

        fun seek(request: SeekRequest) = requestSeek(request)

        override fun body() {
            avutil.av_channel_layout_default(outLayout, outputChannels)
            val opened = FfmpegInput.open(path)
            input = opened
            val stream = opened.openDecoder(avutil.AVMEDIA_TYPE_AUDIO, threads = 1) ?: throw MediaException("в файле нет аудиодорожки")
            val codec = opened.codec!!
            val decodedPacket = avcodec.av_packet_alloc()
            packet = decodedPacket
            val decoded = avutil.av_frame_alloc()
            frame = decoded
            var eof = false
            while (!closed) {
                val request = pending.getAndSet(null)
                if (request != null) {
                    generation = request.generation
                    trimUntil = request.target
                    mediaCursor = Double.NaN
                    eof = false
                    ended = -1
                    drainStale()
                    resampler?.let { swresample.swr_free(it) }
                    resampler = null
                    resamplerKey = ""
                    rebuildTempo(request.tempo)
                    val timestamp = opened.toStreamTime(stream, (request.target - PREROLL).coerceAtLeast(0.0))
                    avformat.av_seek_frame(opened.format, stream.index(), timestamp, avformat.AVSEEK_FLAG_BACKWARD)
                    avcodec.avcodec_flush_buffers(codec)
                }
                if (generation < 0 || eof) {
                    idle()
                    continue
                }
                val read = avformat.av_read_frame(opened.format, decodedPacket)
                if (read < 0) {
                    avcodec.avcodec_send_packet(codec, null)
                } else {
                    if (decodedPacket.stream_index() != stream.index()) {
                        avcodec.av_packet_unref(decodedPacket)
                        continue
                    }
                    avcodec.avcodec_send_packet(codec, decodedPacket)
                    avcodec.av_packet_unref(decodedPacket)
                }
                var interrupted = false
                while (avcodec.avcodec_receive_frame(codec, decoded) == 0) {
                    val pts = opened.seconds(stream, decoded.best_effort_timestamp())
                    val ok = process(decoded, pts)
                    avutil.av_frame_unref(decoded)
                    if (!ok) {
                        interrupted = true
                        break
                    }
                }
                if (interrupted) continue
                if (read < 0) {
                    eof = true
                    ended = generation
                }
            }
        }

        private fun process(source: AVFrame, framePts: Double): Boolean {
            val rate = source.sample_rate()
            val count = source.nb_samples()
            if (count <= 0 || rate <= 0) return true
            val start = if (framePts.isNaN()) (if (mediaCursor.isNaN()) trimUntil.coerceAtLeast(0.0) else mediaCursor) else framePts
            val end = start + count.toDouble() / rate
            if (end <= trimUntil) return true
            val swr = resamplerFor(source) ?: return true
            val capacity = swresample.swr_get_out_samples(swr, count).coerceAtLeast(1)
            val buffer = acquire(capacity * outputChannels * 2)
            val outPointer = BytePointer(buffer)
            val outPlanes = PointerPointer<BytePointer>(1L)
            outPlanes.put(0L, outPointer)
            val produced = swresample.swr_convert(swr, outPlanes, capacity, source.extended_data(), count)
            outPlanes.close()
            outPointer.close()
            if (produced <= 0) {
                release(buffer)
                return true
            }
            buffer.limit(produced * outputChannels * 2)
            var chunkStart = start
            if (start < trimUntil) {
                val skipFrames = ((trimUntil - start) * OUTPUT_RATE).toInt().coerceIn(0, produced)
                buffer.position(skipFrames * outputChannels * 2)
                chunkStart = trimUntil
            }
            if (!buffer.hasRemaining()) {
                release(buffer)
                return true
            }
            if (mediaCursor.isNaN()) mediaCursor = chunkStart
            if (graph == null) {
                val frames = buffer.remaining() / (outputChannels * 2)
                mediaCursor = chunkStart + frames.toDouble() / OUTPUT_RATE
                return offerChunk(buffer, chunkStart, frames.toDouble() / OUTPUT_RATE, frames)
            }
            return stretch(buffer)
        }

        private fun stretch(pcm: ByteBuffer): Boolean {
            val source = graphSource ?: return true
            val sink = graphSink ?: return true
            val input = tempoIn!!
            val output = tempoOut!!
            val frames = pcm.remaining() / (outputChannels * 2)
            avutil.av_frame_unref(input)
            input.format(avutil.AV_SAMPLE_FMT_S16)
            input.sample_rate(OUTPUT_RATE)
            avutil.av_channel_layout_copy(input.ch_layout(), outLayout)
            input.nb_samples(frames)
            if (avutil.av_frame_get_buffer(input, 0) < 0) {
                release(pcm)
                return true
            }
            input.data(0).capacity(pcm.remaining().toLong()).asByteBuffer().put(pcm)
            release(pcm)
            if (avfilter.av_buffersrc_add_frame(source, input) < 0) return true
            while (avfilter.av_buffersink_get_frame(sink, output) >= 0) {
                val produced = output.nb_samples()
                val bytes = produced * outputChannels * 2
                val chunk = acquire(bytes)
                chunk.put(output.data(0).capacity(bytes.toLong()).asByteBuffer())
                chunk.flip()
                avutil.av_frame_unref(output)
                val duration = produced.toDouble() / OUTPUT_RATE * tempo
                val start = mediaCursor
                mediaCursor += duration
                if (!offerChunk(chunk, start, duration, produced)) return false
            }
            return true
        }

        private fun offerChunk(buffer: ByteBuffer, start: Double, duration: Double, frames: Int): Boolean {
            val chunk = AudioChunk(generation, start, duration, buffer, frames, OUTPUT_RATE, outputChannels) { release(buffer) }
            while (!chunks.offer(chunk, 20, TimeUnit.MILLISECONDS)) {
                if (interruptedByCommand()) {
                    chunk.release()
                    return false
                }
            }
            return true
        }

        private fun resamplerFor(source: AVFrame): SwrContext? {
            val key = "${source.format()}|${source.sample_rate()}|${source.ch_layout().nb_channels()}|${source.ch_layout().order()}|${source.ch_layout().u_mask()}"
            if (resampler != null && key == resamplerKey) return resampler
            resampler?.let { swresample.swr_free(it) }
            val holder = PointerPointer<SwrContext>(1)
            holder.put(0L, null as org.bytedeco.javacpp.Pointer?)
            val result = swresample.swr_alloc_set_opts2(
                holder, outLayout, avutil.AV_SAMPLE_FMT_S16, OUTPUT_RATE,
                source.ch_layout(), source.format(), source.sample_rate(), 0, null,
            )
            val created = if (result >= 0) SwrContext(holder.get(0)) else null
            holder.close()
            if (created == null || created.isNull || swresample.swr_init(created) < 0) {
                created?.let { if (!it.isNull) swresample.swr_free(it) }
                resampler = null
                throw MediaException("не удалось подготовить преобразование звука")
            }
            resampler = created
            resamplerKey = key
            return created
        }

        private fun rebuildTempo(value: Double) {
            freeGraph()
            tempo = value
            if (value == 1.0) return
            val created = avfilter.avfilter_graph_alloc() ?: throw MediaException("не удалось создать фильтр темпа")
            graph = created
            val layoutName = if (outputChannels == 1) "mono" else "stereo"
            val args = "time_base=1/$OUTPUT_RATE:sample_rate=$OUTPUT_RATE:sample_fmt=s16:channel_layout=$layoutName"
            val source = createFilter(created, "abuffer", "in", args)
            val sink = createFilter(created, "abuffersink", "out", null)
            var previous = source
            for ((index, stage) in tempoStages(value).withIndex()) {
                val next = createFilter(created, "atempo", "tempo$index", String.format(java.util.Locale.ROOT, "tempo=%.6f", stage))
                check(avfilter.avfilter_link(previous, 0, next, 0) >= 0)
                previous = next
            }
            check(avfilter.avfilter_link(previous, 0, sink, 0) >= 0)
            check(avfilter.avfilter_graph_config(created, null) >= 0)
            graphSource = source
            graphSink = sink
            if (tempoIn == null) tempoIn = avutil.av_frame_alloc()
            if (tempoOut == null) tempoOut = avutil.av_frame_alloc()
        }

        private fun createFilter(owner: AVFilterGraph, filter: String, label: String, args: String?): AVFilterContext {
            val holder = PointerPointer<AVFilterContext>(1)
            holder.put(0L, null as org.bytedeco.javacpp.Pointer?)
            val result = avfilter.avfilter_graph_create_filter(
                holder, avfilter.avfilter_get_by_name(filter), BytePointer(label),
                args?.let { BytePointer(it) }, null, owner,
            )
            check(result >= 0)
            val context = AVFilterContext(holder.get(0))
            holder.close()
            return context
        }

        private fun check(ok: Boolean) {
            if (!ok) throw MediaException("фильтр темпа не собрался")
        }

        private fun tempoStages(value: Double): List<Double> {
            val stages = ArrayList<Double>()
            var rest = value
            while (rest < 0.5) {
                stages += 0.5
                rest /= 0.5
            }
            while (rest > 2.0) {
                stages += 2.0
                rest /= 2.0
            }
            stages += rest
            return stages
        }

        private fun freeGraph() {
            graph?.let { avfilter.avfilter_graph_free(it) }
            graph = null
            graphSource = null
            graphSink = null
        }

        private fun drainStale() {
            val keep = ArrayList<AudioChunk>()
            while (true) {
                val next = chunks.poll() ?: break
                if (next.generation == generation) keep += next else next.release()
            }
            keep.forEach { chunks.offer(it) }
        }

        private fun acquire(bytes: Int): ByteBuffer {
            val candidate = pool.poll()
            if (candidate != null && candidate.capacity() >= bytes) {
                candidate.clear()
                candidate.limit(bytes)
                return candidate
            }
            return ByteBuffer.allocateDirect(maxOf(bytes, MIN_BUFFER)).order(ByteOrder.nativeOrder()).also { it.limit(bytes) }
        }

        private fun release(buffer: ByteBuffer) {
            if (!closed && pool.size < POOL_LIMIT) pool.offer(buffer)
        }

        override fun cleanup() {
            freeGraph()
            tempoIn?.let { avutil.av_frame_free(it) }
            tempoOut?.let { avutil.av_frame_free(it) }
            resampler?.let { swresample.swr_free(it) }
            packet?.let { avcodec.av_packet_free(it) }
            frame?.let { avutil.av_frame_free(it) }
            avutil.av_channel_layout_uninit(outLayout)
            input?.close()
            tempoIn = null
            tempoOut = null
            resampler = null
            packet = null
            frame = null
            input = null
            pool.clear()
        }
    }

    companion object {
        const val OUTPUT_RATE = 48_000
        const val CAPACITY = 48
        private const val PREROLL = 0.05
        private const val MIN_BUFFER = 8192
        private const val POOL_LIMIT = 96
    }
}
