package com.dimalab.storymodengine.client.ui.layout

import com.dimalab.storymodengine.client.ui.UiComputedStyle
import com.dimalab.storymodengine.client.ui.UiNode

/** A measured child, ready to be positioned — [place] records the final coordinates on the underlying [UiNode]. */
class UiPlaceable(val width: Float, val height: Float, private val onPlace: (x: Float, y: Float) -> Unit) {
    fun place(x: Float, y: Float) = onPlace(x, y)
}

/**
 * One child of the node currently being measured — wraps recursive descent back into [UiLayoutPipeline.measureNode],
 * carrying the parent's resolved style for the child to inherit from.
 */
class UiMeasurable internal constructor(val node: UiNode, private val parentStyle: UiComputedStyle? = null) {
    fun measure(constraints: UiConstraints): UiPlaceable = UiLayoutPipeline.measureNode(node, constraints, parentStyle)
}

/**
 * [placeChildren] takes this node's own resolved ABSOLUTE origin (its parent supplies this once it
 * knows where this node itself landed) and is responsible for calling each child placeable's own
 * [UiPlaceable.place] with that origin folded in — there is no implicit nested coordinate frame the
 * way real Compose's `Placeable.PlacementScope` provides, so every measure policy computes child
 * positions relative to its own content box and adds the supplied origin explicitly.
 */
class UiMeasureResult(val width: Float, val height: Float, val placeChildren: (originX: Float, originY: Float) -> Unit)

/** [containerStyle] is the *measuring* node's own already-resolved style — where `gap`/`alignItems`/`grow` totals are read from. */
interface UiMeasureScope {
    val containerStyle: UiComputedStyle

    fun layoutResult(width: Float, height: Float, placeChildren: (originX: Float, originY: Float) -> Unit): UiMeasureResult =
        UiMeasureResult(width, height, placeChildren)
}

/**
 * The same low-level primitive Jetpack/JetBrains Compose's own `Layout`/`MeasurePolicy` exposes —
 * every built-in widget in [com.dimalab.storymodengine.client.ui.UiCompose] is built on top of this,
 * and a screen author can drop to a bespoke [UiMeasurePolicy] for a custom layout without engine
 * changes.
 */
fun interface UiMeasurePolicy {
    fun UiMeasureScope.measure(measurables: List<UiMeasurable>, constraints: UiConstraints): UiMeasureResult
}
