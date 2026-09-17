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
import com.dimalab.storymodengine.client.ui.UiImageFit
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiScreenDefinition
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.imageFit
import com.dimalab.storymodengine.client.ui.opacity
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.tint
import com.dimalab.storymodengine.client.ui.width

@UiScreen("image_test")
fun defineImageTest(): UiScreenDefinition = UiScreenDefinition(
    id = "image_test",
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
                Text("16x32 painting in 72x72:  fill  |  contain  |  cover", modifier = Modifier.fontSize(11f))
                Row(modifier = Modifier.gap(12f)) {
                    fitSample(UiImageFit.FILL)
                    fitSample(UiImageFit.CONTAIN)
                    fitSample(UiImageFit.COVER)
                }
                Text("natural 16x16  |  width 180 only  |  tint + rounded + 60%", modifier = Modifier.fontSize(11f))
                Row(modifier = Modifier.gap(12f)) {
                    Image("minecraft:textures/block/diamond_ore.png")
                    Image("minecraft:textures/gui/title/minecraft.png", modifier = Modifier.width(UiLength.Px(180f)))
                    Image(
                        "minecraft:textures/block/diamond_ore.png",
                        modifier = Modifier
                            .size(UiLength.Px(64f), UiLength.Px(64f))
                            .tint(0xFFFF8844.toInt())
                            .borderRadius(16f)
                            .opacity(0.6f),
                    )
                }
            }
        }
    },
)

@Composable
private fun fitSample(fit: UiImageFit) {
    Image(
        "minecraft:textures/painting/wanderer.png",
        modifier = Modifier
            .size(UiLength.Px(72f), UiLength.Px(72f))
            .background(0xFF2E3440.toInt())
            .borderRadius(8f)
            .imageFit(fit),
    )
}
