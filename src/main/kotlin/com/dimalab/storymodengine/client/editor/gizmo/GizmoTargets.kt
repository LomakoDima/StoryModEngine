package com.dimalab.storymodengine.client.editor.gizmo

import com.dimalab.storymodengine.common.actor.SmeActorEntity
import com.dimalab.storymodengine.common.editor.EditorActorTransformPacket
import com.dimalab.storymodengine.common.entity.custom.ModelEntity
import com.dimalab.storymodengine.common.model.gizmo.PropTransformPacket
import com.dimalab.storymodengine.common.network.Network
import net.minecraft.world.entity.Entity
import org.joml.Quaternionf
import org.joml.Vector3f

object GizmoTargets {

    fun accepts(entity: Entity): Boolean = entity is ModelEntity || entity is SmeActorEntity

    fun actorRotation(yaw: Float, pitch: Float): Quaternionf =
        Quaternionf().rotationYXZ(Math.toRadians(-yaw.toDouble()).toFloat(), Math.toRadians(pitch.toDouble()).toFloat(), 0f)

    fun actorAngles(rotation: Quaternionf): Pair<Float, Float> {
        val euler = rotation.getEulerAnglesYXZ(Vector3f())
        val yaw = -Math.toDegrees(euler.y.toDouble()).toFloat()
        val pitch = Math.toDegrees(euler.x.toDouble()).toFloat().coerceIn(-90f, 90f)
        return yaw to pitch
    }

    fun values(entity: Entity): GizmoTransformValues = when (entity) {
        is ModelEntity -> GizmoTransformValues(entity.position(), entity.modelRotation(), entity.modelScale())
        else -> GizmoTransformValues(entity.position(), actorRotation(entity.yRot, entity.xRot), Vector3f(1f))
    }

    fun apply(entity: Entity, values: GizmoTransformValues) {
        entity.setPos(values.translation.x, values.translation.y, values.translation.z)
        when (entity) {
            is ModelEntity -> {
                entity.setOldPosAndRot()
                entity.setModelRotation(values.rotation)
                entity.setModelScale(values.scale)
            }
            else -> {
                val (yaw, pitch) = actorAngles(values.rotation)
                entity.yRot = yaw
                entity.xRot = pitch
                entity.setOldPosAndRot()
            }
        }
    }

    fun send(entity: Entity, values: GizmoTransformValues) {
        val t = values.translation
        if (entity is ModelEntity) {
            Network.sendToServer(PropTransformPacket(entity.id, t.x, t.y, t.z, Quaternionf(values.rotation), Vector3f(values.scale)))
        } else {
            val (yaw, pitch) = actorAngles(values.rotation)
            Network.sendToServer(EditorActorTransformPacket(entity.id, t.x, t.y, t.z, yaw, pitch))
        }
    }
}
