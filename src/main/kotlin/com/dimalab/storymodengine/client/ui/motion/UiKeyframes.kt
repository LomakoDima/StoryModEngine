package com.dimalab.storymodengine.client.ui.motion

import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.UiComputedStyle
import com.dimalab.storymodengine.client.ui.applyStyleTo

/**
 * A CSS `@keyframes` set written in Kotlin, played with `Modifier.animation`:
 * ```
 * val Pulse = keyframes("pulse") {
 *     at(0f)   { opacity(1f).scale(1f) }
 *     at(0.5f) { opacity(0.5f).scale(1.08f) }
 *     at(1f)   { opacity(1f).scale(1f) }
 * }
 * ```
 * Each frame is an ordinary style-only modifier chain. Only animatable properties (see [UiMotionProps]) move;
 * anything else a frame sets is ignored. As in CSS, each property is interpolated between the nearest frames
 * that actually set *it*, and the node's own value stands in at 0% and 100% when no frame there does.
 */
class UiKeyframes internal constructor(val name: String, frames: List<Frame>) {

    internal class Frame(val offset: Float, val declared: BooleanArray, val values: FloatArray, val tags: IntArray)

    private val frames: List<Frame> = frames.sortedBy { it.offset }
    private val animated: List<UiMotionProp> = UiMotionProps.ALL.filter { prop -> frames.any { it.declared[prop.index] } }

    /** Writes the animated properties at [progress] over [style]; [base]/[out] are caller-owned scratch arrays. */
    internal fun sample(
        style: UiComputedStyle,
        progress: Float,
        easing: UiEasing,
        base: FloatArray,
        baseTags: IntArray,
        out: FloatArray,
        outTags: IntArray,
    ) {
        for (prop in animated) {
            val index = prop.index
            prop.read(style, base, baseTags)
            var previous: Frame? = null
            var next: Frame? = null
            for (frame in frames) {
                if (!frame.declared[index]) {
                    continue
                }
                if (frame.offset <= progress) {
                    previous = frame
                }
                if (frame.offset >= progress && next == null) {
                    next = frame
                }
            }
            val fromOffset = previous?.offset ?: 0f
            val toOffset = next?.offset ?: 1f
            if (toOffset <= fromOffset) {
                val frame = next ?: previous!!
                prop.copy(frame.values, frame.tags, out, outTags)
            } else {
                val fromValues = previous?.values ?: base
                val fromTags = previous?.tags ?: baseTags
                val toValues = next?.values ?: base
                val toTags = next?.tags ?: baseTags
                val local = ((progress - fromOffset) / (toOffset - fromOffset)).coerceIn(0f, 1f)
                if (prop.canInterpolate(fromTags[index], toTags[index])) {
                    // The animation's easing applies per segment between frames, as CSS timing functions do.
                    prop.lerp(fromValues, fromTags, toValues, toTags, easing.transform(local), out, outTags)
                } else {
                    prop.copy(fromValues, fromTags, out, outTags)
                }
            }
            prop.write(style, out, outTags)
        }
    }

    override fun toString() = "UiKeyframes($name)"

    companion object {
        private val registry = HashMap<String, UiKeyframes>()

        /** The set most recently built under [name] by [keyframes], for `Modifier.animation(name, ...)`. */
        fun named(name: String): UiKeyframes? = registry[name]

        internal fun register(keyframes: UiKeyframes) {
            if (registry.put(keyframes.name, keyframes) != null) {
                UiMotionProps.warnOnce("keyframes-replaced:${keyframes.name}", "Keyframes '${keyframes.name}' were defined again; the newer set replaces the older")
            }
        }
    }
}

class UiKeyframesBuilder internal constructor() {
    internal val frames = ArrayList<Pair<Float, Modifier>>()

    /** A frame at [offset] (0..1 of one iteration), styled by [style]. */
    fun at(offset: Float, style: Modifier.() -> Modifier) {
        frames += offset.coerceIn(0f, 1f) to Modifier.style()
    }
}

/** Builds a keyframe set and registers it under [name]. */
fun keyframes(name: String, build: UiKeyframesBuilder.() -> Unit): UiKeyframes {
    val builder = UiKeyframesBuilder().apply(build)
    val frames = builder.frames.map { (offset, modifier) -> resolveFrame(offset, modifier) }
    return UiKeyframes(name, frames).also { UiKeyframes.register(it) }
}

/**
 * Works out which animatable properties a frame sets, and to what, once, when the set is built.
 *
 * A frame block is a chain of constant setters, so applying it to a style whose every animatable property holds
 * an improbable sentinel shows exactly what it declares: the properties no longer at their sentinel.
 */
private fun resolveFrame(offset: Float, modifier: Modifier): UiKeyframes.Frame {
    val probe = UiMotionProps.sentinelStyle()
    modifier.applyStyleTo(probe)
    val values = FloatArray(UiMotionProps.CHANNELS)
    val tags = IntArray(UiMotionProps.COUNT)
    val declared = BooleanArray(UiMotionProps.COUNT)
    for (prop in UiMotionProps.ALL) {
        prop.read(probe, values, tags)
        declared[prop.index] = !prop.same(values, tags, UiMotionProps.sentinelValues, UiMotionProps.sentinelTags)
    }
    return UiKeyframes.Frame(offset, declared, values, tags)
}
