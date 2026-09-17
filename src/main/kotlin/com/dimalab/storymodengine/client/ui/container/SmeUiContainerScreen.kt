package com.dimalab.storymodengine.client.ui.container

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.dimalab.storymodengine.client.ui.UiNode
import com.dimalab.storymodengine.client.ui.UiNodeType
import com.dimalab.storymodengine.client.ui.screen.UiScreenFrame
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.MenuAccess
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.Slot

class SmeUiContainerScreen<M : AbstractContainerMenu>(
    private val containerMenu: M,
    @Suppress("unused") private val inventory: Inventory,
    title: Component,
    content: @Composable (M) -> Unit,
) : Screen(title), MenuAccess<M> {

    val controller = UiMenuController(containerMenu)

    private val frame = UiScreenFrame {
        CompositionLocalProvider(LocalUiMenu provides controller) {
            content(containerMenu)
            CarriedStackLayer()
        }
    }

    private val menuButtons = HashSet<Int>()

    private var mouseX = 0.0
    private var mouseY = 0.0

    override fun getMenu(): M = containerMenu

    override fun render(graphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        this.mouseX = mouseX.toDouble()
        this.mouseY = mouseY.toDouble()
        renderBackground(graphics)
        controller.beforeFrame(mouseX.toFloat(), mouseY.toFloat())
        frame.render(graphics, width, height, mouseX, mouseY)
        super.render(graphics, mouseX, mouseY, partialTick)
    }

    private fun slotIn(path: List<UiNode>): Slot? {
        val node = path.lastOrNull { it.style.containerSlot >= 0 } ?: return null
        return containerMenu.slots.getOrNull(node.style.containerSlot)
    }

    private fun isOutside(path: List<UiNode>): Boolean =
        path.none { it.style.containerPanel || it.style.containerSlot >= 0 } && path.firstOrNull()?.type != UiNodeType.POPUP

    override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
        val path = frame.pathAt(mouseX, mouseY)
        val slot = slotIn(path)
        if (slot != null || isOutside(path)) {
            menuButtons += button
            controller.press(slot, slot == null, button)
            return true
        }
        return frame.mouseClicked(mouseX, mouseY, button) || super.mouseClicked(mouseX, mouseY, button)
    }

    override fun mouseDragged(mouseX: Double, mouseY: Double, button: Int, dragX: Double, dragY: Double): Boolean {
        if (button in menuButtons) {
            controller.drag(slotIn(frame.pathAt(mouseX, mouseY)))
            return true
        }
        return frame.mouseDragged(mouseX, mouseY, button) || super.mouseDragged(mouseX, mouseY, button, dragX, dragY)
    }

    override fun mouseReleased(mouseX: Double, mouseY: Double, button: Int): Boolean {
        if (menuButtons.remove(button)) {
            val path = frame.pathAt(mouseX, mouseY)
            val slot = slotIn(path)
            controller.release(slot, slot == null && isOutside(path), button)
            return true
        }
        return frame.mouseReleased(mouseX, mouseY, button) || super.mouseReleased(mouseX, mouseY, button)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, delta: Double): Boolean =
        frame.mouseScrolled(mouseX, mouseY, delta) || super.mouseScrolled(mouseX, mouseY, delta)

    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        if (frame.keyPressed(keyCode, modifiers)) {
            return true
        }
        if (super.keyPressed(keyCode, scanCode, modifiers)) {
            return true
        }
        if (controller.isInventoryKey(keyCode, scanCode)) {
            onClose()
            return true
        }
        return controller.keyPressed(keyCode, scanCode, slotIn(frame.pathAt(mouseX, mouseY)))
    }

    override fun charTyped(codePoint: Char, modifiers: Int): Boolean =
        frame.charTyped(codePoint, modifiers) || super.charTyped(codePoint, modifiers)

    override fun tick() {
        super.tick()
        val player = minecraft?.player ?: return
        if (!player.isAlive || player.isRemoved) {
            player.closeContainer()
        }
    }

    override fun isPauseScreen(): Boolean = false

    override fun onClose() {
        minecraft?.player?.closeContainer()
        super.onClose()
    }

    override fun removed() {
        super.removed()
        frame.dispose()
        minecraft?.player?.let { containerMenu.removed(it) }
    }
}
