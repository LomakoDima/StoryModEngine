package com.dimalab.storymodengine.client.uidesigner.designer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.ui.render.UiPainter
import com.dimalab.storymodengine.client.ui.screen.UiScreenFrame
import com.dimalab.storymodengine.client.uidesigner.model.ScreenIds
import com.dimalab.storymodengine.client.uidesigner.runtime.HudElements
import com.dimalab.storymodengine.client.uidesigner.runtime.LayoutPaint
import com.dimalab.storymodengine.client.uidesigner.runtime.ScreenLayoutRuntime
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW
import java.util.Collections
import java.util.WeakHashMap

object UiDesigner {

    private val targets = Collections.newSetFromMap(WeakHashMap<Screen, Boolean>())

    init {
        ScreenLayoutRuntime.designerActive = { it is UiDesignerScreen }
    }

    @JvmStatic
    fun isDesigner(screen: Screen?): Boolean = screen is UiDesignerScreen

    @JvmStatic
    fun isDesignerTarget(screen: Screen): Boolean = screen in targets

    @JvmStatic
    @JvmOverloads
    fun open(target: Screen?, fromEditor: Boolean = false) {
        val minecraft = Minecraft.getInstance()
        if (target == null && minecraft.level == null) return
        if (target != null) targets += target
        minecraft.setScreen(UiDesignerScreen(target, target, fromEditor))
    }

    fun switchTo(current: UiDesignerScreen, next: Screen?) {
        if (next != null) targets += next
        Minecraft.getInstance().setScreen(UiDesignerScreen(next, current.returnTo, current.fromEditor))
    }

    internal fun release(screen: Screen?) {
        if (screen != null) targets -= screen
    }
}

private enum class DragMode { NONE, MOVE, RESIZE }

class UiDesignerScreen(
    val target: Screen?,
    val returnTo: Screen?,
    val fromEditor: Boolean = false,
) : Screen(Component.literal("SME UI Designer")) {

    val state = DesignerState(target, target?.let { ScreenIds.idOf(it) } ?: ScreenIds.HUD)
    private val frame: UiScreenFrame
    private var hovered: Selection? = null
    private var dragMode = DragMode.NONE
    private var dragHandle = -1
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var dragBox: Box2? = null
    private var dragSelection: Selection? = null
    var closeRequested by mutableStateOf(false)

    init {
        UiDesigner
        frame = UiScreenFrame { DesignerChrome(this) }
    }

    override fun init() {
        super.init()
        state.width = width.toFloat()
        state.height = height.toFloat()
        target?.init(minecraft!!, width, height)
    }

    override fun tick() {
        target?.tick()
    }

    override fun isPauseScreen(): Boolean = target?.isPauseScreen ?: false

    override fun renderBackground(graphics: GuiGraphics) {
    }

    override fun render(graphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        state.width = width.toFloat()
        state.height = height.toFloat()
        val preview = state.preview
        val target = target
        if (target != null) {
            val mx = if (preview) mouseX else -10000
            val my = if (preview) mouseY else -10000
            target.render(graphics, mx, my, partialTick)
            ScreenLayoutRuntime.renderForeground(target, graphics, mx, my)
        }
        if (!preview) {
            drawCanvas(graphics, mouseX.toFloat(), mouseY.toFloat())
        }
        graphics.flush()
        graphics.pose().pushPose()
        graphics.pose().translate(0.0, 0.0, 300.0)
        frame.render(graphics, width, height, mouseX, mouseY)
        graphics.pose().popPose()
    }

    private fun overCanvas(x: Double, y: Double): Boolean {
        val deepest = frame.pathAt(x, y).lastOrNull() ?: return true
        return deepest.debugId == CANVAS_ID
    }

    private fun hitTest(x: Float, y: Float): Selection? {
        for (element in state.layout.elements.asReversed()) {
            if (element.hidden) continue
            if (state.elementBox(element).contains(x, y)) return Selection.Element(element.id)
        }
        if (state.isHud) {
            for (element in HudElements.all.asReversed()) {
                val override = state.layout.hud[element.overlay.id().toString()]
                if (override?.hidden == true) continue
                if (state.hudBox(element).contains(x, y)) return Selection.Hud(element.overlay.id().toString())
            }
            return null
        }
        for ((widget, key) in state.widgets().asReversed()) {
            if (!widget.visible) continue
            if (state.widgetBox(key)?.contains(x, y) == true) return Selection.Widget(key)
        }
        return null
    }

    private fun handleAt(box: Box2, x: Float, y: Float): Int {
        val points = handles(box)
        points.forEachIndexed { index, (hx, hy) ->
            if (kotlin.math.abs(hx - x) <= 3.5f && kotlin.math.abs(hy - y) <= 3.5f) return index
        }
        return -1
    }

    private fun handles(box: Box2): List<Pair<Float, Float>> = listOf(
        box.x to box.y, box.cx to box.y, box.right to box.y,
        box.right to box.cy, box.right to box.bottom, box.cx to box.bottom,
        box.x to box.bottom, box.x to box.cy,
    )

    private fun drawCanvas(graphics: GuiGraphics, mouseX: Float, mouseY: Float) {
        if (dragMode == DragMode.NONE) hovered = hitTest(mouseX, mouseY)
        graphics.flush()
        graphics.pose().pushPose()
        graphics.pose().translate(0.0, 0.0, 200.0)
        if (state.grid > 0) drawGrid(graphics)
        if (state.isHud) {
            for (element in HudElements.all) {
                val override = state.layout.hud[element.overlay.id().toString()]
                val box = state.hudBox(element)
                outline(graphics, box, if (override?.hidden == true) 0x50E5534B else 0x40FFFFFF, 1f)
            }
        } else {
            for ((widget, key) in state.widgets()) {
                val box = state.widgetBox(key) ?: continue
                outline(graphics, box, if (!widget.visible) 0x50E5534B else 0x30FFFFFF, 1f)
            }
        }
        for (element in state.layout.elements) {
            outline(graphics, state.elementBox(element), if (element.hidden) 0x40E5534B else 0x405B9BF0, 1f)
        }
        hovered?.takeIf { it != state.selection }?.let { selection -> boxOf(selection)?.let { outline(graphics, it, 0xC08FD8FF.toInt(), 1f) } }
        state.selectionBox()?.let { box ->
            outline(graphics, box, 0xFFF0A63A.toInt(), 1.4f)
            for ((hx, hy) in handles(box)) {
                LayoutPaint.rect(graphics, hx - 2.5f, hy - 2.5f, 5f, 5f, 0xFFFFFFFF.toInt(), 0xFFF0A63A.toInt(), 1f, 1f)
            }
            if (dragMode != DragMode.NONE) {
                val label = "${box.x.toInt()}, ${box.y.toInt()}  ·  ${box.w.toInt()}×${box.h.toInt()}"
                val font = Minecraft.getInstance().font
                val lx = box.x
                val ly = (box.y - 12f).coerceAtLeast(2f)
                LayoutPaint.rect(graphics, lx, ly, font.width(label) + 6f, 11f, 0xE0101216.toInt(), radius = 2f)
                graphics.drawString(font, label, (lx + 3f).toInt(), (ly + 2f).toInt(), 0xFFFFFFFF.toInt(), false)
            }
        }
        if (dragMode != DragMode.NONE) {
            for (guide in state.activeGuides) {
                if (guide.vertical) {
                    UiPainter.line(graphics, guide.position, 0f, guide.position, height.toFloat(), 1f, 0xFFFF4FD8.toInt())
                } else {
                    UiPainter.line(graphics, 0f, guide.position, width.toFloat(), guide.position, 1f, 0xFFFF4FD8.toInt())
                }
            }
        }
        UiPainter.flush(graphics)
        graphics.pose().popPose()
    }

    private fun drawGrid(graphics: GuiGraphics) {
        val step = state.grid.coerceAtLeast(2)
        var x = 0
        while (x < width) {
            graphics.fill(x, 0, x + 1, height, 0x14FFFFFF)
            x += step
        }
        var y = 0
        while (y < height) {
            graphics.fill(0, y, width, y + 1, 0x14FFFFFF)
            y += step
        }
    }

    private fun boxOf(selection: Selection): Box2? = when (selection) {
        is Selection.Element -> state.element(selection.id)?.let { state.elementBox(it) }
        is Selection.Widget -> state.widgetBox(selection.key)
        is Selection.Hud -> HudElements.byId(selection.id)?.let { state.hudBox(it) }
        Selection.Decor -> null
    }

    private fun outline(graphics: GuiGraphics, box: Box2, color: Int, width: Float) {
        LayoutPaint.rect(graphics, box.x, box.y, box.w, box.h, 0, color, width, 0f)
    }

    override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
        if (state.preview) {
            if (frame.mouseClicked(mouseX, mouseY, button)) return true
            val target = target ?: return true
            ScreenLayoutRuntime.state(target)?.previewActions = true
            if (ScreenLayoutRuntime.mouseClicked(target, mouseX, mouseY, button)) return true
            return target.mouseClicked(mouseX, mouseY, button)
        }
        if (!overCanvas(mouseX, mouseY)) {
            return frame.mouseClicked(mouseX, mouseY, button)
        }
        frame.mouseClicked(mouseX, mouseY, button)
        if (button != 0) return true
        val x = mouseX.toFloat()
        val y = mouseY.toFloat()
        val selectedBox = state.selectionBox()
        val handle = if (selectedBox != null) handleAt(selectedBox, x, y) else -1
        if (handle >= 0 && selectedBox != null) {
            beginDrag(DragMode.RESIZE, handle, x, y, selectedBox)
            return true
        }
        val hit = hitTest(x, y)
        state.selection = hit
        val box = hit?.let { boxOf(it) }
        if (box != null) beginDrag(DragMode.MOVE, -1, x, y, box)
        return true
    }

    private fun beginDrag(mode: DragMode, handle: Int, x: Float, y: Float, box: Box2) {
        state.checkpoint()
        dragMode = mode
        dragHandle = handle
        dragStartX = x
        dragStartY = y
        dragBox = box.copy()
        dragSelection = state.selection
    }

    override fun mouseDragged(mouseX: Double, mouseY: Double, button: Int, dragX: Double, dragY: Double): Boolean {
        if (state.preview) {
            if (frame.mouseDragged(mouseX, mouseY, button)) return true
            val target = target ?: return true
            if (ScreenLayoutRuntime.mouseDragged(target, mouseX, mouseY, button)) return true
            return target.mouseDragged(mouseX, mouseY, button, dragX, dragY)
        }
        val start = dragBox
        val selection = dragSelection
        if (dragMode == DragMode.NONE || start == null || selection == null) {
            return frame.mouseDragged(mouseX, mouseY, button)
        }
        val dx = mouseX.toFloat() - dragStartX
        val dy = mouseY.toFloat() - dragStartY
        val next = if (dragMode == DragMode.MOVE) {
            state.snapMove(Box2(start.x + dx, start.y + dy, start.w, start.h), selection)
        } else {
            resized(start, dragHandle, dx, dy, hasShiftDown() || selection is Selection.Hud)
        }
        state.applyBox(selection, next)
        state.changed()
        return true
    }

    private fun resized(start: Box2, handle: Int, dx: Float, dy: Float, keepRatio: Boolean): Box2 {
        var left = start.x
        var top = start.y
        var right = start.right
        var bottom = start.bottom
        when (handle) {
            0 -> { left += dx; top += dy }
            1 -> top += dy
            2 -> { right += dx; top += dy }
            3 -> right += dx
            4 -> { right += dx; bottom += dy }
            5 -> bottom += dy
            6 -> { left += dx; bottom += dy }
            7 -> left += dx
        }
        left = state.snap(left)
        top = state.snap(top)
        right = state.snap(right)
        bottom = state.snap(bottom)
        var w = (right - left).coerceAtLeast(4f)
        var h = (bottom - top).coerceAtLeast(4f)
        if (keepRatio && start.w > 0f && start.h > 0f) {
            val ratio = start.w / start.h
            if (handle == 1 || handle == 5) w = h * ratio else h = w / ratio
            if (handle == 0 || handle == 1 || handle == 2) top = bottom - h
            if (handle == 0 || handle == 6 || handle == 7) left = right - w
        }
        state.activeGuides = emptyList()
        return Box2(left, top, w, h)
    }

    override fun mouseReleased(mouseX: Double, mouseY: Double, button: Int): Boolean {
        if (state.preview) {
            if (frame.mouseReleased(mouseX, mouseY, button)) return true
            val target = target ?: return true
            if (ScreenLayoutRuntime.mouseReleased(target, mouseX, mouseY, button)) return true
            return target.mouseReleased(mouseX, mouseY, button)
        }
        if (dragMode != DragMode.NONE) {
            dragMode = DragMode.NONE
            dragBox = null
            state.activeGuides = emptyList()
            return true
        }
        return frame.mouseReleased(mouseX, mouseY, button)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, delta: Double): Boolean {
        if (state.preview) {
            val target = target ?: return true
            return target.mouseScrolled(mouseX, mouseY, delta)
        }
        return frame.mouseScrolled(mouseX, mouseY, delta)
    }

    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        val control = (modifiers and GLFW.GLFW_MOD_CONTROL) != 0
        if (keyCode == GLFW.GLFW_KEY_TAB && !frame.input.editsText()) {
            state.preview = !state.preview
            target?.let { ScreenLayoutRuntime.state(it)?.previewActions = state.preview }
            return true
        }
        if (state.preview) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                state.preview = false
                return true
            }
            return target?.keyPressed(keyCode, scanCode, modifiers) ?: true
        }
        if (control) {
            when (keyCode) {
                GLFW.GLFW_KEY_S -> { state.save(); return true }
                GLFW.GLFW_KEY_Z -> { if (hasShiftDown()) state.redo() else state.undo(); return true }
                GLFW.GLFW_KEY_Y -> { state.redo(); return true }
                GLFW.GLFW_KEY_D -> { state.duplicateSelection(); return true }
            }
        }
        if (frame.keyPressed(keyCode, modifiers)) return true
        if (frame.input.editsText()) return super.keyPressed(keyCode, scanCode, modifiers)
        when (keyCode) {
            GLFW.GLFW_KEY_ESCAPE, GLFW.GLFW_KEY_F8 -> {
                if (state.selection != null && keyCode == GLFW.GLFW_KEY_ESCAPE) state.selection = null else requestClose()
                return true
            }
            GLFW.GLFW_KEY_DELETE -> { state.deleteSelection(); return true }
            GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN -> {
                nudge(keyCode, if (hasShiftDown()) 10f else 1f)
                return true
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers)
    }

    private fun nudge(keyCode: Int, step: Float) {
        val selection = state.selection ?: return
        val box = state.selectionBox() ?: return
        when (keyCode) {
            GLFW.GLFW_KEY_LEFT -> box.x -= step
            GLFW.GLFW_KEY_RIGHT -> box.x += step
            GLFW.GLFW_KEY_UP -> box.y -= step
            GLFW.GLFW_KEY_DOWN -> box.y += step
        }
        state.checkpoint()
        state.applyBox(selection, box)
        state.changed()
    }

    override fun charTyped(codePoint: Char, modifiers: Int): Boolean {
        if (state.preview) return target?.charTyped(codePoint, modifiers) ?: true
        return frame.charTyped(codePoint, modifiers) || super.charTyped(codePoint, modifiers)
    }

    override fun onFilesDrop(paths: List<java.nio.file.Path>) {
        com.dimalab.storymodengine.client.editor.assets.AssetImport.import(paths)
    }

    fun requestClose() {
        if (state.dirty) closeRequested = true else finish(false)
    }

    fun finish(save: Boolean) {
        if (save) state.save() else if (state.dirty) state.discardUnsaved()
        closeRequested = false
        UiDesigner.release(target)
        if (fromEditor) {
            com.dimalab.storymodengine.client.editor.EditorEntry.open()
        } else {
            minecraft?.setScreen(returnTo)
        }
    }

    override fun onClose() {
        requestClose()
    }

    override fun removed() {
        super.removed()
        frame.dispose()
        target?.let { ScreenLayoutRuntime.state(it)?.previewActions = false }
    }

    override fun shouldCloseOnEsc(): Boolean = false

    companion object {
        const val CANVAS_ID = "uid_canvas"
    }
}
