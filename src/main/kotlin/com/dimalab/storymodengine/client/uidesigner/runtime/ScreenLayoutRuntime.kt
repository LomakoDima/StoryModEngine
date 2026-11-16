package com.dimalab.storymodengine.client.uidesigner.runtime

import com.dimalab.storymodengine.client.ui.UiScale
import com.dimalab.storymodengine.client.ui.screen.UiScreenFrame
import com.dimalab.storymodengine.client.uidesigner.model.ButtonSkin
import com.dimalab.storymodengine.client.uidesigner.model.ElementLayer
import com.dimalab.storymodengine.client.uidesigner.model.LayoutElement
import com.dimalab.storymodengine.client.uidesigner.model.ScreenIds
import com.dimalab.storymodengine.client.uidesigner.model.UiLayout
import com.dimalab.storymodengine.client.uidesigner.model.UiLayouts
import com.dimalab.storymodengine.client.uidesigner.model.WidgetKeys
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraftforge.client.event.ScreenEvent
import net.minecraftforge.common.MinecraftForge
import java.util.IdentityHashMap
import java.util.WeakHashMap

class WidgetDefault(val x: Int, val y: Int, val width: Int, val height: Int, val visible: Boolean, val message: Component)

class ScreenLayoutState(val screen: Screen, val id: String) {
    val defaults = IdentityHashMap<AbstractWidget, WidgetDefault>()
    var keys: Map<AbstractWidget, String> = emptyMap()
    val viewport = LayoutViewport()
    var background: UiScreenFrame? = null
    var foreground: UiScreenFrame? = null
    var previewActions = false

    fun layout(): UiLayout? = UiLayouts.layout(id)

    fun widgetFor(key: String): AbstractWidget? = keys.entries.firstOrNull { it.value == key }?.key

    fun dispose() {
        background?.dispose()
        foreground?.dispose()
        background = null
        foreground = null
    }
}

object ScreenLayoutRuntime {

    var designerActive: (Screen) -> Boolean = { false }
    var onPreviewAction: ((LayoutElement) -> Unit)? = null

    private val states = WeakHashMap<Screen, ScreenLayoutState>()
    private val owners = WeakHashMap<AbstractWidget, ScreenLayoutState>()

    fun state(screen: Screen): ScreenLayoutState? = states[screen]

    @JvmStatic
    fun onInit(screen: Screen) {
        if (designerActive(screen)) return
        states.remove(screen)?.dispose()
        val state = ScreenLayoutState(screen, ScreenIds.idOf(screen))
        val widgets = screen.renderables.filterIsInstance<AbstractWidget>()
        state.keys = WidgetKeys.keys(widgets)
        for (widget in widgets) {
            state.defaults[widget] = WidgetDefault(widget.x, widget.y, widget.width, widget.height, widget.visible, widget.message)
            owners[widget] = state
        }
        states[screen] = state
        apply(state)
    }

    fun apply(state: ScreenLayoutState) {
        val layout = state.layout()
        for ((widget, key) in state.keys) {
            val default = state.defaults[widget] ?: continue
            val override = layout?.widgets?.get(key)
            widget.x = default.x + (override?.dx ?: 0)
            widget.y = default.y + (override?.dy ?: 0)
            widget.width = override?.width ?: default.width
            widget.height = override?.height ?: default.height
            widget.visible = default.visible && override?.hidden != true
            widget.message = override?.label?.let { Component.literal(it) } ?: default.message
            widget.setAlpha(override?.alpha ?: 1f)
        }
    }

    @JvmStatic
    fun dispose(screen: Screen) {
        if (captured === screen) captured = null
        states.remove(screen)?.dispose()
    }

    @JvmStatic
    fun skinFor(widget: AbstractWidget): ButtonSkin? {
        val state = owners[widget] ?: return null
        if (states[state.screen] !== state) return null
        val layout = state.layout() ?: return null
        val key = state.keys[widget]
        val own = key?.let { layout.widgets[it]?.skin }
        if (own != null) return own
        return if (widget is Button) layout.buttonSkin else null
    }

    @JvmStatic
    fun layoutOf(screen: Screen): UiLayout? = states[screen]?.layout() ?: UiLayouts.layout(ScreenIds.idOf(screen))

    @JvmStatic
    fun drawCustomBackground(screen: Screen, graphics: GuiGraphics): Boolean {
        val layout = layoutOf(screen) ?: return false
        if (!layout.background.enabled) return false
        LayoutPaint.background(graphics, layout.background, screen.width, screen.height)
        MinecraftForge.EVENT_BUS.post(ScreenEvent.BackgroundRendered(screen, graphics))
        return true
    }

    @JvmStatic
    fun renderBackgroundLayer(screen: Screen, graphics: GuiGraphics, mouseX: Int, mouseY: Int) {
        val state = states[screen] ?: return
        val layout = state.layout() ?: return
        if (layout.elements.none { it.layer == ElementLayer.BACKGROUND }) return
        val frame = state.background ?: createFrame(state, ElementLayer.BACKGROUND).also { state.background = it }
        renderFrame(state, frame, graphics, mouseX, mouseY)
    }

    @JvmStatic
    fun renderForeground(screen: Screen, graphics: GuiGraphics, mouseX: Int, mouseY: Int) {
        val state = states[screen] ?: return
        val layout = state.layout() ?: return
        if (layout.elements.none { it.layer == ElementLayer.FOREGROUND }) return
        val frame = state.foreground ?: createFrame(state, ElementLayer.FOREGROUND).also { state.foreground = it }
        renderFrame(state, frame, graphics, mouseX, mouseY)
    }

    private fun renderFrame(state: ScreenLayoutState, frame: UiScreenFrame, graphics: GuiGraphics, mouseX: Int, mouseY: Int) {
        state.viewport.width = state.screen.width.toFloat()
        state.viewport.height = state.screen.height.toFloat()
        graphics.flush()
        graphics.pose().pushPose()
        graphics.pose().translate(0.0, 0.0, 50.0)
        UiScale.unscaled { frame.render(graphics, state.screen.width, state.screen.height, mouseX, mouseY) }
        graphics.pose().popPose()
    }

    private fun createFrame(state: ScreenLayoutState, layer: ElementLayer): UiScreenFrame = UiScreenFrame {
        LayoutElementsView(state.id, layer, state.viewport) { element ->
            val preview = onPreviewAction
            if (state.previewActions && preview != null) preview(element) else LayoutActions.run(element, state.screen)
        }
    }

    private var captured: Screen? = null

    private fun input(screen: Screen, block: (UiScreenFrame) -> Boolean): Boolean {
        val frame = states[screen]?.foreground ?: return false
        return UiScale.unscaled { block(frame) }
    }

    fun hitsInteractive(screen: Screen, x: Double, y: Double): Boolean {
        val state = states[screen] ?: return false
        if (state.foreground == null) return false
        val layout = state.layout() ?: return false
        val width = screen.width.toFloat()
        val height = screen.height.toFloat()
        return layout.elements.any { element ->
            if (element.hidden || element.layer != ElementLayer.FOREGROUND || element.action == com.dimalab.storymodengine.client.uidesigner.model.ActionType.NONE) return@any false
            val left = elementLeft(element, width)
            val top = elementTop(element, height)
            x >= left && x <= left + element.width && y >= top && y <= top + element.height
        }
    }

    @JvmStatic
    fun mouseClicked(screen: Screen, x: Double, y: Double, button: Int): Boolean {
        if (!hitsInteractive(screen, x, y)) return false
        val consumed = input(screen) { it.mouseClicked(x, y, button) }
        captured = if (consumed) screen else null
        return consumed
    }

    @JvmStatic
    fun mouseReleased(screen: Screen, x: Double, y: Double, button: Int): Boolean {
        if (captured !== screen) return false
        captured = null
        return input(screen) { it.mouseReleased(x, y, button) }
    }

    @JvmStatic
    fun mouseDragged(screen: Screen, x: Double, y: Double, button: Int): Boolean {
        if (captured !== screen) return false
        return input(screen) { it.mouseDragged(x, y, button) }
    }

    @JvmStatic
    fun mouseScrolled(screen: Screen, x: Double, y: Double, delta: Double): Boolean {
        if (!hitsInteractive(screen, x, y)) return false
        return input(screen) { it.mouseScrolled(x, y, delta) }
    }

    @JvmStatic
    fun refresh(screen: Screen) {
        states[screen]?.let { apply(it) }
    }

    fun refreshAll() {
        for (state in states.values.toList()) apply(state)
        Minecraft.getInstance().screen?.let { refresh(it) }
    }
}

object HudCustomLayer {

    private var frame: UiScreenFrame? = null
    private val viewport = LayoutViewport()

    fun replay() {
        viewport.replay++
    }

    @JvmStatic
    fun render(graphics: GuiGraphics) {
        val layout = UiLayouts.hudLayout() ?: return
        if (layout.elements.isEmpty()) return
        val window = Minecraft.getInstance().window
        viewport.width = window.guiScaledWidth.toFloat()
        viewport.height = window.guiScaledHeight.toFloat()
        viewport.editing = true
        val current = frame ?: UiScreenFrame {
            LayoutElementsView(ScreenIds.HUD, null, viewport) { }
        }.also { frame = it }
        UiScale.unscaled { current.render(graphics, window.guiScaledWidth, window.guiScaledHeight, -10000, -10000) }
    }
}
