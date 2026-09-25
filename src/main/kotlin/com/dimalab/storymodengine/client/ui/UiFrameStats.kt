package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class UiFrameSample(
    val composeMs: Float,
    val layoutMs: Float,
    val renderMs: Float,
    val worldMs: Float,
    val measureCalls: Int,
    val measureHits: Int,
    val layers: Int,
    val entities: Int,
    val nodes: Int,
    val batches: Int,
    val drawCalls: Int,
) {
    val totalMs: Float get() = composeMs + layoutMs + renderMs
    val overBudget: Boolean get() = totalMs > UiFrameStats.budgetMs
}

object UiFrameStats {

    var enabled by mutableStateOf(true)

    var measureCalls = 0
    var measureHits = 0
    var layers = 0
    var entities = 0
    var batches = 0
    var drawCalls = 0
    var budgetMs = 6f

    private var composeNanos = 0L
    private var layoutNanos = 0L
    private var renderNanos = 0L
    private var worldNanos = 0L
    private var frames = 0
    private var windowStart = 0L
    private var nodes = 0

    var latest by mutableStateOf<UiFrameSample?>(null)
        private set

    fun beginFrame() {
        measureCalls = 0
        measureHits = 0
        layers = 0
        entities = 0
        batches = 0
        drawCalls = 0
    }

    fun addWorld(nanos: Long) {
        worldNanos += nanos
    }

    fun endFrame(compose: Long, layout: Long, render: Long, nodeCount: Int) {
        composeNanos += compose
        layoutNanos += layout
        renderNanos += render
        nodes = nodeCount
        frames++
        val now = System.nanoTime()
        if (windowStart == 0L) windowStart = now
        if (now - windowStart < WINDOW_NANOS || frames == 0) return
        val n = frames.toFloat()
        latest = UiFrameSample(
            composeNanos / n / 1e6f, layoutNanos / n / 1e6f, renderNanos / n / 1e6f, worldNanos / n / 1e6f,
            measureCalls, measureHits, layers, entities, nodes, batches, drawCalls,
        )
        composeNanos = 0L
        layoutNanos = 0L
        renderNanos = 0L
        worldNanos = 0L
        frames = 0
        windowStart = now
    }

    fun countNodes(root: UiNode): Int {
        var count = 1
        for (child in root.children) count += countNodes(child)
        return count
    }

    private const val WINDOW_NANOS = 500_000_000L
}
