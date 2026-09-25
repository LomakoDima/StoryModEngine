package com.dimalab.storymodengine.client.editor.viewport

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import net.minecraft.client.Minecraft
import net.minecraft.util.Mth
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityDimensions
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.Marker
import net.minecraft.world.entity.Pose
import net.minecraft.world.level.Level
import net.minecraft.world.phys.Vec3
import org.lwjgl.glfw.GLFW
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

private class EditorCameraEntity(level: Level) : Marker(EntityType.MARKER, level) {
    override fun getEyeHeight(pose: Pose, dimensions: EntityDimensions): Float = EditorCamera.EYE_HEIGHT
}

object EditorCamera {

    const val EYE_HEIGHT = 1.62f
    private const val FOCUS_SECONDS = 0.3

    private var activeState by mutableStateOf(false)
    private var camera: EditorCameraEntity? = null
        set(value) {
            field = value
            activeState = value != null
        }
    private var eye = Vec3.ZERO
    private var yaw = 0f
    private var pitch = 0f

    var flying = false
        private set
    const val MIN_SPEED = 1.0
    const val MAX_SPEED = 96.0

    private var speedState by mutableStateOf(loadSpeed())
    val speed: Double get() = speedState

    fun setSpeed(value: Double) {
        speedState = value.coerceIn(MIN_SPEED, MAX_SPEED)
        saveSpeed()
    }

    private val prefsFile get() = net.minecraftforge.fml.loading.FMLPaths.CONFIGDIR.get().resolve("storymodengine").resolve("editor_camera.json")

    private fun loadSpeed(): Double = try {
        val file = prefsFile
        if (java.nio.file.Files.exists(file)) {
            com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(file)).asJsonObject.get("speed").asDouble.coerceIn(MIN_SPEED, MAX_SPEED)
        } else 8.0
    } catch (e: Exception) {
        8.0
    }

    private fun saveSpeed() {
        try {
            val file = prefsFile
            java.nio.file.Files.createDirectories(file.parent)
            val json = com.google.gson.JsonObject()
            json.addProperty("speed", speedState)
            java.nio.file.Files.writeString(file, json.toString())
        } catch (e: Exception) {
        }
    }

    private var lastFrameNanos = 0L
    private val cursorX = DoubleArray(1)
    private val cursorY = DoubleArray(1)
    private var lastCursorX = 0.0
    private var lastCursorY = 0.0
    private var restoreCursorX = 0.0
    private var restoreCursorY = 0.0

    private var focusFrom: Vec3? = null
    private var focusTo: Vec3? = null
    private var focusYawFrom = 0f
    private var focusYawTo = 0f
    private var focusPitchFrom = 0f
    private var focusPitchTo = 0f
    private var focusStart = 0L

    val active: Boolean get() = activeState

    private fun ensureActive(): EditorCameraEntity? {
        camera?.let { return it }
        val minecraft = Minecraft.getInstance()
        val level = minecraft.level ?: return null
        val view = minecraft.gameRenderer.mainCamera
        val entity = EditorCameraEntity(level)
        eye = view.position
        yaw = view.yRot
        pitch = view.xRot
        camera = entity
        apply(entity)
        minecraft.setCameraEntity(entity)
        return entity
    }

    private fun apply(entity: Entity) {
        entity.setPos(eye.x, eye.y - EYE_HEIGHT, eye.z)
        entity.yRot = yaw
        entity.xRot = pitch
        entity.setOldPosAndRot()
    }

    fun beginFly() {
        ensureActive() ?: return
        val window = Minecraft.getInstance().window.window
        GLFW.glfwGetCursorPos(window, cursorX, cursorY)
        restoreCursorX = cursorX[0]
        restoreCursorY = cursorY[0]
        GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_DISABLED)
        GLFW.glfwGetCursorPos(window, cursorX, cursorY)
        lastCursorX = cursorX[0]
        lastCursorY = cursorY[0]
        focusTo = null
        flying = true
    }

    fun endFly() {
        if (!flying) return
        flying = false
        val window = Minecraft.getInstance().window.window
        GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL)
        GLFW.glfwSetCursorPos(window, restoreCursorX, restoreCursorY)
    }

    fun adjustSpeed(delta: Double) {
        setSpeed(speed * if (delta > 0) 1.25 else 0.8)
    }

    fun focus(entity: Entity) {
        ensureActive() ?: return
        val box = entity.boundingBox
        val center = box.center
        val size = max(box.xsize, max(box.ysize, box.zsize))
        val distance = max(3.0, size * 2.4)
        val look = Vec3.directionFromRotation(pitch, yaw)
        val target = center.subtract(look.scale(distance))
        val toCenter = center.subtract(target)
        focusFrom = eye
        focusTo = target
        focusYawFrom = yaw
        focusPitchFrom = pitch
        focusYawTo = yaw + Mth.wrapDegrees((Math.toDegrees(atan2(-toCenter.x, toCenter.z)).toFloat()) - yaw)
        focusPitchTo = Math.toDegrees(-atan2(toCenter.y, sqrt(toCenter.x * toCenter.x + toCenter.z * toCenter.z))).toFloat()
        focusStart = System.nanoTime()
    }

    fun pose(): Triple<Vec3, Float, Float> {
        if (camera != null) return Triple(eye, yaw, pitch)
        val view = Minecraft.getInstance().gameRenderer.mainCamera
        return Triple(view.position, view.yRot, view.xRot)
    }

    fun flyTo(target: Vec3, targetYaw: Float, targetPitch: Float) {
        ensureActive() ?: return
        endFly()
        focusFrom = eye
        focusTo = target
        focusYawFrom = yaw
        focusPitchFrom = pitch
        focusYawTo = yaw + Mth.wrapDegrees(targetYaw - yaw)
        focusPitchTo = targetPitch.coerceIn(-90f, 90f)
        focusStart = System.nanoTime()
    }

    fun lookFrom(position: Vec3, viewYaw: Float, viewPitch: Float) {
        ensureActive() ?: return
        endFly()
        focusTo = null
        eye = position
        yaw = viewYaw
        pitch = viewPitch
        camera?.let { apply(it) }
    }

    fun resetToPlayer() {
        endFly()
        focusTo = null
        if (camera == null) return
        camera = null
        val minecraft = Minecraft.getInstance()
        minecraft.player?.let { minecraft.setCameraEntity(it) }
    }

    fun onRenderTick() {
        val entity = camera ?: return
        val minecraft = Minecraft.getInstance()
        if (minecraft.level == null || entity.level() !== minecraft.level) {
            camera = null
            flying = false
            return
        }
        val now = System.nanoTime()
        val dt = if (lastFrameNanos == 0L) 0.0 else ((now - lastFrameNanos) / 1.0e9).coerceIn(0.0, 0.1)
        lastFrameNanos = now
        val window = minecraft.window.window

        if (flying) {
            if (GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_RIGHT) != GLFW.GLFW_PRESS) {
                endFly()
            } else {
                GLFW.glfwGetCursorPos(window, cursorX, cursorY)
                val dx = cursorX[0] - lastCursorX
                val dy = cursorY[0] - lastCursorY
                lastCursorX = cursorX[0]
                lastCursorY = cursorY[0]
                val sensitivity = minecraft.options.sensitivity().get() * 0.6 + 0.2
                val turn = sensitivity * sensitivity * sensitivity * 8.0 * 0.15
                yaw += (dx * turn).toFloat()
                pitch = (pitch + (dy * turn).toFloat()).coerceIn(-90f, 90f)

                fun down(key: Int) = GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS
                var forward = 0.0
                var strafe = 0.0
                var up = 0.0
                if (down(GLFW.GLFW_KEY_W)) forward += 1.0
                if (down(GLFW.GLFW_KEY_S)) forward -= 1.0
                if (down(GLFW.GLFW_KEY_D)) strafe += 1.0
                if (down(GLFW.GLFW_KEY_A)) strafe -= 1.0
                if (down(GLFW.GLFW_KEY_SPACE) || down(GLFW.GLFW_KEY_E)) up += 1.0
                if (down(GLFW.GLFW_KEY_C) || down(GLFW.GLFW_KEY_Q)) up -= 1.0
                val fast = if (down(GLFW.GLFW_KEY_LEFT_SHIFT) || down(GLFW.GLFW_KEY_RIGHT_SHIFT)) 3.0 else 1.0
                if (forward != 0.0 || strafe != 0.0 || up != 0.0) {
                    val look = Vec3.directionFromRotation(pitch, yaw)
                    val yawRad = Math.toRadians(yaw.toDouble())
                    val right = Vec3(-cos(yawRad), 0.0, -sin(yawRad))
                    val move = look.scale(forward).add(right.scale(strafe)).add(0.0, up, 0.0)
                    val length = move.length()
                    if (length > 1.0e-6) {
                        eye = eye.add(move.scale(speed * fast * dt / length))
                    }
                }
            }
        } else {
            val target = focusTo
            val from = focusFrom
            if (target != null && from != null) {
                val t = ((now - focusStart) / 1.0e9 / FOCUS_SECONDS).coerceIn(0.0, 1.0)
                val eased = t * t * (3.0 - 2.0 * t)
                eye = from.lerp(target, eased)
                yaw = Mth.lerp(eased.toFloat(), focusYawFrom, focusYawTo)
                pitch = Mth.lerp(eased.toFloat(), focusPitchFrom, focusPitchTo)
                if (t >= 1.0) focusTo = null
            }
        }
        apply(entity)
    }
}
