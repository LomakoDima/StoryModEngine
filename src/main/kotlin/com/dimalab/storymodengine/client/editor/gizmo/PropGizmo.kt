package com.dimalab.storymodengine.client.editor.gizmo

import com.dimalab.storymodengine.client.ui.render.UiPainter
import com.dimalab.storymodengine.client.ui.render.UiPoint
import com.dimalab.storymodengine.common.entity.custom.ModelEntity
import com.dimalab.storymodengine.common.model.gizmo.PropTransformPacket
import com.dimalab.storymodengine.common.network.Network
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import org.joml.Matrix4f
import org.joml.Quaternionf
import org.joml.Vector3f
import org.lwjgl.glfw.GLFW
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot

object PropGizmo {

    private const val RANGE = 48.0
    private const val SEND_INTERVAL_MILLIS = 50L
    private const val MAX_DRAW_SPAN = 8000f

    private class Entry(val entity: ModelEntity) {
        var working: GizmoTransformValues = valuesOf(entity)
    }

    private val entries = LinkedHashMap<Int, Entry>()
    private var hoveredId: Int? = null
    private var activeId: Int? = null
    private var draggingId: Int? = null
    private var hoveredHandle: GizmoHandleId? = null
    private var draggingHandle: GizmoHandleId? = null
    private var drag: GizmoDrag? = null
    private var lastSentAt = 0L
    private var unsent = false

    private var lookingAround = false
    private var lookRestoreX = 0.0
    private var lookRestoreY = 0.0
    private val cursorX = DoubleArray(1)
    private val cursorY = DoubleArray(1)

    var enabled = false
        private set
    var mode = GizmoEditMode.TRANSLATE
        private set
    var crosshair = false
        private set

    var hostMode = false
        set(value) {
            if (field != value) {
                release()
                cancelInteraction()
            }
            field = value
        }
    var hostHandles = true

    fun onClientTick() {
        while (GizmoKeyMappings.TOGGLE.consumeClick()) {
            toggle()
        }
        while (GizmoKeyMappings.MODE.consumeClick()) {
            if (enabled) {
                cycleMode()
            }
        }
        while (GizmoKeyMappings.POINTER.consumeClick()) {
            if (enabled) {
                togglePointer()
            }
        }
    }

    fun captureCamera(view: Matrix4f, projection: Matrix4f, cameraPosition: Vec3) {
        WorldToScreenProjector.capture(Matrix4f(view), Matrix4f(projection), cameraPosition)
    }

    fun onRenderTickStart() {
        manageCursor()
        val entry = draggingId?.let(entries::get) ?: return
        applyToEntity(entry)
    }

    fun renderOverlay(graphics: GuiGraphics) {
        if (!isAvailable() || !WorldToScreenProjector.isCaptured) {
            return
        }
        syncEntries()
        if (hostMode && draggingId == null) {
            activeId = com.dimalab.storymodengine.client.editor.EditorSelection.entityId?.takeIf { entries.containsKey(it) }
        }
        val (x, y) = pointer()
        val currentDrag = drag
        val entry = draggingId?.let(entries::get)
        if (currentDrag != null && entry != null) {
            advanceDrag(entry, currentDrag, x, y)
            applyToEntity(entry)
            sendIfDue(entry, force = false)
        } else if (lookingAround || (hostMode && (!hostHandles || com.dimalab.storymodengine.client.editor.viewport.EditorCamera.flying))) {
            hoveredHandle = null
            hoveredId = null
        } else {
            updateHover(x, y)
        }
        draw(graphics)
    }

    fun hidesCrosshair(): Boolean = isAvailable() && !crosshair && !lookingAround

    fun onMouseButton(button: Int, action: Int): Boolean {
        if (hostMode || !isAvailable()) {
            return false
        }
        if (crosshair) {
            if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                return false
            }
            return when (action) {
                GLFW.GLFW_PRESS -> {
                    val (x, y) = WorldToScreenProjector.screenCenter()
                    press(x, y)
                }
                GLFW.GLFW_RELEASE -> release()
                else -> false
            }
        }
        when (button) {
            GLFW.GLFW_MOUSE_BUTTON_LEFT -> when (action) {
                GLFW.GLFW_PRESS -> if (!lookingAround) {
                    val (x, y) = pointer()
                    press(x, y)
                }
                GLFW.GLFW_RELEASE -> release()
            }
            GLFW.GLFW_MOUSE_BUTTON_RIGHT -> when (action) {
                GLFW.GLFW_PRESS -> if (drag == null) beginLook()
                GLFW.GLFW_RELEASE -> endLook()
            }
        }
        return true
    }

    fun toggle() {
        val player = Minecraft.getInstance().player ?: return
        if (!enabled && !player.hasPermissions(PropTransformPacket.PERMISSION_LEVEL)) {
            player.displayClientMessage(Component.literal("The gizmo needs operator permissions"), true)
            return
        }
        enabled = !enabled
        if (!enabled) {
            release()
            cancelInteraction()
            captureMouse()
        }
        player.displayClientMessage(Component.literal(if (enabled) "Gizmo on: ${modeName()}, ${pointerName()}" else "Gizmo off"), true)
    }

    fun setMode(value: GizmoEditMode) {
        release()
        mode = value
    }

    fun hostPress(x: Float, y: Float): Boolean {
        if (!hostMode || !hostHandles || !isAvailable() || !WorldToScreenProjector.isCaptured) {
            return false
        }
        syncEntries()
        activeId = com.dimalab.storymodengine.client.editor.EditorSelection.entityId?.takeIf { entries.containsKey(it) }
        val active = activeId?.let(entries::get) ?: return false
        val handle = activeHandleAt(x, y) ?: return false
        drag = GizmoManipulator.begin(handle, active.working, x, y)
        draggingId = active.entity.id
        draggingHandle = handle.id
        return true
    }

    fun hostRelease(): Boolean = release()

    private fun cycleMode() {
        release()
        mode = GizmoEditMode.values()[(mode.ordinal + 1) % GizmoEditMode.values().size]
        Minecraft.getInstance().player?.displayClientMessage(Component.literal("Gizmo: ${modeName()}"), true)
    }

    private fun togglePointer() {
        release()
        endLook()
        crosshair = !crosshair
        if (crosshair) {
            captureMouse()
        }
        Minecraft.getInstance().player?.displayClientMessage(Component.literal("Gizmo pointer: ${pointerName()}"), true)
    }

    private fun isAvailable(): Boolean {
        val minecraft = Minecraft.getInstance()
        val player = minecraft.player ?: return false
        if (hostMode) {
            return minecraft.level != null &&
                    player.hasPermissions(PropTransformPacket.PERMISSION_LEVEL) &&
                    minecraft.screen is com.dimalab.storymodengine.client.editor.ui.SmeEditorScreen
        }
        return enabled &&
                minecraft.level != null &&
                player.hasPermissions(PropTransformPacket.PERMISSION_LEVEL) &&
                !minecraft.options.hideGui &&
                minecraft.screen == null &&
                !com.dimalab.storymodengine.client.ui.hud.UiHudHost.capturesPointer()
    }

    private fun manageCursor() {
        if (hostMode) {
            return
        }
        val minecraft = Minecraft.getInstance()
        val cursorMode = isAvailable() && !crosshair
        if (lookingAround && (!cursorMode ||
                    GLFW.glfwGetMouseButton(minecraft.window.window, GLFW.GLFW_MOUSE_BUTTON_RIGHT) != GLFW.GLFW_PRESS)) {
            endLook()
        }
        if (cursorMode && !lookingAround && minecraft.mouseHandler.isMouseGrabbed) {
            minecraft.mouseHandler.releaseMouse()
        }
    }

    private fun beginLook() {
        val minecraft = Minecraft.getInstance()
        GLFW.glfwGetCursorPos(minecraft.window.window, cursorX, cursorY)
        lookRestoreX = cursorX[0]
        lookRestoreY = cursorY[0]
        lookingAround = true
        minecraft.mouseHandler.grabMouse()
    }

    private fun endLook() {
        if (!lookingAround) {
            return
        }
        lookingAround = false
        val minecraft = Minecraft.getInstance()
        if (minecraft.screen == null && minecraft.mouseHandler.isMouseGrabbed && !crosshair) {
            minecraft.mouseHandler.releaseMouse()
            GLFW.glfwSetCursorPos(minecraft.window.window, lookRestoreX, lookRestoreY)
        }
    }

    private fun captureMouse() {
        val minecraft = Minecraft.getInstance()
        if (minecraft.screen == null) {
            minecraft.mouseHandler.grabMouse()
        }
    }

    private fun pointer(): Pair<Float, Float> {
        if (crosshair && !hostMode) {
            return WorldToScreenProjector.screenCenter()
        }
        val window = Minecraft.getInstance().window
        GLFW.glfwGetCursorPos(window.window, cursorX, cursorY)
        val x = (cursorX[0] * window.guiScaledWidth / window.screenWidth).toFloat()
        val y = (cursorY[0] * window.guiScaledHeight / window.screenHeight).toFloat()
        return x to y
    }

    private fun modifiers(): Int =
        (if (Screen.hasShiftDown()) GLFW.GLFW_MOD_SHIFT else 0) or (if (Screen.hasControlDown()) GLFW.GLFW_MOD_CONTROL else 0)

    private fun modeName(): String = when (mode) {
        GizmoEditMode.TRANSLATE -> "Move"
        GizmoEditMode.ROTATE -> "Rotate"
        GizmoEditMode.SCALE -> "Scale"
    }

    private fun pointerName(): String = if (crosshair) "crosshair" else "mouse cursor"

    private fun valuesOf(entity: ModelEntity) = GizmoTransformValues(entity.position(), entity.modelRotation(), entity.modelScale())

    private fun syncEntries() {
        val minecraft = Minecraft.getInstance()
        val level = minecraft.level
        val player = minecraft.player
        if (level == null || player == null) {
            entries.clear()
            cancelInteraction()
            return
        }
        val seen = HashSet<Int>()
        for (entity in level.entitiesForRendering()) {
            if (entity !is ModelEntity || !entity.isAlive || entity.distanceToSqr(player) > RANGE * RANGE) {
                continue
            }
            var entry = entries[entity.id]
            if (entry == null || entry.entity !== entity) {
                entry = Entry(entity)
                entries[entity.id] = entry
            }
            if (draggingId != entity.id) {
                entry.working = valuesOf(entity)
            }
            seen += entity.id
        }
        entries.keys.retainAll(seen)
        if (hoveredId != null && !entries.containsKey(hoveredId)) hoveredId = null
        if (activeId != null && !entries.containsKey(activeId)) activeId = null
        if (draggingId != null && !entries.containsKey(draggingId)) {
            drag = null
            draggingId = null
            draggingHandle = null
        }
    }

    private fun cancelInteraction() {
        endLook()
        drag = null
        draggingId = null
        draggingHandle = null
        hoveredId = null
        hoveredHandle = null
        activeId = null
    }

    private fun press(x: Float, y: Float): Boolean {
        syncEntries()
        val active = activeId?.let(entries::get)
        val handle = activeHandleAt(x, y)
        if (handle != null && active != null) {
            drag = GizmoManipulator.begin(handle, active.working, x, y)
            draggingId = active.entity.id
            draggingHandle = handle.id
            return true
        }
        val hit = pickBounds(x, y)
        if (hit != null) {
            activeId = hit
            return true
        }
        activeId = null
        return false
    }

    private fun release(): Boolean {
        val id = draggingId ?: return false
        entries[id]?.let { sendIfDue(it, force = true) }
        drag = null
        draggingId = null
        draggingHandle = null
        return true
    }

    private fun advanceDrag(entry: Entry, currentDrag: GizmoDrag, x: Float, y: Float) {
        val values = GizmoManipulator.update(currentDrag, x, y, modifiers()) ?: return
        entry.working = values
        applyToEntity(entry)
        unsent = true
        sendIfDue(entry, force = false)
    }

    private fun applyToEntity(entry: Entry) {
        val working = entry.working
        entry.entity.setPos(working.translation.x, working.translation.y, working.translation.z)
        entry.entity.setOldPosAndRot()
        entry.entity.setModelRotation(working.rotation)
        entry.entity.setModelScale(working.scale)
    }

    private fun sendIfDue(entry: Entry, force: Boolean) {
        if (!unsent) {
            return
        }
        val now = System.currentTimeMillis()
        if (!force && now - lastSentAt < SEND_INTERVAL_MILLIS) {
            return
        }
        val working = entry.working
        Network.sendToServer(
            PropTransformPacket(
                entry.entity.id, working.translation.x, working.translation.y, working.translation.z,
                Quaternionf(working.rotation), Vector3f(working.scale),
            ),
        )
        lastSentAt = now
        unsent = false
    }

    private fun updateHover(x: Float, y: Float) {
        hoveredHandle = activeHandleAt(x, y)?.id
        hoveredId = if (hoveredHandle != null) activeId else pickBounds(x, y)
    }

    private fun activeHandleAt(x: Float, y: Float): GizmoHandle? {
        val entry = activeId?.let(entries::get) ?: return null
        val handles = GizmoGeometry.buildHandles(entry.working.translation, entry.working.rotation, mode)
        return GizmoPicker.pick(handles, x, y)
    }

    private fun pickBounds(x: Float, y: Float): Int? {
        var best: Int? = null
        var bestDepth = Float.POSITIVE_INFINITY
        for ((id, entry) in entries) {
            val depth = boundsScreenDepthAt(entry.entity.boundingBox, x, y) ?: continue
            if (depth < bestDepth) {
                bestDepth = depth
                best = id
            }
        }
        return best
    }

    private fun boundsScreenDepthAt(bounds: AABB, x: Float, y: Float): Float? {
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var depthSum = 0f
        for (corner in GizmoGeometry.boxCorners(bounds)) {
            val projected = WorldToScreenProjector.project(corner)
            if (!projected.onScreen) {
                return null
            }
            minX = minOf(minX, projected.x)
            minY = minOf(minY, projected.y)
            maxX = maxOf(maxX, projected.x)
            maxY = maxOf(maxY, projected.y)
            depthSum += projected.depth
        }
        val padding = 2f
        if (x < minX - padding || x > maxX + padding || y < minY - padding || y > maxY + padding) {
            return null
        }
        return depthSum / 8f
    }

    private fun draw(graphics: GuiGraphics) {
        for ((id, entry) in entries) {
            if (hostMode) {
                break
            }
            val color = when (id) {
                activeId -> GizmoColors.BOUNDS_ACTIVE
                hoveredId -> GizmoColors.BOUNDS_HOVER
                else -> GizmoColors.BOUNDS
            }
            val box = entry.entity.boundingBox
            val width = boundsLineWidth(box)
            for (edge in GizmoGeometry.buildBoundsEdges(box)) {
                stroke(graphics, edge, color, width)
            }
        }

        val active = activeId?.let(entries::get)
        if (active != null && (!hostMode || hostHandles)) {
            val working = active.working
            val currentDrag = drag
            if (mode == GizmoEditMode.ROTATE && currentDrag != null && draggingId == activeId) {
                val axis = currentDrag.axis
                if (axis != null) {
                    val perPixel = WorldToScreenProjector.worldPerPixel(currentDrag.origin)
                    GizmoGeometry.buildRotationSector(currentDrag.origin, axis, currentDrag.startAngle, currentDrag.angle, perPixel)?.let { sector ->
                        fill(graphics, sector, GizmoColors.SECTOR_FILL)
                        stroke(graphics, sector, GizmoColors.SECTOR_STROKE, 1.1f, closed = true)
                    }
                }
            }

            val handles = GizmoGeometry.buildHandles(working.translation, working.rotation, mode)
                .sortedByDescending { it.depth }
            for (handle in handles) {
                val highlighted = handle.id == draggingHandle || (draggingHandle == null && handle.id == hoveredHandle)
                val color = if (highlighted) GizmoColors.highlighted(handle.color) else handle.color
                handle.fillPolygon?.let { fill(graphics, it, GizmoColors.withAlpha(color, if (handle.id.isSolid()) 0.72f else 0.22f)) }
                for (line in handle.renderLines) {
                    stroke(graphics, line.points, color, handle.width, line.closed)
                }
            }

            if (currentDrag != null) {
                val origin = WorldToScreenProjector.project(working.translation)
                if (origin.onScreen) {
                    UiPainter.label(graphics, formatLabelValue(currentDrag.labelValue), origin.x - 28f, origin.y - 18f)
                }
            }
        }

        if (hostMode) {
            UiPainter.flush(graphics)
            return
        }
        val pointerHint = if (crosshair) "crosshair" else "cursor, hold RMB to look"
        UiPainter.label(
            graphics,
            "Gizmo: ${modeName()} | $pointerHint   [${keyName(GizmoKeyMappings.MODE)}] mode   " +
                    "[${keyName(GizmoKeyMappings.POINTER)}] pointer   [${keyName(GizmoKeyMappings.TOGGLE)}] off",
            4f, 4f,
        )
        UiPainter.flush(graphics)
    }

    private fun keyName(mapping: net.minecraft.client.KeyMapping): String = mapping.translatedKeyMessage.string

    private fun GizmoHandleId.isSolid(): Boolean =
        this == GizmoHandleId.SCALE_X || this == GizmoHandleId.SCALE_Y || this == GizmoHandleId.SCALE_Z || this == GizmoHandleId.SCALE_UNIFORM

    private fun boundsLineWidth(bounds: AABB): Float {
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (corner in arrayOf(Vec3(bounds.minX, bounds.minY, bounds.minZ), Vec3(bounds.maxX, bounds.maxY, bounds.maxZ))) {
            val projected = WorldToScreenProjector.project(corner)
            if (!projected.onScreen) {
                return 1f
            }
            minX = minOf(minX, projected.x)
            minY = minOf(minY, projected.y)
            maxX = maxOf(maxX, projected.x)
            maxY = maxOf(maxY, projected.y)
        }
        return (hypot(maxX - minX, maxY - minY) / 290f).coerceIn(0.5f, 1.2f)
    }

    private fun withinDrawBounds(points: List<UiPoint>): Boolean {
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (point in points) {
            if (!point.x.isFinite() || !point.y.isFinite()) {
                return false
            }
            minX = minOf(minX, point.x)
            minY = minOf(minY, point.y)
            maxX = maxOf(maxX, point.x)
            maxY = maxOf(maxY, point.y)
        }
        return maxX - minX <= MAX_DRAW_SPAN && maxY - minY <= MAX_DRAW_SPAN
    }

    private fun stroke(graphics: GuiGraphics, points: List<UiPoint>, color: Int, width: Float, closed: Boolean = false) {
        if (points.size >= 2 && withinDrawBounds(points)) {
            UiPainter.polyline(graphics, points, width, color, closed)
        }
    }

    private fun fill(graphics: GuiGraphics, points: List<UiPoint>, color: Int) {
        if (points.size >= 3 && withinDrawBounds(points)) {
            UiPainter.polygon(graphics, points, color)
        }
    }

    private fun formatLabelValue(value: Double): String {
        val precision = when {
            abs(value) >= 1000.0 -> 0
            abs(value) >= 100.0 -> 1
            abs(value) >= 1.0 -> 2
            abs(value) >= 0.01 -> 3
            else -> 4
        }
        return "%.${precision}f".format(Locale.ROOT, value)
    }
}
