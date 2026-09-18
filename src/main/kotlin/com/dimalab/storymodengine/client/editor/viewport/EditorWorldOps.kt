package com.dimalab.storymodengine.client.editor.viewport

import com.dimalab.storymodengine.client.editor.EditorSelection
import com.dimalab.storymodengine.common.editor.EditorDeleteEntityPacket
import com.dimalab.storymodengine.common.editor.EditorMoveEntityPacket
import com.dimalab.storymodengine.common.editor.EditorPermissions
import com.dimalab.storymodengine.common.editor.EditorSpawnPropPacket
import com.dimalab.storymodengine.common.entity.custom.ModelEntity
import com.dimalab.storymodengine.common.logging.EngineLog
import com.dimalab.storymodengine.common.model.gizmo.PropTransformPacket
import com.dimalab.storymodengine.common.network.Network
import net.minecraft.client.Minecraft
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.phys.Vec3
import org.joml.Quaternionf
import org.joml.Vector3f

object EditorWorldOps {

    fun canEdit(): Boolean {
        val player = Minecraft.getInstance().player ?: return false
        return player.hasPermissions(EditorPermissions.LEVEL)
    }

    private fun requireEdit(action: String): Boolean {
        if (canEdit()) return true
        EngineLog.channel("Editor").warn("Нужны права оператора, чтобы {}", action)
        return false
    }

    fun selectedEntity(): Entity? {
        val id = EditorSelection.entityId ?: return null
        return Minecraft.getInstance().level?.getEntity(id)
    }

    fun spawnProp(model: String, position: Vec3, rotation: Quaternionf, scale: Vector3f, select: Boolean) {
        if (!requireEdit("ставить пропы")) return
        Network.sendToServer(EditorSpawnPropPacket(model, position.x, position.y, position.z, Quaternionf(rotation), Vector3f(scale), select))
    }

    @JvmStatic
    fun onSpawned(entityId: Int, model: String, select: Boolean) {
        EngineLog.channel("Editor").success("Проп «{}» размещён", model)
        if (select) {
            EditorSelection.entityId = entityId
        }
    }

    fun delete(entity: Entity? = selectedEntity()) {
        if (entity == null || entity is Player) return
        if (!requireEdit("удалять объекты")) return
        Network.sendToServer(EditorDeleteEntityPacket(entity.id))
        if (EditorSelection.entityId == entity.id) {
            EditorSelection.entityId = null
        }
    }

    fun duplicate(entity: Entity? = selectedEntity()) {
        if (entity is com.dimalab.storymodengine.common.actor.SmeActorEntity) {
            if (!requireEdit("дублировать объекты")) return
            val offset = entity.position().add(1.0, 0.0, 0.0)
            Network.sendToServer(com.dimalab.storymodengine.common.editor.EditorSpawnActorPacket(entity.kind().id(), "", entity.props(), offset.x, offset.y, offset.z, entity.yRot, true))
            return
        }
        val prop = entity as? ModelEntity ?: return
        val offset = prop.position().add(1.0, 0.0, 0.0)
        spawnProp(prop.modelName(), offset, prop.modelRotation(), prop.modelScale(), select = true)
    }

    fun spawnActor(category: String, preset: String, position: Vec3, yaw: Float, select: Boolean) {
        if (!requireEdit("размещать объекты")) return
        Network.sendToServer(com.dimalab.storymodengine.common.editor.EditorSpawnActorPacket(category, preset, net.minecraft.nbt.CompoundTag(), position.x, position.y, position.z, yaw, select))
    }

    fun rename(entity: Entity, name: String) {
        if (entity is Player) return
        if (!requireEdit("переименовывать объекты")) return
        Network.sendToServer(com.dimalab.storymodengine.common.editor.EditorRenameEntityPacket(entity.id, name))
    }

    fun setActorProps(actor: com.dimalab.storymodengine.common.actor.SmeActorEntity, props: net.minecraft.nbt.CompoundTag) {
        if (!requireEdit("менять свойства актёров")) return
        Network.sendToServer(com.dimalab.storymodengine.common.editor.EditorActorPropsPacket(actor.id, props))
    }

    fun setActorTransform(actor: com.dimalab.storymodengine.common.actor.SmeActorEntity, position: Vec3, yaw: Float, pitch: Float) {
        if (!requireEdit("перемещать объекты")) return
        actor.setPos(position.x, position.y, position.z)
        actor.yRot = yaw
        actor.xRot = pitch
        actor.setOldPosAndRot()
        Network.sendToServer(com.dimalab.storymodengine.common.editor.EditorActorTransformPacket(actor.id, position.x, position.y, position.z, yaw, pitch))
    }

    fun setPropTransform(prop: ModelEntity, position: Vec3, rotation: Quaternionf, scale: Vector3f) {
        if (!requireEdit("менять трансформацию")) return
        prop.setPos(position.x, position.y, position.z)
        prop.setOldPosAndRot()
        prop.setModelRotation(rotation)
        prop.setModelScale(scale)
        Network.sendToServer(PropTransformPacket(prop.id, position.x, position.y, position.z, Quaternionf(rotation), Vector3f(scale)))
    }

    fun moveEntity(entity: Entity, position: Vec3, yaw: Float) {
        if (entity is Player) return
        if (!requireEdit("перемещать объекты")) return
        Network.sendToServer(EditorMoveEntityPacket(entity.id, position.x, position.y, position.z, yaw))
    }
}
