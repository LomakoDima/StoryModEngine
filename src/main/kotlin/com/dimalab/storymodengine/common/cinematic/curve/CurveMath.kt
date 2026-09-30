package com.dimalab.storymodengine.common.cinematic.curve

import kotlin.math.abs
import kotlin.math.sign

enum class CurveInterp(val id: String) {
    CONSTANT("constant"),
    LINEAR("linear"),
    BEZIER("bezier");

    companion object {
        @JvmStatic
        fun of(id: String?): CurveInterp = entries.firstOrNull { it.id == id } ?: BEZIER
    }
}

enum class CurveHandles(val id: String) {
    AUTO("auto"),
    MIRRORED("mirrored"),
    ALIGNED("aligned"),
    FREE("free");

    companion object {
        @JvmStatic
        fun of(id: String?): CurveHandles = entries.firstOrNull { it.id == id } ?: AUTO
    }
}

class CurveKey(
    @JvmField val time: Float,
    @JvmField val value: Float,
    @JvmField val interp: CurveInterp = CurveInterp.BEZIER,
    @JvmField val handles: CurveHandles = CurveHandles.AUTO,
    @JvmField val inTime: Float = 0f,
    @JvmField val inValue: Float = 0f,
    @JvmField val outTime: Float = 0f,
    @JvmField val outValue: Float = 0f,
)

class CurveChannel(keys: List<CurveKey>, @JvmField val discrete: Boolean = false) {

    @JvmField
    val keys: List<CurveKey> = keys.sortedBy { it.time }

    val isEmpty: Boolean get() = keys.isEmpty()

    fun sample(time: Float, fallback: Float): Float {
        if (keys.isEmpty()) return fallback
        val first = keys.first()
        val last = keys.last()
        if (keys.size == 1 || time <= first.time) return first.value
        if (time >= last.time) return last.value
        var index = 0
        for (i in 0 until keys.size - 1) {
            if (keys[i].time <= time) index = i else break
        }
        val start = keys[index]
        val end = keys[index + 1]
        if (end.time - start.time <= CurveMath.EPSILON) return start.value
        if (discrete) return start.value
        return when (start.interp) {
            CurveInterp.CONSTANT -> start.value
            CurveInterp.LINEAR -> start.value + (end.value - start.value) * ((time - start.time) / (end.time - start.time))
            CurveInterp.BEZIER -> {
                val out = effective(index)
                val incoming = effective(index + 1)
                CurveMath.segment(
                    start.time, start.value, out[2], out[3],
                    end.time, end.value, incoming[0], incoming[1],
                    time,
                )
            }
        }
    }

    fun effective(index: Int): FloatArray {
        val key = keys[index]
        if (key.handles != CurveHandles.AUTO) {
            return floatArrayOf(key.inTime, key.inValue, key.outTime, key.outValue)
        }
        val previous = keys.getOrNull(index - 1)
        val next = keys.getOrNull(index + 1)
        return CurveMath.autoTangents(previous?.time, previous?.value, key.time, key.value, next?.time, next?.value)
    }

    companion object {
        @JvmField
        val EMPTY = CurveChannel(emptyList())
    }
}

object CurveMath {

    const val EPSILON = 1e-5f
    private const val NEWTON_STEPS = 8
    private const val BISECTION_STEPS = 24

    @JvmStatic
    fun segment(
        startTime: Float,
        startValue: Float,
        outTime: Float,
        outValue: Float,
        endTime: Float,
        endValue: Float,
        inTime: Float,
        inValue: Float,
        time: Float,
    ): Float {
        val span = endTime - startTime
        if (span <= EPSILON) return endValue
        if (time <= startTime) return startValue
        if (time >= endTime) return endValue

        val outLength = outTime.coerceAtLeast(0f)
        val inLength = (-inTime).coerceAtLeast(0f)
        val longest = maxOf(outLength, inLength)
        val scale = if (longest > span) span / longest else 1f

        val p0 = startValue
        val p1 = startValue + outValue * scale
        val p2 = endValue + inValue * scale
        val p3 = endValue
        val x1 = startTime + outLength * scale
        val x2 = endTime - inLength * scale

        val s = solve(startTime, x1, x2, endTime, time)
        return cubic(p0, p1, p2, p3, s)
    }

    @JvmStatic
    fun autoTangents(
        previousTime: Float?,
        previousValue: Float?,
        time: Float,
        value: Float,
        nextTime: Float?,
        nextValue: Float?,
    ): FloatArray {
        val backSpan = previousTime?.let { (time - it).coerceAtLeast(0f) }
        val frontSpan = nextTime?.let { (it - time).coerceAtLeast(0f) }
        val slope = if (previousTime != null && previousValue != null && nextTime != null && nextValue != null) {
            val rising = value - previousValue
            val falling = nextValue - value
            val span = nextTime - previousTime
            if (span <= EPSILON || rising == 0f || falling == 0f || sign(rising) != sign(falling)) 0f
            else (nextValue - previousValue) / span
        } else {
            0f
        }
        val inLength = (backSpan ?: frontSpan ?: 0f) / 3f
        val outLength = (frontSpan ?: backSpan ?: 0f) / 3f
        return floatArrayOf(-inLength, -slope * inLength, outLength, slope * outLength)
    }

    private fun solve(x0: Float, x1: Float, x2: Float, x3: Float, time: Float): Float {
        var s = ((time - x0) / (x3 - x0)).coerceIn(0f, 1f)
        repeat(NEWTON_STEPS) {
            val error = cubic(x0, x1, x2, x3, s) - time
            if (abs(error) <= EPSILON) return s
            val slope = slope(x0, x1, x2, x3, s)
            if (abs(slope) <= EPSILON) return@repeat
            s = (s - error / slope).coerceIn(0f, 1f)
        }
        if (abs(cubic(x0, x1, x2, x3, s) - time) <= EPSILON) return s
        var low = 0f
        var high = 1f
        repeat(BISECTION_STEPS) {
            s = (low + high) * 0.5f
            if (cubic(x0, x1, x2, x3, s) < time) low = s else high = s
        }
        return s
    }

    private fun cubic(a: Float, b: Float, c: Float, d: Float, s: Float): Float {
        val inverse = 1f - s
        return inverse * inverse * inverse * a + 3f * inverse * inverse * s * b + 3f * inverse * s * s * c + s * s * s * d
    }

    private fun slope(a: Float, b: Float, c: Float, d: Float, s: Float): Float {
        val inverse = 1f - s
        return 3f * inverse * inverse * (b - a) + 6f * inverse * s * (c - b) + 3f * s * s * (d - c)
    }
}
