package com.dimalab.storymodengine.client.ui.screens

import androidx.compose.runtime.Composable
import com.dimalab.storymodengine.api.ui.annotation.UiScreen
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Image
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiScreenDefinition
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.opacity
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textAlign
import com.dimalab.storymodengine.client.ui.width

private const val PARAGRAPH =
    "The old gatekeeper squints at you. \"Nobody has opened the treasure vault in forty years, " +
        "and the last one who tried never came back.\""

/**
 * Example/reference content, not part of the framework — a check of text wrapping.
 *
 * The same paragraph in three fixed-width boxes, one per alignment, then a single wide line that
 * exercises the two cases word wrapping alone does not: explicit newlines, and a word too long to fit
 * on any line, which has to be broken mid-word rather than left to overflow.
 */
@UiScreen("text_test")
fun defineTextTest(): UiScreenDefinition = UiScreenDefinition(
    id = "text_test",
    closeOnEscape = true,
    content = {
        Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
            Column(
                modifier = Modifier
                    .align(UiAlign.CENTER, UiAlign.CENTER)
                    .background(0xF01B2028.toInt())
                    .border(1f, 0xFF5A6474.toInt(), radius = 8f)
                    .padding(12f)
                    .gap(10f),
            ) {
                Text("wrap:  start  |  center  |  end", modifier = Modifier.fontSize(11f))
                Row(modifier = Modifier.gap(12f)) {
                    paragraph(UiAlign.START)
                    paragraph(UiAlign.CENTER)
                    paragraph(UiAlign.END)
                }
                Text(
                    "Explicit newline follows.\nSecond line.\nThird line with a_very_long_unbreakable_identifier_that_cannot_fit_on_one_line_at_all",
                    modifier = Modifier
                        .width(UiLength.Px(444f))
                        .padding(6f)
                        .background(0xFF2E3440.toInt())
                        .borderRadius(6f),
                )
                Text("row: 16px icon + long text, no width on the text", modifier = Modifier.fontSize(11f))
                Row(modifier = Modifier.width(UiLength.Px(444f)).gap(8f)) {
                    Image("minecraft:textures/item/diamond_sword.png")
                    Text(PARAGRAPH)
                }
                Text("opacity:  100%  |  40%  |  0% leaves only a gap  |  end", modifier = Modifier.fontSize(11f))
                Row(modifier = Modifier.gap(16f)) {
                    Text("[100%]")
                    Text("[40%]", modifier = Modifier.opacity(0.4f))
                    Text("[0%]", modifier = Modifier.opacity(0f))
                    Text("[end]")
                }
            }
        }
    },
)

@Composable
private fun paragraph(align: UiAlign) {
    Text(
        PARAGRAPH,
        modifier = Modifier
            .width(UiLength.Px(140f))
            .padding(6f)
            .background(0xFF2E3440.toInt())
            .borderRadius(6f)
            .textAlign(align),
    )
}
