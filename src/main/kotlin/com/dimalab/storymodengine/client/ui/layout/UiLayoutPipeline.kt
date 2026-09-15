package com.dimalab.storymodengine.client.ui.layout

import com.dimalab.storymodengine.client.ui.UiBoxMode
import com.dimalab.storymodengine.client.ui.UiComputedStyle
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiNode
import com.dimalab.storymodengine.client.ui.UiNodeType
import com.dimalab.storymodengine.client.ui.UiPopupAlignment
import com.dimalab.storymodengine.client.ui.UiRect
import com.dimalab.storymodengine.client.ui.motion.UiMotionState
import com.dimalab.storymodengine.client.ui.render.UiImageTextures
import com.dimalab.storymodengine.client.ui.resolve
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import kotlin.math.floor
import kotlin.math.max

/**
 * Runs once per rendered frame (see `screen/SmeUiScreen.kt`): resolves each node's modifier chain
 * into a [UiComputedStyle] — over what its parent passes down — measures the tree bottom-up (leaf intrinsic sizes for
 * `TEXT`/`IMAGE`/etc., a node's own [com.dimalab.storymodengine.client.ui.layout.UiMeasurePolicy] for `LAYOUT`
 * nodes), then places it top-down, writing each node's final [UiNode.layoutRect].
 */
object UiLayoutPipeline {

    /** Popups collected during the current [layout] call — rendered on top by `SmeUiRenderer` regardless of where `OverlayHost()` was composed; see `UiCompose.kt`'s doc on why v1 doesn't need an exact insertion point. */
    private val collectedPopups = mutableListOf<UiNode>()

    /** The frame [layout] was last called for; every measure in that frame, popups included, animates to this instant. */
    private var frameTimeMillis = 0L

    /** Counts layout passes; every node measured in a pass is stamped with it ([UiNode.layoutFrame]). */
    var currentFrame: Long = 0L
        private set

    fun layout(root: UiNode, availableWidth: Float, availableHeight: Float, frameTimeNanos: Long = System.nanoTime()): List<UiNode> {
        currentFrame++
        frameTimeMillis = frameTimeNanos / 1_000_000L
        collectedPopups.clear()
        val constraints = UiConstraints(0f, availableWidth, 0f, availableHeight)
        measureNode(root, constraints, null).place(0f, 0f)
        // Scroll offsets feed the transforms, so they are settled first.
        UiScrolling.update(root, frameTimeMillis)
        UiTransforms.updateRoot(root)
        // By index: laying a popup out measures its content, which collects any popup nested inside it onto the end
        // of this list, after its parent — so nested popups get laid out, drawn and hit-tested above their parent.
        var index = 0
        while (index < collectedPopups.size) {
            layoutPopup(collectedPopups[index], availableWidth, availableHeight)
            index++
        }
        return collectedPopups.toList()
    }

    /**
     * Places a popup against the whole screen next to its anchor — the explicit `anchorBounds`, or else the on-screen
     * bounds of the node it was composed in. `BELOW_*`/`ABOVE_*` line up with the anchor's left or right edge and
     * flip to the other side when the preferred one runs off the screen and the other fits; `CENTER` centres on the
     * screen. The result is kept inside the screen either way.
     */
    private fun layoutPopup(popup: UiNode, screenWidth: Float, screenHeight: Float) {
        val style = popup.style
        val horizontalPadding = style.paddingLeft + style.paddingRight
        val verticalPadding = style.paddingTop + style.paddingBottom
        val content = UiConstraints(
            0f, (screenWidth - horizontalPadding).coerceAtLeast(0f),
            0f, (screenHeight - verticalPadding).coerceAtLeast(0f),
        )
        // The popup resolved its own style where it was composed, inheriting from there; its content inherits from it.
        val placeables = popup.children.map { measureNode(it, content, style) }
        val width = (placeables.maxOfOrNull { it.width } ?: 0f) + horizontalPadding
        val height = (placeables.maxOfOrNull { it.height } ?: 0f) + verticalPadding

        val anchor = popup.popupAnchor ?: popup.popupDefaultAnchor
        val alignment = popup.popupAlignment
        var x: Float
        var y: Float
        if (alignment == UiPopupAlignment.CENTER) {
            x = (screenWidth - width) / 2f
            y = (screenHeight - height) / 2f
        } else {
            val alignEnd = alignment == UiPopupAlignment.BELOW_END || alignment == UiPopupAlignment.ABOVE_END
            x = if (alignEnd) anchor.x + anchor.width - width else anchor.x
            val below = anchor.y + anchor.height
            val above = anchor.y - height
            val fitsBelow = below + height <= screenHeight
            val fitsAbove = above >= 0f
            val prefersAbove = alignment == UiPopupAlignment.ABOVE_START || alignment == UiPopupAlignment.ABOVE_END
            y = if (prefersAbove) {
                if (!fitsAbove && fitsBelow) below else above
            } else {
                if (!fitsBelow && fitsAbove) above else below
            }
        }
        x = x.coerceIn(0f, max(0f, screenWidth - width))
        y = y.coerceIn(0f, max(0f, screenHeight - height))

        popup.layoutRect = UiRect(x, y, width, height)
        for (callback in popup.handlers.onPlaced) callback(popup.layoutRect)
        for (placeable in placeables) {
            placeable.place(x + style.paddingLeft, y + style.paddingTop)
        }
        UiScrolling.update(popup, frameTimeMillis)
        UiTransforms.updateRoot(popup)
    }

    /**
     * Also called recursively by [UiMeasurable.measure] — every descent through the tree re-resolves that node's style from
     * its (possibly just-recomposed) modifier chain, over [parentStyle] for the inherited properties.
     */
    fun measureNode(node: UiNode, constraints: UiConstraints, parentStyle: UiComputedStyle? = null): UiPlaceable {
        val (style, handlers) = node.modifier.resolve(parentStyle, node.hovered, node.pressed, node.focused, node.focusVisible)
        // Before any size is read, so animated paddings and sizes drive layout and the renderer sees animated values.
        (node.motion ?: UiMotionState().also { node.motion = it }).apply(style, frameTimeMillis)
        node.style = style
        node.handlers = handlers
        node.layoutFrame = currentFrame

        if (node.type == UiNodeType.POPUP) {
            // Takes no space in flow; laid out by layoutPopup once the main tree is done. A row can measure the same
            // child more than once per frame, so collect each popup only once.
            if (collectedPopups.none { it === node }) {
                collectedPopups.add(node)
            }
            return UiPlaceable(0f, 0f) { _, _ -> }
        }

        // A container whose size is stated outright (Px/Percent/Fill) has to measure its content
        // against that size, not against whatever the content happens to want: a measure policy
        // aligns its children inside the box it was itself measured at, so without this an
        // explicitly-sized container would centre its children inside their own intrinsic bounds and
        // appear to ignore the alignment entirely.
        val definiteWidth = definiteLength(style.width, constraints.maxWidth)
        val definiteHeight = definiteLength(style.height, constraints.maxHeight)
        val innerMaxWidth = ((definiteWidth ?: constraints.maxWidth) - style.paddingLeft - style.paddingRight).coerceAtLeast(0f)
        val innerMaxHeight = ((definiteHeight ?: constraints.maxHeight) - style.paddingTop - style.paddingBottom).coerceAtLeast(0f)
        // Along an axis that scrolls, content is laid out at its natural size and allowed to run past the box — that
        // overflow is exactly what there is to scroll to. Constraining it to the box would squeeze or clamp it instead.
        val innerConstraints = UiConstraints(
            minWidth = if (definiteWidth != null && !style.scrollableHorizontal) innerMaxWidth else 0f,
            maxWidth = if (style.scrollableHorizontal) Float.POSITIVE_INFINITY else innerMaxWidth,
            minHeight = if (definiteHeight != null && !style.scrollableVertical) innerMaxHeight else 0f,
            maxHeight = if (style.scrollableVertical) Float.POSITIVE_INFINITY else innerMaxHeight,
        )
        val content = measureContent(node, innerConstraints)

        val intrinsicBorderWidth = content.width + style.paddingLeft + style.paddingRight
        val intrinsicBorderHeight = content.height + style.paddingTop + style.paddingBottom
        val borderWidth = applyMinMax(resolveLength(style.width, constraints.maxWidth, intrinsicBorderWidth), style.minWidth, style.maxWidth)
        val borderHeight = applyMinMax(resolveLength(style.height, constraints.maxHeight, intrinsicBorderHeight), style.minHeight, style.maxHeight)
        val finalWidth = constraints.constrainWidth(borderWidth)
        val finalHeight = constraints.constrainHeight(borderHeight)

        return UiPlaceable(finalWidth, finalHeight) { x, y ->
            node.layoutRect = UiRect(x, y, finalWidth, finalHeight)
            for (callback in node.handlers.onPlaced) callback(node.layoutRect)
            content.placeChildren(x + style.paddingLeft, y + style.paddingTop)
        }
    }

    private fun measureContent(node: UiNode, constraints: UiConstraints): UiMeasureResult = when (node.type) {
        UiNodeType.LAYOUT -> {
            val policy = node.measurePolicy ?: UiMeasurePolicies.box(UiBoxMode.FREE)
            val measurables = node.children.map { UiMeasurable(it, node.style) }
            val scope = SimpleMeasureScope(node.style)
            with(policy) { scope.measure(measurables, constraints) }
        }
        UiNodeType.TEXT -> {
            val font = Minecraft.getInstance().font
            // fontSize is the requested line height, so the scale it implies has to reach measurement
            // too — otherwise a resized label would be laid out at the default size and overflow or
            // leave a gap wherever it is drawn.
            val scale = (node.style.fontSize ?: font.lineHeight.toFloat()) / font.lineHeight.toFloat()
            // Vanilla's own splitter: breaks at word boundaries, hard-breaks a word longer than the line
            // and honours explicit newlines. It measures in unscaled font units, so the available width
            // is divided back down by the scale first. An unbounded width — a label inside a Row, which
            // measures its children at their natural size — leaves only the explicit newlines.
            val wrapWidth = if (node.style.textWrap && constraints.maxWidth.isFinite()) {
                floor(constraints.maxWidth / scale).toInt().coerceAtLeast(1)
            } else {
                Int.MAX_VALUE
            }
            // Broken by index range, so a typewriter reveal (Text's `revealed`) cuts the very lines measured here instead
            // of re-wrapping a shorter string, which would move words between lines as they appear.
            val textStyle = net.minecraft.network.chat.Style.EMPTY.withBold(node.style.fontBold).withItalic(node.style.fontItalic)
            val lines = ArrayList<net.minecraft.util.FormattedCharSequence>()
            val ranges = ArrayList<Int>()
            font.splitter.splitLines(node.textValue, wrapWidth, textStyle, false) { _, start, end ->
                ranges += start
                ranges += end
                lines += net.minecraft.util.FormattedCharSequence.forward(node.textValue.substring(start, end), textStyle)
            }
            node.textLines = lines
            node.textLineRanges = ranges.toIntArray()
            val widest = lines.maxOfOrNull { font.width(it) } ?: 0
            val lineCount = node.textLines.size.coerceAtLeast(1)
            leafResult(constraints, widest * scale, lineCount * font.lineHeight * scale)
        }
        UiNodeType.IMAGE -> {
            // Natural size is the texture's own pixels, one per GUI unit — the scale vanilla's GUI textures
            // are authored at. With only one axis pinned the other follows the texture's proportions, the
            // way an <img> with just a width does. An unresolvable source keeps a 16x16 placeholder.
            val texture = UiImageTextures.resolve(node.imageSource)
            if (texture == null) {
                leafResult(constraints, 16f, 16f)
            } else {
                val textureWidth = texture.width.toFloat()
                val textureHeight = texture.height.toFloat()
                val widthPinned = constraints.maxWidth.isFinite() && constraints.minWidth == constraints.maxWidth
                val heightPinned = constraints.maxHeight.isFinite() && constraints.minHeight == constraints.maxHeight
                when {
                    widthPinned && !heightPinned ->
                        leafResult(constraints, constraints.maxWidth, constraints.maxWidth * textureHeight / textureWidth)
                    heightPinned && !widthPinned ->
                        leafResult(constraints, constraints.maxHeight * textureWidth / textureHeight, constraints.maxHeight)
                    else -> leafResult(constraints, textureWidth, textureHeight)
                }
            }
        }
        UiNodeType.ITEM -> leafResult(constraints, 16f, 16f)
        UiNodeType.ENTITY -> leafResult(constraints, 32f, 32f)
        UiNodeType.TEXT_EDIT -> {
            val edit = node.textEdit
            if (edit == null) {
                leafResult(constraints, 0f, 0f)
            } else {
                // The edit state wraps its lines at the width it is given and reports what it needs; once the final
                // size is known it keeps the caret scrolled into view inside it.
                val wanted = edit.layout(node, Minecraft.getInstance().font, node.style, constraints.maxWidth)
                val width = constraints.constrainWidth(wanted[0])
                val height = constraints.constrainHeight(wanted[1])
                edit.setViewport(width, height)
                UiMeasureResult(width, height) { _, _ -> }
            }
        }
        // Handled earlier in measureNode — POPUP never reaches measureContent.
        UiNodeType.POPUP -> UiMeasureResult(0f, 0f) { _, _ -> }
    }

    private fun leafResult(constraints: UiConstraints, intrinsicWidth: Float, intrinsicHeight: Float): UiMeasureResult =
        UiMeasureResult(constraints.constrainWidth(intrinsicWidth), constraints.constrainHeight(intrinsicHeight)) { _, _ -> }

    /** The size this length states on its own, or null when it can only be known from the content. */
    private fun definiteLength(length: UiLength, available: Float): Float? = when (length) {
        is UiLength.Px -> length.value
        is UiLength.Percent -> if (available.isFinite()) available * (length.value / 100f) else null
        UiLength.Fill -> if (available.isFinite()) available else null
        UiLength.Fit, UiLength.Auto -> null
    }

    private fun resolveLength(length: UiLength, available: Float, intrinsic: Float): Float = when (length) {
        is UiLength.Px -> length.value
        is UiLength.Percent -> if (available.isFinite()) available * (length.value / 100f) else intrinsic
        UiLength.Fill -> if (available.isFinite()) available else intrinsic
        UiLength.Fit, UiLength.Auto -> intrinsic
    }

    private fun applyMinMax(value: Float, min: Float?, max: Float?): Float =
        value.coerceIn(min ?: 0f, max ?: Float.POSITIVE_INFINITY)

    private class SimpleMeasureScope(override val containerStyle: UiComputedStyle) : UiMeasureScope
}
