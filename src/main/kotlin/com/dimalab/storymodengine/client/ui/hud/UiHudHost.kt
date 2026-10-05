package com.dimalab.storymodengine.client.ui.hud

import androidx.compose.runtime.mutableStateOf
import com.dimalab.storymodengine.client.ui.hud.builtin.BuiltinHuds
import com.dimalab.storymodengine.client.ui.hud.builtin.ClientCinematicHud
import com.dimalab.storymodengine.client.ui.hud.builtin.ClientDialogueHud
import com.dimalab.storymodengine.client.ui.hud.builtin.ClientQuestToasts
import com.dimalab.storymodengine.client.ui.UiScale
import com.dimalab.storymodengine.common.logging.EngineLog
import com.mojang.blaze3d.platform.InputConstants
import com.mojang.blaze3d.platform.Lighting
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.VertexSorting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.nbt.CompoundTag
import net.minecraftforge.client.ForgeHooksClient
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay
import org.joml.Matrix4f
import org.lwjgl.glfw.GLFW
import org.lwjgl.opengl.GL11
import kotlin.math.max

object UiHudHost {

    private const val POINTER_SUPPRESSION = "hud_pointer"
    private val POLLED_KEYS = intArrayOf(
        GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER,
    )

    private val surfaces = ArrayList<UiHudSurface>()
    private val pointerOwners = ArrayList<UiHudSurface>()
    private var nextSequence = 0L
    private var builtinsShown = false

    private var capturing = false
    private var heldButton = -1
    private var lastDragX = Float.NaN
    private var lastDragY = Float.NaN
    private val keysDown = HashSet<Int>()
    private val cursorX = DoubleArray(1)
    private val cursorY = DoubleArray(1)

    internal val safeAreaState = mutableStateOf(HudSafeArea(0f, 0f, 4f, 45f, 4f))

    @JvmStatic
    fun show(definition: UiHudDefinition, sessionId: Int?, state: CompoundTag) {
        hide(definition.id)
        surfaces += UiHudSurface(definition, sessionId, state, nextSequence++)
    }

    @JvmStatic
    fun hide(id: String) {
        for (surface in surfaces.filter { it.definition.id == id }) {
            remove(surface)
        }
    }

    @JvmStatic
    fun hideSession(sessionId: Int): Boolean {
        val matching = surfaces.filter { it.sessionId == sessionId }
        matching.forEach(::remove)
        return matching.isNotEmpty()
    }

    @JvmStatic
    fun applyPatch(sessionId: Int, patch: CompoundTag, removed: List<String>): Boolean {
        val surface = surfaces.firstOrNull { it.sessionId == sessionId } ?: return false
        surface.applyPatch(patch, removed)
        return true
    }

    @JvmStatic
    fun isShown(id: String): Boolean = surfaces.any { it.definition.id == id }

    @JvmStatic
    fun capturesPointer(): Boolean = pointerOwners.isNotEmpty()

    internal fun requestPointer(surface: UiHudSurface) {
        pointerOwners.remove(surface)
        pointerOwners.add(surface)
    }

    internal fun releasePointer(surface: UiHudSurface) {
        pointerOwners.remove(surface)
    }

    private fun remove(surface: UiHudSurface) {
        surfaces.remove(surface)
        pointerOwners.remove(surface)
        surface.dispose()
    }

    @JvmStatic
    fun onLogout() {
        for (surface in surfaces.filter { it.sessionId != null }) {
            remove(surface)
        }
        ClientDialogueHud.reset()
        ClientCinematicHud.clearAll()
        ClientQuestToasts.clear()
        heldButton = -1
        keysDown.clear()
    }

    private fun ensureBuiltins() {
        if (builtinsShown) {
            return
        }
        builtinsShown = true
        for (definition in BuiltinHuds.all) {
            show(definition, null, CompoundTag())
        }
    }

    @JvmStatic
    fun renderLayer(layer: UiHudLayer, graphics: GuiGraphics) {
        ensureBuiltins()
        val minecraft = Minecraft.getInstance()
        val window = minecraft.window
        val width = UiScale.toEngine(window.guiScaledWidth.toFloat())
        val height = UiScale.toEngine(window.guiScaledHeight.toFloat())
        if (width <= 0f || height <= 0f) {
            return
        }
        val owner = pointerOwners.lastOrNull()
        val pointer = if (owner != null && minecraft.screen == null) cursorGui() else null
        val nowNanos = System.nanoTime()
        val ordered = surfaces
            .filter { it.definition.layer == layer }
            .sortedWith(compareBy<UiHudSurface>({ it.definition.order }, { it.sequence }))
        if (ordered.isEmpty()) return
        UiScale.withEngineProjection { renderSurfaces(ordered, graphics, width, height, owner, pointer, nowNanos) }
    }

    private fun renderSurfaces(ordered: List<UiHudSurface>, graphics: GuiGraphics, width: Float, height: Float, owner: UiHudSurface?, pointer: Pair<Float, Float>?, nowNanos: Long) {
        for (surface in ordered) {
            if (com.dimalab.storymodengine.client.render.VideoRenderer.hidesHud(surface.definition.id)) continue
            val holdsPointer = surface === owner && pointer != null
            try {
                surface.render(
                    graphics, width, height,
                    if (holdsPointer) pointer!!.first else -1f,
                    if (holdsPointer) pointer!!.second else -1f,
                    nowNanos,
                )
            } catch (e: Exception) {
                EngineLog.channel("Ui").error("HUD overlay '{}' failed to render and was hidden", surface.definition.id, e)
                remove(surface)
            }
        }
    }

    @JvmStatic
    fun renderTop() {
        if (surfaces.none { it.definition.layer == UiHudLayer.TOP } && builtinsShown) {
            return
        }
        val minecraft = Minecraft.getInstance()
        val window = minecraft.window
        if (window.guiScaledWidth <= 0 || window.guiScaledHeight <= 0) {
            return
        }
        val previousProjection = Matrix4f(RenderSystem.getProjectionMatrix())
        val previousSorting = RenderSystem.getVertexSorting()
        minecraft.mainRenderTarget.bindWrite(true)
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX)
        val farPlane = ForgeHooksClient.getGuiFarPlane()
        RenderSystem.setProjectionMatrix(
            Matrix4f().setOrtho(0f, (window.width / window.guiScale).toFloat(), (window.height / window.guiScale).toFloat(), 0f, 1000f, farPlane),
            VertexSorting.ORTHOGRAPHIC_Z,
        )
        val modelView = RenderSystem.getModelViewStack()
        modelView.pushPose()
        modelView.setIdentity()
        modelView.translate(0.0, 0.0, (1000f - farPlane).toDouble())
        RenderSystem.applyModelViewMatrix()
        Lighting.setupFor3DItems()
        try {
            val graphics = GuiGraphics(minecraft, minecraft.renderBuffers().bufferSource())
            renderLayer(UiHudLayer.TOP, graphics)
            graphics.flush()
        } finally {
            modelView.popPose()
            RenderSystem.applyModelViewMatrix()
            RenderSystem.setProjectionMatrix(previousProjection, previousSorting)
        }
    }

    @JvmStatic
    fun updateSafeArea(leftHeight: Int, rightHeight: Int, width: Int, height: Int) {
        val next = HudSafeArea(UiScale.toEngine(width.toFloat()), UiScale.toEngine(height.toFloat()), 4f, UiScale.toEngine(max(leftHeight, rightHeight) + 6f), 4f)
        if (next != safeAreaState.value) {
            safeAreaState.value = next
        }
    }

    @JvmStatic
    fun onRenderTickStart() {
        val minecraft = Minecraft.getInstance()
        val owner = pointerOwners.lastOrNull()
        if (owner == null || minecraft.level == null) {
            if (capturing) {
                capturing = false
                heldButton = -1
                HudSuppression.release(POINTER_SUPPRESSION)
                if (minecraft.screen == null) {
                    minecraft.mouseHandler.grabMouse()
                }
            }
            return
        }
        if (!capturing) {
            capturing = true
            HudSuppression.hide(POINTER_SUPPRESSION, listOf(VanillaGuiOverlay.CROSSHAIR))
        }
        if (minecraft.screen != null) {
            return
        }
        if (minecraft.mouseHandler.isMouseGrabbed) {
            minecraft.mouseHandler.releaseMouse()
        }
        if (heldButton >= 0) {
            val (x, y) = cursorGui()
            if (x != lastDragX || y != lastDragY) {
                lastDragX = x
                lastDragY = y
                owner.mouseDragged(x, y, heldButton)
            }
        }
    }

    @JvmStatic
    fun onMouseButton(button: Int, action: Int): Boolean {
        val owner = pointerOwners.lastOrNull() ?: return false
        val minecraft = Minecraft.getInstance()
        if (minecraft.screen != null || minecraft.level == null) {
            return false
        }
        val (x, y) = cursorGui()
        when (action) {
            GLFW.GLFW_PRESS -> {
                heldButton = button
                lastDragX = x
                lastDragY = y
                owner.mouseClicked(x, y, button)
            }
            GLFW.GLFW_RELEASE -> {
                if (heldButton == button) {
                    heldButton = -1
                }
                owner.mouseReleased(x, y, button)
            }
        }
        return true
    }

    @JvmStatic
    fun onScroll(delta: Double): Boolean {
        val owner = pointerOwners.lastOrNull() ?: return false
        val minecraft = Minecraft.getInstance()
        if (minecraft.screen != null || minecraft.level == null) {
            return false
        }
        val (x, y) = cursorGui()
        owner.mouseScrolled(x, y, delta.toFloat())
        return true
    }

    @JvmStatic
    fun onClientTickStart() {
        val minecraft = Minecraft.getInstance()
        val owner = pointerOwners.lastOrNull()
        if (owner == null || minecraft.screen != null || minecraft.level == null) {
            keysDown.clear()
            return
        }
        val modifiers = currentModifiers()
        for (slot in 0 until 9) {
            while (minecraft.options.keyHotbarSlots[slot].consumeClick()) {
                owner.keyPressed(GLFW.GLFW_KEY_1 + slot, modifiers)
            }
        }
        val window = minecraft.window.window
        for (key in POLLED_KEYS) {
            val down = InputConstants.isKeyDown(window, key)
            if (down && key !in keysDown) {
                owner.keyPressed(key, modifiers)
            }
            if (down) keysDown += key else keysDown -= key
        }
    }

    private fun cursorGui(): Pair<Float, Float> {
        val window = Minecraft.getInstance().window
        GLFW.glfwGetCursorPos(window.window, cursorX, cursorY)
        val x = UiScale.toEngine((cursorX[0] * window.guiScaledWidth / window.screenWidth).toFloat())
        val y = UiScale.toEngine((cursorY[0] * window.guiScaledHeight / window.screenHeight).toFloat())
        return x to y
    }

    private fun currentModifiers(): Int =
        (if (Screen.hasShiftDown()) GLFW.GLFW_MOD_SHIFT else 0) or
                (if (Screen.hasControlDown()) GLFW.GLFW_MOD_CONTROL else 0) or
                (if (Screen.hasAltDown()) GLFW.GLFW_MOD_ALT else 0)
}
