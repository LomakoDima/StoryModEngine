package com.dimalab.storymodengine.client.ui.screens

import com.dimalab.storymodengine.api.ui.annotation.UiScreen
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiScreenDefinition
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.backgroundGradient
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.clip
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.position
import com.dimalab.storymodengine.client.ui.size

/**
 * Example/reference content, not part of the framework — a side-by-side check of what layered
 * clipping does, since it is the half of the layer system that cannot be seen from an ordinary screen.
 *
 * Both panels hold the same deliberately-overflowing content; only the left one clips. What the left
 * one proves is exactly what a rectangular scissor could not do: the overflow is cut along a *rounded*
 * edge, and the blue square is cut twice — once by the gradient tile it hangs out of, and again by the
 * outer panel — which is clipping that composes through nesting rather than replacing the region.
 */
@UiScreen("clip_test")
fun defineClipTest(): UiScreenDefinition = UiScreenDefinition(
    id = "clip_test",
    closeOnEscape = true,
    content = {
        Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
            Column(
                modifier = Modifier
                    .align(UiAlign.CENTER, UiAlign.CENTER)
                    .background(0xF01B2028.toInt())
                    .border(1f, 0xFF5A6474.toInt(), radius = 8f)
                    .padding(16f)
                    .gap(10f),
            ) {
                Text("left: clipped    right: same content, unclipped", modifier = Modifier.fontSize(11f))
                Row(modifier = Modifier.gap(24f)) {
                    overflowingPanel(clipped = true)
                    overflowingPanel(clipped = false)
                }
            }
        }
    },
)

@androidx.compose.runtime.Composable
private fun overflowingPanel(clipped: Boolean) {
    val outer = Modifier
        .size(UiLength.Px(200f), UiLength.Px(100f))
        .background(0xFF2E3440.toInt())
        .borderRadius(28f)
    Box(modifier = if (clipped) outer.clip() else outer) {
        val tile = Modifier
            .size(UiLength.Px(140f), UiLength.Px(140f))
            .position(90f, -28f)
            .backgroundGradient(0xFFFFB300.toInt(), 0xFFE91E63.toInt(), angleDegrees = 45f)
            .borderRadius(18f)
        Box(modifier = if (clipped) tile.clip() else tile) {
            Box(
                modifier = Modifier
                    .size(UiLength.Px(70f), UiLength.Px(40f))
                    .position(100f, 20f)
                    .background(0xFF2196F3.toInt()),
            )
        }
    }
}
