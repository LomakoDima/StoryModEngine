package com.dimalab.storymodengine.client.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.api.ui.annotation.UiScreen
import com.dimalab.storymodengine.client.ui.AnimatedVisibility
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiAnimationDirection
import com.dimalab.storymodengine.client.ui.UiAnimationFillMode
import com.dimalab.storymodengine.client.ui.UiAnimationSpec
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiScreenDefinition
import com.dimalab.storymodengine.client.ui.UiTransitionSpec
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.animateFloatAsState
import com.dimalab.storymodengine.client.ui.animation
import com.dimalab.storymodengine.client.ui.backdropBlur
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.motion.UiEasing
import com.dimalab.storymodengine.client.ui.motion.keyframes
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.opacity
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.pressed
import com.dimalab.storymodengine.client.ui.rotate
import com.dimalab.storymodengine.client.ui.scale
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.transition
import com.dimalab.storymodengine.client.ui.translate

private val Pulse = keyframes("anim_test_pulse") {
    at(0f) { opacity(1f).scale(1f) }
    at(1f) { opacity(0.35f).scale(0.75f) }
}

private val Spin = keyframes("anim_test_spin") {
    at(0f) { rotate(0f) }
    at(1f) { rotate(360f) }
}

// The translate is declared only in the last frame, so it should glide across the whole cycle while the colour
// passes through all three stops — the per-property keyframe rule.
private val ColourDrift = keyframes("anim_test_colour_drift") {
    at(0f) { background(0xFFE5484D.toInt()) }
    at(0.5f) { background(0xFF46A758.toInt()) }
    at(1f) { background(0xFF3E63DD.toInt()).translate(28f, 0f) }
}

private val SlideIn = keyframes("anim_test_slide_in") {
    at(0f) { opacity(0f).translate(-24f, 0f) }
    at(1f) { opacity(1f).translate(0f, 0f) }
}

/**
 * Example/reference content, not part of the framework — a check of transitions, keyframes and the animation helpers.
 *
 * Row 1 is the controls themselves: hover and press styling, with a label inside that must not break the hover.
 * Row 2 plays four keyframe sets. Row 3 animates a width and padding, so its neighbours have to slide with it.
 * Row 4: a panel shown/hidden by `AnimatedVisibility`, a bar driven by `animateFloatAsState`, and a glass card
 * whose backdrop blur animates in on hover.
 */
@UiScreen("anim_test")
fun defineAnimTest(): UiScreenDefinition = UiScreenDefinition(
    id = "anim_test",
    closeOnEscape = true,
    content = {
        var wide by remember { mutableStateOf(false) }
        var panelShown by remember { mutableStateOf(false) }

        Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
            Column(
                modifier = Modifier
                    .align(UiAlign.CENTER, UiAlign.CENTER)
                    .background(0xE01B2028.toInt())
                    .border(1f, 0xFF5A6474.toInt(), radius = 8f)
                    .padding(10f)
                    .gap(6f),
            ) {
                caption("hover / press  —  pointing at a label keeps its button hovered")
                Row(modifier = Modifier.gap(8f)) {
                    button("toggle width") { wide = !wide }
                    button("toggle panel") { panelShown = !panelShown }
                    button("does nothing") {}
                }

                caption("keyframes:  pulse  |  spin  |  colour + late translate  |  slide-in after 600 ms")
                Row(modifier = Modifier.gap(16f)) {
                    swatch(
                        Modifier.background(0xFFF5A524.toInt()).animation(
                            Pulse, 700, UiEasing.EASE_IN_OUT,
                            iterationCount = UiAnimationSpec.INFINITE, direction = UiAnimationDirection.ALTERNATE,
                        ),
                    )
                    swatch(
                        Modifier.background(0xFF8E4EC6.toInt()).animation(
                            Spin, 1600, UiEasing.LINEAR, iterationCount = UiAnimationSpec.INFINITE,
                        ),
                    )
                    Box(modifier = Modifier.size(UiLength.Px(56f), UiLength.Px(28f))) {
                        swatch(
                            Modifier.animation(
                                ColourDrift, 1800, UiEasing.LINEAR,
                                iterationCount = UiAnimationSpec.INFINITE, direction = UiAnimationDirection.ALTERNATE,
                            ),
                        )
                    }
                    swatch(
                        Modifier.background(0xFF12A594.toInt()).animation(
                            SlideIn, 500, UiEasing.EASE_OUT, delayMillis = 600, fillMode = UiAnimationFillMode.BOTH,
                        ),
                    )
                }

                caption("layout:  the neighbours slide while the first box resizes")
                Row(modifier = Modifier.gap(6f)) {
                    Box(
                        modifier = Modifier
                            .size(UiLength.Px(if (wide) 240f else 120f), UiLength.Px(22f))
                            .padding(if (wide) 16f else 4f, 4f)
                            .background(if (wide) 0xFF3E63DD.toInt() else 0xFF2E3440.toInt())
                            .borderRadius(4f)
                            .transition(
                                UiTransitionSpec("size", 350, UiEasing.EASE_IN_OUT),
                                UiTransitionSpec("padding", 350, UiEasing.EASE_IN_OUT),
                                UiTransitionSpec("background", 350),
                            ),
                    ) {
                        Text(if (wide) "240 px" else "120 px")
                    }
                    block("neighbour")
                    block("neighbour")
                }

                caption("AnimatedVisibility  |  animateFloatAsState  |  hover the glass for backdrop blur")
                Row(modifier = Modifier.gap(12f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                    Box(modifier = Modifier.size(UiLength.Px(110f), UiLength.Px(40f))) {
                        AnimatedVisibility(visible = panelShown, durationMillis = 220, slideY = -8f, scaleFrom = 0.9f) {
                            Box(
                                modifier = Modifier
                                    .size(UiLength.Px(110f), UiLength.Px(40f))
                                    .background(0xFF3E63DD.toInt())
                                    .borderRadius(6f),
                            ) {
                                Text("panel", modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER))
                            }
                        }
                    }

                    val fill by animateFloatAsState(if (panelShown) 1f else 0.15f, durationMillis = 450, easing = UiEasing.EASE_IN_OUT)
                    Box(modifier = Modifier.size(UiLength.Px(120f), UiLength.Px(8f)).background(0xFF2E3440.toInt()).borderRadius(4f)) {
                        Box(modifier = Modifier.size(UiLength.Px(120f * fill), UiLength.Px(8f)).background(0xFF46A758.toInt()).borderRadius(4f))
                    }

                    Box(modifier = Modifier.size(UiLength.Px(72f), UiLength.Px(40f))) {
                        Text(
                            "BLUR",
                            modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).fontSize(16f).foreground(0xFFF5A524.toInt()),
                        )
                        Box(
                            modifier = Modifier
                                .size(UiLength.Px(72f), UiLength.Px(40f))
                                .background(0x30FFFFFF)
                                .borderRadius(6f)
                                .transition("backdrop-blur", 300, UiEasing.EASE_OUT)
                                .hovered { backdropBlur(3f) },
                        )
                    }
                }
            }
        }
    },
)

@Composable
private fun caption(text: String) {
    Text(text, modifier = Modifier.fontSize(8f).foreground(0xFF9AA4B2.toInt()))
}

@Composable
private fun button(label: String, action: () -> Unit) {
    Box(
        modifier = Modifier
            .padding(8f, 5f)
            .background(0xFF2E3440.toInt())
            .border(1f, 0xFF4C566A.toInt(), radius = 4f)
            .transition("all", 150, UiEasing.EASE_OUT)
            .hovered { background(0xFF434C5E.toInt()).borderRadius(9f).scale(1.06f) }
            .pressed { background(0xFF5E81AC.toInt()).scale(0.94f) }
            .onClick { action() },
    ) {
        Text(label)
    }
}

@Composable
private fun swatch(look: Modifier) {
    Box(modifier = look.size(UiLength.Px(28f), UiLength.Px(28f)).borderRadius(6f))
}

@Composable
private fun block(label: String) {
    Box(modifier = Modifier.size(UiLength.Px(60f), UiLength.Px(22f)).background(0xFF2E3440.toInt()).borderRadius(4f)) {
        Text(label, modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).fontSize(8f))
    }
}
