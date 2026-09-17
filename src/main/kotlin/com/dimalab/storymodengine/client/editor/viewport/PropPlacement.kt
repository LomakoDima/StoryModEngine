package com.dimalab.storymodengine.client.editor.viewport

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.gizmo.GizmoGeometry
import com.dimalab.storymodengine.client.editor.gizmo.GizmoSnap
import com.dimalab.storymodengine.client.editor.gizmo.WorldToScreenProjector
import com.dimalab.storymodengine.client.model.gpu.InstanceFlush
import com.dimalab.storymodengine.client.ui.render.UiPainter
import com.dimalab.storymodengine.common.entity.custom.ModelEntity
import com.mojang.blaze3d.vertex.PoseStack
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.LevelRenderer
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.world.level.ClipContext
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec3
import org.joml.Vector3f
import kotlin.math.round

object PropPlacement {

    private const val REACH = 160.0
    private const val DRAG_TIMEOUT_NANOS = 150_000_000L

    var model by mutableStateOf<String?>(null)
        private set

    var yaw = 0f
        private set
    var scale = 1f
        private set

    private var ghost: ModelEntity? = null
    private var ghostModel: String? = null
    private var ghostPosition: Vec3? = null
    private var ghostDrawn = false

    private var dragModel: String? = null
    private var dragX = 0f
    private var dragY = 0f
    private var dragSeenAt = 0L

    val active: Boolean get() = model != null

    fun begin(name: String) {
        model = name
        val player = Minecraft.getInstance().player
        if (player != null) yaw = player.yRot + 180f
    }

    fun cancel() {
        model = null
        ghostPosition = null
    }

    fun rotate(delta: Double, fine: Boolean) {
        val step = if (fine) 5f else 15f
        yaw += if (delta > 0) step else -step
    }

    fun rescale(up: Boolean) {
        scale = (scale * if (up) 1.1f else 0.9f).coerceIn(ModelEntity.MIN_SCALE, ModelEntity.MAX_SCALE)
    }

    fun dragOver(name: String, x: Float, y: Float) {
        dragModel = name
        dragX = x
        dragY = y
        dragSeenAt = System.nanoTime()
    }

    fun drop(name: String, x: Float, y: Float): Boolean {
        dragModel = null
        val position = hitAt(x, y) ?: return false
        val player = Minecraft.getInstance().player
        val dropYaw = if (player != null) player.yRot + 180f else 0f
        EditorWorldOps.spawnProp(name, position, ModelEntity.yawRotation(dropYaw), Vector3f(1f), select = true)
        return true
    }

    fun place(series: Boolean) {
        val name = model ?: return
        val position = ghostPosition ?: return
        EditorWorldOps.spawnProp(name, position, ModelEntity.yawRotation(yaw), Vector3f(scale), select = !series)
        if (!series) cancel()
    }

    private fun currentPreview(): Pair<String, Vec3>? {
        val now = System.nanoTime()
        val dragging = dragModel?.takeIf { now - dragSeenAt < DRAG_TIMEOUT_NANOS }
        if (dragging != null) {
            val position = hitAt(dragX, dragY) ?: return null
            return dragging to position
        }
        val name = model ?: return null
        if (EditorCamera.flying) return ghostPosition?.let { name to it }
        val (x, y) = EditorViewport.pointer()
        if (!EditorViewport.contains(x, y)) return ghostPosition?.let { name to it }
        val position = hitAt(x, y)
        ghostPosition = position
        return position?.let { name to it }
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
        val (name, position) = currentPreview() ?: return
        val entity = ghostFor(name) ?: return
        val minecraft = Minecraft.getInstance()
        val level = minecraft.level ?: return
        val dragging = dragModel != null && name == dragModel
        entity.setPos(position.x, position.y, position.z)
        entity.setOldPosAndRot()
        entity.setModelRotation(ModelEntity.yawRotation(if (dragging) (minecraft.player?.yRot ?: 0f) + 180f else yaw))
        entity.setModelScale(Vector3f(if (dragging) 1f else scale))
        val buffers = minecraft.renderBuffers().bufferSource()
        val light = LevelRenderer.getLightColor(level, BlockPos.containing(position.add(0.0, 0.5, 0.0)))
        minecraft.entityRenderDispatcher.render(
            entity, position.x - cameraPosition.x, position.y - cameraPosition.y, position.z - cameraPosition.z,
            0f, partialTick, poseStack, buffers, light,
        )
        buffers.endBatch()
        InstanceFlush.flushPending()
        ghostDrawn = true
    }

    fun drawOutline(graphics: GuiGraphics) {
        if (!ghostDrawn) return
        ghostDrawn = false
        val entity = ghost ?: return
        for (edge in GizmoGeometry.buildBoundsEdges(entity.boundingBox)) {
            if (edge.size >= 2 && edge.all { it.x.isFinite() && it.y.isFinite() }) {
                UiPainter.polyline(graphics, edge, 1.2f, GHOST_OUTLINE)
            }
        }
        UiPainter.flush(graphics)
    }

    private const val GHOST_OUTLINE = 0xFF6BD68A.toInt()
}
