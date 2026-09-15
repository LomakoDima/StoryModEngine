package com.dimalab.storymodengine.client.ui.render

/**
 * Screen-space bounding box of whatever one batch is currently holding but has not drawn yet.
 *
 * The renderer runs two independent batches (boxes and textured quads) that each submit their own
 * GL draw, so whichever draws first ends up underneath. Rather than flushing on every switch between
 * them — which in a UI of labelled buttons would mean a draw call per widget — each batch only forces
 * the other to flush when the geometry being added actually lands on top of what the other is still
 * holding. Non-overlapping content keeps accumulating, and the invariant that falls out is useful on
 * its own: two pending batches never contain overlapping pixels, so at a full flush their relative
 * order cannot matter.
 */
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
