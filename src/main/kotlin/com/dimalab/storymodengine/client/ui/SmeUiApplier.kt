package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.AbstractApplier

/**
 * A scoped-down port of HollowEngine's own `HollowUiApplier` — the standard Compose extension point
 * for building a custom render target (verified against their real source: `AbstractApplier<UiNode>`
 * with `insertTopDown`/`insertBottomUp`/`remove`/`move`/`onClear` mutating the node tree directly).
 * It also keeps each node's [UiNode.parent], which key events bubble along.
 */
class SmeUiApplier(root: UiNode) : AbstractApplier<UiNode>(root) {

    override fun insertTopDown(index: Int, instance: UiNode) {
        // Real insertion happens in insertBottomUp — UiNode never needs a fully-formed subtree
        // before it can be attached to its parent, so only one of the two hooks is needed.
    }

    override fun insertBottomUp(index: Int, instance: UiNode) {
        current.children.add(index, instance)
        instance.parent = current
    }

    override fun remove(index: Int, count: Int) {
        repeat(count) { current.children.removeAt(index).parent = null }
    }

    override fun move(from: Int, to: Int, count: Int) {
        current.children.moveRange(from, to, count)
    }

    override fun onClear() {
        for (child in root.children) {
            child.parent = null
        }
        root.children.clear()
    }
}

private fun <T> MutableList<T>.moveRange(from: Int, to: Int, count: Int) {
    if (from == to || count == 0) return
    if (from > to) {
        for (i in 0 until count) {
            add(to + i, removeAt(from + i))
        }
    } else {
        for (i in 0 until count) {
            add(to - 1, removeAt(from))
        }
    }
}
