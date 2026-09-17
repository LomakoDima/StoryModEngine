package com.dimalab.storymodengine.client.ui.layout

import com.dimalab.storymodengine.client.ui.UiComputedStyle
import com.dimalab.storymodengine.client.ui.UiNode

class UiPlaceable(val width: Float, val height: Float, private val onPlace: (x: Float, y: Float) -> Unit) {
    fun place(x: Float, y: Float) = onPlace(x, y)
}

class UiMeasurable internal constructor(val node: UiNode, private val parentStyle: UiComputedStyle? = null) {
    fun measure(constraints: UiConstraints): UiPlaceable = UiLayoutPipeline.measureNode(node, constraints, parentStyle)
}

class UiMeasureResult(val width: Float, val height: Float, val placeChildren: (originX: Float, originY: Float) -> Unit)

interface UiMeasureScope {
    val containerStyle: UiComputedStyle

    fun layoutResult(width: Float, height: Float, placeChildren: (originX: Float, originY: Float) -> Unit): UiMeasureResult =
        UiMeasureResult(width, height, placeChildren)
}

fun interface UiMeasurePolicy {
    fun UiMeasureScope.measure(measurables: List<UiMeasurable>, constraints: UiConstraints): UiMeasureResult
}
