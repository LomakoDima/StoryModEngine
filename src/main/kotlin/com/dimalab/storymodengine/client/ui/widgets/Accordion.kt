package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.ui.layout.UiConstraints
import com.dimalab.storymodengine.client.ui.layout.UiMeasurePolicy
import com.dimalab.storymodengine.client.ui.render.UiPoint

@Composable
fun CollapsibleSection(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    id: String? = null,
    modifier: Modifier = Modifier,
    content: UiContent,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val progress by animateFloatAsState(if (expanded) 1f else 0f, 200L)
    val policy = remember {
        CollapseState()
    }
    policy.fraction = progress

    Column(id = id, modifier = Modifier.width(UiLength.Percent(100f)).then(modifier)) {
        Row(
            modifier = Modifier
                .width(UiLength.Percent(100f))
                .padding(5f, 4f)
                .gap(5f)
                .alignItems(UiAlign.START, UiAlign.CENTER)
                .background(colors.surfaceRaised)
                .borderRadius(theme.radius)
                .cursor(UiCursorShape.POINTER)
                .focusable()
                .then(theme.focusRing())
                .hovered { background(colors.surfaceHover) }
                .onClick { onToggle() }
                .onKeyInput { event -> activatesControl(event.key).also { if (it) onToggle() } },
        ) {
            Canvas(modifier = Modifier.size(UiLength.Px(8f), UiLength.Px(8f))) {
                withTransform(4f, 4f, 90f * progress) {
                    polygon(listOf(UiPoint(-2f, -3f), UiPoint(2.5f, 0f), UiPoint(-2f, 3f)), colors.textMuted)
                }
            }
            Text(title, modifier = Modifier.textWrap(false).fontStyle(bold = true))
        }
        if (progress > 0.001f) {
            Layout(
                modifier = Modifier.width(UiLength.Percent(100f)).clip().opacity(progress),
                measurePolicy = policy.measure,
            ) {
                Column(modifier = Modifier.width(UiLength.Percent(100f)).padding(6f, 4f)) {
                    content()
                }
            }
        }
    }
}

private class CollapseState {
    var fraction = 0f
    val measure = UiMeasurePolicy { measurables, constraints ->
        val child = measurables.firstOrNull()?.measure(UiConstraints(0f, constraints.maxWidth, 0f, Float.POSITIVE_INFINITY))
        val width = constraints.constrainWidth(child?.width ?: 0f)
        val height = constraints.constrainHeight((child?.height ?: 0f) * fraction)
        layoutResult(width, height) { originX, originY -> child?.place(originX, originY) }
    }
}

@Composable
fun Accordion(
    sections: List<Pair<String, UiContent>>,
    singleOpen: Boolean = true,
    id: String? = null,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(setOf<Int>()) }
    Column(id = id, modifier = Modifier.gap(3f).then(modifier)) {
        sections.forEachIndexed { index, (title, body) ->
            CollapsibleSection(
                title = title,
                expanded = index in open,
                onToggle = {
                    open = when {
                        index in open -> open - index
                        singleOpen -> setOf(index)
                        else -> open + index
                    }
                },
                content = body,
            )
        }
    }
}

@Composable
fun SegmentedControl(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    segmentWidth: Float = 56f,
    id: String? = null,
    modifier: Modifier = Modifier,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val indicatorX by animateFloatAsState(selected.coerceAtLeast(0) * segmentWidth, 160L)
    Box(
        id = id,
        modifier = Modifier
            .size(UiLength.Px(segmentWidth * options.size + 4f), UiLength.Px(18f))
            .padding(2f)
            .background(colors.surface)
            .border(1f, colors.border, theme.radius + 2f)
            .focusable()
            .then(theme.focusRing(theme.radius + 2f))
            .onKeyInput { event ->
                val delta = when (event.key) {
                    org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT -> -1
                    org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT -> 1
                    else -> 0
                }
                if (delta != 0 && options.isNotEmpty()) onSelect((selected + delta + options.size) % options.size)
                delta != 0
            }
            .then(modifier),
    ) {
        if (selected in options.indices) {
            Box(
                modifier = Modifier
                    .position(indicatorX, 0f)
                    .size(UiLength.Px(segmentWidth), UiLength.Px(14f))
                    .background(colors.accent)
                    .borderRadius(theme.radius),
            )
        }
        Row {
            options.forEachIndexed { index, label ->
                val active = index == selected
                Box(
                    modifier = Modifier
                        .size(UiLength.Px(segmentWidth), UiLength.Px(14f))
                        .cursor(UiCursorShape.POINTER)
                        .foreground(if (active) colors.onAccent else colors.textMuted)
                        .then(theme.transitions("color"))
                        .hovered { if (active) this else foreground(colors.text) }
                        .onClick { if (!active) onSelect(index) },
                ) {
                    Text(label, modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).textWrap(false))
                }
            }
        }
    }
}
