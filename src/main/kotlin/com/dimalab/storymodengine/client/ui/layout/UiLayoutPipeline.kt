package com.dimalab.storymodengine.client.ui.layout

import com.dimalab.storymodengine.client.ui.UiBoxMode
import com.dimalab.storymodengine.client.ui.UiComputedStyle
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiFrameStats
import com.dimalab.storymodengine.client.ui.UiNode
import com.dimalab.storymodengine.client.ui.UiNodeType
import com.dimalab.storymodengine.client.ui.UiPopupAlignment
import com.dimalab.storymodengine.client.ui.UiRect
import com.dimalab.storymodengine.client.ui.UiRichTextLayout
import com.dimalab.storymodengine.client.ui.text.font.UiFontFace
import com.dimalab.storymodengine.client.ui.text.font.UiFonts
import com.dimalab.storymodengine.client.ui.motion.UiMotionState
import com.dimalab.storymodengine.client.ui.render.UiImageTextures
import com.dimalab.storymodengine.client.ui.resolve
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import kotlin.math.floor
import kotlin.math.max

object UiLayoutPipeline {

    private val collectedPopups = mutableListOf<UiNode>()

    val autoFocusRequests: List<UiNode>
        get() = collectedAutoFocus

    private val collectedAutoFocus = mutableListOf<UiNode>()

    private var frameTimeMillis = 0L

    var currentFrame: Long = 0L
        private set

    fun layout(root: UiNode, availableWidth: Float, availableHeight: Float, frameTimeNanos: Long = System.nanoTime()): List<UiNode> {
        currentFrame++
        frameTimeMillis = frameTimeNanos / 1_000_000L
        collectedPopups.clear()
        collectedAutoFocus.clear()
        val constraints = UiConstraints(0f, availableWidth, 0f, availableHeight)
        measureNode(root, constraints, null).place(0f, 0f)
        UiScrolling.update(root, frameTimeMillis)
        UiTransforms.updateRoot(root)
        var index = 0
        while (index < collectedPopups.size) {
            layoutPopup(collectedPopups[index], availableWidth, availableHeight)
            index++
        }
        return collectedPopups.toList()
    }

    private fun layoutPopup(popup: UiNode, screenWidth: Float, screenHeight: Float) {
        val style = popup.style
        val horizontalPadding = style.paddingLeft + style.paddingRight
        val verticalPadding = style.paddingTop + style.paddingBottom
        val content = UiConstraints(
            0f, (screenWidth - horizontalPadding).coerceAtLeast(0f),
            0f, (screenHeight - verticalPadding).coerceAtLeast(0f),
        )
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
        } else if (alignment == UiPopupAlignment.END_TOP || alignment == UiPopupAlignment.START_TOP) {
            val after = anchor.x + anchor.width
            val before = anchor.x - width
            val fitsAfter = after + width <= screenWidth
            val fitsBefore = before >= 0f
            x = if (alignment == UiPopupAlignment.END_TOP) {
                if (!fitsAfter && fitsBefore) before else after
            } else {
                if (!fitsBefore && fitsAfter) after else before
            }
            y = anchor.y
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

    fun measureNode(node: UiNode, constraints: UiConstraints, parentStyle: UiComputedStyle? = null): UiPlaceable {
        UiFrameStats.measureCalls++
        if (node.measureFrame == currentFrame) {
            for ((cachedConstraints, cachedPlaceable) in node.measureCache) {
                if (cachedConstraints == constraints) {
                    UiFrameStats.measureHits++
                    return cachedPlaceable
                }
            }
        } else {
            node.measureFrame = currentFrame
            node.measureCache.clear()
        }
        val placeable = measureNodeUncached(node, constraints, parentStyle)
        if (node.measureCache.size < MEASURE_CACHE_SIZE) {
            node.measureCache.add(constraints to placeable)
        }
        return placeable
    }

    private fun measureNodeUncached(node: UiNode, constraints: UiConstraints, parentStyle: UiComputedStyle?): UiPlaceable {
        if (node.styleFrame != currentFrame) {
            val (resolved, handlers) = node.modifier.resolve(parentStyle, node.hovered, node.pressed, node.focused, node.focusVisible, node.dragOver)
            (node.motion ?: UiMotionState().also { node.motion = it }).apply(resolved, frameTimeMillis)
            node.style = resolved
            node.handlers = handlers
            node.styleFrame = currentFrame
        }
        val style = node.style
        node.layoutFrame = currentFrame
        if (style.autoFocus && !node.autoFocusDone && collectedAutoFocus.none { it === node }) {
            collectedAutoFocus.add(node)
        }

        if (node.type == UiNodeType.POPUP) {
            if (collectedPopups.none { it === node }) {
                collectedPopups.add(node)
            }
            return UiPlaceable(0f, 0f) { _, _ -> }
        }

        val definiteWidth = definiteLength(style.width, constraints.maxWidth)
        val definiteHeight = definiteLength(style.height, constraints.maxHeight)
        val innerMaxWidth = ((definiteWidth ?: constraints.maxWidth) - style.paddingLeft - style.paddingRight).coerceAtLeast(0f)
        val innerMaxHeight = ((definiteHeight ?: constraints.maxHeight) - style.paddingTop - style.paddingBottom).coerceAtLeast(0f)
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

        val finalInnerWidth = (finalWidth - style.paddingLeft - style.paddingRight).coerceAtLeast(0f)
        val finalInnerHeight = (finalHeight - style.paddingTop - style.paddingBottom).coerceAtLeast(0f)
        val stretchWidth = !style.scrollableHorizontal && finalInnerWidth > content.width + STRETCH_EPSILON
        val stretchHeight = !style.scrollableVertical && finalInnerHeight > content.height + STRETCH_EPSILON
        val placed = if (stretchWidth || stretchHeight) {
            measureContent(
                node,
                UiConstraints(
                    if (stretchWidth) finalInnerWidth else innerConstraints.minWidth,
                    if (stretchWidth) finalInnerWidth else innerConstraints.maxWidth,
                    if (stretchHeight) finalInnerHeight else innerConstraints.minHeight,
                    if (stretchHeight) finalInnerHeight else innerConstraints.maxHeight,
                ),
            )
        } else {
            content
        }

        return UiPlaceable(finalWidth, finalHeight) { x, y ->
            node.layoutRect = UiRect(x, y, finalWidth, finalHeight)
            for (callback in node.handlers.onPlaced) callback(node.layoutRect)
            placed.placeChildren(x + style.paddingLeft, y + style.paddingTop)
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
            val face = UiFonts.face(node.style.fontFamily, node.style.fontBold, node.style.fontItalic)
            node.textFace = face
            val scale = (node.style.fontSize ?: face.lineHeight) / face.lineHeight
            val wrapWidth = if (node.style.textWrap && constraints.maxWidth.isFinite()) {
                floor(constraints.maxWidth / scale).coerceAtLeast(1f)
            } else {
                Float.POSITIVE_INFINITY
            }
            if (node.textMeasuredValue != node.textValue || node.textMeasuredFace !== face || node.textMeasuredWrap != wrapWidth) {
                val ranges = ArrayList<Int>()
                var widest = 0f
                face.splitLines(node.textValue, wrapWidth) { start, end ->
                    ranges += start
                    ranges += end
                    widest = max(widest, face.width(node.textValue, start, end))
                }
                node.textLineRanges = ranges.toIntArray()
                node.textMeasuredValue = node.textValue
                node.textMeasuredFace = face
                node.textMeasuredWrap = wrapWidth
                node.textMeasuredWidest = widest
                node.ellipsisKey = Long.MIN_VALUE
            }
            val ranges = node.textLineRanges
            val widest = node.textMeasuredWidest
            node.textNaturalWidth = widest * scale + node.style.paddingLeft + node.style.paddingRight
            val lineCount = (ranges.size / 2).coerceAtLeast(1)
            leafResult(constraints, widest * scale, lineCount * face.lineHeight * scale)
        }
        UiNodeType.RICH_TEXT -> {
            val lineHeight = UiFontFace.LINE_HEIGHT
            val scale = (node.style.fontSize ?: lineHeight) / lineHeight
            val style = node.style
            val unitsKey = listOf(node.richDocument, style.fontFamily, style.fontBold, style.fontItalic, style.textEffects)
            if (node.richUnitsKey != unitsKey) {
                node.richUnits = UiRichTextLayout.units(node.richDocument, style.fontFamily, style.fontBold, style.fontItalic, style.textEffects)
                node.richUnitsKey = unitsKey
            }
            val wrapWidth = if (node.style.textWrap && constraints.maxWidth.isFinite()) {
                (constraints.maxWidth / scale).coerceAtLeast(1f)
            } else {
                Float.POSITIVE_INFINITY
            }
            val layout = UiRichTextLayout.build(node.richUnits, wrapWidth)
            node.richLayout = layout
            leafResult(constraints, layout.width * scale, layout.lines.size.coerceAtLeast(1) * lineHeight * scale)
        }
        UiNodeType.IMAGE -> {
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
        UiNodeType.CANVAS -> leafResult(constraints, 0f, 0f)
        UiNodeType.ENTITY -> leafResult(constraints, 32f, 32f)
        UiNodeType.TEXT_EDIT -> {
            val edit = node.textEdit
            if (edit == null) {
                leafResult(constraints, 0f, 0f)
            } else {
                val wanted = edit.layout(node, node.style, constraints.maxWidth)
                val width = constraints.constrainWidth(wanted[0])
                val height = constraints.constrainHeight(wanted[1])
                edit.setViewport(width, height)
                UiMeasureResult(width, height) { _, _ -> }
            }
        }
        UiNodeType.POPUP -> UiMeasureResult(0f, 0f) { _, _ -> }
    }

    private fun leafResult(constraints: UiConstraints, intrinsicWidth: Float, intrinsicHeight: Float): UiMeasureResult =
        UiMeasureResult(constraints.constrainWidth(intrinsicWidth), constraints.constrainHeight(intrinsicHeight)) { _, _ -> }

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

    private const val MEASURE_CACHE_SIZE = 4

    private const val STRETCH_EPSILON = 0.01f
}
