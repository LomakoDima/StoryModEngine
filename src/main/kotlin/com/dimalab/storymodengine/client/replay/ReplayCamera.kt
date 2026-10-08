package com.dimalab.storymodengine.client.replay

import com.dimalab.storymodengine.api.math.Angles
import com.dimalab.storymodengine.client.cinematic.ClientCutscenePlayer
import com.dimalab.storymodengine.common.cinematic.state.CameraState
import com.dimalab.storymodengine.common.replay.TakeActor
import com.dimalab.storymodengine.common.replay.TakeModel
import net.minecraft.client.Minecraft
import net.minecraft.client.player.Input
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.phys.Vec3
import org.joml.Vector3f
import kotlin.math.cos
import kotlin.math.sin

enum class ViewMode(val title: String) {
    GAMEPLAY("от лица игрока"),
    THIRD("третье лицо"),
    DRONE_FOLLOW("дрон: следует"),
    DRONE_ATTACH("дрон: прикреплён"),
    DRONE_FREE("дрон: свободный"),
}

object ReplayCamera {

    private const val SPEED = 6.0
    private const val SPRINT = 3.0
    private const val MIN_DISTANCE = 1.5
    private const val MAX_DISTANCE = 24.0

    var mode = ViewMode.THIRD
        private set
    var focus = -1
        private set

    private var position: Vec3? = null
    private var yaw = 0f
    private var pitch = 0f
    private var distance = 4.5
    private var followOffset = Vec3(0.0, 2.0, -4.0)
    private var attachOffset = Vec3(0.8, 1.8, -3.0)
    private var forward = 0f
    private var strafe = 0f
    private var vertical = 0f
    private var sprint = false
    private var lastFrame = 0L
    private var pendingSync = true

    fun reset(model: TakeModel?) {
        mode = ViewMode.THIRD
        focus = model?.let { CameraOperator.mainActor(it)?.id } ?: -1
        position = null
        distance = 4.5
        pendingSync = true
        lastFrame = 0L
    }

    fun nextMode() {
        mode = ViewMode.entries[(mode.ordinal + 1) % ViewMode.entries.size]
        pendingSync = true
    }

    fun nextTarget(model: TakeModel, tick: Int) {
        val alive = model.actors.filter { it.alive(tick) }
        if (alive.isEmpty()) return
        val index = alive.indexOfFirst { it.id == focus }
        focus = alive[(index + 1).mod(alive.size)].id
        pendingSync = true
    }

    fun focusLabel(model: TakeModel?): String? = model?.actor(focus)?.label

    fun captureInput(input: Input) {
        forward = input.forwardImpulse
        strafe = input.leftImpulse
        vertical = (if (input.jumping) 1f else 0f) - (if (input.shiftKeyDown) 1f else 0f)
        sprint = Minecraft.getInstance().options.keySprint.isDown
        input.forwardImpulse = 0f
        input.leftImpulse = 0f
        input.jumping = false
        input.shiftKeyDown = false
        input.up = false
        input.down = false
        input.left = false
        input.right = false
    }

    fun end() {
        position = null
        lastFrame = 0L
        forward = 0f
        strafe = 0f
        vertical = 0f
        if (ClientCutscenePlayer.editorViewActive()) ClientCutscenePlayer.editorViewEnd()
    }

    fun frame(playback: TakePlayback, partialTick: Float) {
        val model = playback.model ?: return
        val minecraft = Minecraft.getInstance()
        val level = minecraft.level ?: return
        val player = minecraft.player ?: return
        val actor = model.actor(focus) ?: CameraOperator.mainActor(model)?.also { focus = it.id } ?: return
        val entity = playback.puppetOf(actor.id)
        val now = System.nanoTime()
        val dt = if (lastFrame == 0L) 0.016 else ((now - lastFrame) / 1e9).coerceIn(0.0, 0.1)
        lastFrame = now
        val target = entity?.getPosition(partialTick)?.add(0.0, CameraOperator.eyeHeight(actor), 0.0)
        val previous = position ?: target?.add(0.0, 1.0, -4.0) ?: return
        if (pendingSync) {
            sync(previous, target, entity, player)
            pendingSync = false
        }
        val speed = SPEED * (if (sprint) SPRINT else 1.0) * dt
        when (mode) {
            ViewMode.GAMEPLAY -> {
                if (entity == null) return
                val eye = entity.getEyePosition(partialTick)
                position = eye
                yaw = entity.getViewYRot(partialTick)
                pitch = entity.getViewXRot(partialTick)
            }
            ViewMode.THIRD -> {
                if (target == null) return
                distance = (distance - forward * speed * 1.5).coerceIn(MIN_DISTANCE, MAX_DISTANCE)
                yaw = player.yRot
                pitch = player.xRot.coerceIn(-70f, 85f)
                val desired = target.subtract(direction(yaw, pitch).scale(distance))
                position = unblocked(level, target, desired)
            }
            ViewMode.DRONE_FOLLOW -> {
                if (target == null) return
                followOffset = followOffset.add(move(yaw, speed))
                position = unblocked(level, target, target.add(followOffset))
                val look = CameraOperator.look(position!!, target)
                yaw = look[0]
                pitch = look[1]
            }
            ViewMode.DRONE_ATTACH -> {
                if (entity == null || target == null) return
                val body = (entity as? LivingEntity)?.let { lerpAngle(partialTick, it.yBodyRotO, it.yBodyRot) } ?: entity.getViewYRot(partialTick)
                val step = move(player.yRot, speed)
                attachOffset = attachOffset.add(rotate(step, -body))
                yaw = player.yRot
                pitch = player.xRot
                position = unblocked(level, target, target.add(rotate(attachOffset, body)))
            }
            ViewMode.DRONE_FREE -> {
                yaw = player.yRot
                pitch = player.xRot
                val look = direction(yaw, pitch)
                val right = Vec3(-cos(Math.toRadians(yaw.toDouble())), 0.0, -sin(Math.toRadians(yaw.toDouble())))
                position = previous.add(look.scale(forward * speed)).add(right.scale(-strafe * speed)).add(0.0, vertical * speed, 0.0)
            }
        }
        val at = position ?: return
        ClientCutscenePlayer.editorView(
            CameraState(Vector3f(at.x.toFloat(), at.y.toFloat(), at.z.toFloat()), Angles.fromYawPitch(yaw, pitch), 70f, 0f),
        )
    }

    private fun sync(from: Vec3, target: Vec3?, entity: Entity?, player: net.minecraft.client.player.LocalPlayer) {
        val look = if (target != null) CameraOperator.look(from, target) else floatArrayOf(yaw, pitch)
        yaw = look[0]
        pitch = look[1]
        player.yRot = yaw
        player.yRotO = yaw
        player.xRot = pitch.coerceIn(-89f, 89f)
        player.xRotO = player.xRot
        if (target != null) {
            distance = from.distanceTo(target).coerceIn(MIN_DISTANCE, MAX_DISTANCE)
            followOffset = from.subtract(target)
            val body = (entity as? LivingEntity)?.yBodyRot ?: entity?.yRot ?: 0f
            attachOffset = rotate(from.subtract(target), -body)
        }
        position = from
    }

    private fun move(yawDegrees: Float, step: Double): Vec3 {
        val radians = Math.toRadians(yawDegrees.toDouble())
        val forwardX = -sin(radians)
        val forwardZ = cos(radians)
        val rightX = -cos(radians)
        val rightZ = -sin(radians)
        return Vec3(
            (forwardX * forward - rightX * strafe) * step,
            vertical * step,
            (forwardZ * forward - rightZ * strafe) * step,
        )
    }

    private fun direction(yawDegrees: Float, pitchDegrees: Float): Vec3 {
        val yawRadians = Math.toRadians(yawDegrees.toDouble())
        val pitchRadians = Math.toRadians(pitchDegrees.toDouble())
        val horizontal = cos(pitchRadians)
        return Vec3(-sin(yawRadians) * horizontal, -sin(pitchRadians), cos(yawRadians) * horizontal)
    }

    private fun rotate(vector: Vec3, degrees: Float): Vec3 {
        val radians = Math.toRadians(degrees.toDouble())
        val c = cos(radians)
        val s = sin(radians)
        return Vec3(vector.x * c - vector.z * s, vector.y, vector.x * s + vector.z * c)
    }

    private fun unblocked(level: net.minecraft.world.level.Level, target: Vec3, desired: Vec3): Vec3 {
        val hit = CameraOperator.clip(level, target, desired) ?: return desired
        val direction = hit.subtract(target)
        val length = direction.length()
        if (length < 0.5) return target
        return target.add(direction.scale((length - 0.3) / length))
    }

    private fun lerpAngle(partial: Float, from: Float, to: Float): Float {
        var delta = (to - from) % 360f
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        return from + delta * partial
    }

    fun hidesPuppet(entity: Entity): Boolean {
        if (!TakePlayback.isPuppet(entity)) return false
        val camera = Minecraft.getInstance().gameRenderer.mainCamera
        if (!camera.isInitialized) return false
        return entity.getEyePosition(1f).distanceToSqr(camera.position) < 0.8 * 0.8
    }
}
