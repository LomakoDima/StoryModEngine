package com.dimalab.storymodengine.client.editor.history

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.viewport.EditorCamera
import com.dimalab.storymodengine.client.editor.viewport.EditorViewport
import com.dimalab.storymodengine.client.editor.viewport.EditorWorldOps
import com.dimalab.storymodengine.client.editor.viewport.PropPlacement
import com.dimalab.storymodengine.common.logging.EngineLog
import net.minecraft.world.entity.Entity
import net.minecraft.world.phys.Vec3
import org.joml.Quaternionf
import org.joml.Vector3f

enum class TransformPart(val title: String) { POSITION("позицию"), ROTATION("поворот"), SCALE("масштаб"), ALL("всё") }

object EditorClipboard {

    private var storeId: Int? = null

    var count by mutableStateOf(0)
        private set
    var transform by mutableStateOf<EntityPose?>(null)
        private set

    val canPaste: Boolean get() = storeId != null && count > 0

    fun copy(entities: List<Entity> = EditorWorldOps.selectedEntities(), announce: Boolean = true) {
        if (entities.isEmpty() || !EditorWorldOps.canEdit()) return
        val store = EditorRequests.newStore()
        storeId = store
        EditorScene.capture(entities.map { it.uuid }, store, false) { reply ->
            if (storeId == store) count = reply.uuids.size
            if (announce) EngineLog.channel("Editor").info("Скопировано объектов: {}", reply.uuids.size)
        }
    }

    fun cut(entities: List<Entity> = EditorWorldOps.selectedEntities()) {
        if (entities.isEmpty() || !EditorWorldOps.canEdit()) return
        copy(entities, announce = false)
        EditorWorldOps.delete(entities)
    }

    fun paste() {
        val store = storeId ?: return
        if (!EditorWorldOps.canEdit()) return
        EditorScene.restore(store, true, pastePoint(), true) { reply ->
            if (reply.uuids.isEmpty()) return@restore
            EditorHistory.push(ExistenceCommand("Вставка: ${reply.uuids.size}", reply.uuids, existsAfter = true))
            EditorScene.selectLater(reply.ids)
        }
    }

    fun pastePoint(): Vec3 {
        val (x, y) = EditorViewport.pointer()
        if (EditorViewport.contains(x, y)) PropPlacement.hitAt(x, y)?.let { return it }
        val (cx, cy) = EditorViewport.center()
        PropPlacement.hitAt(cx, cy)?.let { return it }
        val (eye, yaw, pitch) = EditorCamera.pose()
        return eye.add(Vec3.directionFromRotation(pitch, yaw).scale(4.0))
    }

    fun copyTransform(entity: Entity? = EditorWorldOps.selectedEntity()) {
        entity ?: return
        transform = EditorScene.pose(entity)
        EngineLog.channel("Editor").info("Трансформация скопирована: {}", EditorWorldOps.displayName(entity))
    }

    fun pasteTransform(part: TransformPart, entities: List<Entity> = EditorWorldOps.selectedEntities()) {
        val source = transform ?: return
        val changes = entities.map { entity ->
            val pose = EditorScene.pose(entity)
            val position = if (part == TransformPart.POSITION || part == TransformPart.ALL) source.position else pose.position
            val rotation = if (part == TransformPart.ROTATION || part == TransformPart.ALL) source.rotation else pose.rotation
            val scale = if (part == TransformPart.SCALE || part == TransformPart.ALL) source.scale else pose.scale
            entity to EditorScene.withRotation(entity, pose, position, rotation, scale)
        }
        EditorWorldOps.setPoses(changes, "Вставить ${part.title}")
    }

    fun resetRotation(entities: List<Entity> = EditorWorldOps.selectedEntities()) {
        val changes = entities.map { entity ->
            val pose = EditorScene.pose(entity)
            entity to EditorScene.withRotation(entity, pose, pose.position, Quaternionf(), pose.scale)
        }
        EditorWorldOps.setPoses(changes, "Сбросить поворот")
    }

    fun resetScale(entities: List<Entity> = EditorWorldOps.selectedEntities()) {
        val changes = entities.map { entity ->
            val pose = EditorScene.pose(entity)
            entity to EditorScene.withRotation(entity, pose, pose.position, pose.rotation, Vector3f(1f))
        }
        EditorWorldOps.setPoses(changes, "Сбросить масштаб")
    }
}
