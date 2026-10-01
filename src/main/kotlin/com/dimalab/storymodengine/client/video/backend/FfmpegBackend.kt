package com.dimalab.storymodengine.client.video.backend

import com.dimalab.storymodengine.client.video.AudioReader
import com.dimalab.storymodengine.client.video.AudioTrackInfo
import com.dimalab.storymodengine.client.video.MediaBackend
import com.dimalab.storymodengine.client.video.MediaException
import com.dimalab.storymodengine.client.video.MediaInfo
import com.dimalab.storymodengine.client.video.ResolvedSource
import com.dimalab.storymodengine.client.video.ThumbnailImage
import com.dimalab.storymodengine.client.video.VideoReader
import com.dimalab.storymodengine.client.video.VideoTrackInfo
import org.bytedeco.ffmpeg.avcodec.AVCodecContext
import org.bytedeco.ffmpeg.avcodec.AVCodecParameters
import org.bytedeco.ffmpeg.avformat.AVFormatContext
import org.bytedeco.ffmpeg.avformat.AVStream
import org.bytedeco.ffmpeg.avutil.AVFrame
import org.bytedeco.ffmpeg.global.avcodec
import org.bytedeco.ffmpeg.global.avformat
import org.bytedeco.ffmpeg.global.avutil
import org.bytedeco.ffmpeg.global.swscale
import org.bytedeco.javacpp.BytePointer
import org.bytedeco.javacpp.IntPointer
import org.bytedeco.javacpp.PointerPointer
import kotlin.math.abs
import kotlin.math.roundToInt

object FfmpegBackend : MediaBackend {

    override val name: String = "FFmpeg"

    override fun available(): Boolean {
        if (FfmpegRuntime.state == FfmpegRuntime.State.UNLOADED) FfmpegRuntime.preload()
        return FfmpegRuntime.state != FfmpegRuntime.State.FAILED
    }

    override fun status(): String = FfmpegRuntime.describe()

    override fun probe(resolved: ResolvedSource, label: String): MediaInfo {
        requireRuntime()
        val input = FfmpegInput.open(resolved.path.toString())
        try {
            val format = input.format
            val videoIndex = avformat.av_find_best_stream(format, avutil.AVMEDIA_TYPE_VIDEO, -1, -1, null as PointerPointer<*>?, 0)
            val audioIndex = avformat.av_find_best_stream(format, avutil.AVMEDIA_TYPE_AUDIO, -1, videoIndex, null as PointerPointer<*>?, 0)
            val video = if (videoIndex >= 0) videoInfo(format.streams(videoIndex)) else null
            val audio = if (audioIndex >= 0) audioInfo(format.streams(audioIndex)) else null
            if (video == null && audio == null) throw MediaException("в файле нет ни видео, ни аудио")
            val duration = if (format.duration() != avutil.AV_NOPTS_VALUE) format.duration() / avutil.AV_TIME_BASE.toDouble() else 0.0
            val container = format.iformat()?.name()?.string ?: "?"
            return MediaInfo(label, container, duration, format.bit_rate(), resolved.size, video, audio)
        } finally {
            input.close()
        }
    }

    override fun openVideo(resolved: ResolvedSource, info: MediaInfo): VideoReader? {
        if (info.video == null) return null
        requireRuntime()
        return FfmpegVideoReader(resolved.path.toString())
    }

    override fun openAudio(resolved: ResolvedSource, info: MediaInfo, channels: Int): AudioReader? {
        if (info.audio == null) return null
        requireRuntime()
        return FfmpegAudioReader(resolved.path.toString(), channels)
    }

    override fun thumbnail(resolved: ResolvedSource, info: MediaInfo, at: Double, maxWidth: Int, maxHeight: Int): ThumbnailImage? {
        if (info.video == null) return null
        requireRuntime()
        val input = FfmpegInput.open(resolved.path.toString())
        try {
            val stream = input.openDecoder(avutil.AVMEDIA_TYPE_VIDEO, threads = 2) ?: return null
            val codec = input.codec ?: return null
            val target = at.coerceIn(0.0, (info.duration - 0.1).coerceAtLeast(0.0))
            avformat.av_seek_frame(input.format, stream.index(), input.toStreamTime(stream, target), avformat.AVSEEK_FLAG_BACKWARD)
            avcodec.avcodec_flush_buffers(codec)
            val packet = avcodec.av_packet_alloc()
            val frame = avutil.av_frame_alloc()
            var picked: AVFrame? = null
            try {
                var packets = 0
                while (picked == null && packets < 4000) {
                    val read = avformat.av_read_frame(input.format, packet)
                    if (read < 0) {
                        avcodec.avcodec_send_packet(codec, null)
                    } else {
                        packets++
                        if (packet.stream_index() != stream.index()) {
                            avcodec.av_packet_unref(packet)
                            continue
                        }
                        avcodec.avcodec_send_packet(codec, packet)
                        avcodec.av_packet_unref(packet)
                    }
                    while (avcodec.avcodec_receive_frame(codec, frame) == 0) {
                        val pts = input.seconds(stream, frame.best_effort_timestamp())
                        if (pts + 0.0001 >= target || read < 0) {
                            picked?.let { avutil.av_frame_free(it) }
                            picked = avutil.av_frame_clone(frame)
                        }
                        avutil.av_frame_unref(frame)
                        if (picked != null) break
                    }
                    if (read < 0) break
                }
                val source = picked ?: return null
                val rotation = info.video.rotation
                val sourceWidth = info.video.displayWidth
                val sourceHeight = info.video.displayHeight
                val swapped = rotation == 90 || rotation == 270
                val logicalWidth = if (swapped) sourceHeight else sourceWidth
                val logicalHeight = if (swapped) sourceWidth else sourceHeight
                val scale = minOf(maxWidth / logicalWidth.toDouble(), maxHeight / logicalHeight.toDouble(), 1.0)
                val outWidth = (sourceWidth * scale).roundToInt().coerceAtLeast(2)
                val outHeight = (sourceHeight * scale).roundToInt().coerceAtLeast(2)
                val rgba = scaleToRgba(source, outWidth, outHeight)
                avutil.av_frame_free(source)
                val rotated = rotateRgba(rgba, outWidth, outHeight, rotation)
                return ThumbnailImage(if (swapped) outHeight else outWidth, if (swapped) outWidth else outHeight, rotated, target)
            } finally {
                avcodec.av_packet_free(packet)
                avutil.av_frame_free(frame)
            }
        } finally {
            input.close()
        }
    }

    private fun requireRuntime() {
        if (!FfmpegRuntime.ensure()) throw MediaException(FfmpegRuntime.describe())
    }

    private fun scaleToRgba(frame: AVFrame, width: Int, height: Int): ByteArray {
        val context = swscale.sws_getContext(
            frame.width(), frame.height(), frame.format(),
            width, height, avutil.AV_PIX_FMT_RGBA,
            swscale.SWS_BICUBIC, null, null, null as DoubleArray?,
        ) ?: throw MediaException("не удалось подготовить масштабирование кадра")
        val output = avutil.av_frame_alloc()
        try {
            output.format(avutil.AV_PIX_FMT_RGBA)
            output.width(width)
            output.height(height)
            if (avutil.av_frame_get_buffer(output, 32) < 0) throw MediaException("не хватило памяти на кадр")
            swscale.sws_scale_frame(context, output, frame)
            val bytes = ByteArray(width * height * 4)
            val stride = output.linesize(0)
            val data = output.data(0)
            for (row in 0 until height) {
                data.position(row.toLong() * stride).get(bytes, row * width * 4, width * 4)
            }
            return bytes
        } finally {
            avutil.av_frame_free(output)
            swscale.sws_freeContext(context)
        }
    }

    private fun rotateRgba(source: ByteArray, width: Int, height: Int, rotation: Int): ByteArray {
        if (rotation == 0) return source
        val out = ByteArray(source.size)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val (nx, ny, nw) = when (rotation) {
                    90 -> Triple(height - 1 - y, x, height)
                    180 -> Triple(width - 1 - x, height - 1 - y, width)
                    else -> Triple(y, width - 1 - x, height)
                }
                System.arraycopy(source, (y * width + x) * 4, out, (ny * nw + nx) * 4, 4)
            }
        }
        return out
    }

    private fun videoInfo(stream: AVStream): VideoTrackInfo {
        val parameters = stream.codecpar()
        val width = parameters.width()
        val height = parameters.height()
        val sar = parameters.sample_aspect_ratio().takeIf { it.num() > 0 && it.den() > 0 } ?: stream.sample_aspect_ratio()
        val sarValue = if (sar.num() > 0 && sar.den() > 0) sar.num().toDouble() / sar.den() else 1.0
        val displayWidth = if (abs(sarValue - 1.0) < 0.001) width else (width * sarValue).roundToInt()
        val frameRate = stream.avg_frame_rate().takeIf { it.num() > 0 && it.den() > 0 } ?: stream.r_frame_rate()
        val fps = if (frameRate.num() > 0 && frameRate.den() > 0) frameRate.num().toDouble() / frameRate.den() else 0.0
        return VideoTrackInfo(
            codec = avcodec.avcodec_get_name(parameters.codec_id()).string,
            codecName = codecTitle(parameters),
            profile = avcodec.avcodec_profile_name(parameters.codec_id(), parameters.profile())?.string,
            level = parameters.level(),
            width = width,
            height = height,
            displayWidth = displayWidth,
            displayHeight = height,
            fps = fps,
            pixelFormat = avutil.av_get_pix_fmt_name(parameters.format())?.string ?: "?",
            colorSpace = colorSpaceName(parameters.color_space(), height),
            colorRange = if (parameters.color_range() == avutil.AVCOL_RANGE_JPEG) "полный (0–255)" else "ограниченный (16–235)",
            rotation = rotationOf(parameters),
            bitRate = parameters.bit_rate(),
            frameCount = stream.nb_frames(),
        )
    }

    private fun audioInfo(stream: AVStream): AudioTrackInfo {
        val parameters = stream.codecpar()
        val layout = BytePointer(64L)
        avutil.av_channel_layout_describe(parameters.ch_layout(), layout, 64L)
        val described = cString(layout, 64)
        layout.close()
        return AudioTrackInfo(
            codec = avcodec.avcodec_get_name(parameters.codec_id()).string,
            codecName = codecTitle(parameters),
            profile = avcodec.avcodec_profile_name(parameters.codec_id(), parameters.profile())?.string,
            sampleRate = parameters.sample_rate(),
            channels = parameters.ch_layout().nb_channels(),
            layout = described,
            bitRate = parameters.bit_rate(),
        )
    }

    private fun codecTitle(parameters: AVCodecParameters): String = when (val name = avcodec.avcodec_get_name(parameters.codec_id()).string) {
        "h264" -> "H.264"
        "hevc" -> "H.265 / HEVC"
        "av1" -> "AV1"
        "vp9" -> "VP9"
        "aac" -> "AAC"
        "mp3", "mp3float" -> "MP3"
        "opus" -> "Opus"
        else -> name.uppercase()
    }

    private fun colorSpaceName(space: Int, height: Int): String = when (space) {
        avutil.AVCOL_SPC_BT709 -> "BT.709"
        avutil.AVCOL_SPC_BT470BG, avutil.AVCOL_SPC_SMPTE170M -> "BT.601"
        avutil.AVCOL_SPC_BT2020_NCL, avutil.AVCOL_SPC_BT2020_CL -> "BT.2020"
        else -> if (height >= 720) "BT.709 (по умолчанию)" else "BT.601 (по умолчанию)"
    }

    internal fun rotationOf(parameters: AVCodecParameters): Int {
        val side = avcodec.av_packet_side_data_get(parameters.coded_side_data(), parameters.nb_coded_side_data(), avcodec.AV_PKT_DATA_DISPLAYMATRIX)
            ?: return 0
        if (side.isNull || side.size() < 36) return 0
        val angle = avutil.av_display_rotation_get(IntPointer(side.data()))
        if (angle.isNaN()) return 0
        val normalized = ((-angle).roundToInt() % 360 + 360) % 360
        return ((normalized + 45) / 90 * 90) % 360
    }

    private fun cString(buffer: BytePointer, size: Int): String {
        val bytes = ByteArray(size)
        buffer.position(0L).get(bytes)
        val end = bytes.indexOf(0.toByte()).let { if (it < 0) bytes.size else it }
        return String(bytes, 0, end, Charsets.UTF_8).trim()
    }

    internal fun errorText(code: Int): String {
        val buffer = BytePointer(256L)
        val text = try {
            if (avutil.av_strerror(code, buffer, 256L) < 0) return "код ошибки $code"
            cString(buffer, 256)
        } finally {
            buffer.close()
        }
        return text.ifEmpty { "код ошибки $code" }
    }
}

internal class FfmpegInput private constructor(val format: AVFormatContext) : AutoCloseable {

    var codec: AVCodecContext? = null
        private set

    private val origin: Double = if (format.start_time() != avutil.AV_NOPTS_VALUE) format.start_time() / avutil.AV_TIME_BASE.toDouble() else 0.0

    fun openDecoder(type: Int, threads: Int): AVStream? {
        val index = avformat.av_find_best_stream(format, type, -1, -1, null as PointerPointer<*>?, 0)
        if (index < 0) return null
        val stream = format.streams(index)
        val decoder = avcodec.avcodec_find_decoder(stream.codecpar().codec_id())
            ?: throw MediaException("кодек ${avcodec.avcodec_get_name(stream.codecpar().codec_id()).string} не поддерживается")
        val context = avcodec.avcodec_alloc_context3(decoder) ?: throw MediaException("не удалось создать декодер")
        avcodec.avcodec_parameters_to_context(context, stream.codecpar())
        context.pkt_timebase(stream.time_base())
        context.thread_count(threads)
        context.thread_type(THREAD_FRAME or THREAD_SLICE)
        val opened = avcodec.avcodec_open2(context, decoder, null as PointerPointer<*>?)
        if (opened < 0) {
            avcodec.avcodec_free_context(context)
            throw MediaException("декодер не открылся: ${FfmpegBackend.errorText(opened)}")
        }
        codec = context
        return stream
    }

    fun seconds(stream: AVStream, timestamp: Long): Double {
        if (timestamp == avutil.AV_NOPTS_VALUE) return Double.NaN
        val base = stream.time_base()
        return timestamp * base.num().toDouble() / base.den() - origin
    }

    fun toStreamTime(stream: AVStream, seconds: Double): Long {
        val base = stream.time_base()
        return ((seconds + origin) * base.den() / base.num()).toLong()
    }

    override fun close() {
        codec?.let { avcodec.avcodec_free_context(it) }
        codec = null
        avformat.avformat_close_input(format)
    }

    companion object {
        private const val THREAD_FRAME = 1
        private const val THREAD_SLICE = 2

        fun open(path: String): FfmpegInput {
            val format = avformat.avformat_alloc_context() ?: throw MediaException("не удалось выделить память под контейнер")
            val opened = avformat.avformat_open_input(format, path, null, null)
            if (opened < 0) throw MediaException("файл не открылся: ${FfmpegBackend.errorText(opened)}")
            val info = avformat.avformat_find_stream_info(format, null as PointerPointer<*>?)
            if (info < 0) {
                avformat.avformat_close_input(format)
                throw MediaException("файл повреждён или не является видео: ${FfmpegBackend.errorText(info)}")
            }
            return FfmpegInput(format)
        }
    }
}
