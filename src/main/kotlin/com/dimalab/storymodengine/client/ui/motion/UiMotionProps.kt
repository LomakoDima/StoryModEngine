package com.dimalab.storymodengine.client.ui.motion

import com.dimalab.storymodengine.client.ui.UiComputedStyle
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiTransitionSpec
import com.dimalab.storymodengine.common.logging.EngineLog
import kotlin.math.roundToInt

/**
 * One style property that transitions and keyframe animations can move.
 *
 * Values are copied out of a [UiComputedStyle] into flat float channels (one per float or length, four per
 * colour) plus one int tag per property, so a node's whole motion state is a handful of preallocated arrays
 * instead of a style copy per frame. The tag holds what a float cannot: whether a colour is null, and which
 * unit a length is in.
 */
internal class UiMotionProp(
    val names: Set<String>,
    val kind: Kind,
    val index: Int,
    val offset: Int,
    private val reader: (UiComputedStyle, FloatArray, Int) -> Int,
    private val writer: (UiComputedStyle, FloatArray, Int, Int) -> Unit,
    private val sentinel: (UiComputedStyle) -> Unit,
) {

    enum class Kind(val channels: Int) { FLOAT(1), COLOR(4), LENGTH(1) }

    fun read(style: UiComputedStyle, values: FloatArray, tags: IntArray) {
        tags[index] = reader(style, values, offset)
    }

    fun write(style: UiComputedStyle, values: FloatArray, tags: IntArray) {
        writer(style, values, offset, tags[index])
    }

    fun writeSentinel(style: UiComputedStyle) {
        sentinel(style)
    }

    fun same(a: FloatArray, aTags: IntArray, b: FloatArray, bTags: IntArray): Boolean {
        if (aTags[index] != bTags[index]) {
            return false
        }
        for (channel in 0 until kind.channels) {
            if (a[offset + channel] != b[offset + channel]) {
                return false
            }
        }
        return true
    }

    fun copy(source: FloatArray, sourceTags: IntArray, destination: FloatArray, destinationTags: IntArray) {
        System.arraycopy(source, offset, destination, offset, kind.channels)
        destinationTags[index] = sourceTags[index]
    }

    /** Lengths only animate within one unit: there is no in-between for `Fit` and `Px(200)`. */
    fun canInterpolate(fromTag: Int, toTag: Int): Boolean =
        kind != Kind.LENGTH || (fromTag == toTag && fromTag <= UiMotionProps.TAG_PERCENT)

    fun lerp(from: FloatArray, fromTags: IntArray, to: FloatArray, toTags: IntArray, t: Float, out: FloatArray, outTags: IntArray) {
        val fromNull = kind == Kind.COLOR && fromTags[index] == UiMotionProps.TAG_NULL
        val toNull = kind == Kind.COLOR && toTags[index] == UiMotionProps.TAG_NULL
        if (fromNull && toNull) {
            copy(to, toTags, out, outTags)
            return
        }
        for (channel in 0 until kind.channels) {
            // A null colour stands for its other end's colour at zero alpha, so a background fading in or out
            // keeps its hue instead of passing through black.
            val a = if (fromNull && channel > 0) to[offset + channel] else from[offset + channel]
            val b = if (toNull && channel > 0) from[offset + channel] else to[offset + channel]
            out[offset + channel] = a + (b - a) * t
        }
        outTags[index] = if (kind == Kind.COLOR) UiMotionProps.TAG_VALUE else toTags[index]
    }
}

/**
 * The table of animatable properties and the transition names each answers to.
 *
 * `all` matches every property; a specific name in the same transition list wins over `all`. Names:
 * `opacity`, `background` (`background-color` for the colour alone), `color`, `tint`, `border` (`border-color`,
 * `border-width`), `radius` (`border-radius`), `blur`, `backdrop-blur`, `transform` (`translate`, `rotate`,
 * `scale`), `size` (`width`, `height`), `padding`, `margin`, `gap`.
 */
internal object UiMotionProps {

    const val TAG_VALUE = 0
    const val TAG_NULL = 1

    const val TAG_PX = 0
    const val TAG_PERCENT = 1
    const val TAG_FIT = 2
    const val TAG_AUTO = 3
    const val TAG_FILL = 4

    private const val SENTINEL = -98765.43f
    private const val SENTINEL_COLOR = 0x5A3C1E0F
    private val OPAQUE = 0xFF000000.toInt()

    val ALL: List<UiMotionProp> = Table().apply {
        float("opacity", get = { it.opacity }, set = { s, v -> s.opacity = v })

        color("background", "background-color", get = { it.backgroundColor }, set = { s, v -> s.backgroundColor = v })
        // A flat fill is a gradient whose two ends match, so a gradient can grow out of one and collapse back into it.
        color("background", get = { it.backgroundGradientColor ?: it.backgroundColor }, set = { s, v -> s.backgroundGradientColor = v })
        float("background", get = { it.backgroundGradientAngle }, set = { s, v -> s.backgroundGradientAngle = v })

        // The renderer draws a null foreground as white and ignores its alpha (fading text is `opacity`'s job).
        color("color", get = { (it.foregroundColor ?: 0xFFFFFF) or OPAQUE }, set = { s, v -> s.foregroundColor = v })
        // Same normalisation as SmeUiRenderer.drawImage: no tint is white, and a tint without an alpha byte is opaque.
        color("tint", get = { style -> style.tint?.let { if (it ushr 24 == 0) it or OPAQUE else it } ?: -1 }, set = { s, v -> s.tint = v })

        color("border", "border-color", get = { it.borderColor }, set = { s, v -> s.borderColor = v })
        float("border", "border-width", get = { it.borderWidth }, set = { s, v -> s.borderWidth = v })
        float("radius", "border-radius", get = { it.borderRadius }, set = { s, v -> s.borderRadius = v })

        float("blur", get = { it.blurRadius }, set = { s, v -> s.blurRadius = v })
        float("backdrop-blur", get = { it.backdropBlurRadius }, set = { s, v -> s.backdropBlurRadius = v })

        float("transform", "translate", get = { it.translateX }, set = { s, v -> s.translateX = v })
        float("transform", "translate", get = { it.translateY }, set = { s, v -> s.translateY = v })
        float("transform", "rotate", get = { it.rotateDegrees }, set = { s, v -> s.rotateDegrees = v })
        float("transform", "scale", get = { it.scaleX }, set = { s, v -> s.scaleX = v })
        float("transform", "scale", get = { it.scaleY }, set = { s, v -> s.scaleY = v })

        length("size", "width", get = { it.width }, set = { s, v -> s.width = v })
        length("size", "height", get = { it.height }, set = { s, v -> s.height = v })

        float("padding", get = { it.paddingLeft }, set = { s, v -> s.paddingLeft = v })
        float("padding", get = { it.paddingTop }, set = { s, v -> s.paddingTop = v })
        float("padding", get = { it.paddingRight }, set = { s, v -> s.paddingRight = v })
        float("padding", get = { it.paddingBottom }, set = { s, v -> s.paddingBottom = v })
        float("margin", get = { it.marginLeft }, set = { s, v -> s.marginLeft = v })
        float("margin", get = { it.marginTop }, set = { s, v -> s.marginTop = v })
        float("margin", get = { it.marginRight }, set = { s, v -> s.marginRight = v })
        float("margin", get = { it.marginBottom }, set = { s, v -> s.marginBottom = v })
        float("gap", get = { it.gap }, set = { s, v -> s.gap = v })
    }.props

    val COUNT: Int = ALL.size
    val CHANNELS: Int = ALL.sumOf { it.kind.channels }

    private val knownNames: Set<String> = ALL.flatMapTo(HashSet()) { it.names } + "all"

    /** What every property reads as on a [sentinelStyle] — see `UiKeyframes`' use of it. */
    val sentinelValues = FloatArray(CHANNELS)
    val sentinelTags = IntArray(COUNT)

    init {
        val probe = sentinelStyle()
        for (prop in ALL) {
            prop.read(probe, sentinelValues, sentinelTags)
        }
    }

    private val warned = HashSet<String>()

    /** A style whose every animatable property holds a value no real style would use. */
    fun sentinelStyle(): UiComputedStyle {
        val style = UiComputedStyle()
        for (prop in ALL) {
            prop.writeSentinel(style)
        }
        return style
    }

    fun specFor(prop: UiMotionProp, transitions: List<UiTransitionSpec>): UiTransitionSpec? {
        if (transitions.isEmpty()) {
            return null
        }
        var specific: UiTransitionSpec? = null
        var all: UiTransitionSpec? = null
        for (spec in transitions) {
            if (spec.property == "all") {
                all = spec
            } else if (spec.property in prop.names) {
                specific = spec
            }
        }
        return specific ?: all
    }

    fun checkTransitionName(name: String) {
        if (name !in knownNames) {
            warnOnce("transition:$name", "Unknown transition property '$name' is ignored; known: ${knownNames.sorted()}")
        }
    }

    fun warnOnce(key: String, message: String) {
        if (warned.add(key)) {
            EngineLog.channel("Ui").warn(message)
        }
    }

    private class Table {
        val props = ArrayList<UiMotionProp>()
        private var channels = 0

        private fun add(
            names: Array<out String>,
            kind: UiMotionProp.Kind,
            reader: (UiComputedStyle, FloatArray, Int) -> Int,
            writer: (UiComputedStyle, FloatArray, Int, Int) -> Unit,
            sentinel: (UiComputedStyle) -> Unit,
        ) {
            props += UiMotionProp(names.toSet(), kind, props.size, channels, reader, writer, sentinel)
            channels += kind.channels
        }

        fun float(vararg names: String, get: (UiComputedStyle) -> Float, set: (UiComputedStyle, Float) -> Unit) = add(
            names, UiMotionProp.Kind.FLOAT,
            reader = { style, values, offset ->
                values[offset] = get(style)
                TAG_VALUE
            },
            writer = { style, values, offset, _ -> set(style, values[offset]) },
            sentinel = { set(it, SENTINEL) },
        )

        fun color(vararg names: String, get: (UiComputedStyle) -> Int?, set: (UiComputedStyle, Int?) -> Unit) = add(
            names, UiMotionProp.Kind.COLOR,
            reader = { style, values, offset ->
                val color = get(style)
                if (color == null) {
                    values.fill(0f, offset, offset + 4)
                    TAG_NULL
                } else {
                    values[offset] = (color ushr 24).toFloat()
                    values[offset + 1] = (color ushr 16 and 0xFF).toFloat()
                    values[offset + 2] = (color ushr 8 and 0xFF).toFloat()
                    values[offset + 3] = (color and 0xFF).toFloat()
                    TAG_VALUE
                }
            },
            writer = { style, values, offset, tag -> set(style, if (tag == TAG_NULL) null else argb(values, offset)) },
            sentinel = { set(it, SENTINEL_COLOR) },
        )

        fun length(vararg names: String, get: (UiComputedStyle) -> UiLength, set: (UiComputedStyle, UiLength) -> Unit) = add(
            names, UiMotionProp.Kind.LENGTH,
            reader = { style, values, offset ->
                when (val length = get(style)) {
                    is UiLength.Px -> {
                        values[offset] = length.value
                        TAG_PX
                    }
                    is UiLength.Percent -> {
                        values[offset] = length.value
                        TAG_PERCENT
                    }
                    is UiLength.Fit -> {
                        values[offset] = 0f
                        TAG_FIT
                    }
                    is UiLength.Auto -> {
                        values[offset] = 0f
                        TAG_AUTO
                    }
                    is UiLength.Fill -> {
                        values[offset] = 0f
                        TAG_FILL
                    }
                }
            },
            writer = { style, values, offset, tag ->
                when (tag) {
                    TAG_PX -> set(style, UiLength.Px(values[offset]))
                    TAG_PERCENT -> set(style, UiLength.Percent(values[offset]))
                    else -> Unit
                }
            },
            sentinel = { set(it, UiLength.Px(SENTINEL)) },
        )

        private fun argb(values: FloatArray, offset: Int): Int =
            (channel(values[offset]) shl 24) or (channel(values[offset + 1]) shl 16) or
                    (channel(values[offset + 2]) shl 8) or channel(values[offset + 3])

        private fun channel(value: Float): Int = value.roundToInt().coerceIn(0, 255)
    }
}
