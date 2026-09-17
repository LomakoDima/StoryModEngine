package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.AbstractApplier

class SmeUiApplier(root: UiNode) : AbstractApplier<UiNode>(root) {

    override fun insertTopDown(index: Int, instance: UiNode) {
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
