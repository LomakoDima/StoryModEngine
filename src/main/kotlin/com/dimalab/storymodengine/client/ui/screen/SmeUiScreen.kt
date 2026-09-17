package com.dimalab.storymodengine.client.ui.screen

import androidx.compose.runtime.CompositionLocalProvider
import com.dimalab.storymodengine.client.ui.LocalUiData
import com.dimalab.storymodengine.client.ui.UiData
import com.dimalab.storymodengine.client.ui.UiScope
import com.dimalab.storymodengine.client.ui.UiScreenDefinition
import com.dimalab.storymodengine.common.network.Network
import com.dimalab.storymodengine.common.ui.network.CloseUiPacket
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component

class SmeUiScreen(
    val sessionId: Int,
    private val definition: UiScreenDefinition,
    initialState: CompoundTag,
) : Screen(Component.literal(definition.id)) {

    private val uiData = UiData(initialState)
    private val scope = UiScope(sessionId)

    private val frame = UiScreenFrame {
        CompositionLocalProvider(LocalUiData provides uiData) {
            definition.content(scope)
        }
    }

    var closedByServer: Boolean = false

    fun applyPatch(patch: CompoundTag, removed: List<String>) {
        uiData.applyPatch(patch, removed)
    }

    override fun render(graphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        frame.render(graphics, width, height, mouseX, mouseY)
        super.render(graphics, mouseX, mouseY, partialTick)
    }

    override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean =
        frame.mouseClicked(mouseX, mouseY, button) || super.mouseClicked(mouseX, mouseY, button)

    override fun mouseReleased(mouseX: Double, mouseY: Double, button: Int): Boolean =
        frame.mouseReleased(mouseX, mouseY, button) || super.mouseReleased(mouseX, mouseY, button)

    override fun mouseDragged(mouseX: Double, mouseY: Double, button: Int, dragX: Double, dragY: Double): Boolean =
        frame.mouseDragged(mouseX, mouseY, button) || super.mouseDragged(mouseX, mouseY, button, dragX, dragY)

    override fun mouseScrolled(mouseX: Double, mouseY: Double, delta: Double): Boolean =
        frame.mouseScrolled(mouseX, mouseY, delta) || super.mouseScrolled(mouseX, mouseY, delta)

    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean =
        frame.keyPressed(keyCode, modifiers) || super.keyPressed(keyCode, scanCode, modifiers)

    override fun charTyped(codePoint: Char, modifiers: Int): Boolean =
        frame.charTyped(codePoint, modifiers) || super.charTyped(codePoint, modifiers)

    override fun shouldCloseOnEsc(): Boolean = definition.closeOnEscape

    override fun isPauseScreen(): Boolean = false

    override fun removed() {
        super.removed()
        frame.dispose()
        if (!closedByServer) {
            Network.sendToServer(CloseUiPacket(sessionId))
        }
    }
}
