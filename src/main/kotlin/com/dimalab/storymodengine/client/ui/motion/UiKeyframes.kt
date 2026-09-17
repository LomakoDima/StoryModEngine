package com.dimalab.storymodengine.client.ui.motion

import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.UiComputedStyle
import com.dimalab.storymodengine.client.ui.applyStyleTo

class UiKeyframes internal constructor(val name: String, frames: List<Frame>) {

    internal class Frame(val offset: Float, val declared: BooleanArray, val values: FloatArray, val tags: IntArray)

    private val frames: List<Frame> = frames.sortedBy { it.offset }
    private val animated: List<UiMotionProp> = UiMotionProps.ALL.filter { prop -> frames.any { it.declared[prop.index] } }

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

    fun at(offset: Float, style: Modifier.() -> Modifier) {
        frames += offset.coerceIn(0f, 1f) to Modifier.style()
    }
}

fun keyframes(name: String, build: UiKeyframesBuilder.() -> Unit): UiKeyframes {
    val builder = UiKeyframesBuilder().apply(build)
    val frames = builder.frames.map { (offset, modifier) -> resolveFrame(offset, modifier) }
    return UiKeyframes(name, frames).also { UiKeyframes.register(it) }
}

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
