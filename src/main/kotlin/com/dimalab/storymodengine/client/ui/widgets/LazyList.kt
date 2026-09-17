package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlin.math.abs

interface LazyListScope {
    fun item(key: Any? = null, content: UiContent)

    fun items(count: Int, key: ((index: Int) -> Any)? = null, itemContent: @Composable (index: Int) -> Unit)
}

fun <T> LazyListScope.items(items: List<T>, key: ((item: T) -> Any)? = null, itemContent: @Composable (item: T) -> Unit) =
    items(items.size, key?.let { k -> { index: Int -> k(items[index]) } }) { index -> itemContent(items[index]) }

private class LazyInterval(val count: Int, val key: ((Int) -> Any)?, val content: @Composable (Int) -> Unit)

private class LazyListScopeImpl : LazyListScope {
    val intervals = ArrayList<LazyInterval>()
    var count = 0
        private set

    override fun item(key: Any?, content: UiContent) =
        items(1, key?.let { k -> { _: Int -> k } }) { content() }

    override fun items(count: Int, key: ((Int) -> Any)?, itemContent: @Composable (Int) -> Unit) {
        if (count <= 0) return
        intervals += LazyInterval(count, key, itemContent)
        this.count += count
    }

    private inline fun <R> locate(index: Int, block: (LazyInterval, Int) -> R): R {
        var remaining = index
        for (interval in intervals) {
            if (remaining < interval.count) return block(interval, remaining)
            remaining -= interval.count
        }
        error("Lazy list index $index is out of bounds ($count)")
    }

    fun keyOf(index: Int): Any = locate(index) { interval, local -> interval.key?.invoke(local) ?: index }

    @Composable
    fun Item(index: Int) = locate(index) { interval, local -> interval.content(local) }
}

class LazyListState {
    internal var offset by mutableStateOf(0f)
    internal var viewport by mutableStateOf(0f)
    internal var request by mutableStateOf<UiScrollRequest?>(null)

    internal var sizeVersion by mutableStateOf(0)

    private val sizes = HashMap<Int, Float>()
    private var measuredTotal = 0f
    internal var count = 0
    internal var gap = 0f
    internal var horizontal = false
    private var serial = 0L

    private val average: Float
        get() = if (sizes.isEmpty()) DEFAULT_ROW else measuredTotal / sizes.size

    var composedCount: Int = 0
        internal set

    val firstVisibleIndex: Int
        get() = indexAt(offset)

    fun scrollToIndex(index: Int, animated: Boolean = true) {
        val start = startOf(index.coerceIn(0, count))
        request = if (horizontal) {
            UiScrollRequest(++serial, start, null, animated)
        } else {
            UiScrollRequest(++serial, null, start, animated)
        }
    }

    internal fun sizeOf(index: Int): Float = sizes[index] ?: average

    internal fun startOf(index: Int): Float {
        var position = 0f
        for (i in 0 until index) {
            position += sizeOf(i) + gap
        }
        return position
    }

    internal fun indexAt(position: Float): Int {
        var start = 0f
        for (i in 0 until count) {
            val end = start + sizeOf(i) + gap
            if (end > position) return i
            start = end
        }
        return (count - 1).coerceAtLeast(0)
    }

    internal fun record(index: Int, size: Float): Float {
        val previous = sizes[index]
        if (previous != null && abs(previous - size) < 0.01f) {
            return 0f
        }
        val guessed = previous ?: average
        if (previous != null) {
            measuredTotal -= previous
        }
        sizes[index] = size
        measuredTotal += size
        sizeVersion++
        return if (startOf(index) + guessed <= offset) size - guessed else 0f
    }

    internal fun anchor(delta: Float) {
        val target = offset + delta
        request = if (horizontal) UiScrollRequest(++serial, target, null, false) else UiScrollRequest(++serial, null, target, false)
    }

    private companion object {
        const val DEFAULT_ROW = 14f
    }
}

@Composable
fun rememberLazyListState(): LazyListState = remember { LazyListState() }

@Composable
fun LazyColumn(
    state: LazyListState = rememberLazyListState(),
    gap: Float = 0f,
    overscan: Int = 4,
    id: String? = null,
    modifier: Modifier = Modifier,
    content: LazyListScope.() -> Unit,
) = LazyList(horizontal = false, state, gap, overscan, id, modifier, content)

@Composable
fun LazyRow(
    state: LazyListState = rememberLazyListState(),
    gap: Float = 0f,
    overscan: Int = 4,
    id: String? = null,
    modifier: Modifier = Modifier,
    content: LazyListScope.() -> Unit,
) = LazyList(horizontal = true, state, gap, overscan, id, modifier, content)

@Composable
private fun LazyList(
    horizontal: Boolean,
    state: LazyListState,
    gap: Float,
    overscan: Int,
    id: String?,
    modifier: Modifier,
    content: LazyListScope.() -> Unit,
) {
    val scope = LazyListScopeImpl().apply(content)
    val count = scope.count
    state.count = count
    state.gap = gap
    state.horizontal = horizontal
    state.sizeVersion
    val offset = state.offset
    val viewport = if (state.viewport > 0f) state.viewport else FALLBACK_VIEWPORT

    val first = (state.indexAt(offset) - overscan).coerceIn(0, count)
    val last = (state.indexAt(offset + viewport) + 1 + overscan).coerceIn(first, count)
    state.composedCount = last - first
    val leading = state.startOf(first)
    val beforeLast = state.startOf(last)
    val total = state.startOf(count)

    val listModifier = Modifier
        .gap(gap)
        .scrollable(vertical = !horizontal, horizontal = horizontal)
        .onScrollChanged { info ->
            val nextOffset = if (horizontal) info.offsetX else info.offsetY
            val nextViewport = if (horizontal) info.viewportWidth else info.viewportHeight
            if (nextOffset != state.offset) state.offset = nextOffset
            if (nextViewport != state.viewport) state.viewport = nextViewport
        }
        .scrollRequest(state.request) then modifier

    val body: UiContent = {
        if (first > 0) {
            Spacer(horizontal, leading - gap)
        }
        for (index in first until last) {
            key(scope.keyOf(index)) {
                Box(
                    modifier = Modifier
                        .then(if (horizontal) Modifier.height(UiLength.Percent(100f)) else Modifier.width(UiLength.Percent(100f)))
                        .onPlaced { rect ->
                            val delta = state.record(index, if (horizontal) rect.width else rect.height)
                            if (delta != 0f) {
                                state.anchor(delta)
                            }
                        },
                ) {
                    scope.Item(index)
                }
            }
        }
        if (last < count) {
            Spacer(horizontal, total - beforeLast - gap)
        }
    }
    if (horizontal) {
        Row(id = id, modifier = listModifier, content = body)
    } else {
        Column(id = id, modifier = listModifier, content = body)
    }
}

@Composable
private fun Spacer(horizontal: Boolean, size: Float) {
    if (size <= 0f) return
    val modifier = if (horizontal) {
        Modifier.size(UiLength.Px(size), UiLength.Px(0f))
    } else {
        Modifier.size(UiLength.Px(0f), UiLength.Px(size))
    }
    Box(modifier = modifier)
}

private const val FALLBACK_VIEWPORT = 200f
