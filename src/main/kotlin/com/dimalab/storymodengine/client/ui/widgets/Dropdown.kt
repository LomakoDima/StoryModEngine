package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.lwjgl.glfw.GLFW

/**
 * One of [options], picked from a list that opens under the control. The list scrolls past a few rows and follows the
 * highlighted one.
 *
 * With focus: Enter, Space or Down opens it; Up and Down move the highlight; Enter picks; Escape closes it. Typing a
 * letter jumps to the next option starting with it — highlighting it while open, picking it while closed.
 */
@Composable
fun <T> Dropdown(
    options: List<T>,
    selected: T?,
    onSelect: (T) -> Unit,
    label: (T) -> String = { it.toString() },
    placeholder: String = "Select…",
    enabled: Boolean = true,
    id: String? = null,
    modifier: Modifier = Modifier,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    var expanded by remember { mutableStateOf(false) }
    var highlight by remember { mutableStateOf(-1) }
    var anchorWidth by remember { mutableStateOf(140f) }
    val arrowTurn by animateFloatAsState(if (expanded) 180f else 0f, durationMillis = theme.transitionMillis)

    fun open() {
        if (!enabled || options.isEmpty()) {
            return
        }
        highlight = options.indexOf(selected).coerceAtLeast(0)
        expanded = true
    }

    fun choose(index: Int) {
        if (index in options.indices) {
            onSelect(options[index])
        }
        expanded = false
    }

    val look = Modifier
        .size(UiLength.Px(140f), UiLength.Fit)
        .padding(8f, 5f)
        .gap(6f)
        .alignItems(UiAlign.START, UiAlign.CENTER)
        .background(colors.surfaceRaised)
        .border(1f, colors.border, theme.radius)
        .foreground(colors.text)
        .cursor(UiCursorShape.POINTER)
        .focusable()
        .then(theme.transitions("background", "border"))
        .hovered { background(colors.surfaceHover) }
        .focused { border(1f, colors.accent, theme.radius) }
        .then(theme.disabledLook())
        .disabled(!enabled)
        .onPlaced { if (it.width != anchorWidth) anchorWidth = it.width }
        .onClick { if (expanded) expanded = false else open() }
        .onUnfocus { expanded = false }
        .onKeyInput { event ->
            when (event.key) {
                GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> {
                    if (expanded) choose(highlight) else open()
                    true
                }
                GLFW.GLFW_KEY_DOWN -> {
                    if (expanded) highlight = (highlight + 1).coerceAtMost(options.lastIndex) else open()
                    true
                }
                GLFW.GLFW_KEY_UP -> {
                    if (expanded) highlight = (highlight - 1).coerceAtLeast(0)
                    expanded
                }
                GLFW.GLFW_KEY_HOME -> {
                    if (expanded) highlight = 0
                    expanded
                }
                GLFW.GLFW_KEY_END -> {
                    if (expanded) highlight = options.lastIndex
                    expanded
                }
                else -> false
            }
        }
        .onCharInput { event ->
            if (options.isEmpty() || !event.char.isLetterOrDigit()) {
                false
            } else {
                val from = if (expanded) highlight else options.indexOf(selected)
                val match = (1..options.size)
                    .map { (from + it + options.size) % options.size }
                    .firstOrNull { label(options[it]).startsWith(event.char, ignoreCase = true) }
                if (match != null) {
                    if (expanded) highlight = match else onSelect(options[match])
                }
                true
            }
        }

    Row(id = id, modifier = look then modifier) {
        Text(
            selected?.let(label) ?: placeholder,
            modifier = Modifier.grow(1f).textWrap(false).let { if (selected == null) it.foreground(colors.textMuted) else it },
        )
        // A chevron drawn from two bars, turned over while the list is open.
        Box(modifier = Modifier.size(UiLength.Px(8f), UiLength.Px(5f)).rotate(arrowTurn)) {
            val bar = Modifier.background(colors.textMuted).borderRadius(0.75f)
            Box(modifier = bar.size(UiLength.Px(1.5f), UiLength.Px(5.9f)).position(1.5f, -0.7f).rotate(-45f))
            Box(modifier = bar.size(UiLength.Px(1.5f), UiLength.Px(5.9f)).position(5f, -0.7f).rotate(45f))
        }

        if (expanded) {
            Popup(onDismiss = { expanded = false }, modifier = Modifier.padding(0f, 2f, 0f, 0f)) {
                Column(
                    modifier = Modifier
                        .width(UiLength.Px(anchorWidth))
                        .maxSize(maxHeight = 160f)
                        .scrollable()
                        .scrollbar(thickness = 3f)
                        .padding(3f)
                        .gap(1f)
                        .background(colors.surfaceRaised)
                        .border(1f, colors.border, theme.radius)
                        .foreground(colors.text),
                ) {
                    options.forEachIndexed { index, option ->
                        val rowColor = when {
                            index == highlight -> withAlpha(colors.accent, 0x70)
                            else -> withAlpha(colors.accent, 0)
                        }
                        Box(
                            modifier = Modifier
                                .size(UiLength.Fill, UiLength.Fit)
                                .padding(6f, 3f)
                                .borderRadius(3f)
                                .background(rowColor)
                                .cursor(UiCursorShape.POINTER)
                                .bringIntoView(index == highlight)
                                .onHoverChange { if (it) highlight = index }
                                .onClick { choose(index) },
                        ) {
                            Text(
                                label(option),
                                modifier = Modifier.textWrap(false).let { if (option == selected) it.foreground(colors.accentHover) else it },
                            )
                        }
                    }
                }
            }
        }
    }
}
