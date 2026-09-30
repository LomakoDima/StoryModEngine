package com.dimalab.storymodengine.client.ui.timeline

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.common.cinematic.curve.CurveMath
import kotlin.math.abs
import kotlin.math.round

object ChannelColors {
    const val X = 0xFFE06C6C.toInt()
    const val Y = 0xFF7FC97F.toInt()
    const val Z = 0xFF6C9CE0.toInt()
    const val W = 0xFFC678DD.toInt()
    const val SCALAR = 0xFFE5C07B.toInt()
    const val ALPHA = 0xFFABB2BF.toInt()
}

enum class ChannelSampling { CONTINUOUS, DISCRETE }

class ChannelValueOption(val value: Float, val label: String)

class ChannelSpec(
    val name: String,
    val color: Int,
    val isAngle: Boolean = false,
    val sampling: ChannelSampling = ChannelSampling.CONTINUOUS,
    val valueOptions: List<ChannelValueOption> = emptyList(),
    val min: Float = Float.NEGATIVE_INFINITY,
    val max: Float = Float.POSITIVE_INFINITY,
    val formatter: ((Float) -> String)? = null,
) {
    val cyclePeriod: Float? get() = if (isAngle) 360f else null

    val supportsCurve: Boolean get() = sampling == ChannelSampling.CONTINUOUS

    fun normalize(value: Float): Float {
        val clamped = value.coerceIn(min, max)
        if (valueOptions.isEmpty()) return clamped
        return valueOptions.minByOrNull { abs(it.value - clamped) }?.value ?: clamped
    }

    fun unwrap(value: Float, reference: Float): Float {
        val period = cyclePeriod?.takeIf { it > 0f } ?: return value
        return value + round((reference - value) / period) * period
    }

    fun format(value: Float): String {
        val option = valueOptions.firstOrNull { abs(it.value - value) < 0.001f }
        if (option != null) return option.label
        formatter?.let { return it(value) }
        return String.format(java.util.Locale.ROOT, if (abs(value) >= 100f) "%.0f" else "%.2f", value)
    }
}

enum class KeyInterpolation(val title: String) { CONSTANT("Ступень"), LINEAR("Линейная"), BEZIER("Безье") }

enum class HandleMode(val title: String) { AUTO("Авто"), MIRRORED("Зеркальные"), ALIGNED("Связанные"), FREE("Свободные") }

enum class EasePreset(
    val title: String,
    val group: String,
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val interpolation: KeyInterpolation = KeyInterpolation.BEZIER,
) {
    LINEAR("Линейно", "Базовые", 0f, 0f, 1f, 1f, KeyInterpolation.LINEAR),
    HOLD("Удержание", "Базовые", 0f, 0f, 1f, 1f, KeyInterpolation.CONSTANT),
    SMOOTH("Плавно", "Базовые", 0.33f, 0f, 0.67f, 1f),
    SINE_IN("Sine In", "Sine", 0.12f, 0f, 0.39f, 0f),
    SINE_OUT("Sine Out", "Sine", 0.61f, 1f, 0.88f, 1f),
    SINE_IN_OUT("Sine In Out", "Sine", 0.37f, 0f, 0.63f, 1f),
    QUAD_IN("Quad In", "Quad", 0.11f, 0f, 0.5f, 0f),
    QUAD_OUT("Quad Out", "Quad", 0.5f, 1f, 0.89f, 1f),
    QUAD_IN_OUT("Quad In Out", "Quad", 0.45f, 0f, 0.55f, 1f),
    CUBIC_IN("Cubic In", "Cubic", 0.32f, 0f, 0.67f, 0f),
    CUBIC_OUT("Cubic Out", "Cubic", 0.33f, 1f, 0.68f, 1f),
    CUBIC_IN_OUT("Cubic In Out", "Cubic", 0.65f, 0f, 0.35f, 1f),
    QUART_IN("Quart In", "Quart", 0.5f, 0f, 0.75f, 0f),
    QUART_OUT("Quart Out", "Quart", 0.25f, 1f, 0.5f, 1f),
    QUART_IN_OUT("Quart In Out", "Quart", 0.76f, 0f, 0.24f, 1f),
    QUINT_IN("Quint In", "Quint", 0.64f, 0f, 0.78f, 0f),
    QUINT_OUT("Quint Out", "Quint", 0.22f, 1f, 0.36f, 1f),
    QUINT_IN_OUT("Quint In Out", "Quint", 0.83f, 0f, 0.17f, 1f),
    EXPO_IN("Expo In", "Expo", 0.7f, 0f, 0.84f, 0f),
    EXPO_OUT("Expo Out", "Expo", 0.16f, 1f, 0.3f, 1f),
    EXPO_IN_OUT("Expo In Out", "Expo", 0.87f, 0f, 0.13f, 1f),
    CIRC_IN("Circ In", "Circ", 0.55f, 0f, 1f, 0.45f),
    CIRC_OUT("Circ Out", "Circ", 0f, 0.55f, 0.45f, 1f),
    CIRC_IN_OUT("Circ In Out", "Circ", 0.85f, 0f, 0.15f, 1f),
    BACK_IN("Back In", "Back", 0.36f, 0f, 0.66f, -0.56f),
    BACK_OUT("Back Out", "Back", 0.34f, 1.56f, 0.64f, 1f),
    BACK_IN_OUT("Back In Out", "Back", 0.68f, -0.6f, 0.32f, 1.6f);

    companion object {
        fun groups(): List<Pair<String, List<EasePreset>>> = entries.groupBy { it.group }.toList()
    }
}

class KeyTangent(val time: Float, val value: Float) {
    companion object {
        val ZERO = KeyTangent(0f, 0f)
    }
}

class Keyframe(
    time: Float,
    value: Float,
    interpolation: KeyInterpolation = KeyInterpolation.BEZIER,
    handleMode: HandleMode = HandleMode.AUTO,
    incoming: KeyTangent = KeyTangent(-0.1f, 0f),
    outgoing: KeyTangent = KeyTangent(0.1f, 0f),
) {
    var time by mutableStateOf(time)
    var value by mutableStateOf(value)
    var interpolation by mutableStateOf(interpolation)
    var handleMode by mutableStateOf(handleMode)
    var incoming by mutableStateOf(incoming)
    var outgoing by mutableStateOf(outgoing)

    fun copy(time: Float = this.time): Keyframe =
        Keyframe(time, value, interpolation, handleMode, incoming, outgoing)
}

class ChannelCurve(val spec: ChannelSpec) {

    val keyframes = mutableStateListOf<Keyframe>()
    var visible by mutableStateOf(true)
    var shared = false

    val name: String get() = spec.name
    val color: Int get() = spec.color

    fun sort() {
        for (index in 1 until keyframes.size) {
            if (keyframes[index - 1].time <= keyframes[index].time) continue
            val sorted = keyframes.sortedBy { it.time }
            keyframes.clear()
            keyframes.addAll(sorted)
            return
        }
    }

    fun keyAt(time: Float, epsilon: Float = KEY_EPSILON): Keyframe? =
        keyframes.firstOrNull { abs(it.time - time) <= epsilon }

    fun valueAt(time: Float, fallback: Float): Float {
        if (keyframes.isEmpty()) return fallback
        val first = keyframes.first()
        val last = keyframes.last()
        if (keyframes.size == 1 || time <= first.time) return first.value
        if (time >= last.time) return last.value
        var index = 0
        for (i in keyframes.indices) {
            if (keyframes[i].time <= time) index = i else break
        }
        val start = keyframes[index]
        val end = keyframes.getOrNull(index + 1) ?: return start.value
        val duration = end.time - start.time
        if (duration <= 1e-5f) return end.value
        val fraction = (time - start.time) / duration
        return when (start.interpolation) {
            KeyInterpolation.CONSTANT -> start.value
            KeyInterpolation.LINEAR -> start.value + (end.value - start.value) * fraction
            KeyInterpolation.BEZIER -> if (shared) sharedBezier(index, start, end, time) else bezier(index, start, end, fraction, duration)
        }
    }

    private var viewLower = 0f
    private var viewUpper = 1f
    private var framed = false

    fun view(): Pair<Float, Float> {
        if (!framed) frame()
        return viewLower to viewUpper
    }

    fun frame() {
        val fitted = bounds()
        viewLower = fitted.first
        viewUpper = fitted.second
        framed = true
    }

    fun panView(delta: Float) {
        if (!framed) frame()
        viewLower += delta
        viewUpper += delta
    }

    fun zoomView(factor: Float, pivot: Float) {
        if (!framed) frame()
        val scale = factor.coerceIn(0.1f, 10f)
        val lower = pivot + (viewLower - pivot) * scale
        val upper = pivot + (viewUpper - pivot) * scale
        if (upper - lower < 1e-3f || upper - lower > 1e7f) return
        viewLower = lower
        viewUpper = upper
    }

    fun bounds(): Pair<Float, Float> {
        if (keyframes.isEmpty()) return 0f to 1f
        var lower = Float.MAX_VALUE
        var upper = -Float.MAX_VALUE
        for (key in keyframes) {
            lower = minOf(lower, key.value)
            upper = maxOf(upper, key.value)
        }
        if (abs(upper - lower) < 1e-4f) return (lower - 0.5f) to (upper + 0.5f)
        val pad = (upper - lower) * 0.15f
        return (lower - pad) to (upper + pad)
    }

    fun outgoingOf(index: Int): KeyTangent {
        val key = keyframes.getOrNull(index) ?: return KeyTangent.ZERO
        if (key.handleMode != HandleMode.AUTO) return key.outgoing
        if (shared) return sharedAuto(index).let { KeyTangent(it[2], it[3]) }
        val next = keyframes.getOrNull(index + 1) ?: return KeyTangent(0.1f, 0f)
        val span = ((next.time - key.time) / 3f).coerceAtLeast(1e-4f)
        return KeyTangent(span, autoSlope(index) * span)
    }

    fun incomingOf(index: Int): KeyTangent {
        val key = keyframes.getOrNull(index) ?: return KeyTangent.ZERO
        if (key.handleMode != HandleMode.AUTO) return key.incoming
        if (shared) return sharedAuto(index).let { KeyTangent(it[0], it[1]) }
        val previous = keyframes.getOrNull(index - 1) ?: return KeyTangent(-0.1f, 0f)
        val span = ((key.time - previous.time) / 3f).coerceAtLeast(1e-4f)
        return KeyTangent(-span, -autoSlope(index) * span)
    }

    private fun sharedAuto(index: Int): FloatArray {
        val key = keyframes[index]
        val previous = keyframes.getOrNull(index - 1)
        val next = keyframes.getOrNull(index + 1)
        return CurveMath.autoTangents(previous?.time, previous?.value, key.time, key.value, next?.time, next?.value)
    }

    private fun sharedBezier(index: Int, start: Keyframe, end: Keyframe, time: Float): Float {
        val out = outgoingOf(index)
        val incoming = incomingOf(index + 1)
        return CurveMath.segment(start.time, start.value, out.time, out.value, end.time, end.value, incoming.time, incoming.value, time)
    }

    private fun autoSlope(index: Int): Float {
        val key = keyframes.getOrNull(index) ?: return 0f
        val previous = keyframes.getOrNull(index - 1)
        val next = keyframes.getOrNull(index + 1)
        if (previous == null && next == null) return 0f
        if (previous == null) {
            val span = next!!.time - key.time
            return if (span > 1e-5f) (next.value - key.value) / span else 0f
        }
        if (next == null) {
            val span = key.time - previous.time
            return if (span > 1e-5f) (key.value - previous.value) / span else 0f
        }
        val span = next.time - previous.time
        if (span <= 1e-5f) return 0f
        val slope = (next.value - previous.value) / span
        val lower = minOf(previous.value, next.value)
        val upper = maxOf(previous.value, next.value)
        if (key.value <= lower || key.value >= upper) return 0f
        return slope
    }

    private fun bezier(index: Int, start: Keyframe, end: Keyframe, fraction: Float, duration: Float): Float {
        val out = outgoingOf(index)
        val incoming = incomingOf(index + 1)
        val p0 = start.value
        val p1 = start.value + out.value
        val p2 = end.value + incoming.value
        val p3 = end.value
        val x1 = (out.time / duration).coerceIn(0f, 1f)
        val x2 = (1f + incoming.time / duration).coerceIn(0f, 1f)
        val t = solveT(fraction, x1, x2)
        val inv = 1f - t
        return inv * inv * inv * p0 + 3f * inv * inv * t * p1 + 3f * inv * t * t * p2 + t * t * t * p3
    }

    private fun solveT(target: Float, x1: Float, x2: Float): Float {
        var low = 0f
        var high = 1f
        var t = target
        for (step in 0 until 12) {
            val inv = 1f - t
            val x = 3f * inv * inv * t * x1 + 3f * inv * t * t * x2 + t * t * t
            if (abs(x - target) < 1e-4f) return t
            if (x < target) low = t else high = t
            t = (low + high) / 2f
        }
        return t
    }

    companion object {
        const val KEY_EPSILON = 0.0005f
    }
}

interface PropertyType {
    val id: String
    val channels: List<ChannelSpec>
}

class FloatPropertyType(
    name: String = "Значение",
    min: Float = Float.NEGATIVE_INFINITY,
    max: Float = Float.POSITIVE_INFINITY,
) : PropertyType {
    override val id = "float"
    override val channels = listOf(ChannelSpec(name, ChannelColors.SCALAR, min = min, max = max))
}

class TogglePropertyType(name: String = "Вкл") : PropertyType {
    override val id = "toggle"
    override val channels = listOf(
        ChannelSpec(
            name,
            ChannelColors.SCALAR,
            sampling = ChannelSampling.DISCRETE,
            valueOptions = listOf(ChannelValueOption(0f, "выкл"), ChannelValueOption(1f, "вкл")),
            min = 0f,
            max = 1f,
        ),
    )
}

class VectorPropertyType : PropertyType {
    override val id = "vector"
    override val channels = listOf(
        ChannelSpec("X", ChannelColors.X),
        ChannelSpec("Y", ChannelColors.Y),
        ChannelSpec("Z", ChannelColors.Z),
    )
}

class RotationPropertyType : PropertyType {
    override val id = "rotation"
    override val channels = listOf(
        ChannelSpec("Тангаж", ChannelColors.X, isAngle = true),
        ChannelSpec("Рыскание", ChannelColors.Y, isAngle = true),
        ChannelSpec("Крен", ChannelColors.Z, isAngle = true),
    )
}

class ColorPropertyType : PropertyType {
    override val id = "color"
    override val channels = listOf(
        ChannelSpec("R", ChannelColors.X, min = 0f, max = 1f),
        ChannelSpec("G", ChannelColors.Y, min = 0f, max = 1f),
        ChannelSpec("B", ChannelColors.Z, min = 0f, max = 1f),
        ChannelSpec("A", ChannelColors.ALPHA, min = 0f, max = 1f),
    )
}

class AnimProperty(
    val id: String,
    val name: String,
    val type: PropertyType,
    val defaults: FloatArray,
) {
    val curves: List<ChannelCurve> = type.channels.map { ChannelCurve(it) }
    var listed by mutableStateOf(false)
    var expanded by mutableStateOf(false)

    val hasKeys: Boolean get() = curves.any { it.keyframes.isNotEmpty() }

    fun defaultOf(channel: Int): Float = defaults.getOrElse(channel) { 0f }

    fun valueAt(channel: Int, time: Float): Float =
        curves.getOrNull(channel)?.valueAt(time, defaultOf(channel)) ?: defaultOf(channel)

    fun clear() {
        curves.forEach { it.keyframes.clear() }
    }
}

class TrackSpan(val start: Float, val end: Float, val loop: Boolean)

class TrackGroup(val id: String, val label: String, val color: Int) {
    val properties = mutableStateListOf<AnimProperty>()
    var listed by mutableStateOf(false)
    var collapsed by mutableStateOf(false)
    var structural by mutableStateOf(false)
    var span by mutableStateOf<TrackSpan?>(null)
    var markers by mutableStateOf<List<Float>>(emptyList())
    var caption by mutableStateOf("")
    val lanes = mutableStateListOf<ClipLane>()
}

class TrackClip(val id: String, start: Float, duration: Float, label: String, color: Int) {
    var start by mutableStateOf(start)
    var duration by mutableStateOf(duration)
    var label by mutableStateOf(label)
    var color by mutableStateOf(color)

    val end: Float get() = start + duration
}

class ClipLane(val id: String, val label: String, val icon: String, val color: Int, val instant: Boolean = false) {
    val clips = mutableStateListOf<TrackClip>()
}
