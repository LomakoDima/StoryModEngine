package com.dimalab.storymodengine.client.ui.screens

import androidx.compose.runtime.Composable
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
import com.dimalab.storymodengine.client.ui.backdropBlur
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.backgroundGradient
import com.dimalab.storymodengine.client.ui.blur
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.size

/**
 * Example/reference content, not part of the framework — a side-by-side check of both blurs.
 *
 * The first two cards are identical translucent glass except that the first blurs its backdrop, so the
 * world seen through it should be soft where the second shows it sharp. Nothing sits behind the cards
 * but the world itself: a backdrop blur only ever sees what was drawn before it, so a solid panel
 * underneath would leave it nothing to blur. The third card blurs its own contents, label included.
 */
@UiScreen("blur_test")
fun defineBlurTest(): UiScreenDefinition = UiScreenDefinition(
    id = "blur_test",
    closeOnEscape = true,
    content = {
        Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
            Column(modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).gap(12f)) {
                Text(
                    "backdrop blur  |  no blur  |  content blur",
                    modifier = Modifier.padding(8f, 4f).background(0xC0101418.toInt()).borderRadius(4f),
                )
                Row(modifier = Modifier.gap(16f)) {
                    card("backdrop blur", Modifier.background(0x50202830).backdropBlur(6f))
                    card("no blur", Modifier.background(0x50202830))
                    card(
                        "content blur",
                        Modifier.backgroundGradient(0xFFFFB300.toInt(), 0xFFE91E63.toInt(), angleDegrees = 45f).blur(2.5f),
                    )
                }
            }
        }
    },
)

@Composable
private fun card(label: String, look: Modifier) {
    Box(modifier = look.size(UiLength.Px(120f), UiLength.Px(80f)).borderRadius(16f)) {
        Text(label, modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER))
    }
}
