package com.dimalab.storymodengine.client.vfx.ir

import com.dimalab.storymodengine.client.vfx.definition.TimelineDef
import com.dimalab.storymodengine.client.vfx.definition.VfxKeyDef
import com.dimalab.storymodengine.client.vfx.definition.VfxKeyInterp
import kotlin.math.abs

private const val SAMPLES = 129

class CompiledCurve(val channel: Int, private val samples: FloatArray, private val from: Float, private val to: Float) {

    fun valueAt(time: Float): Float {
        if (samples.isEmpty()) return 0f
        if (to <= from) return samples[0]
        val fraction = ((time - from) / (to - from)).coerceIn(0f, 1f)
        val position = fraction * (samples.size - 1)
        val index = position.toInt().coerceIn(0, samples.size - 1)
        val next = (index + 1).coerceAtMost(samples.size - 1)
        val blend = position - index
        return samples[index] + (samples[next] - samples[index]) * blend
    }

    companion object {
        fun bake(channel: Int, keys: List<VfxKeyDef>): CompiledCurve? {
            if (keys.isEmpty()) return null
            val sorted = keys.sortedBy { it.time }
            val from = sorted.first().time
            val to = sorted.last().time
            if (sorted.size == 1 || to - from <= 1e-5f) {
                return CompiledCurve(channel, floatArrayOf(sorted.first().value), from, from)
            }
            val samples = FloatArray(SAMPLES)
            for (index in 0 until SAMPLES) {
                val time = from + (to - from) * index / (SAMPLES - 1)
                samples[index] = sample(sorted, time)
            }
            return CompiledCurve(channel, samples, from, to)
        }

        private fun sample(keys: List<VfxKeyDef>, time: Float): Float {
            if (time <= keys.first().time) return keys.first().value
            if (time >= keys.last().time) return keys.last().value
            for (index in 0 until keys.size - 1) {
                val start = keys[index]
                val end = keys[index + 1]
                if (time < start.time || time > end.time) continue
                val duration = end.time - start.time
                if (duration <= 1e-5f) return end.value
                val fraction = (time - start.time) / duration
                return when (start.interp) {
                    VfxKeyInterp.CONSTANT -> start.value
                    VfxKeyInterp.LINEAR -> start.value + (end.value - start.value) * fraction
                    VfxKeyInterp.BEZIER -> bezier(start, end, fraction, duration)
                }
            }
            return keys.last().value
        }

        private fun bezier(start: VfxKeyDef, end: VfxKeyDef, fraction: Float, duration: Float): Float {
            val p0 = start.value
            val p1 = start.value + start.outValue
            val p2 = end.value + end.inValue
            val p3 = end.value
            val x1 = (start.outTime / duration).coerceIn(0f, 1f)
            val x2 = (1f + end.inTime / duration).coerceIn(0f, 1f)
            var low = 0f
            var high = 1f
            var t = fraction
            for (step in 0 until 12) {
                val inv = 1f - t
                val x = 3f * inv * inv * t * x1 + 3f * inv * t * t * x2 + t * t * t
                if (abs(x - fraction) < 1e-4f) break
                if (x < fraction) low = t else high = t
                t = (low + high) / 2f
            }
            val inv = 1f - t
            return inv * inv * inv * p0 + 3f * inv * inv * t * p1 + 3f * inv * t * t * p2 + t * t * t * p3
        }
    }
}

class CompiledTrack(val node: String, val property: String, val curves: List<CompiledCurve>) {
    val key: String get() = "$node|$property"
}

class CompiledTimeline(val duration: Float, val loop: Boolean, val tracks: List<CompiledTrack>) {

    val isEmpty: Boolean get() = tracks.isEmpty()

    fun timeAt(age: Float): Float {
        if (duration <= 0f) return age
        if (!loop) return age.coerceAtMost(duration)
        return age % duration
    }

    companion object {
        val EMPTY = CompiledTimeline(0f, true, emptyList())

        fun compile(definition: TimelineDef): CompiledTimeline {
            if (definition.isEmpty) return EMPTY
            val tracks = definition.tracks.mapNotNull { track ->
                val curves = track.curves.mapNotNull { CompiledCurve.bake(it.channel, it.keys) }
                if (curves.isEmpty()) null else CompiledTrack(track.node, track.property, curves)
            }
            return CompiledTimeline(definition.duration, definition.loop, tracks)
        }
    }
}
