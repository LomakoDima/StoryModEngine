package com.dimalab.storymodengine.client.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.ExperimentalBadge
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiBoxMode
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiScale
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.height
import com.dimalab.storymodengine.client.ui.inputTransparent
import com.dimalab.storymodengine.client.ui.position
import com.dimalab.storymodengine.client.ui.screen.UiScreenFrame
import com.dimalab.storymodengine.client.ui.size
import net.minecraft.client.gui.GuiGraphics

object TitleScreenBadge {

    private var left by mutableStateOf(0f)
    private var top by mutableStateOf(0f)
    private var rowHeight by mutableStateOf(20f)
    private var frame: UiScreenFrame? = null

    @JvmStatic
    fun render(graphics: GuiGraphics, screenWidth: Int, screenHeight: Int, x: Int, y: Int, height: Int) {
        left = x.toFloat()
        top = y.toFloat()
        rowHeight = height.toFloat()
        val current = frame ?: UiScreenFrame {
            Box(mode = UiBoxMode.FREE, modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).inputTransparent()) {
                Row(
                    modifier = Modifier
                        .position(left, top)
                        .height(UiLength.Px(rowHeight))
                        .alignItems(UiAlign.START, UiAlign.CENTER)
                        .inputTransparent(),
                ) {
                    ExperimentalBadge()
                }
            }
        }.also { frame = it }
        graphics.flush()
        graphics.pose().pushPose()
        graphics.pose().translate(0.0, 0.0, 200.0)
        UiScale.unscaled { current.render(graphics, screenWidth, screenHeight, -10000, -10000) }
        graphics.pose().popPose()
    }
}
