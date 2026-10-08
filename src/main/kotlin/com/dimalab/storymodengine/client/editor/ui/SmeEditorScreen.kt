package com.dimalab.storymodengine.client.editor.ui

import com.dimalab.storymodengine.client.editor.EditorActions
import com.dimalab.storymodengine.client.editor.EditorBuiltins
import com.dimalab.storymodengine.client.editor.EditorKeyMappings
import com.dimalab.storymodengine.client.editor.EditorSession
import com.dimalab.storymodengine.client.editor.assets.AssetImport
import com.dimalab.storymodengine.client.editor.dock.EditorLayout
import com.dimalab.storymodengine.client.editor.viewport.EditorCamera
import com.dimalab.storymodengine.client.editor.viewport.EditorViewport
import com.dimalab.storymodengine.client.editor.viewport.PropPlacement
import com.dimalab.storymodengine.client.ui.hud.HudSuppression
import com.dimalab.storymodengine.client.ui.screen.UiScreenFrame
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay
import org.lwjgl.glfw.GLFW
import java.nio.file.Path

class SmeEditorScreen : Screen(Component.literal("StoryModEngine Editor")) {

    private val frame: UiScreenFrame
    private var viewportButtons = 0

    init {
        EditorBuiltins.ensureRegistered()
        EditorLayout.ensureLoaded()
        EditorSession.paletteOpen = false
        EditorSession.dialog = null
        frame = UiScreenFrame { EditorRoot() }
        frame.profiled = true
    }

    override fun init() {
        super.init()
        EditorSession.closeRequest = { onClose() }
        HudSuppression.hideAllExcept(SUPPRESSION_OWNER, listOf(VanillaGuiOverlay.DEBUG_TEXT))
        if (!EditorViewport.isOpen) {
            EditorViewport.open()
        }
    }

    override fun render(graphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        val pointerX = if (EditorCamera.flying) -10_000 else mouseX
        val pointerY = if (EditorCamera.flying) -10_000 else mouseY
        frame.render(graphics, width, height, pointerX, pointerY)
        super.render(graphics, pointerX, pointerY, partialTick)
    }

    private fun overViewport(x: Double, y: Double): Boolean {
        val deepest = frame.pathAt(x, y).lastOrNull() ?: return false
        return deepest.debugId == EditorViewport.NODE_ID
    }

    private fun popupsOpen(): Boolean = frame.popups.any { it.popupDismissOnOutside }

    override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
        if (EditorCamera.flying) return true
        frame.pathAt(mouseX, mouseY).firstOrNull { it.debugId?.startsWith(com.dimalab.storymodengine.client.editor.dock.EditorWindows.NODE_PREFIX) == true }?.let { node ->
            com.dimalab.storymodengine.client.editor.dock.EditorWindows.bringToFrontById(node.debugId!!.removePrefix(com.dimalab.storymodengine.client.editor.dock.EditorWindows.NODE_PREFIX))
        }
        val viewport = overViewport(mouseX, mouseY) && !popupsOpen()
        val handled = frame.mouseClicked(mouseX, mouseY, button)
        if (viewport && EditorViewport.mousePressed(mouseX.toFloat(), mouseY.toFloat(), button, currentModifiers())) {
            viewportButtons = viewportButtons or (1 shl button)
            return true
        }
        return handled || super.mouseClicked(mouseX, mouseY, button)
    }

    override fun mouseReleased(mouseX: Double, mouseY: Double, button: Int): Boolean {
        val handled = frame.mouseReleased(mouseX, mouseY, button)
        if (viewportButtons and (1 shl button) != 0) {
            viewportButtons = viewportButtons and (1 shl button).inv()
            EditorViewport.mouseReleased(button)
            return true
        }
        return handled || super.mouseReleased(mouseX, mouseY, button)
    }

    override fun mouseDragged(mouseX: Double, mouseY: Double, button: Int, dragX: Double, dragY: Double): Boolean {
        if (viewportButtons and (1 shl button) != 0) return true
        return frame.mouseDragged(mouseX, mouseY, button) || super.mouseDragged(mouseX, mouseY, button, dragX, dragY)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, delta: Double): Boolean {
        if (EditorCamera.flying || (overViewport(mouseX, mouseY) && !popupsOpen())) {
            if (EditorViewport.mouseScrolled(delta, hasShiftDown())) return true
        }
        return frame.mouseScrolled(mouseX, mouseY, delta) || super.mouseScrolled(mouseX, mouseY, delta)
    }

    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        if (EditorCamera.flying) return true
        val chord = (modifiers and GLFW.GLFW_MOD_CONTROL) != 0 || keyCode in GLFW.GLFW_KEY_F1..GLFW.GLFW_KEY_F25
        if (EditorKeyMappings.OPEN.isActiveAndMatches(InputConstants.getKey(keyCode, scanCode))) {
            onClose()
            return true
        }
        if (!frame.input.editsText() && !popupsOpen() &&
            com.dimalab.storymodengine.client.ui.SequencerInput.handle(keyCode, modifiers)
        ) {
            return true
        }
        val textChord = frame.input.editsText() && (modifiers and GLFW.GLFW_MOD_CONTROL) != 0 && keyCode in TEXT_CHORDS
        if (chord && !textChord && EditorActions.dispatchShortcut(keyCode, modifiers)) {
            return true
        }
        if (frame.keyPressed(keyCode, modifiers)) {
            return true
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            when {
                EditorSession.dialog != null -> EditorSession.dialog = null
                com.dimalab.storymodengine.client.editor.assetedit.AssetEditorFullscreen.active ->
                    com.dimalab.storymodengine.client.editor.assetedit.AssetEditorFullscreen.close()
                EditorSession.paletteOpen -> EditorSession.paletteOpen = false
                com.dimalab.storymodengine.client.editor.settings.EditorSettingsPage.open -> com.dimalab.storymodengine.client.editor.settings.EditorSettingsPage.close()
                com.dimalab.storymodengine.client.editor.assets.EditorDrawer.open -> com.dimalab.storymodengine.client.editor.assets.EditorDrawer.close()
                com.dimalab.storymodengine.client.editor.viewport.PlaceActorsPopup.open ->
                    com.dimalab.storymodengine.client.editor.viewport.PlaceActorsPopup.close()
                PropPlacement.active -> PropPlacement.cancel()
                else -> onClose()
            }
            return true
        }
        if (!frame.input.editsText() && !popupsOpen()) {
            val (x, y) = EditorViewport.pointer()
            val pointerInViewport = overViewport(x.toDouble(), y.toDouble())
            val anywhere = keyCode == GLFW.GLFW_KEY_DELETE || keyCode == GLFW.GLFW_KEY_END ||
                (keyCode == GLFW.GLFW_KEY_H && com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments.active == null)
            if ((pointerInViewport || anywhere) && EditorViewport.keyPressed(keyCode, modifiers)) {
                return true
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers)
    }

    override fun charTyped(codePoint: Char, modifiers: Int): Boolean {
        if (EditorCamera.flying) return true
        return frame.charTyped(codePoint, modifiers) || super.charTyped(codePoint, modifiers)
    }

    override fun onFilesDrop(paths: List<Path>) {
        AssetImport.import(paths)
    }

    override fun isPauseScreen(): Boolean = false

    override fun renderBackground(graphics: GuiGraphics) {
    }

    override fun removed() {
        super.removed()
        frame.dispose()
        EditorViewport.close()
        EditorSession.paletteOpen = false
        EditorSession.dialog = null
        EditorSession.closeRequest = null
        HudSuppression.release(SUPPRESSION_OWNER)
        EditorLayout.save()
    }

    private fun currentModifiers(): Int =
        (if (hasShiftDown()) GLFW.GLFW_MOD_SHIFT else 0) or
            (if (hasControlDown()) GLFW.GLFW_MOD_CONTROL else 0) or
            (if (hasAltDown()) GLFW.GLFW_MOD_ALT else 0)

    private companion object {
        const val SUPPRESSION_OWNER = "sme_editor"
        val TEXT_CHORDS = setOf(GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_C, GLFW.GLFW_KEY_V, GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_Y, GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_SLASH, GLFW.GLFW_KEY_F, GLFW.GLFW_KEY_H, GLFW.GLFW_KEY_B, GLFW.GLFW_KEY_SPACE)
    }
}
