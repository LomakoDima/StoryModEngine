package com.dimalab.storymodengine.client.ui.layout

data class UiConstraints(val minWidth: Float, val maxWidth: Float, val minHeight: Float, val maxHeight: Float) {

    fun constrainWidth(value: Float): Float = value.coerceIn(minWidth, maxOf(minWidth, maxWidth))
    fun constrainHeight(value: Float): Float = value.coerceIn(minHeight, maxOf(minHeight, maxHeight))

    companion object {
        val UNBOUNDED = UiConstraints(0f, Float.POSITIVE_INFINITY, 0f, Float.POSITIVE_INFINITY)
    }
}
