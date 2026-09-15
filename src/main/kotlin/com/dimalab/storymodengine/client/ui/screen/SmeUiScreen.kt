package com.dimalab.storymodengine.client.ui.screen

import androidx.compose.runtime.CompositionLocalProvider
import com.dimalab.storymodengine.client.ui.LocalUiData
import com.dimalab.storymodengine.client.ui.UiBoxMode
import com.dimalab.storymodengine.client.ui.UiComposition
import com.dimalab.storymodengine.client.ui.UiData
import com.dimalab.storymodengine.client.ui.UiNode
import com.dimalab.storymodengine.client.ui.UiNodeType
import com.dimalab.storymodengine.client.ui.UiScope
import com.dimalab.storymodengine.client.ui.UiScreenDefinition
import com.dimalab.storymodengine.client.ui.input.SmeUiInputController
import com.dimalab.storymodengine.client.ui.input.UiCursor
import com.dimalab.storymodengine.client.ui.layout.UiLayoutPipeline
import com.dimalab.storymodengine.client.ui.layout.UiMeasurePolicies
import com.dimalab.storymodengine.client.ui.render.SmeUiRenderer
import com.dimalab.storymodengine.common.network.Network
import com.dimalab.storymodengine.common.ui.network.CloseUiPacket
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component

/**
 * The one vanilla [Screen] subclass every registered UI screen renders through — renders at the
 * screen's native vanilla GUI scale via [GuiGraphics] (no Skia), deliberately skipping
 * HollowEngine's own background-thread frame pipelining, which is a pure performance optimization
 * out of scope for a first cut.
 */
class SmeUiScreen(
    val sessionId: Int,
    private val definition: UiScreenDefinition,
    initialState: CompoundTag,
) : Screen(Component.literal(definition.id)) {

    private val uiData = UiData(initialState)
    private val root = UiNode(UiNodeType.LAYOUT).also { it.measurePolicy = UiMeasurePolicies.box(UiBoxMode.STACK) }
    private val composition = UiComposition(root)

    /** This screen's own input state — HUD overlays keep theirs, so focus or a held press never leaks between the two. */
    private val input = SmeUiInputController()

    /** Set by [com.dimalab.storymodengine.client.ui.ClientUiPlayer.onClosedByServer] before it calls `Minecraft.setScreen(null)`, so [removed] doesn't send a redundant [CloseUiPacket] back. */
    var closedByServer: Boolean = false

    init {
        val scope = UiScope(sessionId)
        composition.setContent {
            CompositionLocalProvider(LocalUiData provides uiData) {
                definition.content(scope)
            }
        }
    }

    fun applyPatch(patch: CompoundTag, removed: List<String>) {
        uiData.applyPatch(patch, removed)
    }

    /** The popups from the last layout — what is on screen, and so what input is routed against. */
    private var popups: List<UiNode> = emptyList()

    override fun render(graphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        val frameTimeNanos = System.nanoTime()
        // Hover first, against the rects currently on screen: a hover change then styles this frame's layout,
        // and state written by onEnter/onExit is recomposed by this frame's sendFrame rather than the next one.
        input.updateHover(root, popups, mouseX.toFloat(), mouseY.toFloat())
        composition.sendFrame(frameTimeNanos)
        popups = UiLayoutPipeline.layout(root, width.toFloat(), height.toFloat(), frameTimeNanos)
        input.afterLayout(popups, UiLayoutPipeline.currentFrame)
        UiCursor.apply(input.cursorShape())
        SmeUiRenderer.render(graphics, root, popups, mouseX.toFloat(), mouseY.toFloat(), input.hoveredNode)
        super.render(graphics, mouseX, mouseY, partialTick)
    }

    override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
        if (input.mouseClicked(root, popups, mouseX.toFloat(), mouseY.toFloat(), button)) {
            return true
        }
        return super.mouseClicked(mouseX, mouseY, button)
    }

    override fun mouseReleased(mouseX: Double, mouseY: Double, button: Int): Boolean {
        if (input.mouseReleased(root, popups, mouseX.toFloat(), mouseY.toFloat(), button)) {
            return true
        }
        return super.mouseReleased(mouseX, mouseY, button)
    }

    override fun mouseDragged(mouseX: Double, mouseY: Double, button: Int, dragX: Double, dragY: Double): Boolean {
        if (input.mouseDragged(root, popups, mouseX.toFloat(), mouseY.toFloat(), button)) {
            return true
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, delta: Double): Boolean {
        if (input.mouseScrolled(root, popups, mouseX.toFloat(), mouseY.toFloat(), delta.toFloat())) {
            return true
        }
        return super.mouseScrolled(mouseX, mouseY, delta)
    }

    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        // Escape reaches open popups first, so it closes the topmost one before it could close the screen.
        if (input.keyPressed(root, popups, keyCode, modifiers)) {
            return true
        }
        return super.keyPressed(keyCode, scanCode, modifiers)
    }

    override fun charTyped(codePoint: Char, modifiers: Int): Boolean {
        if (input.charTyped(root, popups, codePoint, modifiers)) {
            return true
        }
        return super.charTyped(codePoint, modifiers)
    }

    override fun shouldCloseOnEsc(): Boolean = definition.closeOnEscape

    override fun isPauseScreen(): Boolean = false

    override fun removed() {
        super.removed()
        composition.dispose()
        UiCursor.reset()
        input.reset()
        if (!closedByServer) {
            Network.sendToServer(CloseUiPacket(sessionId))
        }
    }
}
