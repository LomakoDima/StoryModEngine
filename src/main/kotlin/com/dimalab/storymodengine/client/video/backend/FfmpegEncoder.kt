package com.dimalab.storymodengine.client.video.backend

import com.dimalab.storymodengine.client.video.MediaException
import org.bytedeco.ffmpeg.avcodec.AVCodec
import org.bytedeco.ffmpeg.avcodec.AVCodecContext
import org.bytedeco.ffmpeg.avcodec.AVPacket
import org.bytedeco.ffmpeg.avformat.AVFormatContext
import org.bytedeco.ffmpeg.avformat.AVIOContext
import org.bytedeco.ffmpeg.avformat.AVStream
import org.bytedeco.ffmpeg.avutil.AVDictionary
import org.bytedeco.ffmpeg.avutil.AVFrame
import org.bytedeco.ffmpeg.global.avcodec
import org.bytedeco.ffmpeg.global.avformat
import org.bytedeco.ffmpeg.global.avutil
import org.bytedeco.ffmpeg.global.swscale
import org.bytedeco.ffmpeg.swscale.SwsContext
import org.bytedeco.javacpp.BytePointer
import org.bytedeco.javacpp.FloatPointer
import java.nio.ByteBuffer

class EncoderSettings(
    @JvmField val path: String,
    @JvmField val width: Int,
    @JvmField val height: Int,
    @JvmField val fps: Int,
    @JvmField val bitRate: Long,
    @JvmField val encoder: String?,
    @JvmField val audio: Boolean,
)

class FfmpegEncoder(private val settings: EncoderSettings) : AutoCloseable {

    var encoderName: String = ""
        private set

    private val format: AVFormatContext
    private var video: AVCodecContext? = null
    private var videoStream: AVStream? = null
    private var audio: AVCodecContext? = null
    private var audioStream: AVStream? = null
    private var sws: SwsContext? = null
    private val packet: AVPacket = avcodec.av_packet_alloc()
    private val frame: AVFrame = avutil.av_frame_alloc()
    private val source: AVFrame = avutil.av_frame_alloc()
    private var opened = false
    private var finished = false
    private var audioSamples = 0L

    init {
        if (!FfmpegRuntime.ensure(30)) throw MediaException("FFmpeg недоступен: ${FfmpegRuntime.describe()}")
        if (settings.width % 2 != 0 || settings.height % 2 != 0) throw MediaException("размер кадра должен быть чётным")
        val context = AVFormatContext(null)
        val allocated = avformat.avformat_alloc_output_context2(context, null, "mp4", settings.path)
        if (allocated < 0 || context.isNull) throw MediaException("не удалось создать контейнер mp4: ${FfmpegBackend.errorText(allocated)}")
        format = context
        try {
            openVideo()
            if (settings.audio) openAudio()
            val io = AVIOContext(null)
            val ioResult = avformat.avio_open(io, settings.path, avformat.AVIO_FLAG_WRITE)
            if (ioResult < 0) throw MediaException("файл не открылся для записи: ${FfmpegBackend.errorText(ioResult)}")
            format.pb(io)
            val options = AVDictionary(null)
            avutil.av_dict_set(options, "movflags", "+faststart", 0)
            val header = avformat.avformat_write_header(format, options)
            avutil.av_dict_free(options)
            if (header < 0) throw MediaException("не удалось записать заголовок: ${FfmpegBackend.errorText(header)}")
            opened = true
        } catch (e: Exception) {
            release()
            throw e
        }
    }

    private fun openVideo() {
        val candidates = settings.encoder?.let { listOf(it) } ?: listOf("h264_nvenc", "h264_mf", "libopenh264", "mpeg4")
        var lastError = "нет подходящего кодировщика"
        for (name in candidates) {
            val codec = avcodec.avcodec_find_encoder_by_name(name) ?: continue
            val context = avcodec.avcodec_alloc_context3(codec) ?: continue
            context.width(settings.width)
            context.height(settings.height)
            context.time_base(avutil.av_make_q(1, settings.fps))
            context.framerate(avutil.av_make_q(settings.fps, 1))
            context.pix_fmt(pixelFormat(codec))
            context.bit_rate(settings.bitRate)
            context.gop_size(settings.fps * 2)
            context.max_b_frames(0)
            if (format.oformat().flags() and avformat.AVFMT_GLOBALHEADER != 0) {
                context.flags(context.flags() or avcodec.AV_CODEC_FLAG_GLOBAL_HEADER)
            }
            val options = AVDictionary(null)
            when (name) {
                "h264_nvenc" -> {
                    avutil.av_dict_set(options, "preset", "p5", 0)
                    avutil.av_dict_set(options, "rc", "vbr", 0)
                }
                "libopenh264" -> avutil.av_dict_set(options, "allow_skip_frames", "0", 0)
            }
            val result = avcodec.avcodec_open2(context, codec, options)
            avutil.av_dict_free(options)
            if (result < 0) {
                lastError = "$name: ${FfmpegBackend.errorText(result)}"
                avcodec.avcodec_free_context(context)
                continue
            }
            val stream = avformat.avformat_new_stream(format, null) ?: throw MediaException("не удалось создать видеодорожку")
            avcodec.avcodec_parameters_from_context(stream.codecpar(), context)
            stream.time_base(context.time_base())
            stream.avg_frame_rate(avutil.av_make_q(settings.fps, 1))
            video = context
            videoStream = stream
            encoderName = name
            frame.format(context.pix_fmt())
            frame.width(settings.width)
            frame.height(settings.height)
            if (avutil.av_frame_get_buffer(frame, 32) < 0) throw MediaException("не хватило памяти на кадр")
            sws = swscale.sws_getContext(
                settings.width, settings.height, avutil.AV_PIX_FMT_RGBA,
                settings.width, settings.height, context.pix_fmt(),
                swscale.SWS_BICUBIC, null, null, null as DoubleArray?,
            ) ?: throw MediaException("не удалось подготовить преобразование цвета")
            return
        }
        throw MediaException("H.264 не кодируется: $lastError")
    }

    private fun pixelFormat(codec: AVCodec): Int {
        val list = codec.pix_fmts() ?: return avutil.AV_PIX_FMT_YUV420P
        val supported = ArrayList<Int>()
        var index = 0L
        while (index < 64) {
            val value = list.get(index)
            if (value < 0) break
            supported += value
            index++
        }
        return when {
            supported.isEmpty() -> avutil.AV_PIX_FMT_YUV420P
            avutil.AV_PIX_FMT_YUV420P in supported -> avutil.AV_PIX_FMT_YUV420P
            avutil.AV_PIX_FMT_NV12 in supported -> avutil.AV_PIX_FMT_NV12
            else -> supported.first()
        }
    }

    private fun openAudio() {
        val codec = avcodec.avcodec_find_encoder_by_name("aac") ?: throw MediaException("кодировщик AAC не найден")
        val context = avcodec.avcodec_alloc_context3(codec) ?: throw MediaException("не удалось создать кодировщик AAC")
        context.sample_fmt(avutil.AV_SAMPLE_FMT_FLTP)
        context.sample_rate(SAMPLE_RATE)
        avutil.av_channel_layout_default(context.ch_layout(), 2)
        context.bit_rate(192_000)
        context.time_base(avutil.av_make_q(1, SAMPLE_RATE))
        if (format.oformat().flags() and avformat.AVFMT_GLOBALHEADER != 0) {
            context.flags(context.flags() or avcodec.AV_CODEC_FLAG_GLOBAL_HEADER)
        }
        val result = avcodec.avcodec_open2(context, codec, null as AVDictionary?)
        if (result < 0) {
            avcodec.avcodec_free_context(context)
            throw MediaException("AAC не открылся: ${FfmpegBackend.errorText(result)}")
        }
        val stream = avformat.avformat_new_stream(format, null) ?: throw MediaException("не удалось создать звуковую дорожку")
        avcodec.avcodec_parameters_from_context(stream.codecpar(), context)
        stream.time_base(context.time_base())
        audio = context
        audioStream = stream
    }

    fun writeVideo(rgba: ByteBuffer, index: Long) {
        val context = video ?: return
        val scaler = sws ?: return
        if (avutil.av_frame_make_writable(frame) < 0) throw MediaException("кадр недоступен для записи")
        source.format(avutil.AV_PIX_FMT_RGBA)
        source.width(settings.width)
        source.height(settings.height)
        source.data(0, BytePointer(rgba))
        source.linesize(0, settings.width * 4)
        swscale.sws_scale_frame(scaler, frame, source)
        frame.pts(index)
        send(context, videoStream!!, frame)
    }

    fun writeAudio(interleaved: FloatArray) {
        val context = audio ?: return
        val stream = audioStream ?: return
        val frameSize = context.frame_size().takeIf { it > 0 } ?: 1024
        val total = interleaved.size / 2
        val chunk = avutil.av_frame_alloc()
        try {
            var offset = 0
            val left = FloatArray(frameSize)
            val right = FloatArray(frameSize)
            while (offset < total) {
                val count = minOf(frameSize, total - offset)
                chunk.nb_samples(count)
                chunk.format(avutil.AV_SAMPLE_FMT_FLTP)
                chunk.sample_rate(SAMPLE_RATE)
                avutil.av_channel_layout_copy(chunk.ch_layout(), context.ch_layout())
                if (avutil.av_frame_get_buffer(chunk, 0) < 0) throw MediaException("не хватило памяти на звук")
                for (i in 0 until count) {
                    left[i] = interleaved[(offset + i) * 2]
                    right[i] = interleaved[(offset + i) * 2 + 1]
                }
                FloatPointer(chunk.data(0)).put(left, 0, count)
                FloatPointer(chunk.data(1)).put(right, 0, count)
                chunk.pts(audioSamples)
                audioSamples += count
                send(context, stream, chunk)
                avutil.av_frame_unref(chunk)
                offset += count
            }
        } finally {
            avutil.av_frame_free(chunk)
        }
    }

    private fun send(context: AVCodecContext, stream: AVStream, input: AVFrame?) {
        val sent = avcodec.avcodec_send_frame(context, input)
        if (sent < 0 && sent != avutil.AVERROR_EOF()) throw MediaException("кодировщик отказался от кадра: ${FfmpegBackend.errorText(sent)}")
        while (true) {
            val received = avcodec.avcodec_receive_packet(context, packet)
            if (received == avutil.AVERROR_EAGAIN() || received == avutil.AVERROR_EOF()) return
            if (received < 0) throw MediaException("ошибка кодирования: ${FfmpegBackend.errorText(received)}")
            avcodec.av_packet_rescale_ts(packet, context.time_base(), stream.time_base())
            packet.stream_index(stream.index())
            val written = avformat.av_interleaved_write_frame(format, packet)
            avcodec.av_packet_unref(packet)
            if (written < 0) throw MediaException("не удалось записать в файл: ${FfmpegBackend.errorText(written)}")
        }
    }

    fun finish() {
        if (!opened || finished) return
        finished = true
        video?.let { send(it, videoStream!!, null) }
        audio?.let { send(it, audioStream!!, null) }
        avformat.av_write_trailer(format)
    }

    override fun close() {
        release()
    }

    private fun release() {
        video?.let { avcodec.avcodec_free_context(it) }
        video = null
        audio?.let { avcodec.avcodec_free_context(it) }
        audio = null
        sws?.let { swscale.sws_freeContext(it) }
        sws = null
        if (!format.isNull) {
            val io = format.pb()
            if (io != null && !io.isNull) avformat.avio_closep(io)
            format.pb(null)
            avformat.avformat_free_context(format)
        }
        avcodec.av_packet_free(packet)
        avutil.av_frame_free(frame)
        source.data(0, null as BytePointer?)
        avutil.av_frame_free(source)
    }

    companion object {
        const val SAMPLE_RATE = 48000
    }
}
