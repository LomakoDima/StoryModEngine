package com.dimalab.storymodengine.client.editor.viewport

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.EditorSelection
import com.dimalab.storymodengine.client.editor.gizmo.GizmoEditMode
import com.dimalab.storymodengine.client.editor.gizmo.GizmoGeometry
import com.dimalab.storymodengine.client.editor.gizmo.GizmoSnap
import com.dimalab.storymodengine.client.editor.gizmo.PropGizmo
import com.dimalab.storymodengine.client.editor.gizmo.WorldToScreenProjector
import com.dimalab.storymodengine.client.ui.UiRect
import com.dimalab.storymodengine.client.ui.render.UiPainter
import com.dimalab.storymodengine.client.ui.render.UiPoint
import com.dimalab.storymodengine.common.entity.custom.ModelEntity
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.phys.AABB
import org.lwjgl.glfw.GLFW

enum class ViewportTool(val title: String, val icon: String, val key: Int, val keyLabel: String) {
    SELECT("Выбор", "select", GLFW.GLFW_KEY_Q, "Q"),
    MOVE("Перемещение", "move", GLFW.GLFW_KEY_W, "W"),
    ROTATE("Поворот", "rotate", GLFW.GLFW_KEY_E, "E"),
    SCALE("Масштаб", "scale", GLFW.GLFW_KEY_R, "R"),
}

object EditorViewport {

    const val NODE_ID = "sme_viewport"
    private const val PICK_RANGE = 96.0

    var isOpen = false
        private set

    var tool by mutableStateOf(ViewportTool.MOVE)
        private set
    var snapEnabled by mutableStateOf(GizmoSnap.enabled)
        private set
    var snapTranslation by mutableStateOf(GizmoSnap.translation)
        private set
    var snapRotation by mutableStateOf(GizmoSnap.rotation)
        private set
    var pickerOpen by mutableStateOf(false)

    var rect = UiRect(0f, 0f, 0f, 0f)

    private var hoveredId: Int? = null
    private var leftDown = false
    private val cursorX = DoubleArray(1)
    private val cursorY = DoubleArray(1)

    fun open() {
        isOpen = true
        PropGizmo.hostMode = true
        applyTool()
    }

    fun close() {
        isOpen = false
        leftDown = false
        pickerOpen = false
        PropGizmo.hostRelease()
        PropGizmo.hostMode = false
        PropPlacement.cancel()
        EditorCamera.resetToPlayer()
    }

    fun selectTool(value: ViewportTool) {
        tool = value
        applyTool()
    }

    private fun applyTool() {
        PropGizmo.hostHandles = tool != ViewportTool.SELECT
        when (tool) {
            ViewportTool.MOVE -> PropGizmo.setMode(GizmoEditMode.TRANSLATE)
            ViewportTool.ROTATE -> PropGizmo.setMode(GizmoEditMode.ROTATE)
            ViewportTool.SCALE -> PropGizmo.setMode(GizmoEditMode.SCALE)
            ViewportTool.SELECT -> Unit
        }
    }

    fun toggleSnap() {
        GizmoSnap.enabled = !GizmoSnap.enabled
        snapEnabled = GizmoSnap.enabled
    }

    fun setTranslationSnap(step: Double) {
        GizmoSnap.translation = step
        snapTranslation = step
    }

    fun setRotationSnap(step: Double) {
        GizmoSnap.rotation = step
        snapRotation = step
    }

    fun pointer(): Pair<Float, Float> {
        val window = Minecraft.getInstance().window
        GLFW.glfwGetCursorPos(window.window, cursorX, cursorY)
        val x = (cursorX[0] * window.guiScaledWidth / window.screenWidth).toFloat()
        val y = (cursorY[0] * window.guiScaledHeight / window.screenHeight).toFloat()
        return x to y
    }

    fun contains(x: Float, y: Float): Boolean =
        x >= rect.x && y >= rect.y && x < rect.x + rect.width && y < rect.y + rect.height

    fun mousePressed(x: Float, y: Float, button: Int, modifiers: Int): Boolean {
        when (button) {
            GLFW.GLFW_MOUSE_BUTTON_LEFT -> {
                if (PropPlacement.active) {
                    PropPlacement.place(series = (modifiers and GLFW.GLFW_MOD_SHIFT) != 0)
                    return true
                }
                leftDown = true
                if (tool != ViewportTool.SELECT && PropGizmo.hostPress(x, y)) {
                    return true
                }
                EditorSelection.entityId = pick(x, y)?.id
                return true
            }
            GLFW.GLFW_MOUSE_BUTTON_RIGHT -> {
                if (PropPlacement.active) {
                    PropPlacement.cancel()
                    return true
                }
                EditorCamera.beginFly()
                return true
            }
        }
        return false
    }

    fun mouseReleased(button: Int): Boolean {
        return when (button) {
            GLFW.GLFW_MOUSE_BUTTON_LEFT -> {
                val wasDown = leftDown
                leftDown = false
                PropGizmo.hostRelease() || wasDown
            }
            GLFW.GLFW_MOUSE_BUTTON_RIGHT -> {
                val was = EditorCamera.flying
                EditorCamera.endFly()
                was
            }
            else -> false
        }
    }

    fun capturesPointer(): Boolean = leftDown || EditorCamera.flying

    fun mouseScrolled(delta: Double, shift: Boolean): Boolean {
        if (EditorCamera.flying) {
            EditorCamera.adjustSpeed(delta)
            return true
        }
        if (PropPlacement.active) {
            PropPlacement.rotate(delta, shift)
            return true
        }
        return false
    }

    fun keyPressed(keyCode: Int, modifiers: Int): Boolean {
        if (EditorCamera.flying) return true
        if (modifiers and (GLFW.GLFW_MOD_CONTROL or GLFW.GLFW_MOD_ALT) != 0) return false
        ViewportTool.values().firstOrNull { it.key == keyCode }?.let {
            selectTool(it)
            return true
        }
        when (keyCode) {
            GLFW.GLFW_KEY_F -> {
                EditorWorldOps.selectedEntity()?.let { EditorCamera.focus(it) }
                return true
            }
            GLFW.GLFW_KEY_HOME -> {
                EditorCamera.resetToPlayer()
                return true
            }
            GLFW.GLFW_KEY_DELETE -> {
                EditorWorldOps.delete()
                return true
            }
            GLFW.GLFW_KEY_LEFT_BRACKET, GLFW.GLFW_KEY_RIGHT_BRACKET -> {
                if (PropPlacement.active) {
                    PropPlacement.rescale(keyCode == GLFW.GLFW_KEY_RIGHT_BRACKET)
                    return true
                }
            }
        }
        return false
    }

    private fun candidates(): Sequence<Entity> {
        val minecraft = Minecraft.getInstance()
        val level = minecraft.level ?: return emptySequence()
        val camera = WorldToScreenProjector.cameraPosition
        return level.entitiesForRendering().asSequence().filter { entity ->
            entity !is Player && entity.isAlive &&
                (entity is LivingEntity || entity is ModelEntity || entity is com.dimalab.storymodengine.common.actor.SmeActorEntity) &&
                entity.distanceToSqr(camera) < PICK_RANGE * PICK_RANGE &&
                !com.dimalab.storymodengine.client.editor.EditorSceneState.isHidden(entity) &&
                !com.dimalab.storymodengine.client.editor.EditorSceneState.isLocked(entity)
        }
    }

    fun pick(x: Float, y: Float): Entity? {
        if (!WorldToScreenProjector.isCaptured) return null
        val ray = WorldToScreenProjector.screenRay(x, y) ?: return null
        val end = ray.origin.add(ray.direction.scale(PICK_RANGE * 2))
        var best: Entity? = null
        var bestDistance = Double.MAX_VALUE
        for (entity in candidates()) {
            val hit = entity.boundingBox.inflate(0.05).clip(ray.origin, end)
            if (hit.isEmpty) continue
            val distance = hit.get().distanceToSqr(ray.origin)
            if (distance < bestDistance) {
                bestDistance = distance
                best = entity
            }
        }
        return best
    }

    fun renderOverlay(graphics: GuiGraphics) {
        if (!isOpen || !WorldToScreenProjector.isCaptured) return
        val minecraft = Minecraft.getInstance()
        val level = minecraft.level ?: return
        if (PropPlacement.active || EditorCamera.flying) {
            hoveredId = null
        } else if (!leftDown) {
            val (x, y) = pointer()
            hoveredId = if (contains(x, y)) pick(x, y)?.id else null
        }
        val selectedId = EditorSelection.entityId
        hoveredId?.takeIf { it != selectedId }?.let { id ->
            level.getEntity(id)?.let { drawBox(graphics, it.boundingBox, HOVER_COLOR, 1f) }
        }
        selectedId?.let { id ->
            level.getEntity(id)?.let { drawBox(graphics, it.boundingBox, SELECT_COLOR, 1.4f) }
        }
        UiPainter.flush(graphics)
        PropPlacement.drawOutline(graphics)
    }

    private fun drawBox(graphics: GuiGraphics, box: AABB, color: Int, width: Float) {
        for (edge in GizmoGeometry.buildBoundsEdges(box)) {
            if (visible(edge)) UiPainter.polyline(graphics, edge, width, color)
        }
    }

    private fun visible(points: List<UiPoint>): Boolean =
        points.size >= 2 && points.all { it.x.isFinite() && it.y.isFinite() && it.x > -8000f && it.x < 8000f && it.y > -8000f && it.y < 8000f }

    private const val HOVER_COLOR = 0x9ACFE3FF.toInt()
    private const val SELECT_COLOR = 0xFFF0A63A.toInt()
}
