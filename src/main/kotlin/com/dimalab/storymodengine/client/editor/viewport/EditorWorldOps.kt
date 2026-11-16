package com.dimalab.storymodengine.client.editor.viewport

import com.dimalab.storymodengine.client.editor.EditorSelection
import com.dimalab.storymodengine.client.editor.history.EditorHistory
import com.dimalab.storymodengine.client.editor.history.EditorRequests
import com.dimalab.storymodengine.client.editor.history.EditorScene
import com.dimalab.storymodengine.client.editor.history.EntityPose
import com.dimalab.storymodengine.client.editor.history.ExistenceCommand
import com.dimalab.storymodengine.client.editor.history.PropsCommand
import com.dimalab.storymodengine.client.editor.history.RenameCommand
import com.dimalab.storymodengine.client.editor.history.TransformCommand
import com.dimalab.storymodengine.common.actor.SmeActorEntity
import com.dimalab.storymodengine.common.editor.EditorPermissions
import com.dimalab.storymodengine.common.editor.EditorSpawnActorPacket
import com.dimalab.storymodengine.common.editor.EditorSpawnPropPacket
import com.dimalab.storymodengine.common.entity.custom.ModelEntity
import com.dimalab.storymodengine.common.logging.EngineLog
import com.dimalab.storymodengine.common.network.Network
import net.minecraft.client.Minecraft
import net.minecraft.nbt.CompoundTag
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.phys.Vec3
import org.joml.Quaternionf
import org.joml.Vector3f
import java.util.UUID

object EditorWorldOps {

    fun canEdit(): Boolean {
        val player = Minecraft.getInstance().player ?: return false
        return player.hasPermissions(EditorPermissions.LEVEL)
    }

    private fun requireEdit(action: String): Boolean {
        if (canEdit()) return true
        EngineLog.channel("Editor").warn("Operator permission required to {}", action)
        return false
    }

    fun selectedEntity(): Entity? {
        val id = EditorSelection.entityId ?: return null
        return Minecraft.getInstance().level?.getEntity(id)
    }

    fun selectedEntities(): List<Entity> = EditorSelection.entities().filter { it !is Player }

    fun spawnProp(model: String, position: Vec3, rotation: Quaternionf, scale: Vector3f, select: Boolean) {
        if (!requireEdit("ставить пропы")) return
        Network.sendToServer(EditorSpawnPropPacket(model, position.x, position.y, position.z, Quaternionf(rotation), Vector3f(scale), select))
    }

    @JvmStatic
    fun onSpawned(entityId: Int, uuid: UUID, model: String, select: Boolean) {
        EngineLog.channel("Editor").success("Placed: '{}'", model)
        EditorHistory.push(ExistenceCommand("Размещение: $model", listOf(uuid), existsAfter = true))
        if (select) {
            EditorSelection.entityId = entityId
        }
    }

    fun delete(entities: List<Entity> = selectedEntities()) {
        val targets = entities.filter { it !is Player }
        if (targets.isEmpty()) return
        if (!requireEdit("удалять объекты")) return
        val storeId = EditorRequests.newStore()
        val title = if (targets.size == 1) "Удаление: ${displayName(targets[0])}" else "Удаление: ${targets.size} объектов"
        EditorScene.delete(targets.map { it.uuid }, storeId) { reply ->
            if (reply.uuids.isNotEmpty()) EditorHistory.push(ExistenceCommand(title, reply.uuids, existsAfter = false, storeId = storeId))
        }
    }

    fun delete(entity: Entity?) {
        if (entity != null) delete(listOf(entity))
    }

    fun duplicate(entities: List<Entity> = selectedEntities(), offset: Vec3 = Vec3(1.0, 0.0, 0.0)) {
        val targets = entities.filter { it !is Player }
        if (targets.isEmpty()) return
        if (!requireEdit("дублировать объекты")) return
        val storeId = EditorRequests.newStore()
        EditorScene.capture(targets.map { it.uuid }, storeId, false)
        EditorScene.restore(storeId, true, offset, false) { reply ->
            if (reply.uuids.isEmpty()) return@restore
            EditorHistory.push(ExistenceCommand("Дублирование: ${reply.uuids.size}", reply.uuids, existsAfter = true))
            EditorScene.selectLater(reply.ids)
        }
    }

    fun duplicate(entity: Entity?) {
        if (entity != null) duplicate(listOf(entity))
    }

    fun spawnActor(category: String, preset: String, position: Vec3, yaw: Float, select: Boolean, props: CompoundTag = CompoundTag()) {
        if (!requireEdit("размещать объекты")) return
        Network.sendToServer(EditorSpawnActorPacket(category, preset, props, position.x, position.y, position.z, yaw, select))
    }

    fun rename(entity: Entity, name: String) {
        if (entity is Player) return
        if (!requireEdit("переименовывать объекты")) return
        val before = EditorScene.nameOf(entity)
        if (before == name) return
        EditorScene.rename(entity.uuid, name)
        EditorHistory.push(RenameCommand(entity.uuid, before, name))
    }

    fun setActorProps(actor: SmeActorEntity, props: CompoundTag) {
        if (!requireEdit("менять свойства актёров")) return
        val before = actor.props().copy()
        EditorScene.setProps(actor.uuid, props)
        EditorHistory.push(PropsCommand(actor.uuid, displayName(actor), before, props.copy()))
    }

    fun setPose(entity: Entity, pose: EntityPose, title: String = "Трансформация: ${displayName(entity)}") {
        if (entity is Player) return
        if (!requireEdit("менять трансформацию")) return
        val before = EditorScene.pose(entity)
        if (before.same(pose)) return
        EditorScene.applyLocal(entity, pose)
        EditorScene.send(listOf(pose))
        EditorHistory.push(TransformCommand(title, listOf(before), listOf(pose), mergeKey = "pose:${entity.uuid}"))
    }

    fun setPoses(changes: List<Pair<Entity, EntityPose>>, title: String) {
        if (changes.isEmpty()) return
        if (!requireEdit("менять трансформацию")) return
        val before = changes.map { EditorScene.pose(it.first) }
        val after = changes.map { it.second }
        if (before.zip(after).all { (a, b) -> a.same(b) }) return
        for ((entity, pose) in changes) EditorScene.applyLocal(entity, pose)
        EditorScene.send(after)
        EditorHistory.breakMerge()
        EditorHistory.push(TransformCommand(title, before, after))
    }

    fun recordPoses(title: String, before: List<EntityPose>, after: List<EntityPose>) {
        if (before.zip(after).all { (a, b) -> a.same(b) }) return
        EditorHistory.breakMerge()
        EditorHistory.push(TransformCommand(title, before, after))
    }

    fun setPropTransform(prop: ModelEntity, position: Vec3, rotation: Quaternionf, scale: Vector3f) {
        setPose(prop, EditorScene.pose(prop).copy(position = position, rotation = Quaternionf(rotation), scale = Vector3f(scale)))
    }

    fun setActorTransform(actor: SmeActorEntity, position: Vec3, yaw: Float, pitch: Float) {
        setPose(actor, EditorScene.pose(actor).copy(position = position, yaw = yaw, pitch = pitch, rotation = EditorScene.actorRotation(yaw, pitch)))
    }

    fun moveEntity(entity: Entity, position: Vec3, yaw: Float) {
        setPose(entity, EditorScene.pose(entity).copy(position = position, yaw = yaw, rotation = EditorScene.actorRotation(yaw, 0f)))
    }

    fun displayName(entity: Entity): String = com.dimalab.storymodengine.client.editor.panels.outlinerName(entity)
}
