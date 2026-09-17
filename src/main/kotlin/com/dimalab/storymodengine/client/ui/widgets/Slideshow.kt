package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.ui.motion.keyframes
import kotlinx.coroutines.isActive
import org.lwjgl.glfw.GLFW

enum class UiSlideTransition { FADE, SLIDE, ZOOM }

@Composable
fun Slideshow(
    count: Int,
    index: Int,
    onIndexChange: (Int) -> Unit,
    width: Float,
    height: Float,
    transition: UiSlideTransition = UiSlideTransition.FADE,
    autoAdvanceMillis: Long = 0L,
    loop: Boolean = true,
    showControls: Boolean = true,
    id: String? = null,
    modifier: Modifier = Modifier,
    page: @Composable (Int) -> Unit,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    var shownIndex by remember { mutableStateOf(index) }
    var previous by remember { mutableStateOf(-1) }
    var direction by remember { mutableStateOf(1) }
    var progress by remember { mutableStateOf(1f) }
    var hovered by remember { mutableStateOf(false) }
    val change by rememberUpdatedState(onIndexChange)

    if (index != shownIndex) {
        direction = if (index > shownIndex) 1 else -1
        previous = shownIndex
        shownIndex = index
        progress = 0f
    }

    LaunchedEffect(shownIndex) {
        if (previous < 0) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (isActive) {
            val t = ((withFrameNanos { it } - start) / TRANSITION_NANOS).coerceIn(0f, 1f)
            progress = 1f - (1f - t) * (1f - t)
            if (t >= 1f) break
        }
        previous = -1
    }

    fun go(delta: Int) {
        if (count <= 0) return
        val next = index + delta
        val target = when {
            next in 0 until count -> next
            loop -> (next + count) % count
            else -> return
        }
        change(target)
    }

    LaunchedEffect(index, hovered, autoAdvanceMillis, count) {
        if (autoAdvanceMillis <= 0L || hovered || count <= 1) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (isActive) {
            if (withFrameNanos { it } - start >= autoAdvanceMillis * 1_000_000L) {
                go(1)
                break
            }
        }
    }

    Box(
        id = id,
        modifier = Modifier
            .size(UiLength.Px(width), UiLength.Px(height))
            .clip()
            .borderRadius(theme.radius)
            .background(withAlpha(0xFF000000.toInt(), 0x60))
            .focusable()
            .then(theme.focusRing())
            .onHoverChange { hovered = it }
            .onKeyInput { event ->
                when (event.key) {
                    GLFW.GLFW_KEY_LEFT -> { go(-1); true }
                    GLFW.GLFW_KEY_RIGHT -> { go(1); true }
                    else -> false
                }
            }
            .then(modifier),
    ) {
        val p = progress
        if (previous in 0 until count) {
            key(previous) {
                Box(modifier = slideModifier(transition, outgoing = true, p, direction, width)) { page(previous) }
            }
        }
        if (shownIndex in 0 until count) {
            key(shownIndex) {
                Box(modifier = slideModifier(transition, outgoing = false, p, direction, width)) { page(shownIndex) }
            }
        }
        if (showControls && count > 1) {
            SlideArrow("‹", Modifier.align(UiAlign.START, UiAlign.CENTER).margin(4f)) { go(-1) }
            SlideArrow("›", Modifier.align(UiAlign.END, UiAlign.CENTER).margin(4f)) { go(1) }
            Row(modifier = Modifier.align(UiAlign.CENTER, UiAlign.END).margin(0f, 0f, 0f, 5f).gap(3f)) {
                for (i in 0 until count) {
                    Box(
                        modifier = Modifier
                            .size(UiLength.Px(if (i == index) 10f else 5f), UiLength.Px(5f))
                            .borderRadius(2.5f)
                            .background(if (i == index) colors.accent else withAlpha(0xFFFFFFFF.toInt(), 0x70))
                            .cursor(UiCursorShape.POINTER)
                            .then(theme.transitions("size", "background"))
                            .onClick { if (i != index) change(i) },
                    )
                }
            }
        }
    }
}

private fun slideModifier(transition: UiSlideTransition, outgoing: Boolean, p: Float, direction: Int, width: Float): Modifier {
    val base = Modifier.position(0f, 0f).size(UiLength.Percent(100f), UiLength.Percent(100f))
    return when (transition) {
        UiSlideTransition.FADE -> base.opacity(if (outgoing) 1f - p else p)
        UiSlideTransition.SLIDE -> base.translate(if (outgoing) -direction * width * p else direction * width * (1f - p), 0f)
        UiSlideTransition.ZOOM -> if (outgoing) base.scale(1f + 0.12f * p).opacity(1f - p) else base.scale(0.88f + 0.12f * p).opacity(p)
    }
}

@Composable
private fun SlideArrow(glyph: String, modifier: Modifier, onClick: () -> Unit) {
    val colors = LocalUiTheme.current.colors
    Box(
        modifier = Modifier
            .size(UiLength.Px(14f), UiLength.Px(20f))
            .borderRadius(3f)
            .background(withAlpha(0xFF000000.toInt(), 0x70))
            .foreground(colors.text)
            .cursor(UiCursorShape.POINTER)
            .hovered { background(withAlpha(0xFF000000.toInt(), 0xB0)) }
            .onClick { onClick() }
            .then(modifier),
    ) {
        Text(glyph, modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).textWrap(false))
    }
}

data class ComicPanel(val x: Float, val y: Float, val width: Float, val height: Float)

private val PanelPop = keyframes("sme_comic_panel_pop") {
    at(0f) { opacity(0f).scale(0.94f) }
    at(1f) { opacity(1f).scale(1f) }
}

@Composable
fun ComicPage(
    panels: List<ComicPanel>,
    revealed: Int,
    onReveal: (Int) -> Unit,
    width: Float,
    height: Float,
    onFinished: (() -> Unit)? = null,
    gutter: Float = 4f,
    id: String? = null,
    modifier: Modifier = Modifier,
    panel: @Composable (Int) -> Unit,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    fun advance() {
        if (revealed < panels.size) onReveal(revealed + 1) else onFinished?.invoke()
    }
    Box(
        id = id,
        modifier = Modifier
            .size(UiLength.Px(width), UiLength.Px(height))
            .background(0xFF15171C.toInt())
            .borderRadius(theme.radius)
            .cursor(UiCursorShape.POINTER)
            .focusable()
            .then(theme.focusRing())
            .onClick { advance() }
            .onKeyInput { event -> activatesControl(event.key).also { if (it) advance() } }
            .then(modifier),
    ) {
        for (i in panels.indices) {
            if (i >= revealed) continue
            val spec = panels[i]
            key(i) {
                Box(
                    modifier = Modifier
                        .position(gutter + spec.x * (width - gutter), gutter + spec.y * (height - gutter))
                        .size(UiLength.Px(spec.width * (width - gutter) - gutter), UiLength.Px(spec.height * (height - gutter) - gutter))
                        .clip()
                        .background(colors.surfaceRaised)
                        .border(1.5f, 0xFFE8E2D0.toInt(), 2f)
                        .animation(PanelPop, 260L, fillMode = UiAnimationFillMode.BOTH),
                ) {
                    panel(i)
                }
            }
        }
        if (revealed < panels.size) {
            Text(
                "▸",
                modifier = Modifier.align(UiAlign.END, UiAlign.END).margin(0f, 0f, 5f, 3f).foreground(colors.textMuted).textWrap(false),
            )
        }
    }
}

private const val TRANSITION_NANOS = 400_000_000f
