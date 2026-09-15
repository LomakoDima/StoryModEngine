package com.dimalab.storymodengine.client.ui.layout

import com.dimalab.storymodengine.client.ui.UiNode
import com.dimalab.storymodengine.client.ui.UiNodeType
import kotlin.math.abs
import kotlin.math.max

/** One scrollbar of a scroll container, in the container's own unscrolled layout space. */
class UiScrollbar(
    val vertical: Boolean,
    val trackX: Float,
    val trackY: Float,
    val trackWidth: Float,
    val trackHeight: Float,
    val thumbX: Float,
    val thumbY: Float,
    val thumbWidth: Float,
    val thumbHeight: Float,
) {
    val trackStart: Float get() = if (vertical) trackY else trackX
    val trackLength: Float get() = if (vertical) trackHeight else trackWidth
    val thumbStart: Float get() = if (vertical) thumbY else thumbX
    val thumbLength: Float get() = if (vertical) thumbHeight else thumbWidth

    fun along(x: Float, y: Float): Float = if (vertical) y else x

    /** Grown by [HIT_SLOP] on every side: a bar a few units thick is too thin to aim at exactly. */
    fun trackContains(x: Float, y: Float): Boolean =
        x >= trackX - HIT_SLOP && x < trackX + trackWidth + HIT_SLOP &&
                y >= trackY - HIT_SLOP && y < trackY + trackHeight + HIT_SLOP

    fun thumbContains(x: Float, y: Float): Boolean =
        x >= thumbX - HIT_SLOP && x < thumbX + thumbWidth + HIT_SLOP &&
                y >= thumbY - HIT_SLOP && y < thumbY + thumbHeight + HIT_SLOP

    private companion object {
        const val HIT_SLOP = 2f
    }
}

/**
 * Scroll containers: how far each can travel, where it currently is, and its scrollbars.
 *
 * Scrolling is transform-only — children keep their layout positions and `layout/UiTransforms` shifts them back by the
 * offset. The wheel moves a *target* that the offset eases toward over [DURATION_MILLIS]; a scrollbar drag sets the
 * offset directly, since the thumb has to stay under the pointer.
 */
object UiScrolling {

    const val WHEEL_STEP = 24f

    private const val DURATION_MILLIS = 190L
    private const val MARGIN = 2f
    private const val MIN_THUMB = 12f
    private const val EPSILON = 0.01f
    private const val IDLE = Long.MIN_VALUE

    /**
     * Recomputes the range and advances easing of every scroll container under [root], and scrolls toward any node asking
     * to be brought into view; runs after placement, before transforms.
     */
    fun update(root: UiNode, nowMillis: Long) {
        update(root, nowMillis, null)
    }

    private fun update(node: UiNode, nowMillis: Long, container: UiNode?) {
        val style = node.style
        val scrolls = style.scrollableVertical || style.scrollableHorizontal
        if (scrolls) {
            updateContainer(node, nowMillis)
        }
        // The container above is walked first, so its range is already current here.
        if (style.bringIntoView && container != null) {
            reveal(container, node, nowMillis)
        }
        val inner = if (scrolls) node else container
        for (child in node.children) {
            if (child.type != UiNodeType.POPUP) {
                update(child, nowMillis, inner)
            }
        }
    }

    /** Moves [container]'s target the least distance that shows [node] whole — nothing when it already is. */
    private fun reveal(container: UiNode, node: UiNode, nowMillis: Long) {
        // Both rects are in layout space, where scrolled content keeps its unscrolled position.
        val view = container.layoutRect
        val target = node.layoutRect
        val targetX = if (container.style.scrollableHorizontal) {
            revealAxis(target.x - view.x, target.width, view.width, container.scrollTargetX)
        } else {
            container.scrollTargetX
        }
        val targetY = if (container.style.scrollableVertical) {
            revealAxis(target.y - view.y, target.height, view.height, container.scrollTargetY)
        } else {
            container.scrollTargetY
        }
        if (abs(targetX - container.scrollTargetX) >= EPSILON || abs(targetY - container.scrollTargetY) >= EPSILON) {
            scrollBy(container, targetX - container.scrollTargetX, targetY - container.scrollTargetY, nowMillis)
        }
    }

    private fun revealAxis(start: Float, size: Float, viewport: Float, current: Float): Float = when {
        start < current -> start
        start + size > current + viewport -> start + size - viewport
        else -> current
    }

    /** Moves [node]'s target by a wheel step; false when it cannot move that way, so the wheel passes to an outer container. */
    fun scrollBy(node: UiNode, deltaX: Float, deltaY: Float, nowMillis: Long): Boolean {
        val targetX = (node.scrollTargetX + deltaX).coerceIn(0f, node.scrollRangeX)
        val targetY = (node.scrollTargetY + deltaY).coerceIn(0f, node.scrollRangeY)
        if (abs(targetX - node.scrollTargetX) < EPSILON && abs(targetY - node.scrollTargetY) < EPSILON) {
            return false
        }
        // Easing restarts from where the content is right now, so a quick second notch accelerates instead of jumping.
        node.scrollStartX = node.scrollOffsetX
        node.scrollStartY = node.scrollOffsetY
        node.scrollTargetX = targetX
        node.scrollTargetY = targetY
        node.scrollStartedAt = nowMillis
        return true
    }

    /** Sets an axis immediately, with no easing; a null axis keeps its current offset. */
    fun jumpTo(node: UiNode, x: Float?, y: Float?) {
        if (x != null) {
            node.scrollOffsetX = x.coerceIn(0f, node.scrollRangeX)
        }
        if (y != null) {
            node.scrollOffsetY = y.coerceIn(0f, node.scrollRangeY)
        }
        node.scrollTargetX = node.scrollOffsetX
        node.scrollTargetY = node.scrollOffsetY
        node.scrollStartedAt = IDLE
    }

    /** The scrollbars [node] currently shows: one per axis that has somewhere to scroll, unless hidden by style. */
    fun scrollbars(node: UiNode): List<UiScrollbar> {
        val style = node.style
        if (!style.scrollbarVisible) {
            return emptyList()
        }
        val vertical = style.scrollableVertical && node.scrollRangeY > EPSILON
        val horizontal = style.scrollableHorizontal && node.scrollRangeX > EPSILON
        if (!vertical && !horizontal) {
            return emptyList()
        }
        val rect = node.layoutRect
        val thickness = style.scrollbarThickness
        val bars = ArrayList<UiScrollbar>(2)
        if (vertical) {
            // Stops short of the corner a horizontal bar would occupy.
            val trackLength = rect.height - MARGIN * 2f - (if (horizontal) thickness + MARGIN else 0f)
            if (trackLength > 0f) {
                val trackX = rect.x + rect.width - thickness - MARGIN
                val trackY = rect.y + MARGIN
                val thumbLength = thumbLength(trackLength, rect.height, node.scrollRangeY)
                val thumbY = trackY + (trackLength - thumbLength) * (node.scrollOffsetY / node.scrollRangeY).coerceIn(0f, 1f)
                bars += UiScrollbar(true, trackX, trackY, thickness, trackLength, trackX, thumbY, thickness, thumbLength)
            }
        }
        if (horizontal) {
            val trackLength = rect.width - MARGIN * 2f - (if (vertical) thickness + MARGIN else 0f)
            if (trackLength > 0f) {
                val trackX = rect.x + MARGIN
                val trackY = rect.y + rect.height - thickness - MARGIN
                val thumbLength = thumbLength(trackLength, rect.width, node.scrollRangeX)
                val thumbX = trackX + (trackLength - thumbLength) * (node.scrollOffsetX / node.scrollRangeX).coerceIn(0f, 1f)
                bars += UiScrollbar(false, trackX, trackY, trackLength, thickness, thumbX, trackY, thumbLength, thickness)
            }
        }
        return bars
    }

    private fun updateContainer(node: UiNode, nowMillis: Long) {
        val style = node.style
        val rect = node.layoutRect
        var contentRight = rect.x + style.paddingLeft
        var contentBottom = rect.y + style.paddingTop
        for (child in node.children) {
            if (child.type == UiNodeType.POPUP) {
                continue
            }
            val childRect = child.layoutRect
            contentRight = max(contentRight, childRect.x + childRect.width + child.style.marginRight)
            contentBottom = max(contentBottom, childRect.y + childRect.height + child.style.marginBottom)
        }
        // The end padding belongs to the scrolled content, so the last row can be brought fully clear of the edge.
        node.scrollRangeX = if (style.scrollableHorizontal) max(0f, contentRight + style.paddingRight - (rect.x + rect.width)) else 0f
        node.scrollRangeY = if (style.scrollableVertical) max(0f, contentBottom + style.paddingBottom - (rect.y + rect.height)) else 0f

        // Content that shrank must not leave the view stranded past its new end.
        node.scrollTargetX = node.scrollTargetX.coerceIn(0f, node.scrollRangeX)
        node.scrollTargetY = node.scrollTargetY.coerceIn(0f, node.scrollRangeY)
        if (node.scrollStartedAt != IDLE) {
            val linear = ((nowMillis - node.scrollStartedAt).toFloat() / DURATION_MILLIS).coerceIn(0f, 1f)
            val eased = 1f - (1f - linear) * (1f - linear)
            node.scrollOffsetX = node.scrollStartX + (node.scrollTargetX - node.scrollStartX) * eased
            node.scrollOffsetY = node.scrollStartY + (node.scrollTargetY - node.scrollStartY) * eased
            if (linear >= 1f) {
                node.scrollStartedAt = IDLE
            }
        }
        node.scrollOffsetX = node.scrollOffsetX.coerceIn(0f, node.scrollRangeX)
        node.scrollOffsetY = node.scrollOffsetY.coerceIn(0f, node.scrollRangeY)
    }

    private fun thumbLength(trackLength: Float, viewport: Float, range: Float): Float =
        max(MIN_THUMB, trackLength * viewport / (viewport + range)).coerceAtMost(trackLength)
}
