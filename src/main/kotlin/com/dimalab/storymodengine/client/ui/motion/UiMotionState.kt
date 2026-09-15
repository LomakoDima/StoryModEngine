package com.dimalab.storymodengine.client.ui.motion

import com.dimalab.storymodengine.client.ui.UiAnimationDirection
import com.dimalab.storymodengine.client.ui.UiAnimationFillMode
import com.dimalab.storymodengine.client.ui.UiAnimationSpec
import com.dimalab.storymodengine.client.ui.UiComputedStyle
import com.dimalab.storymodengine.client.ui.UiTransitionSpec
import kotlin.math.floor

/**
 * One node's transitions and keyframe animation, carried from frame to frame.
 *
 * [apply] runs right after the node's modifier chain is resolved, so it rewrites the freshly resolved (target)
 * style into what should be on screen this frame, before layout reads a single size from it.
 *
 * Layout can measure the same node several times in one frame (a row's natural, grow and shrink passes), so
 * [apply] must give the same answer for the same frame time: a transition restarts only when a target value
 * differs from the one already recorded, and progress depends on nothing but `now - startedAt`.
 */
internal class UiMotionState {

    private val read = FloatArray(UiMotionProps.CHANNELS)
    private val readTags = IntArray(UiMotionProps.COUNT)
    private val target = FloatArray(UiMotionProps.CHANNELS)
    private val targetTags = IntArray(UiMotionProps.COUNT)
    private val current = FloatArray(UiMotionProps.CHANNELS)
    private val currentTags = IntArray(UiMotionProps.COUNT)
    private val from = FloatArray(UiMotionProps.CHANNELS)
    private val fromTags = IntArray(UiMotionProps.COUNT)
    private val scratch = FloatArray(UiMotionProps.CHANNELS)
    private val scratchTags = IntArray(UiMotionProps.COUNT)

    // Per property, so starting one transition never restarts another that is already under way.
    private val startedAt = LongArray(UiMotionProps.COUNT) { IDLE }
    private val specs = arrayOfNulls<UiTransitionSpec>(UiMotionProps.COUNT)

    private var initialized = false
    private var animation: UiAnimationSpec? = null
    private var animationStartedAt = 0L

    fun apply(style: UiComputedStyle, nowMillis: Long) {
        val props = UiMotionProps.ALL
        for (prop in props) {
            prop.read(style, read, readTags)
        }
        if (!initialized) {
            // Like CSS, nothing transitions on a node's first appearance: there is no earlier value to come from.
            initialized = true
            for (prop in props) {
                prop.copy(read, readTags, target, targetTags)
                prop.copy(read, readTags, current, currentTags)
            }
        } else {
            for (prop in props) {
                transition(prop, style, nowMillis)
            }
        }
        animate(style, nowMillis)
    }

    private fun transition(prop: UiMotionProp, style: UiComputedStyle, nowMillis: Long) {
        val index = prop.index
        if (!prop.same(read, readTags, target, targetTags)) {
            prop.copy(read, readTags, target, targetTags)
            // The transition that governs a change is the one on the style being changed *to*, as in CSS.
            val spec = UiMotionProps.specFor(prop, style.transitions)
            if (spec == null ||
                (spec.durationMillis <= 0L && spec.delayMillis <= 0L) ||
                !prop.canInterpolate(currentTags[index], targetTags[index])
            ) {
                settle(prop)
                return
            }
            // Start from what is on screen, so retargeting mid-flight turns around smoothly instead of jumping.
            prop.copy(current, currentTags, from, fromTags)
            startedAt[index] = nowMillis
            specs[index] = spec
        }
        if (startedAt[index] == IDLE) {
            return
        }
        val spec = specs[index]!!
        val elapsed = nowMillis - startedAt[index] - spec.delayMillis
        if (elapsed >= spec.durationMillis) {
            // Settling leaves the resolved target untouched in the style, null colours and non-px lengths included.
            settle(prop)
            return
        }
        val linear = if (elapsed <= 0L) 0f else elapsed.toFloat() / spec.durationMillis.toFloat()
        prop.lerp(from, fromTags, target, targetTags, spec.easing.transform(linear), current, currentTags)
        prop.write(style, current, currentTags)
    }

    private fun settle(prop: UiMotionProp) {
        prop.copy(target, targetTags, current, currentTags)
        startedAt[prop.index] = IDLE
        specs[prop.index] = null
    }

    private fun animate(style: UiComputedStyle, nowMillis: Long) {
        val spec = style.animation
        if (spec == null) {
            animation = null
            return
        }
        if (spec != animation) {
            animation = spec
            animationStartedAt = nowMillis
        }
        val progress = progressOf(spec, nowMillis - animationStartedAt) ?: return
        spec.keyframes.sample(style, progress, spec.easing, read, readTags, scratch, scratchTags)
    }

    /** Where in the keyframes the animation is, or null when it has no effect right now (outside its active time with no fill). */
    private fun progressOf(spec: UiAnimationSpec, elapsedMillis: Long): Float? {
        val fillsBackwards = spec.fillMode == UiAnimationFillMode.BACKWARDS || spec.fillMode == UiAnimationFillMode.BOTH
        val fillsForwards = spec.fillMode == UiAnimationFillMode.FORWARDS || spec.fillMode == UiAnimationFillMode.BOTH
        val active = elapsedMillis - spec.delayMillis
        if (active < 0L) {
            return if (fillsBackwards) directed(spec, 0, 0f) else null
        }
        val iterations = spec.iterationCount
        if (iterations.isNaN() || iterations <= 0f) {
            return null
        }
        val duration = spec.durationMillis.toFloat()
        val total = if (iterations.isInfinite()) Float.POSITIVE_INFINITY else duration * iterations
        if (active.toFloat() >= total) {
            if (!fillsForwards) {
                return null
            }
            // A fractional count (1.5) ends part-way through its last iteration, not at its end.
            val whole = floor(iterations)
            val fraction = iterations - whole
            return if (fraction == 0f) directed(spec, whole.toInt() - 1, 1f) else directed(spec, whole.toInt(), fraction)
        }
        val iteration = floor(active / duration).toInt()
        val local = (active % spec.durationMillis).toFloat() / duration
        return directed(spec, iteration, local)
    }

    private fun directed(spec: UiAnimationSpec, iteration: Int, local: Float): Float {
        val reverse = when (spec.direction) {
            UiAnimationDirection.NORMAL -> false
            UiAnimationDirection.REVERSE -> true
            UiAnimationDirection.ALTERNATE -> iteration % 2 == 1
            UiAnimationDirection.ALTERNATE_REVERSE -> iteration % 2 == 0
        }
        return if (reverse) 1f - local else local
    }

    private companion object {
        const val IDLE = Long.MIN_VALUE
    }
}
