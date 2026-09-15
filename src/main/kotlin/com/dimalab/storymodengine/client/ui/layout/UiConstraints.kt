package com.dimalab.storymodengine.client.ui.layout

data class UiConstraints(val minWidth: Float, val maxWidth: Float, val minHeight: Float, val maxHeight: Float) {

    fun constrainWidth(value: Float): Float = value.coerceIn(minWidth, maxOf(minWidth, maxWidth))
    fun constrainHeight(value: Float): Float = value.coerceIn(minHeight, maxOf(minHeight, maxHeight))

    companion object {
        /** [Float.POSITIVE_INFINITY], not [Float.MAX_VALUE] — the latter is still finite, which would defeat every `.isFinite()` "is this axis actually bounded" check the flex measurer relies on. */
        val UNBOUNDED = UiConstraints(0f, Float.POSITIVE_INFINITY, 0f, Float.POSITIVE_INFINITY)
    }
}
