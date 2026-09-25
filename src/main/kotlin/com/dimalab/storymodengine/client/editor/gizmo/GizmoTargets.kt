package com.dimalab.storymodengine.client.editor.gizmo

import com.dimalab.storymodengine.client.editor.history.EditorScene
import com.dimalab.storymodengine.client.editor.history.EntityPose
import com.dimalab.storymodengine.common.actor.SmeActorEntity
import com.dimalab.storymodengine.common.entity.custom.ModelEntity
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player
import org.joml.Quaternionf
import org.joml.Vector3f

object GizmoTargets {

    fun accepts(entity: Entity, host: Boolean = false): Boolean =
        entity is ModelEntity || entity is SmeActorEntity || (host && entity is LivingEntity && entity !is Player)

    fun actorRotation(yaw: Float, pitch: Float): Quaternionf = EditorScene.actorRotation(yaw, pitch)

    fun actorAngles(rotation: Quaternionf): Pair<Float, Float> = EditorScene.actorAngles(rotation)

    fun values(entity: Entity): GizmoTransformValues = values(EditorScene.pose(entity))

    fun values(pose: EntityPose): GizmoTransformValues = GizmoTransformValues(pose.position, Quaternionf(pose.rotation), Vector3f(pose.scale))

    fun pose(entity: Entity, values: GizmoTransformValues): EntityPose =
        EditorScene.withRotation(entity, EditorScene.pose(entity), values.translation, values.rotation, values.scale)

    fun apply(entity: Entity, values: GizmoTransformValues) {
        EditorScene.applyLocal(entity, pose(entity, values))
    }

    fun send(entity: Entity, values: GizmoTransformValues) {
        EditorScene.send(listOf(pose(entity, values)))
    }
}
