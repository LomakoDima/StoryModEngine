package com.dimalab.storymodengine.client.editor.history

import com.dimalab.storymodengine.client.editor.EditorSelection
import com.dimalab.storymodengine.common.actor.SmeActorEntity
import com.dimalab.storymodengine.common.editor.scene.EditorCapturePacket
import com.dimalab.storymodengine.common.editor.scene.EditorDeletePacket
import com.dimalab.storymodengine.common.editor.scene.EditorEditPacket
import com.dimalab.storymodengine.common.editor.scene.EditorRestorePacket
import com.dimalab.storymodengine.common.editor.scene.EditorTransformBatchPacket
import com.dimalab.storymodengine.common.editor.scene.EditorTransformEntry
import com.dimalab.storymodengine.common.editor.scene.EditorUploadPacket
import com.dimalab.storymodengine.common.entity.custom.ModelEntity
import com.dimalab.storymodengine.common.network.Network
import net.minecraft.client.Minecraft
import net.minecraft.nbt.CompoundTag
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.phys.Vec3
import org.joml.Quaternionf
import org.joml.Vector3f
import java.util.UUID

class EditorReply(val uuids: List<UUID>, val ids: List<Int>, val data: List<CompoundTag>)

object EditorRequests {

    private var nextRequest = 1
    private var nextStore = (System.nanoTime() and 0xFFFFF).toInt() + 1
    private val pending = HashMap<Int, (EditorReply) -> Unit>()

    fun request(callback: (EditorReply) -> Unit): Int {
        val id = nextRequest++
        pending[id] = callback
        return id
    }

    fun newStore(): Int = nextStore++

    @JvmStatic
    fun complete(requestId: Int, uuids: List<UUID>, ids: List<Int>, data: List<CompoundTag>) {
        val callback = pending.remove(requestId) ?: return
        callback(EditorReply(uuids, ids, data))
    }
}

data class EntityPose(val uuid: UUID, val position: Vec3, val yaw: Float, val pitch: Float, val rotation: Quaternionf, val scale: Vector3f) {

    fun same(other: EntityPose): Boolean =
        position.distanceToSqr(other.position) < 1e-8 &&
            rotation.equals(other.rotation, 1e-5f) &&
            scale.equals(other.scale, 1e-5f) &&
            kotlin.math.abs(yaw - other.yaw) < 1e-3f &&
            kotlin.math.abs(pitch - other.pitch) < 1e-3f
}

object EditorScene {

    private const val BATCH = 96

    fun find(uuid: UUID): Entity? {
        val level = Minecraft.getInstance().level ?: return null
        return level.entitiesForRendering().firstOrNull { it.uuid == uuid && it.isAlive }
    }

    fun findAll(uuids: Collection<UUID>): List<Entity> {
        val level = Minecraft.getInstance().level ?: return emptyList()
        val wanted = uuids.toHashSet()
        return level.entitiesForRendering().filter { it.isAlive && it.uuid in wanted }
    }

    fun actorRotation(yaw: Float, pitch: Float): Quaternionf =
        Quaternionf().rotationYXZ(Math.toRadians(-yaw.toDouble()).toFloat(), Math.toRadians(pitch.toDouble()).toFloat(), 0f)

    fun actorAngles(rotation: Quaternionf): Pair<Float, Float> {
        val euler = rotation.getEulerAnglesYXZ(Vector3f())
        val yaw = -Math.toDegrees(euler.y.toDouble()).toFloat()
        val pitch = Math.toDegrees(euler.x.toDouble()).toFloat().coerceIn(-90f, 90f)
        return yaw to pitch
    }

    fun pose(entity: Entity): EntityPose = when (entity) {
        is ModelEntity -> EntityPose(entity.uuid, entity.position(), entity.yRot, entity.xRot, Quaternionf(entity.modelRotation()), Vector3f(entity.modelScale()))
        is SmeActorEntity -> EntityPose(entity.uuid, entity.position(), entity.yRot, entity.xRot, actorRotation(entity.yRot, entity.xRot), Vector3f(1f))
        else -> EntityPose(entity.uuid, entity.position(), entity.yRot, 0f, actorRotation(entity.yRot, 0f), Vector3f(1f))
    }

    fun withRotation(entity: Entity, pose: EntityPose, position: Vec3, rotation: Quaternionf, scale: Vector3f): EntityPose = when (entity) {
        is ModelEntity -> pose.copy(position = position, rotation = Quaternionf(rotation).normalize(), scale = Vector3f(scale))
        is SmeActorEntity -> {
            val (yaw, pitch) = actorAngles(rotation)
            pose.copy(position = position, yaw = yaw, pitch = pitch, rotation = actorRotation(yaw, pitch))
        }
        else -> {
            val (yaw, _) = actorAngles(rotation)
            pose.copy(position = position, yaw = yaw, rotation = actorRotation(yaw, 0f))
        }
    }

    fun applyLocal(entity: Entity, pose: EntityPose) {
        entity.setPos(pose.position.x, pose.position.y, pose.position.z)
        when (entity) {
            is ModelEntity -> {
                entity.setModelRotation(pose.rotation)
                entity.setModelScale(pose.scale)
            }
            is SmeActorEntity -> {
                entity.yRot = pose.yaw
                entity.xRot = pose.pitch
            }
            else -> {
                entity.yRot = pose.yaw
                if (entity is LivingEntity) {
                    entity.yHeadRot = pose.yaw
                    entity.yBodyRot = pose.yaw
                }
            }
        }
        entity.setOldPosAndRot()
    }

    fun send(poses: List<EntityPose>) {
        for (chunk in poses.chunked(BATCH)) {
            Network.sendToServer(EditorTransformBatchPacket(chunk.map {
                EditorTransformEntry(it.uuid, it.position.x, it.position.y, it.position.z, it.yaw, it.pitch, Quaternionf(it.rotation), Vector3f(it.scale))
            }))
        }
    }

    fun setPoses(poses: List<EntityPose>) {
        val byUuid = findAll(poses.map { it.uuid }).associateBy { it.uuid }
        for (pose in poses) byUuid[pose.uuid]?.let { applyLocal(it, pose) }
        send(poses)
    }

    fun delete(uuids: List<UUID>, storeId: Int, then: (EditorReply) -> Unit = {}) {
        if (uuids.isEmpty()) return
        val ids = findAll(uuids).map { it.id }
        EditorSelection.remove(ids)
        Network.sendToServer(EditorDeletePacket(EditorRequests.request(then), storeId, ArrayList(uuids)))
    }

    fun capture(uuids: List<UUID>, storeId: Int, returnData: Boolean, then: (EditorReply) -> Unit = {}) {
        if (uuids.isEmpty()) return
        Network.sendToServer(EditorCapturePacket(EditorRequests.request(then), storeId, ArrayList(uuids), returnData))
    }

    fun upload(storeId: Int, tags: List<CompoundTag>) {
        tags.forEachIndexed { index, tag -> Network.sendToServer(EditorUploadPacket(storeId, index, tag)) }
    }

    fun restore(storeId: Int, newUuids: Boolean, offset: Vec3, absolute: Boolean, then: (EditorReply) -> Unit = {}) {
        Network.sendToServer(EditorRestorePacket(EditorRequests.request(then), storeId, newUuids, offset.x, offset.y, offset.z, absolute))
    }

    fun rename(uuid: UUID, name: String) {
        Network.sendToServer(EditorEditPacket(uuid, true, name, CompoundTag()))
    }

    fun setProps(uuid: UUID, props: CompoundTag) {
        Network.sendToServer(EditorEditPacket(uuid, false, "", props.copy()))
    }

    fun nameOf(entity: Entity): String = when (entity) {
        is SmeActorEntity -> entity.actorName()
        else -> entity.customName?.string ?: ""
    }

    fun selectLater(ids: List<Int>) {
        if (ids.isNotEmpty()) EditorSelection.set(ids)
    }
}

class TransformCommand(
    override val title: String,
    private val before: List<EntityPose>,
    private var after: List<EntityPose>,
    override val mergeKey: String? = null,
) : EditorCommand {

    override val icon: String get() = "move"

    override fun undo() = EditorScene.setPoses(before)

    override fun redo() = EditorScene.setPoses(after)

    override fun merge(next: EditorCommand): Boolean {
        if (next !is TransformCommand) return false
        after = next.after
        return true
    }
}

class ExistenceCommand(
    override val title: String,
    private val uuids: List<UUID>,
    private val existsAfter: Boolean,
    private val storeId: Int = EditorRequests.newStore(),
) : EditorCommand {

    override val icon: String get() = if (existsAfter) "add_prop" else "delete"

    private fun remove() = EditorScene.delete(uuids, storeId)

    private fun bringBack() = EditorScene.restore(storeId, false, Vec3.ZERO, false) { reply -> EditorScene.selectLater(reply.ids) }

    override fun undo() = if (existsAfter) remove() else bringBack()

    override fun redo() = if (existsAfter) bringBack() else remove()
}

class RenameCommand(private val uuid: UUID, private val before: String, private var after: String) : EditorCommand {

    override val title: String get() = "Переименование: $after"
    override val icon: String get() = "properties"
    override val mergeKey: String get() = "rename:$uuid"

    override fun undo() = EditorScene.rename(uuid, before)

    override fun redo() = EditorScene.rename(uuid, after)

    override fun merge(next: EditorCommand): Boolean {
        if (next !is RenameCommand) return false
        after = next.after
        return true
    }
}

class PropsCommand(private val uuid: UUID, private val label: String, private val before: CompoundTag, private var after: CompoundTag) : EditorCommand {

    override val title: String get() = "Свойства: $label"
    override val icon: String get() = "properties"
    override val mergeKey: String get() = "props:$uuid"

    override fun undo() = EditorScene.setProps(uuid, before)

    override fun redo() = EditorScene.setProps(uuid, after)

    override fun merge(next: EditorCommand): Boolean {
        if (next !is PropsCommand) return false
        after = next.after
        return true
    }
}
