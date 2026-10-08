package com.dimalab.storymodengine.client.playermodel

import com.mojang.blaze3d.platform.InputConstants
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.ChatFormatting
import net.minecraft.client.CameraType
import net.minecraft.client.GameNarrator
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import org.lwjgl.glfw.GLFW

class PerspectiveSwitcherScreen : Screen(GameNarrator.NO_TITLE) {

    enum class Mode(key: String, val camera: CameraType, val body: Boolean) {
        FIRST_BODY("first_body", CameraType.FIRST_PERSON, true),
        FIRST_HANDS("first_hands", CameraType.FIRST_PERSON, false),
        THIRD_BACK("third_back", CameraType.THIRD_PERSON_BACK, true),
        THIRD_FRONT("third_front", CameraType.THIRD_PERSON_FRONT, true);

        val title: Component = Component.translatable("storymodengine.perspective.$key")

        fun next(): Mode = entries[(ordinal + 1) % entries.size]

        companion object {
            fun current(): Mode {
                val minecraft = Minecraft.getInstance()
                return when (minecraft.options.cameraType) {
                    CameraType.THIRD_PERSON_BACK -> THIRD_BACK
                    CameraType.THIRD_PERSON_FRONT -> THIRD_FRONT
                    else -> if (PlayerModelSettings.firstPerson) FIRST_BODY else FIRST_HANDS
                }
            }
        }
    }

    private var hovered = Mode.current().next()
    private var firstMouseX = 0
    private var firstMouseY = 0
    private var mouseCaptured = false
    private val slots = ArrayList<Slot>()

    override fun init() {
        super.init()
        slots.clear()
        val total = Mode.entries.size * SLOT_STEP - SLOT_PADDING
        for ((index, mode) in Mode.entries.withIndex()) {
            val slot = Slot(mode, width / 2 - total / 2 + index * SLOT_STEP, height / 2 - SLOT_STEP)
            slots += slot
            addRenderableWidget(slot)
        }
    }

    override fun render(graphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        if (closeIfReleased()) return
        graphics.pose().pushPose()
        RenderSystem.enableBlend()
        graphics.blit(TEXTURE, width / 2 - 62, height / 2 - SLOT_STEP - 27, 0f, 0f, 125, 75, 128, 128)
        graphics.pose().popPose()
        super.render(graphics, mouseX, mouseY, partialTick)
        graphics.drawCenteredString(font, hovered.title, width / 2, height / 2 - SLOT_STEP - 20, -1)
        graphics.drawCenteredString(font, SELECT_NEXT, width / 2, height / 2 + 5, 0xFFFFFF)
        if (!mouseCaptured) {
            firstMouseX = mouseX
            firstMouseY = mouseY
            mouseCaptured = true
        }
        val mouseStill = firstMouseX == mouseX && firstMouseY == mouseY
        for (slot in slots) {
            slot.selected = slot.mode == hovered
            if (!mouseStill && slot.isMouseOver(mouseX.toDouble(), mouseY.toDouble())) hovered = slot.mode
        }
    }

    private fun closeIfReleased(): Boolean {
        val minecraft = minecraft ?: return true
        if (InputConstants.isKeyDown(minecraft.window.window, GLFW.GLFW_KEY_F3)) return false
        apply(minecraft, hovered)
        minecraft.setScreen(null)
        return true
    }

    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        if (keyCode == GLFW.GLFW_KEY_F5) {
            mouseCaptured = false
            hovered = hovered.next()
            return true
        }
        return super.keyPressed(keyCode, scanCode, modifiers)
    }

    override fun isPauseScreen(): Boolean = false

    private class Slot(val mode: Mode, x: Int, y: Int) : AbstractWidget(x, y, SLOT_SIZE, SLOT_SIZE, mode.title) {

        var selected = false

        override fun renderWidget(graphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
            graphics.blit(TEXTURE, x, y, 0f, 75f, SLOT_SIZE, SLOT_SIZE, 128, 128)
            graphics.blit(ICONS, x + 5, y + 5, 16, 16, mode.ordinal * ICON_SOURCE.toFloat(), 0f, ICON_SOURCE, ICON_SOURCE, ICON_SOURCE * 4, ICON_SOURCE)
            if (selected) graphics.blit(TEXTURE, x, y, 26f, 75f, SLOT_SIZE, SLOT_SIZE, 128, 128)
        }

        override fun updateWidgetNarration(output: NarrationElementOutput) {
            defaultButtonNarrationText(output)
        }
    }

    companion object {
        private val TEXTURE = ResourceLocation("textures/gui/container/gamemode_switcher.png")
        private val ICONS = ResourceLocation("storymodengine", "textures/gui/perspective_icons.png")
        private const val ICON_SOURCE = 32
        private const val SLOT_SIZE = 26
        private const val SLOT_PADDING = 5
        private const val SLOT_STEP = 31
        private val SELECT_NEXT: Component = Component.translatable(
            "storymodengine.perspective.select_next",
            Component.translatable("storymodengine.perspective.press_f5").withStyle(ChatFormatting.AQUA),
        )

        fun apply(minecraft: Minecraft, mode: Mode) {
            val previous = minecraft.options.cameraType
            if (mode.camera.isFirstPerson && PlayerModelSettings.firstPerson != mode.body) {
                PlayerModelSettings.firstPerson = mode.body
            }
            if (previous != mode.camera) {
                minecraft.options.cameraType = mode.camera
                if (previous.isFirstPerson != mode.camera.isFirstPerson) {
                    minecraft.gameRenderer.checkEntityPostEffect(if (mode.camera.isFirstPerson) minecraft.getCameraEntity() else null)
                }
                minecraft.levelRenderer.needsUpdate()
            }
        }

        @JvmStatic
        fun open() {
            val minecraft = Minecraft.getInstance()
            if (minecraft.player == null) return
            minecraft.setScreen(PerspectiveSwitcherScreen())
        }
    }
}
