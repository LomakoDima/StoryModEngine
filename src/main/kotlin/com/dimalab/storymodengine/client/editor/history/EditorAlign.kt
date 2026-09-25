package com.dimalab.storymodengine.client.editor.history

import com.dimalab.storymodengine.client.editor.viewport.EditorWorldOps
import net.minecraft.client.Minecraft
import net.minecraft.core.Direction
import net.minecraft.world.entity.Entity
import net.minecraft.world.level.ClipContext
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec3
import kotlin.math.min

enum class AlignEdge(val title: String) { MIN("по минимуму"), CENTER("по центру"), MAX("по максимуму") }

object EditorAlign {

    private const val DROP_DEPTH = 64.0

    private fun axisName(axis: Direction.Axis): String = axis.name

    private fun AABB.edge(axis: Direction.Axis, edge: AlignEdge): Double = when (edge) {
        AlignEdge.MIN -> min(axis)
        AlignEdge.MAX -> max(axis)
        AlignEdge.CENTER -> (min(axis) + max(axis)) / 2.0
    }

    private fun Vec3.plus(axis: Direction.Axis, amount: Double): Vec3 = when (axis) {
        Direction.Axis.X -> add(amount, 0.0, 0.0)
        Direction.Axis.Y -> add(0.0, amount, 0.0)
        Direction.Axis.Z -> add(0.0, 0.0, amount)
    }

    fun dropToGround(entities: List<Entity> = EditorWorldOps.selectedEntities()) {
        val minecraft = Minecraft.getInstance()
        val level = minecraft.level ?: return
        val player = minecraft.player ?: return
        val changes = ArrayList<Pair<Entity, EntityPose>>()
        for (entity in entities) {
            val box = entity.boundingBox
            val center = box.center
            val start = Vec3(center.x, min(center.y, box.minY + 1.0), center.z)
            val end = Vec3(center.x, box.minY - DROP_DEPTH, center.z)
            val hit = level.clip(ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player))
            if (hit.type == HitResult.Type.MISS) continue
            val drop = hit.location.y - box.minY
            if (kotlin.math.abs(drop) < 1e-4) continue
            val pose = EditorScene.pose(entity)
            changes += entity to pose.copy(position = pose.position.add(0.0, drop, 0.0))
        }
        EditorWorldOps.setPoses(changes, if (changes.size == 1) "На землю: ${EditorWorldOps.displayName(changes[0].first)}" else "На землю: ${changes.size} объектов")
    }

    fun align(axis: Direction.Axis, edge: AlignEdge, entities: List<Entity> = EditorWorldOps.selectedEntities()) {
        if (entities.size < 2) return
        val reference = entities.last()
        val target = reference.boundingBox.edge(axis, edge)
        val changes = entities.dropLast(1).map { entity ->
            val shift = target - entity.boundingBox.edge(axis, edge)
            val pose = EditorScene.pose(entity)
            entity to pose.copy(position = pose.position.plus(axis, shift))
        }
        EditorWorldOps.setPoses(changes, "Выравнивание ${axisName(axis)} ${edge.title}")
    }

    fun distribute(axis: Direction.Axis, entities: List<Entity> = EditorWorldOps.selectedEntities()) {
        if (entities.size < 3) return
        val sorted = entities.sortedBy { it.boundingBox.edge(axis, AlignEdge.CENTER) }
        val first = sorted.first().boundingBox.edge(axis, AlignEdge.CENTER)
        val last = sorted.last().boundingBox.edge(axis, AlignEdge.CENTER)
        val step = (last - first) / (sorted.size - 1)
        val changes = sorted.mapIndexed { index, entity ->
            val shift = first + step * index - entity.boundingBox.edge(axis, AlignEdge.CENTER)
            val pose = EditorScene.pose(entity)
            entity to pose.copy(position = pose.position.plus(axis, shift))
        }
        EditorWorldOps.setPoses(changes, "Распределение по ${axisName(axis)}")
    }
}
