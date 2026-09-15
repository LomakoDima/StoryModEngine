package com.dimalab.storymodengine.client.ui.motion

import kotlin.math.ceil
import kotlin.math.floor

/**
 * Maps linear progress (0..1) onto eased progress — CSS `transition-timing-function`.
 *
 * The named curves are CSS's own cubic-bezier definitions, so a timing copied from a web stylesheet behaves
 * the same here. A bezier whose y control points leave 0..1 overshoots, and that is passed through on purpose:
 * it is how a "back" ease springs past its target.
 */
sealed class UiEasing {

    abstract fun transform(progress: Float): Float

    private object Linear : UiEasing() {
        override fun transform(progress: Float): Float = progress.coerceIn(0f, 1f)
        override fun toString() = "LINEAR"
    }

    data class CubicBezier(val x1: Float, val y1: Float, val x2: Float, val y2: Float) : UiEasing() {
        override fun transform(progress: Float): Float {
            val x = progress.coerceIn(0f, 1f)
            if (x == 0f || x == 1f) {
                return x
            }
            // x(t) is monotonic for x control points inside 0..1 (CSS requires that too), so bisection finds t.
            var low = 0f
            var high = 1f
            repeat(20) {
                val mid = (low + high) / 2f
                if (sample(mid, x1, x2) < x) low = mid else high = mid
            }
            return sample((low + high) / 2f, y1, y2)
        }

        private fun sample(t: Float, a1: Float, a2: Float): Float {
            val u = 1f - t
            return 3f * u * u * t * a1 + 3f * u * t * t * a2 + t * t * t
        }
    }

    data class Steps(val count: Int, val position: StepPosition = StepPosition.END) : UiEasing() {
        override fun transform(progress: Float): Float {
            val linear = progress.coerceIn(0f, 1f)
            if (linear >= 1f) {
                return 1f
            }
            val steps = count.coerceAtLeast(1).toFloat()
            return when (position) {
                StepPosition.START -> ceil(linear * steps) / steps
                StepPosition.END -> floor(linear * steps) / steps
            }
        }
    }

    enum class StepPosition { START, END }

    companion object {
        val LINEAR: UiEasing = Linear
        val EASE: UiEasing = CubicBezier(0.25f, 0.1f, 0.25f, 1f)
        val EASE_IN: UiEasing = CubicBezier(0.42f, 0f, 1f, 1f)
        val EASE_OUT: UiEasing = CubicBezier(0f, 0f, 0.58f, 1f)
        val EASE_IN_OUT: UiEasing = CubicBezier(0.42f, 0f, 0.58f, 1f)
    }
}
