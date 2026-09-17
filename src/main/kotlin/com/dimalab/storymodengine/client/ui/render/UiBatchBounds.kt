package com.dimalab.storymodengine.client.ui.render

class UiBatchBounds {

    private var minX = Float.MAX_VALUE
    private var minY = Float.MAX_VALUE
    private var maxX = -Float.MAX_VALUE
    private var maxY = -Float.MAX_VALUE

    val isEmpty: Boolean get() = minX > maxX

    fun clear() {
        minX = Float.MAX_VALUE
        minY = Float.MAX_VALUE
        maxX = -Float.MAX_VALUE
        maxY = -Float.MAX_VALUE
    }

    fun add(x0: Float, y0: Float, x1: Float, y1: Float) {
        if (x0 < minX) minX = x0
        if (y0 < minY) minY = y0
        if (x1 > maxX) maxX = x1
        if (y1 > maxY) maxY = y1
    }

    fun overlaps(x0: Float, y0: Float, x1: Float, y1: Float): Boolean {
        if (isEmpty) {
            return false
        }
        return x1 > minX && x0 < maxX && y1 > minY && y0 < maxY
    }
}
