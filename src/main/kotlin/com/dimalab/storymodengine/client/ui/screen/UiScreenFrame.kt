package com.dimalab.storymodengine.client.ui.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.dimalab.storymodengine.client.ui.DragLayer
import com.dimalab.storymodengine.client.ui.LocalUiDrag
import com.dimalab.storymodengine.client.ui.UiBoxMode
import com.dimalab.storymodengine.client.ui.UiComposition
import com.dimalab.storymodengine.client.ui.UiFrameStats
import com.dimalab.storymodengine.client.ui.UiNode
import com.dimalab.storymodengine.client.ui.UiNodeType
import com.dimalab.storymodengine.client.ui.input.SmeUiInputController
import com.dimalab.storymodengine.client.ui.input.UiCursor
import com.dimalab.storymodengine.client.ui.layout.UiLayoutPipeline
import com.dimalab.storymodengine.client.ui.layout.UiMeasurePolicies
import com.dimalab.storymodengine.client.ui.render.SmeUiRenderer
import net.minecraft.client.gui.GuiGraphics

class UiScreenFrame(content: @Composable () -> Unit) {

    val root = UiNode(UiNodeType.LAYOUT).also { it.measurePolicy = UiMeasurePolicies.box(UiBoxMode.STACK) }
    private val composition = UiComposition(root)

    val input = SmeUiInputController()

    var popups: List<UiNode> = emptyList()
        private set

    init {
        composition.setContent {
            CompositionLocalProvider(LocalUiDrag provides input.drag) {
                content()
                DragLayer()
            }
        }
    }

    var profiled = false

    fun render(graphics: GuiGraphics, width: Int, height: Int, mouseX: Int, mouseY: Int) {
        val frameTimeNanos = System.nanoTime()
        if (profiled) UiFrameStats.beginFrame()
        input.updateHover(root, popups, mouseX.toFloat(), mouseY.toFloat())
        composition.sendFrame(frameTimeNanos)
        val composed = System.nanoTime()
        popups = UiLayoutPipeline.layout(root, width.toFloat(), height.toFloat(), frameTimeNanos)
        input.afterLayout(popups, UiLayoutPipeline.currentFrame)
        val laidOut = System.nanoTime()
        UiCursor.apply(input.cursorShape())
        SmeUiRenderer.render(graphics, root, popups, mouseX.toFloat(), mouseY.toFloat(), input.hoveredNode)
        if (profiled) {
            UiFrameStats.endFrame(composed - frameTimeNanos, laidOut - composed, System.nanoTime() - laidOut, UiFrameStats.countNodes(root))
        }
    }

    fun pathAt(x: Double, y: Double): List<UiNode> = input.hitPathAt(root, popups, x.toFloat(), y.toFloat())

    fun mouseClicked(x: Double, y: Double, button: Int): Boolean = input.mouseClicked(root, popups, x.toFloat(), y.toFloat(), button)

    fun mouseReleased(x: Double, y: Double, button: Int): Boolean = input.mouseReleased(root, popups, x.toFloat(), y.toFloat(), button)

    fun mouseDragged(x: Double, y: Double, button: Int): Boolean = input.mouseDragged(root, popups, x.toFloat(), y.toFloat(), button)

    fun mouseScrolled(x: Double, y: Double, delta: Double): Boolean = input.mouseScrolled(root, popups, x.toFloat(), y.toFloat(), delta.toFloat())

    fun keyPressed(keyCode: Int, modifiers: Int): Boolean = input.keyPressed(root, popups, keyCode, modifiers)

    fun charTyped(codePoint: Char, modifiers: Int): Boolean = input.charTyped(root, popups, codePoint, modifiers)

    fun dispose() {
        composition.dispose()
        UiCursor.reset()
        input.reset()
    }
}
