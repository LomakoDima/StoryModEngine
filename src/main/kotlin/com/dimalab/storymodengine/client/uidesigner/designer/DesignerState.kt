package com.dimalab.storymodengine.client.uidesigner.designer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.uidesigner.model.ElementLayer
import com.dimalab.storymodengine.client.uidesigner.model.ElementType
import com.dimalab.storymodengine.client.uidesigner.model.LayoutAnchor
import com.dimalab.storymodengine.client.uidesigner.model.LayoutElement
import com.dimalab.storymodengine.client.uidesigner.model.ScreenIds
import com.dimalab.storymodengine.client.uidesigner.model.UiLayout
import com.dimalab.storymodengine.client.uidesigner.model.UiLayouts
import com.dimalab.storymodengine.client.uidesigner.runtime.HudElement
import com.dimalab.storymodengine.client.uidesigner.runtime.HudElements
import com.dimalab.storymodengine.client.uidesigner.runtime.ScreenLayoutRuntime
import com.dimalab.storymodengine.client.uidesigner.runtime.elementLeft
import com.dimalab.storymodengine.client.uidesigner.runtime.elementTop
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.screens.Screen
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

sealed interface Selection {
    data class Element(val id: String) : Selection
    data class Widget(val key: String) : Selection
    data class Hud(val id: String) : Selection
    object Decor : Selection
}

class Box2(var x: Float, var y: Float, var w: Float, var h: Float) {
    val right: Float get() = x + w
    val bottom: Float get() = y + h
    val cx: Float get() = x + w / 2f
    val cy: Float get() = y + h / 2f
    fun contains(px: Float, py: Float): Boolean = px >= x && py >= y && px < x + w && py < y + h
    fun copy() = Box2(x, y, w, h)
}

class Guide(val vertical: Boolean, val position: Float)

class DesignerState(val target: Screen?, val targetId: String) {

    var layout: UiLayout = UiLayouts.editable(targetId)
        private set
    var selection by mutableStateOf<Selection?>(null)
    var revision by mutableStateOf(0)
        private set
    var dirty by mutableStateOf(false)
        private set
    var preview by mutableStateOf(false)
    var grid by mutableStateOf(0)
    var guides by mutableStateOf(true)
    var width = 0f
    var height = 0f
    var activeGuides: List<Guide> = emptyList()

    private val undo = ArrayDeque<String>()
    private val redo = ArrayDeque<String>()

    val isHud: Boolean get() = targetId == ScreenIds.HUD

    init {
        UiLayouts.putLocal(layout)
    }

    fun widgets(): List<Pair<AbstractWidget, String>> {
        val screen = target ?: return emptyList()
        val state = ScreenLayoutRuntime.state(screen) ?: return emptyList()
        return state.keys.entries.map { it.key to it.value }
    }

    fun widgetDefault(key: String): Box2? {
        val screen = target ?: return null
        val state = ScreenLayoutRuntime.state(screen) ?: return null
        val widget = state.widgetFor(key) ?: return null
        val default = state.defaults[widget] ?: return null
        return Box2(default.x.toFloat(), default.y.toFloat(), default.width.toFloat(), default.height.toFloat())
    }

    fun widgetBox(key: String): Box2? {
        val default = widgetDefault(key) ?: return null
        val override = layout.widgets[key]
        return Box2(default.x + (override?.dx ?: 0), default.y + (override?.dy ?: 0), (override?.width ?: default.w.toInt()).toFloat(), (override?.height ?: default.h.toInt()).toFloat())
    }

    fun widgetLabel(widget: AbstractWidget): String = widget.message.string.ifBlank { widget.javaClass.simpleName }

    fun element(id: String): LayoutElement? = layout.elements.firstOrNull { it.id == id }

    fun elementBox(element: LayoutElement): Box2 = Box2(elementLeft(element, width), elementTop(element, height), element.width, element.height)

    fun hudBox(element: HudElement): Box2 {
        val rect = HudElements.transformed(element, layout.hud[element.overlay.id().toString()], width, height)
        return Box2(rect.x, rect.y, rect.w, rect.h)
    }

    fun selectionBox(): Box2? = when (val current = selection) {
        is Selection.Element -> element(current.id)?.let { elementBox(it) }
        is Selection.Widget -> widgetBox(current.key)
        is Selection.Hud -> HudElements.byId(current.id)?.let { hudBox(it) }
        else -> null
    }

    fun checkpoint() {
        undo.addLast(UiLayouts.toJson(layout))
        while (undo.size > 100) undo.removeFirst()
        redo.clear()
    }

    fun changed() {
        dirty = true
        UiLayouts.putLocal(layout)
        target?.let { ScreenLayoutRuntime.refresh(it) }
        revision++
    }

    fun edit(block: UiLayout.() -> Unit) {
        checkpoint()
        layout.block()
        changed()
    }

    fun undo() {
        val previous = undo.removeLastOrNull() ?: return
        redo.addLast(UiLayouts.toJson(layout))
        replace(UiLayouts.fromJson(previous))
    }

    fun redo() {
        val next = redo.removeLastOrNull() ?: return
        undo.addLast(UiLayouts.toJson(layout))
        replace(UiLayouts.fromJson(next))
    }

    val canUndo: Boolean get() = undo.isNotEmpty()
    val canRedo: Boolean get() = redo.isNotEmpty()

    private fun replace(next: UiLayout) {
        layout = next
        val current = selection
        if (current is Selection.Element && element(current.id) == null) selection = null
        changed()
    }

    fun save() {
        UiLayouts.save(layout)
        layout = UiLayouts.editable(targetId)
        UiLayouts.putLocal(layout)
        dirty = false
        revision++
    }

    fun revert() {
        UiLayouts.discardLocal(targetId)
        checkpoint()
        replace(UiLayouts.editable(targetId))
        dirty = false
    }

    fun resetAll() {
        edit {
            widgets.clear()
            hud.clear()
            elements.clear()
            background = com.dimalab.storymodengine.client.uidesigner.model.BackgroundStyle()
            hideLogo = false
            logo = ""
            hideSplash = false
            hidePanoramaOverlay = false
            buttonSkin = null
        }
        selection = null
    }

    fun discardUnsaved() {
        UiLayouts.discardLocal(targetId)
        target?.let { ScreenLayoutRuntime.refresh(it) }
    }

    fun addElement(type: ElementType, centerX: Float = width / 2f, centerY: Float = height / 2f) {
        val element = LayoutElement().apply {
            id = UUID.randomUUID().toString().substring(0, 8)
            this.type = type
            name = type.title + " " + (layout.elements.count { it.type == type } + 1)
            anchor = LayoutAnchor.CENTER
            when (type) {
                ElementType.PANEL -> {
                    width = 140f
                    height = 80f
                }
                ElementType.IMAGE -> {
                    width = 64f
                    height = 64f
                    image = "minecraft:textures/block/grass_block_side.png"
                    radius = 0f
                }
                ElementType.TEXT -> {
                    width = 160f
                    height = 20f
                    text = "Новый текст"
                    fill = 0
                    fontSize = 12f
                }
                ElementType.BUTTON -> {
                    width = 120f
                    height = 20f
                    text = "Кнопка"
                    fill = 0xE0202630.toInt()
                    borderWidth = 1f
                    border = 0xFF5B9BF0.toInt()
                    radius = 4f
                    action = com.dimalab.storymodengine.client.uidesigner.model.ActionType.OPEN_SCREEN
                    actionTarget = "select_world"
                }
            }
            layer = ElementLayer.FOREGROUND
            x = snap(centerX - this@DesignerState.width / 2f)
            y = snap(centerY - this@DesignerState.height / 2f)
        }
        edit { elements.add(element) }
        selection = Selection.Element(element.id)
    }

    fun deleteSelection() {
        when (val current = selection) {
            is Selection.Element -> {
                edit { elements.removeIf { it.id == current.id } }
                selection = null
            }
            is Selection.Widget -> edit { widget(current.key).hidden = true }
            is Selection.Hud -> edit { hudOverride(current.id).hidden = true }
            else -> Unit
        }
    }

    fun duplicateSelection() {
        val current = selection as? Selection.Element ?: return
        val source = element(current.id) ?: return
        val copy = UiLayouts.fromJson(UiLayouts.toJson(UiLayout().also { it.elements.add(source) })).elements.first()
        copy.id = UUID.randomUUID().toString().substring(0, 8)
        copy.name = source.name + " (копия)"
        copy.x += 8f
        copy.y += 8f
        edit { elements.add(copy) }
        selection = Selection.Element(copy.id)
    }

    fun moveElementOrder(id: String, delta: Int) {
        val index = layout.elements.indexOfFirst { it.id == id }
        val next = index + delta
        if (index < 0 || next !in layout.elements.indices) return
        edit {
            val element = elements.removeAt(index)
            elements.add(next, element)
        }
    }

    fun snap(value: Float): Float = if (grid > 0) (value / grid).roundToInt() * grid.toFloat() else value.roundToInt().toFloat()

    fun applyBox(selection: Selection, box: Box2) {
        when (selection) {
            is Selection.Element -> {
                val element = element(selection.id) ?: return
                element.width = box.w.coerceAtLeast(2f)
                element.height = box.h.coerceAtLeast(2f)
                element.x = box.x - element.anchor.fx * width + element.anchor.fx * element.width
                element.y = box.y - element.anchor.fy * height + element.anchor.fy * element.height
            }
            is Selection.Widget -> {
                val default = widgetDefault(selection.key) ?: return
                val override = layout.widget(selection.key)
                override.dx = (box.x - default.x).roundToInt()
                override.dy = (box.y - default.y).roundToInt()
                val w = box.w.roundToInt().coerceAtLeast(4)
                val h = box.h.roundToInt().coerceAtLeast(4)
                override.width = if (w == default.w.roundToInt()) null else w
                override.height = if (h == default.h.roundToInt()) null else h
            }
            is Selection.Hud -> {
                val element = HudElements.byId(selection.id) ?: return
                val base = element.rect(width, height)
                val override = layout.hudOverride(selection.id)
                override.scale = (box.w / base.w).coerceIn(0.25f, 4f)
                override.dx = box.cx - base.cx
                override.dy = box.cy - base.cy
            }
            Selection.Decor -> Unit
        }
    }

    fun snapCandidates(exclude: Selection?): Pair<List<Float>, List<Float>> {
        val xs = arrayListOf(0f, width / 2f, width)
        val ys = arrayListOf(0f, height / 2f, height)
        fun add(box: Box2) {
            xs += box.x; xs += box.cx; xs += box.right
            ys += box.y; ys += box.cy; ys += box.bottom
        }
        for (element in layout.elements) {
            if (exclude is Selection.Element && exclude.id == element.id) continue
            if (!element.hidden) add(elementBox(element))
        }
        for ((widget, key) in widgets()) {
            if (exclude is Selection.Widget && exclude.key == key) continue
            if (widget.visible) widgetBox(key)?.let { add(it) }
        }
        return xs to ys
    }

    fun snapMove(box: Box2, exclude: Selection?): Box2 {
        val result = box.copy()
        val guides = ArrayList<Guide>()
        if (this.guides) {
            val (xs, ys) = snapCandidates(exclude)
            bestSnap(listOf(result.x, result.cx, result.right), xs)?.let { (delta, line) ->
                result.x += delta
                guides += Guide(true, line)
            }
            bestSnap(listOf(result.y, result.cy, result.bottom), ys)?.let { (delta, line) ->
                result.y += delta
                guides += Guide(false, line)
            }
        }
        if (guides.none { it.vertical }) result.x = snap(result.x)
        if (guides.none { !it.vertical }) result.y = snap(result.y)
        activeGuides = guides
        return result
    }

    private fun bestSnap(edges: List<Float>, lines: List<Float>): Pair<Float, Float>? {
        var best: Pair<Float, Float>? = null
        var bestDistance = SNAP_DISTANCE
        for (edge in edges) for (line in lines) {
            val distance = abs(line - edge)
            if (distance < bestDistance) {
                bestDistance = distance
                best = (line - edge) to line
            }
        }
        return best
    }

    companion object {
        const val SNAP_DISTANCE = 4f
    }
}
