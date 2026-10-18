package com.dimalab.storymodengine.client.editor.viewport

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.gizmo.GizmoGeometry
import com.dimalab.storymodengine.client.editor.gizmo.GizmoSnap
import com.dimalab.storymodengine.client.editor.gizmo.WorldToScreenProjector
import com.dimalab.storymodengine.client.model.gpu.InstanceFlush
import com.dimalab.storymodengine.client.ui.render.UiPainter
import com.dimalab.storymodengine.common.editor.EditorSpawnActorPacket
import com.dimalab.storymodengine.common.entity.custom.ModelEntity
import com.mojang.blaze3d.vertex.PoseStack
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.LevelRenderer
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.world.level.ClipContext
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec3
import org.joml.Vector3f
import kotlin.math.round

data class PlaceItem(
    val category: String,
    val preset: String,
    val title: String,
    val icon: String,
    val color: Int,
    val subtitle: String = "",
) {
    val isModel: Boolean get() = category == EditorSpawnActorPacket.MODEL
    val isNpc: Boolean get() = category == EditorSpawnActorPacket.NPC

    companion object {
        fun model(name: String) = PlaceItem(EditorSpawnActorPacket.MODEL, name, name, "model", 0xFF6BD68A.toInt())
    }
}

object PropPlacement {

    private const val REACH = 160.0
    private const val DRAG_TIMEOUT_NANOS = 150_000_000L

    var item by mutableStateOf<PlaceItem?>(null)
        private set

    val model: String? get() = item?.takeIf { it.isModel }?.preset

    var yaw = 0f
        private set
    var scale = 1f
        private set
    var quarterTurns by mutableStateOf(0)
        private set
    var mirrored by mutableStateOf(false)
        private set

    val structureRotation: net.minecraft.world.level.block.Rotation
        get() = net.minecraft.world.level.block.Rotation.values()[quarterTurns and 3]

    val structureMirror: net.minecraft.world.level.block.Mirror
        get() = if (mirrored) net.minecraft.world.level.block.Mirror.FRONT_BACK else net.minecraft.world.level.block.Mirror.NONE

    val placingStructure: Boolean
        get() = item?.let { com.dimalab.storymodengine.client.editor.assets.WorldContent.templateId(it.preset) != null && it.category == com.dimalab.storymodengine.client.editor.assets.WorldContent.CATEGORY } == true

    private var ghost: ModelEntity? = null
    private var ghostModel: String? = null
    private var placePosition: Vec3? = null
    private var ghostDrawn = false
    private var markerBox: AABB? = null
    private var markerColor = 0

    private var dragItem: PlaceItem? = null
    private var dragX = 0f
    private var dragY = 0f
    private var dragSeenAt = 0L

    val active: Boolean get() = item != null

    fun begin(name: String) = beginItem(PlaceItem.model(name))

    fun beginItem(value: PlaceItem) {
        item = value
        scale = 1f
        quarterTurns = 0
        mirrored = false
        val player = Minecraft.getInstance().player
        if (player != null) yaw = player.yRot + 180f
    }

    fun cancel() {
        item = null
        placePosition = null
    }

    fun rotate(delta: Double, fine: Boolean) {
        if (placingStructure) {
            quarterTurns = (quarterTurns + if (delta > 0) 1 else 3) and 3
            return
        }
        val step = if (fine) 5f else 15f
        yaw += if (delta > 0) step else -step
    }

    fun toggleMirror() {
        if (placingStructure) mirrored = !mirrored
    }

    fun rescale(up: Boolean) {
        scale = (scale * if (up) 1.1f else 0.9f).coerceIn(ModelEntity.MIN_SCALE, ModelEntity.MAX_SCALE)
    }

    fun dragOver(value: PlaceItem, x: Float, y: Float) {
        dragItem = value
        dragX = x
        dragY = y
        dragSeenAt = System.nanoTime()
    }

    fun dragOver(name: String, x: Float, y: Float) = dragOver(PlaceItem.model(name), x, y)

    fun drop(value: PlaceItem, x: Float, y: Float): Boolean {
        dragItem = null
        val position = hitAt(x, y) ?: return false
        spawn(value, position, defaultYaw(), 1f, select = true, net.minecraft.world.level.block.Rotation.NONE, net.minecraft.world.level.block.Mirror.NONE)
        return true
    }

    fun drop(name: String, x: Float, y: Float): Boolean = drop(PlaceItem.model(name), x, y)

    private fun defaultYaw(): Float {
        val player = Minecraft.getInstance().player
        return if (player != null) player.yRot + 180f else 0f
    }

    private fun spawn(
        value: PlaceItem,
        position: Vec3,
        spawnYaw: Float,
        spawnScale: Float,
        select: Boolean,
        rotation: net.minecraft.world.level.block.Rotation,
        mirror: net.minecraft.world.level.block.Mirror,
    ) {
        if (value.category == com.dimalab.storymodengine.client.editor.assets.WorldContent.CATEGORY) {
            com.dimalab.storymodengine.client.editor.assets.WorldContent.place(value.preset, position, rotation, mirror)
        } else if (value.category == com.dimalab.storymodengine.client.editor.prefab.Prefabs.CATEGORY) {
            net.minecraft.resources.ResourceLocation.tryParse(value.preset)?.let { com.dimalab.storymodengine.client.editor.prefab.Prefabs.place(it, position, select) }
        } else if (value.isModel) {
            EditorWorldOps.spawnProp(value.preset, position, ModelEntity.yawRotation(spawnYaw), Vector3f(spawnScale), select)
        } else if (value.category == com.dimalab.storymodengine.common.actor.ActorKind.VFX.id()) {
            EditorWorldOps.spawnActor(value.category, value.preset, position, spawnYaw, select, VfxEffects.propsFor(value.preset))
        } else {
            EditorWorldOps.spawnActor(value.category, value.preset, position, spawnYaw, select)
        }
    }

    fun place(series: Boolean) {
        val value = item ?: return
        val position = placePosition ?: return
        spawn(value, position, yaw, scale, select = !series, structureRotation, structureMirror)
        if (!series) cancel()
    }

    private fun currentPreview(): Pair<PlaceItem, Vec3>? {
        val now = System.nanoTime()
        val dragging = dragItem?.takeIf { now - dragSeenAt < DRAG_TIMEOUT_NANOS }
        if (dragging != null) {
            val position = hitAt(dragX, dragY) ?: return null
            return dragging to position
        }
        val value = item ?: return null
        if (EditorCamera.flying) return placePosition?.let { value to it }
        val (x, y) = EditorViewport.pointer()
        if (!EditorViewport.contains(x, y)) return placePosition?.let { value to it }
        val position = hitAt(x, y)
        placePosition = position
        return position?.let { value to it }
    }

    fun hitAt(x: Float, y: Float): Vec3? {
        if (!WorldToScreenProjector.isCaptured) return null
        val minecraft = Minecraft.getInstance()
        val level = minecraft.level ?: return null
        val player = minecraft.player ?: return null
        val ray = WorldToScreenProjector.screenRay(x, y) ?: return null
        val end = ray.origin.add(ray.direction.scale(REACH))
        val hit: BlockHitResult = level.clip(ClipContext(ray.origin, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player))
        if (hit.type == HitResult.Type.MISS) return null
        var position = hit.location
        if (hit.direction != Direction.UP && hit.direction != Direction.DOWN) {
            position = position.add(Vec3.atLowerCornerOf(hit.direction.normal).scale(0.5))
        }
        if (GizmoSnap.enabled) {
            val step = GizmoSnap.translation
            position = Vec3(round(position.x / step) * step, position.y, round(position.z / step) * step)
        }
        return position
    }

    private fun ghostFor(name: String): ModelEntity? {
        if (ghostModel != name || ghost == null || ghost?.level() !== Minecraft.getInstance().level) {
            ghost = ModelPreviews.create(name)
            ghostModel = name
        }
        return ghost
    }

    fun renderGhost(poseStack: PoseStack, cameraPosition: Vec3, partialTick: Float) {
        markerBox = null
        val (value, position) = currentPreview() ?: return
        val dragging = dragItem != null && value == dragItem
        val structure = com.dimalab.storymodengine.client.editor.assets.WorldContent.templateId(value.preset)
            ?.takeIf { value.category == com.dimalab.storymodengine.client.editor.assets.WorldContent.CATEGORY }
        if (structure != null) {
            val rotation = if (dragging) net.minecraft.world.level.block.Rotation.NONE else structureRotation
            val mirror = if (dragging) net.minecraft.world.level.block.Mirror.NONE else structureMirror
            val box = StructureGhost.render(structure, BlockPos.containing(position), rotation, mirror, poseStack, cameraPosition)
            if (box != null) {
                markerBox = box
                markerColor = value.color
                ghostDrawn = true
                return
            }
        }
        if (!value.isModel) {
            val worldgen = value.category == com.dimalab.storymodengine.client.editor.assets.WorldContent.CATEGORY
            val half = if (value.isNpc) 0.3 else if (worldgen) 0.5 else 0.25
            val height = if (value.isNpc) 1.8 else if (worldgen) 1.0 else 0.5
            markerBox = AABB(position.x - half, position.y, position.z - half, position.x + half, position.y + height, position.z + half)
            markerColor = value.color
            ghostDrawn = true
            return
        }
        val entity = ghostFor(value.preset) ?: return
        val minecraft = Minecraft.getInstance()
        val level = minecraft.level ?: return
        entity.setPos(position.x, position.y, position.z)
        entity.setOldPosAndRot()
        entity.setModelRotation(ModelEntity.yawRotation(if (dragging) defaultYaw() else yaw))
        entity.setModelScale(Vector3f(if (dragging) 1f else scale))
        val buffers = minecraft.renderBuffers().bufferSource()
        val light = LevelRenderer.getLightColor(level, BlockPos.containing(position.add(0.0, 0.5, 0.0)))
        minecraft.entityRenderDispatcher.render(
            entity, position.x - cameraPosition.x, position.y - cameraPosition.y, position.z - cameraPosition.z,
            0f, partialTick, poseStack, buffers, light,
        )
        buffers.endBatch()
        InstanceFlush.flushPending()
        markerBox = entity.boundingBox
        markerColor = GHOST_OUTLINE
        ghostDrawn = true
    }

    fun drawOutline(graphics: GuiGraphics) {
        if (!ghostDrawn) return
        ghostDrawn = false
        val box = markerBox ?: return
        UiPainter.strokes(
            graphics,
            GizmoGeometry.World.buildBoundsEdges(box).filter { edge -> edge.size >= 2 && edge.all { it.x.isFinite() && it.y.isFinite() } },
            1.2f,
            markerColor,
        )
        UiPainter.flush(graphics)
    }

    private const val GHOST_OUTLINE = 0xFF6BD68A.toInt()
}
