package com.dimalab.storymodengine.client.ui.layout

import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiBoxMode
import com.dimalab.storymodengine.client.ui.UiComputedStyle
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiNode
import com.dimalab.storymodengine.client.ui.UiNodeType
import kotlin.math.max

object UiMeasurePolicies {

    val Row: UiMeasurePolicy = UiMeasurePolicy { measurables, constraints -> measureFlex(measurables, constraints, horizontal = true) }

    val Column: UiMeasurePolicy = UiMeasurePolicy { measurables, constraints -> measureFlex(measurables, constraints, horizontal = false) }

    fun box(mode: UiBoxMode): UiMeasurePolicy = UiMeasurePolicy { measurables, constraints ->
        val childConstraints = UiConstraints(0f, constraints.maxWidth, 0f, constraints.maxHeight)
        val placed = measurables.map { it to it.measure(childConstraints) }
        val width = constraints.constrainWidth(placed.maxOfOrNull { (_, p) -> p.width } ?: 0f)
        val height = constraints.constrainHeight(placed.maxOfOrNull { (_, p) -> p.height } ?: 0f)
        layoutResult(width, height) { originX, originY ->
            for ((measurable, placeable) in placed) {
                val style = measurable.node.style
                val horizontal = if (style.alignSelfHorizontal != UiAlign.AUTO) style.alignSelfHorizontal else containerStyle.alignItemsHorizontal
                val vertical = if (style.alignSelfVertical != UiAlign.AUTO) style.alignSelfVertical else containerStyle.alignItemsVertical
                val x = crossOffset(horizontal, width, placeable.width) + style.positionX + style.marginLeft
                val y = crossOffset(vertical, height, placeable.height) + style.positionY + style.marginTop
                placeable.place(originX + x, originY + y)
            }
        }
    }

    val Flow: UiMeasurePolicy = UiMeasurePolicy { measurables, constraints ->
        if (measurables.isEmpty()) {
            layoutResult(0f, 0f) { _, _ -> }
        } else {
            val gap = containerStyle.gap
            val available = if (constraints.maxWidth.isFinite()) constraints.maxWidth else Float.POSITIVE_INFINITY
            val placeables = measurables.map { it.measure(UiConstraints(0f, available, 0f, Float.POSITIVE_INFINITY)) }
            val lineStarts = ArrayList<Int>()
            val lineWidths = ArrayList<Float>()
            val lineHeights = ArrayList<Float>()
            var start = 0
            var lineWidth = 0f
            var lineHeight = 0f
            for (index in placeables.indices) {
                val placeable = placeables[index]
                val extra = if (index == start) placeable.width else lineWidth + gap + placeable.width
                if (index > start && extra > available) {
                    lineStarts += start
                    lineWidths += lineWidth
                    lineHeights += lineHeight
                    start = index
                    lineWidth = placeable.width
                    lineHeight = placeable.height
                } else {
                    lineWidth = extra
                    lineHeight = max(lineHeight, placeable.height)
                }
            }
            lineStarts += start
            lineWidths += lineWidth
            lineHeights += lineHeight
            val width = constraints.constrainWidth(lineWidths.max())
            val height = constraints.constrainHeight(lineHeights.sum() + gap * (lineHeights.size - 1))
            layoutResult(width, height) { originX, originY ->
                var y = originY
                for (line in lineStarts.indices) {
                    val from = lineStarts[line]
                    val to = if (line + 1 < lineStarts.size) lineStarts[line + 1] else placeables.size
                    val extraSpace = width - lineWidths[line]
                    val (leading, between) = distributeSpace(containerStyle.alignItemsHorizontal, extraSpace, to - from)
                    var x = originX + leading
                    for (index in from until to) {
                        val placeable = placeables[index]
                        val offset = crossOffset(containerStyle.alignItemsVertical, lineHeights[line], placeable.height)
                        placeable.place(x, y + offset)
                        x += placeable.width + gap + between
                    }
                    y += lineHeights[line] + gap
                }
            }
        }
    }

    fun grid(columns: Int): UiMeasurePolicy = UiMeasurePolicy { measurables, constraints ->
        val columnCount = columns.coerceAtLeast(1)
        if (measurables.isEmpty()) {
            layoutResult(0f, 0f) { _, _ -> }
        } else {
            val gap = containerStyle.gap
            val columnGaps = gap * (columnCount - 1)
            val widthFixed = constraints.maxWidth.isFinite() && constraints.minWidth == constraints.maxWidth
            val cellWidth = if (widthFixed) {
                ((constraints.maxWidth - columnGaps) / columnCount).coerceAtLeast(0f)
            } else {
                measurables.maxOf { it.measure(UiConstraints.UNBOUNDED).width }
            }
            val placeables = measurables.map { it.measure(UiConstraints(0f, cellWidth, 0f, Float.POSITIVE_INFINITY)) }
            val rowCount = (placeables.size + columnCount - 1) / columnCount
            val rowHeights = FloatArray(rowCount) { row ->
                (0 until columnCount).maxOf { column -> placeables.getOrNull(row * columnCount + column)?.height ?: 0f }
            }
            val width = constraints.constrainWidth(cellWidth * columnCount + columnGaps)
            val height = constraints.constrainHeight(rowHeights.sum() + gap * (rowCount - 1))
            layoutResult(width, height) { originX, originY ->
                var rowY = originY
                for (row in 0 until rowCount) {
                    for (column in 0 until columnCount) {
                        val index = row * columnCount + column
                        if (index >= placeables.size) {
                            break
                        }
                        val placeable = placeables[index]
                        val style = measurables[index].node.style
                        val x = originX + column * (cellWidth + gap) +
                                crossOffset(containerStyle.alignItemsHorizontal, cellWidth, placeable.width) + style.marginLeft
                        val y = rowY + crossOffset(containerStyle.alignItemsVertical, rowHeights[row], placeable.height) + style.marginTop
                        placeable.place(x, y)
                    }
                    rowY += rowHeights[row] + gap
                }
            }
        }
    }

    private fun UiMeasureScope.measureFlex(measurables: List<UiMeasurable>, constraints: UiConstraints, horizontal: Boolean): UiMeasureResult {
        if (measurables.isEmpty()) {
            return layoutResult(0f, 0f) { _, _ -> }
        }

        val gap = containerStyle.gap
        val crossMax = if (horizontal) constraints.maxHeight else constraints.maxWidth

        data class Entry(val measurable: UiMeasurable, val placeable: UiPlaceable, val mainMargin: Float, val crossMargin: Float)

        fun mainSizeOf(p: UiPlaceable) = if (horizontal) p.width else p.height
        fun crossSizeOf(p: UiPlaceable) = if (horizontal) p.height else p.width
        fun mainMarginOf(style: UiComputedStyle) =
            if (horizontal) style.marginLeft + style.marginRight else style.marginTop + style.marginBottom
        fun crossMarginOf(style: UiComputedStyle) =
            if (horizontal) style.marginTop + style.marginBottom else style.marginLeft + style.marginRight

        val mainBudget = if (horizontal) constraints.maxWidth else constraints.maxHeight

        var entries = measurables.map { m ->
            val style = m.node.style
            val childConstraints = if (horizontal)
                UiConstraints(0f, mainBudget, 0f, crossMax)
            else
                UiConstraints(0f, crossMax, 0f, mainBudget)
            Entry(m, m.measure(childConstraints), mainMarginOf(style), crossMarginOf(style))
        }

        var usedMain = entries.sumOf { (mainSizeOf(it.placeable) + it.mainMargin).toDouble() }.toFloat() +
                gap * (entries.size - 1).coerceAtLeast(0)

        val mainMax = if (horizontal) constraints.maxWidth else constraints.maxHeight
        val totalGrow = entries.sumOf { it.measurable.node.style.grow.toDouble() }.toFloat()
        if (totalGrow > 0f && mainMax.isFinite() && mainMax > usedMain) {
            val extra = mainMax - usedMain
            entries = entries.map { entry ->
                val growValue = entry.measurable.node.style.grow
                if (growValue <= 0f) {
                    return@map entry
                }
                val newMain = mainSizeOf(entry.placeable) + extra * (growValue / totalGrow)
                val childConstraints = if (horizontal)
                    UiConstraints(newMain, newMain, 0f, crossMax)
                else
                    UiConstraints(0f, crossMax, newMain, newMain)
                entry.copy(placeable = entry.measurable.measure(childConstraints))
            }
            usedMain = mainMax
        } else if (totalGrow > 0f && mainMax.isFinite() && usedMain > mainMax) {
            val growNatural = entries
                .filter { it.measurable.node.style.grow > 0f }
                .sumOf { mainSizeOf(it.placeable).toDouble() }
                .toFloat()
            val remaining = (mainMax - (usedMain - growNatural)).coerceAtLeast(0f)
            entries = entries.map { entry ->
                val growValue = entry.measurable.node.style.grow
                if (growValue <= 0f) {
                    return@map entry
                }
                val newMain = remaining * (growValue / totalGrow)
                val childConstraints = if (horizontal)
                    UiConstraints(newMain, newMain, 0f, crossMax)
                else
                    UiConstraints(0f, crossMax, newMain, newMain)
                entry.copy(placeable = entry.measurable.measure(childConstraints))
            }
            usedMain = entries.sumOf { (mainSizeOf(it.placeable) + it.mainMargin).toDouble() }.toFloat() +
                    gap * (entries.size - 1).coerceAtLeast(0)
        }

        if (horizontal && mainMax.isFinite() && usedMain > mainMax) {
            val naturalShrinkable = entries
                .filter { canShrink(it.measurable.node) }
                .sumOf { mainSizeOf(it.placeable).toDouble() }
                .toFloat()
            val available = mainMax - (usedMain - naturalShrinkable)
            if (naturalShrinkable > 0f && available > 0f) {
                entries = entries.map { entry ->
                    if (!canShrink(entry.measurable.node)) {
                        return@map entry
                    }
                    val share = available * (mainSizeOf(entry.placeable) / naturalShrinkable)
                    entry.copy(placeable = entry.measurable.measure(UiConstraints(0f, share, 0f, crossMax)))
                }
                usedMain = entries.sumOf { (mainSizeOf(it.placeable) + it.mainMargin).toDouble() }.toFloat() +
                        gap * (entries.size - 1).coerceAtLeast(0)
            }
        }

        val finalCross = entries.maxOfOrNull { crossSizeOf(it.placeable) + it.crossMargin } ?: 0f
        val width = constraints.constrainWidth(if (horizontal) usedMain else finalCross)
        val height = constraints.constrainHeight(if (horizontal) finalCross else usedMain)

        return layoutResult(width, height) { originX, originY ->
            val mainAlign = if (horizontal) containerStyle.alignItemsHorizontal else containerStyle.alignItemsVertical
            val crossAlign = if (horizontal) containerStyle.alignItemsVertical else containerStyle.alignItemsHorizontal
            val containerMain = if (horizontal) width else height
            val containerCross = if (horizontal) height else width
            val extraSpace = containerMain - usedMain
            val (leading, between) = distributeSpace(mainAlign, extraSpace, entries.size)

            var mainCursor = leading
            for (entry in entries) {
                val placeable = entry.placeable
                val style = entry.measurable.node.style
                val ownCrossAlign = when {
                    horizontal && style.alignSelfVertical != UiAlign.AUTO -> style.alignSelfVertical
                    !horizontal && style.alignSelfHorizontal != UiAlign.AUTO -> style.alignSelfHorizontal
                    else -> crossAlign
                }
                val marginMainLeading = if (horizontal) style.marginLeft else style.marginTop
                val marginCrossLeading = if (horizontal) style.marginTop else style.marginLeft
                val crossPos = crossOffset(ownCrossAlign, containerCross, crossSizeOf(placeable)) + marginCrossLeading

                val x = if (horizontal) mainCursor + marginMainLeading else crossPos
                val y = if (horizontal) crossPos else mainCursor + marginMainLeading
                placeable.place(originX + x, originY + y)

                mainCursor += mainSizeOf(placeable) + entry.mainMargin + gap + between
            }
        }
    }

    private fun canShrink(node: UiNode): Boolean {
        if (!node.style.shrink) return false
        if (node.type != UiNodeType.TEXT && node.type != UiNodeType.RICH_TEXT && node.type != UiNodeType.LAYOUT) {
            return false
        }
        val width = node.style.width
        return width == UiLength.Fit || width == UiLength.Auto
    }

    private fun distributeSpace(align: UiAlign, extraSpace: Float, count: Int): Pair<Float, Float> {
        if (extraSpace <= 0f || count == 0) {
            return 0f to 0f
        }
        return when (align) {
            UiAlign.CENTER -> extraSpace / 2f to 0f
            UiAlign.END -> extraSpace to 0f
            UiAlign.SPACE_BETWEEN -> 0f to (if (count > 1) extraSpace / (count - 1) else 0f)
            UiAlign.SPACE_AROUND -> (extraSpace / count / 2f) to (extraSpace / count)
            UiAlign.SPACE_EVENLY -> (extraSpace / (count + 1)) to (extraSpace / (count + 1))
            else -> 0f to 0f
        }
    }

    private fun crossOffset(align: UiAlign, containerSize: Float, childSize: Float): Float = when (align) {
        UiAlign.CENTER -> (containerSize - childSize) / 2f
        UiAlign.END -> containerSize - childSize
        else -> 0f
    }
}
