package com.dimalab.storymodengine.client.video.backend

import com.dimalab.storymodengine.client.video.MediaException
import org.bytedeco.ffmpeg.avutil.AVChannelLayout
import org.bytedeco.ffmpeg.global.avcodec
import org.bytedeco.ffmpeg.global.avformat
import org.bytedeco.ffmpeg.global.avutil
import org.bytedeco.ffmpeg.global.swresample
import org.bytedeco.ffmpeg.swresample.SwrContext
import org.bytedeco.javacpp.BytePointer
import org.bytedeco.javacpp.FloatPointer
import org.bytedeco.javacpp.PointerPointer

object FfmpegAudioDecode {

    fun decode(path: String, rate: Int, startSeconds: Double = 0.0, maxSeconds: Double = Double.MAX_VALUE): FloatArray {
        if (!FfmpegRuntime.ensure(30)) throw MediaException("FFmpeg недоступен: ${FfmpegRuntime.describe()}")
        val input = FfmpegInput.open(path)
        val outLayout = AVChannelLayout()
        var swr: SwrContext? = null
        val packet = avcodec.av_packet_alloc()
        val frame = avutil.av_frame_alloc()
        var output = FloatArray(rate * 2 * 4)
        var written = 0
        val limit = if (maxSeconds == Double.MAX_VALUE) Int.MAX_VALUE else (maxSeconds * rate).toLong().coerceAtMost(Int.MAX_VALUE / 2L).toInt()
        try {
            avutil.av_channel_layout_default(outLayout, 2)
            val stream = input.openDecoder(avutil.AVMEDIA_TYPE_AUDIO, threads = 1) ?: throw MediaException("в файле нет звука")
            val codec = input.codec!!
            if (startSeconds > 0.0) {
                avformat.av_seek_frame(input.format, stream.index(), input.toStreamTime(stream, startSeconds), avformat.AVSEEK_FLAG_BACKWARD)
                avcodec.avcodec_flush_buffers(codec)
            }
            var skip = -1L
            var finished = false
            var draining = false
            while (!finished && written / 2 < limit) {
                if (!draining) {
                    val read = avformat.av_read_frame(input.format, packet)
                    if (read < 0) {
                        avcodec.avcodec_send_packet(codec, null)
                        draining = true
                    } else {
                        if (packet.stream_index() == stream.index()) avcodec.avcodec_send_packet(codec, packet)
                        avcodec.av_packet_unref(packet)
                    }
                }
                while (true) {
                    val received = avcodec.avcodec_receive_frame(codec, frame)
                    if (received == avutil.AVERROR_EAGAIN()) break
                    if (received < 0) {
                        finished = true
                        break
                    }
                    if (skip < 0) {
                        val pts = input.seconds(stream, frame.best_effort_timestamp())
                        skip = if (startSeconds > 0.0 && !pts.isNaN() && pts < startSeconds) ((startSeconds - pts) * rate).toLong() else 0L
                    }
                    val context = swr ?: createSwr(frame.ch_layout(), frame.format(), frame.sample_rate(), outLayout, rate).also { swr = it }
                    val capacity = swresample.swr_get_out_samples(context, frame.nb_samples()).coerceAtLeast(frame.nb_samples() + 64)
                    val buffer = FloatPointer(capacity.toLong() * 2)
                    val planes = PointerPointer<BytePointer>(1L)
                    planes.put(0L, buffer)
                    val produced = swresample.swr_convert(context, planes, capacity, frame.extended_data(), frame.nb_samples())
                    planes.close()
                    if (produced > 0) {
                        var from = 0
                        if (skip > 0) {
                            val cut = minOf(skip, produced.toLong()).toInt()
                            skip -= cut
                            from = cut
                        }
                        val count = produced - from
                        if (count > 0) {
                            if (written + count * 2 > output.size) output = output.copyOf(maxOf(output.size * 2, written + count * 2))
                            val temp = FloatArray(produced * 2)
                            buffer.get(temp, 0, produced * 2)
                            System.arraycopy(temp, from * 2, output, written, count * 2)
                            written += count * 2
                        }
                    }
                    buffer.close()
                    avutil.av_frame_unref(frame)
                    if (written / 2 >= limit) {
                        finished = true
                        break
                    }
                }
                if (draining && !finished) {
                    finished = true
                }
            }
        } finally {
            swr?.let { swresample.swr_free(it) }
            avcodec.av_packet_free(packet)
            avutil.av_frame_free(frame)
            input.close()
            outLayout.close()
        }
        val samples = minOf(written / 2, limit)
        return output.copyOf(samples * 2)
    }

    private fun createSwr(inLayout: AVChannelLayout, inFormat: Int, inRate: Int, outLayout: AVChannelLayout, outRate: Int): SwrContext {
        val holder = PointerPointer<SwrContext>(1)
        holder.put(0L, null as org.bytedeco.javacpp.Pointer?)
        val result = swresample.swr_alloc_set_opts2(holder, outLayout, avutil.AV_SAMPLE_FMT_FLT, outRate, inLayout, inFormat, inRate, 0, null)
        val created = if (result >= 0) SwrContext(holder.get(0)) else null
        holder.close()
        if (created == null || created.isNull || swresample.swr_init(created) < 0) {
            created?.let { if (!it.isNull) swresample.swr_free(it) }
            throw MediaException("не удалось подготовить преобразование звука")
        }
        return created
    }
}
