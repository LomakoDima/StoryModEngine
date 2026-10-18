package com.dimalab.storymodengine.client.editor.viewport

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.EditorSceneState
import com.dimalab.storymodengine.client.editor.EditorSelection
import com.dimalab.storymodengine.client.editor.gizmo.GizmoEditMode
import com.dimalab.storymodengine.client.editor.gizmo.GizmoGeometry
import com.dimalab.storymodengine.client.editor.gizmo.GizmoSnap
import com.dimalab.storymodengine.client.editor.gizmo.PropGizmo
import com.dimalab.storymodengine.client.editor.gizmo.WorldToScreenProjector
import com.dimalab.storymodengine.client.editor.history.EditorAlign
import com.dimalab.storymodengine.client.editor.history.EditorBookmarks
import com.dimalab.storymodengine.client.ui.UiRect
import com.dimalab.storymodengine.client.ui.UiScale
import com.dimalab.storymodengine.client.ui.render.UiPainter
import com.dimalab.storymodengine.client.ui.render.UiPoint
import com.dimalab.storymodengine.common.actor.SmeActorEntity
import com.dimalab.storymodengine.common.entity.custom.ModelEntity
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.phys.AABB
import org.lwjgl.glfw.GLFW
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class ViewportTool(val title: String, val icon: String, val key: Int, val keyLabel: String) {
    SELECT("Выбор", "select", GLFW.GLFW_KEY_Q, "Q"),
    MOVE("Перемещение", "move", GLFW.GLFW_KEY_W, "W"),
    ROTATE("Поворот", "rotate", GLFW.GLFW_KEY_E, "E"),
    SCALE("Масштаб", "scale", GLFW.GLFW_KEY_R, "R"),
}

object EditorViewport {

    const val NODE_ID = "sme_viewport"
    private const val PICK_RANGE = 96.0
    private const val MARQUEE_THRESHOLD = 3f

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

    var localSpace by mutableStateOf(false)
    var pivotCenter by mutableStateOf(true)
    var surfaceSnap by mutableStateOf(false)
    var gameView by mutableStateOf(false)

    var rect = UiRect(0f, 0f, 0f, 0f)

    private var hoveredId: Int? = null
    private var leftDown = false
    private var marquee = false
    private var marqueeAdditive = false
    private var pressX = 0f
    private var pressY = 0f
    private val cursorX = DoubleArray(1)
    private val cursorY = DoubleArray(1)

    @JvmStatic
    fun showsHelpers(): Boolean = isOpen && !gameView && !CameraPreview.rendering

    fun open() {
        isOpen = true
        PropGizmo.hostMode = true
        applyTool()
    }

    fun close() {
        isOpen = false
        leftDown = false
        marquee = false
        PropGizmo.hostRelease()
        PropGizmo.hostMode = false
        PropPlacement.cancel()
        EditorCamera.resetToPlayer()
        CameraPreview.release()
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

    fun toggleSpace() {
        localSpace = !localSpace
    }

    fun toggleGameView() {
        gameView = !gameView
    }

    fun pointer(): Pair<Float, Float> {
        val window = Minecraft.getInstance().window
        GLFW.glfwGetCursorPos(window.window, cursorX, cursorY)
        val x = (cursorX[0] * window.guiScaledWidth / window.screenWidth).toFloat()
        val y = (cursorY[0] * window.guiScaledHeight / window.screenHeight).toFloat()
        return x to y
    }

    fun center(): Pair<Float, Float> =
        UiScale.toGui(rect.x + rect.width / 2f) to UiScale.toGui(rect.y + rect.height / 2f)

    fun contains(x: Float, y: Float): Boolean {
        val ex = UiScale.toEngine(x)
        val ey = UiScale.toEngine(y)
        return ex >= rect.x && ey >= rect.y && ex < rect.x + rect.width && ey < rect.y + rect.height
    }

    fun mousePressed(x: Float, y: Float, button: Int, modifiers: Int): Boolean {
        when (button) {
            GLFW.GLFW_MOUSE_BUTTON_LEFT -> {
                if (PropPlacement.active) {
                    PropPlacement.place(series = (modifiers and GLFW.GLFW_MOD_SHIFT) != 0)
                    return true
                }
                leftDown = true
                val alt = (modifiers and GLFW.GLFW_MOD_ALT) != 0
                if (tool != ViewportTool.SELECT && PropGizmo.hostPress(x, y, alt)) {
                    return true
                }
                val additive = (modifiers and (GLFW.GLFW_MOD_CONTROL or GLFW.GLFW_MOD_SHIFT)) != 0
                val hit = pick(x, y)
                if (hit != null) {
                    if (additive) EditorSelection.toggle(hit.id) else EditorSelection.entityId = hit.id
                } else {
                    marquee = true
                    marqueeAdditive = additive
                    pressX = x
                    pressY = y
                }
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
                if (marquee) {
                    marquee = false
                    finishMarquee()
                }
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

    private fun finishMarquee() {
        val (x, y) = pointer()
        if (abs(x - pressX) < MARQUEE_THRESHOLD && abs(y - pressY) < MARQUEE_THRESHOLD) {
            if (!marqueeAdditive) EditorSelection.clear()
            return
        }
        val left = min(x, pressX)
        val right = max(x, pressX)
        val top = min(y, pressY)
        val bottom = max(y, pressY)
        val inside = candidates().filter { entity ->
            val projected = WorldToScreenProjector.project(entity.boundingBox.center)
            projected.onScreen && projected.x in left..right && projected.y in top..bottom
        }.map { it.id }.toList()
        if (marqueeAdditive) EditorSelection.add(inside) else EditorSelection.set(inside)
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
        val ctrl = (modifiers and GLFW.GLFW_MOD_CONTROL) != 0
        val shift = (modifiers and GLFW.GLFW_MOD_SHIFT) != 0
        val alt = (modifiers and GLFW.GLFW_MOD_ALT) != 0
        if (keyCode in GLFW.GLFW_KEY_1..GLFW.GLFW_KEY_9 && !alt && !shift) {
            val slot = keyCode - GLFW.GLFW_KEY_0
            if (ctrl) EditorBookmarks.save(slot) else EditorBookmarks.go(slot)
            return true
        }
        if (keyCode == GLFW.GLFW_KEY_H && !ctrl) {
            when {
                alt -> EditorSceneState.showAll()
                shift -> isolateSelection()
                else -> hideSelection()
            }
            return true
        }
        if (ctrl || alt) return false
        if (PropPlacement.placingStructure && keyCode == GLFW.GLFW_KEY_R) {
            PropPlacement.rotate(if (shift) -1.0 else 1.0, false)
            return true
        }
        if (PropPlacement.placingStructure && keyCode == GLFW.GLFW_KEY_M) {
            PropPlacement.toggleMirror()
            return true
        }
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
            GLFW.GLFW_KEY_END -> {
                EditorAlign.dropToGround()
                return true
            }
            GLFW.GLFW_KEY_T -> {
                toggleSpace()
                return true
            }
            GLFW.GLFW_KEY_G -> {
                toggleGameView()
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

    fun hideSelection() {
        val targets = EditorWorldOps.selectedEntities()
        if (targets.isEmpty()) return
        EditorSceneState.setHiddenAll(targets, true, if (targets.size == 1) "Скрыть: ${EditorWorldOps.displayName(targets[0])}" else "Скрыть: ${targets.size} объектов")
        EditorSelection.clear()
    }

    private var isolatedFrom: Set<java.util.UUID>? = null

    fun isolateSelection() {
        val previous = isolatedFrom
        if (previous != null) {
            isolatedFrom = null
            EditorSceneState.setHiddenUuids(previous, "Выйти из изоляции")
            return
        }
        val keep = EditorWorldOps.selectedEntities().map { it.uuid }.toSet()
        if (keep.isEmpty()) return
        isolatedFrom = EditorSceneState.hiddenUuids()
        val others = allCandidates().filter { it.uuid !in keep }.toList()
        EditorSceneState.setHiddenAll(others, true, "Изоляция: ${keep.size}")
    }

    fun isolating(): Boolean = isolatedFrom != null

    private fun allCandidates(): Sequence<Entity> {
        val minecraft = Minecraft.getInstance()
        val level = minecraft.level ?: return emptySequence()
        val camera = WorldToScreenProjector.cameraPosition
        return level.entitiesForRendering().asSequence().filter { entity ->
            entity !is Player && entity.isAlive &&
                (entity is LivingEntity || entity is ModelEntity || entity is SmeActorEntity) &&
                entity.distanceToSqr(camera) < PICK_RANGE * PICK_RANGE
        }
    }

    fun candidates(): Sequence<Entity> = allCandidates().filter { entity ->
        !EditorSceneState.isHidden(entity) && !EditorSceneState.isLocked(entity)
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
        if (gameView) {
            PropPlacement.drawOutline(graphics)
            return
        }
        if (PropPlacement.active || EditorCamera.flying || PropGizmo.groupDragging()) {
            hoveredId = null
        } else if (!leftDown) {
            val (x, y) = pointer()
            hoveredId = if (contains(x, y)) pick(x, y)?.id else null
        }
        hoveredId?.takeIf { !EditorSelection.isSelected(it) }?.let { id ->
            level.getEntity(id)?.let { drawBox(graphics, it.boundingBox, HOVER_COLOR, 1f) }
        }
        val primary = EditorSelection.entityId
        for (id in EditorSelection.ids) {
            val entity = level.getEntity(id) ?: continue
            if (id == primary) drawBox(graphics, entity.boundingBox, SELECT_COLOR, 1.4f) else drawBox(graphics, entity.boundingBox, GROUP_COLOR, 1.1f)
        }
        if (marquee && leftDown) {
            val (x, y) = pointer()
            val corners = listOf(UiPoint(pressX, pressY), UiPoint(x, pressY), UiPoint(x, y), UiPoint(pressX, y))
            UiPainter.polygon(graphics, corners, MARQUEE_FILL)
            UiPainter.polyline(graphics, corners, 1f, MARQUEE_STROKE, true)
        }
        com.dimalab.storymodengine.client.editor.cutscene.CutsceneViewportOverlay.draw(graphics)
        UiPainter.flush(graphics)
        PropPlacement.drawOutline(graphics)
    }

    private fun drawBox(graphics: GuiGraphics, box: AABB, color: Int, width: Float) {
        UiPainter.strokes(graphics, GizmoGeometry.World.buildBoundsEdges(box).filter { visible(it) }, width, color)
    }

    private fun visible(points: List<UiPoint>): Boolean =
        points.size >= 2 && points.all { it.x.isFinite() && it.y.isFinite() && it.x > -8000f && it.x < 8000f && it.y > -8000f && it.y < 8000f }

    private const val HOVER_COLOR = 0x9ACFE3FF.toInt()
    private const val SELECT_COLOR = 0xFFF0A63A.toInt()
    private const val GROUP_COLOR = 0xC0F0C27A.toInt()
    private const val MARQUEE_FILL = 0x305B9BF0
    private const val MARQUEE_STROKE = 0xE08FB8FF.toInt()
}
