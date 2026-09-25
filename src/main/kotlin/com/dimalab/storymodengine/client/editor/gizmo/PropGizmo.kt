package com.dimalab.storymodengine.client.editor.gizmo

import com.dimalab.storymodengine.client.editor.EditorSelection
import com.dimalab.storymodengine.client.editor.history.CompositeCommand
import com.dimalab.storymodengine.client.editor.history.EditorHistory
import com.dimalab.storymodengine.client.editor.history.EditorRequests
import com.dimalab.storymodengine.client.editor.history.EditorScene
import com.dimalab.storymodengine.client.editor.history.EntityPose
import com.dimalab.storymodengine.client.editor.history.ExistenceCommand
import com.dimalab.storymodengine.client.editor.history.TransformCommand
import com.dimalab.storymodengine.client.editor.viewport.EditorCamera
import com.dimalab.storymodengine.client.editor.viewport.EditorViewport
import com.dimalab.storymodengine.client.editor.viewport.EditorWorldOps
import com.dimalab.storymodengine.client.editor.viewport.PropPlacement
import com.dimalab.storymodengine.client.ui.render.UiPainter
import com.dimalab.storymodengine.client.ui.render.UiPoint
import com.dimalab.storymodengine.common.entity.custom.ModelEntity
import com.dimalab.storymodengine.common.model.gizmo.PropTransformPacket
import com.dimalab.storymodengine.common.network.Network
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.Entity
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

    private class Entry(val entity: net.minecraft.world.entity.Entity) {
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

    private class Member(val entity: Entity, val start: EntityPose)

    private class GroupDrag(
        val drag: GizmoDrag,
        val start: GizmoTransformValues,
        val members: List<Member>,
        val composite: CompositeCommand?,
    ) {
        var proxy: GizmoTransformValues = start
        var current: List<EntityPose> = members.map { it.start }
    }

    private var group: GroupDrag? = null
    private var hostProxy: GizmoTransformValues? = null
    private val surfaceHandles = setOf(GizmoHandleId.CENTER, GizmoHandleId.PLANE_Y)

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
        group?.let { current ->
            current.members.forEachIndexed { index, member -> EditorScene.applyLocal(member.entity, current.current[index]) }
            return
        }
        val entry = draggingId?.let(entries::get) ?: return
        applyToEntity(entry)
    }

    fun renderOverlay(graphics: GuiGraphics) {
        if (!isAvailable() || !WorldToScreenProjector.isCaptured) {
            return
        }
        syncEntries()
        if (hostMode) {
            renderHost(graphics)
            return
        }
        val (x, y) = pointer()
        val currentDrag = drag
        val entry = draggingId?.let(entries::get)
        if (currentDrag != null && entry != null) {
            advanceDrag(entry, currentDrag, x, y)
            applyToEntity(entry)
            sendIfDue(entry, force = false)
        } else if (lookingAround) {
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

    fun hostPress(x: Float, y: Float, alt: Boolean = false): Boolean {
        if (!hostMode || !hostHandles || !isAvailable() || !WorldToScreenProjector.isCaptured) {
            return false
        }
        syncEntries()
        val members = hostMembers()
        val proxy = hostProxyFor(members) ?: return false
        val handle = GizmoPicker.pick(handlesFor(proxy), x, y) ?: return false
        val composite = if (alt && EditorWorldOps.canEdit()) duplicateInPlace(members) else null
        group = GroupDrag(GizmoManipulator.begin(handle, proxy, x, y), proxy, members.map { Member(it, EditorScene.pose(it)) }, composite)
        draggingHandle = handle.id
        unsent = false
        return true
    }

    fun groupDragging(): Boolean = group != null

    private fun hostMembers(): List<Entity> = EditorSelection.ids.mapNotNull { id -> entries[id]?.entity }

    private fun hostProxyFor(members: List<Entity>): GizmoTransformValues? {
        val primary = members.lastOrNull() ?: return null
        val pivot = if (members.size > 1 && EditorViewport.pivotCenter) {
            var x = 0.0
            var y = 0.0
            var z = 0.0
            for (member in members) {
                x += member.x
                y += member.y
                z += member.z
            }
            Vec3(x / members.size, y / members.size, z / members.size)
        } else {
            primary.position()
        }
        val local = EditorViewport.localSpace || mode == GizmoEditMode.SCALE
        val basis = if (local) Quaternionf(EditorScene.pose(primary).rotation) else Quaternionf()
        return GizmoTransformValues(pivot, basis, Vector3f(1f))
    }

    private fun handlesFor(proxy: GizmoTransformValues): List<GizmoHandle> =
        GizmoGeometry.buildHandles(proxy.translation, proxy.rotation, mode, basisOverride = proxy.rotation)

    private fun duplicateInPlace(members: List<Entity>): CompositeCommand {
        val composite = CompositeCommand("Копия перетаскиванием", "copy")
        val storeId = EditorRequests.newStore()
        val uuids = members.map { it.uuid }
        EditorScene.capture(uuids, storeId, false)
        EditorScene.restore(storeId, true, Vec3.ZERO, false) { reply ->
            if (reply.uuids.isNotEmpty()) {
                composite.children.add(0, ExistenceCommand("Копии: ${reply.uuids.size}", reply.uuids, existsAfter = true))
            }
        }
        return composite
    }

    private fun renderHost(graphics: GuiGraphics) {
        val (x, y) = pointer()
        val current = group
        if (current != null) {
            advanceGroup(current, x, y)
            hostProxy = current.proxy
        } else {
            hostProxy = if (hostHandles) hostProxyFor(hostMembers()) else null
            hoveredHandle = if (EditorCamera.flying || EditorViewport.gameView) null else hostProxy?.let { GizmoPicker.pick(handlesFor(it), x, y) }?.id
        }
        val proxy = hostProxy
        if (proxy != null && !EditorViewport.gameView) {
            drawHandles(graphics, handlesFor(proxy), proxy.translation, current?.drag)
        }
        UiPainter.flush(graphics)
    }

    private fun advanceGroup(current: GroupDrag, x: Float, y: Float) {
        var values = GizmoManipulator.update(current.drag, x, y, modifiers()) ?: return
        if (mode == GizmoEditMode.TRANSLATE && EditorViewport.surfaceSnap && current.drag.handleId in surfaceHandles) {
            PropPlacement.hitAt(x, y)?.let { values = values.copy(translation = it) }
        }
        current.proxy = values
        current.current = memberPoses(current, values)
        current.members.forEachIndexed { index, member -> EditorScene.applyLocal(member.entity, current.current[index]) }
        unsent = true
        sendGroup(current, force = false)
    }

    private fun memberPoses(current: GroupDrag, values: GizmoTransformValues): List<EntityPose> {
        val start = current.start
        val pivot = start.translation
        val delta = values.translation.subtract(start.translation)
        val turn = Quaternionf(values.rotation).mul(Quaternionf(start.rotation).invert())
        val ratio = Vector3f(values.scale).div(start.scale)
        val basisInverse = Quaternionf(start.rotation).invert()
        return current.members.map { member ->
            val pose = member.start
            when (mode) {
                GizmoEditMode.TRANSLATE -> EditorScene.withRotation(member.entity, pose, pose.position.add(delta), pose.rotation, pose.scale)
                GizmoEditMode.ROTATE -> {
                    val offset = pose.position.subtract(pivot).toVector3f()
                    turn.transform(offset)
                    val position = pivot.add(offset.x.toDouble(), offset.y.toDouble(), offset.z.toDouble())
                    EditorScene.withRotation(member.entity, pose, position, Quaternionf(turn).mul(pose.rotation), pose.scale)
                }
                GizmoEditMode.SCALE -> {
                    val offset = pose.position.subtract(pivot).toVector3f()
                    basisInverse.transform(offset)
                    offset.mul(ratio)
                    start.rotation.transform(offset)
                    val position = pivot.add(offset.x.toDouble(), offset.y.toDouble(), offset.z.toDouble())
                    EditorScene.withRotation(member.entity, pose, position, pose.rotation, Vector3f(pose.scale).mul(ratio))
                }
            }
        }
    }

    private fun sendGroup(current: GroupDrag, force: Boolean) {
        if (!unsent) {
            return
        }
        val now = System.currentTimeMillis()
        if (!force && now - lastSentAt < SEND_INTERVAL_MILLIS) {
            return
        }
        EditorScene.send(current.current)
        lastSentAt = now
        unsent = false
    }

    private fun releaseGroup(): Boolean {
        val current = group ?: return false
        sendGroup(current, force = true)
        group = null
        draggingHandle = null
        val before = current.members.map { it.start }
        val changed = before.zip(current.current).any { (a, b) -> !a.same(b) }
        val verb = when (mode) {
            GizmoEditMode.TRANSLATE -> "Перемещение"
            GizmoEditMode.ROTATE -> "Поворот"
            GizmoEditMode.SCALE -> "Масштаб"
        }
        val subject = if (current.members.size == 1) EditorWorldOps.displayName(current.members[0].entity) else "${current.members.size} объектов"
        val transform = if (changed) TransformCommand("$verb: $subject", before, current.current) else null
        val composite = current.composite
        EditorHistory.breakMerge()
        if (composite != null) {
            transform?.let { composite.children.add(it) }
            EditorHistory.push(composite)
        } else if (transform != null) {
            EditorHistory.push(transform)
        }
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

    private fun valuesOf(entity: net.minecraft.world.entity.Entity) = GizmoTargets.values(entity)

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
            if (!GizmoTargets.accepts(entity, hostMode) || !entity.isAlive || entity.distanceToSqr(player) > RANGE * RANGE ||
                (hostMode && (com.dimalab.storymodengine.client.editor.EditorSceneState.isHidden(entity) || com.dimalab.storymodengine.client.editor.EditorSceneState.isLocked(entity)))) {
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
        group = null
        hostProxy = null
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
        if (group != null) {
            return releaseGroup()
        }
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
        GizmoTargets.apply(entry.entity, entry.working)
    }

    private fun sendIfDue(entry: Entry, force: Boolean) {
        if (!unsent) {
            return
        }
        val now = System.currentTimeMillis()
        if (!force && now - lastSentAt < SEND_INTERVAL_MILLIS) {
            return
        }
        GizmoTargets.send(entry.entity, entry.working)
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
        if (active != null) {
            val working = active.working
            val currentDrag = drag?.takeIf { draggingId == activeId }
            drawHandles(graphics, GizmoGeometry.buildHandles(working.translation, working.rotation, mode), working.translation, currentDrag)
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

    private fun drawHandles(graphics: GuiGraphics, handles: List<GizmoHandle>, origin: Vec3, currentDrag: GizmoDrag?) {
        if (mode == GizmoEditMode.ROTATE && currentDrag != null) {
            val axis = currentDrag.axis
            if (axis != null) {
                val perPixel = WorldToScreenProjector.worldPerPixel(currentDrag.origin)
                GizmoGeometry.buildRotationSector(currentDrag.origin, axis, currentDrag.startAngle, currentDrag.angle, perPixel)?.let { sector ->
                    fill(graphics, sector, GizmoColors.SECTOR_FILL)
                    stroke(graphics, sector, GizmoColors.SECTOR_STROKE, 1.1f, closed = true)
                }
            }
        }
        for (handle in handles.sortedByDescending { it.depth }) {
            val highlighted = handle.id == draggingHandle || (draggingHandle == null && handle.id == hoveredHandle)
            val color = if (highlighted) GizmoColors.highlighted(handle.color) else handle.color
            handle.fillPolygon?.let { fill(graphics, it, GizmoColors.withAlpha(color, if (handle.id.isSolid()) 0.72f else 0.22f)) }
            for (line in handle.renderLines) {
                stroke(graphics, line.points, color, handle.width, line.closed)
            }
        }
        if (currentDrag != null) {
            val projected = WorldToScreenProjector.project(origin)
            if (projected.onScreen) {
                UiPainter.label(graphics, formatLabelValue(currentDrag.labelValue), projected.x - 28f, projected.y - 18f)
            }
        }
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
