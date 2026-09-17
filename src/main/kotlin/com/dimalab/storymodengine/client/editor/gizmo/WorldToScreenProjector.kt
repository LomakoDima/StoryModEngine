package com.dimalab.storymodengine.client.editor.gizmo

import net.minecraft.client.Minecraft
import net.minecraft.world.phys.Vec3
import org.joml.Matrix4f
import org.joml.Vector4f

data class ScreenPoint(val x: Float, val y: Float, val depth: Float, val onScreen: Boolean)

data class WorldRay(val origin: Vec3, val direction: Vec3)

object WorldToScreenProjector {

    private const val NEAR_PLANE_EPSILON = 0.05f

    private val combined = Matrix4f()
    private val inverse = Matrix4f()
    private val scratch = Vector4f()
    private var camX = 0.0
    private var camY = 0.0
    private var camZ = 0.0
    private var projectionM11 = 1f

    var isCaptured = false
        private set

    fun capture(view: Matrix4f, projection: Matrix4f, cameraPosition: Vec3) {
        combined.set(projection).mul(view)
        combined.invert(inverse)
        camX = cameraPosition.x
        camY = cameraPosition.y
        camZ = cameraPosition.z
        projectionM11 = projection.m11()
        isCaptured = true
    }

    val width: Float get() = Minecraft.getInstance().window.guiScaledWidth.toFloat()
    val height: Float get() = Minecraft.getInstance().window.guiScaledHeight.toFloat()
    val cameraPosition: Vec3 get() = Vec3(camX, camY, camZ)

    fun screenCenter(): Pair<Float, Float> = width * 0.5f to height * 0.5f

    fun project(world: Vec3): ScreenPoint = project(world.x, world.y, world.z)

    fun project(worldX: Double, worldY: Double, worldZ: Double): ScreenPoint {
        scratch.set((worldX - camX).toFloat(), (worldY - camY).toFloat(), (worldZ - camZ).toFloat(), 1f)
        combined.transform(scratch)
        val w = scratch.w
        if (!w.isFinite() || w <= NEAR_PLANE_EPSILON) {
            return ScreenPoint(0f, 0f, w, onScreen = false)
        }
        val screenX = (scratch.x / w * 0.5f + 0.5f) * width
        val screenY = (0.5f - scratch.y / w * 0.5f) * height
        if (!screenX.isFinite() || !screenY.isFinite()) {
            return ScreenPoint(0f, 0f, w, onScreen = false)
        }
        return ScreenPoint(screenX, screenY, depth = w, onScreen = true)
    }

    fun screenRay(screenX: Float, screenY: Float): WorldRay? {
        val ndcX = screenX / width * 2f - 1f
        val ndcY = 1f - screenY / height * 2f
        val near = unproject(ndcX, ndcY, -1f) ?: return null
        val far = unproject(ndcX, ndcY, 1f) ?: return null
        val direction = far.subtract(near)
        val length = direction.length()
        if (length < 1.0e-9) {
            return null
        }
        return WorldRay(near, direction.scale(1.0 / length))
    }

    private fun unproject(ndcX: Float, ndcY: Float, ndcZ: Float): Vec3? {
        scratch.set(ndcX, ndcY, ndcZ, 1f)
        inverse.transform(scratch)
        val w = scratch.w
        if (w == 0f) {
            return null
        }
        return Vec3(scratch.x / w + camX, scratch.y / w + camY, scratch.z / w + camZ)
    }

    fun worldPerPixel(world: Vec3): Float {
        val screenHeight = height
        if (screenHeight <= 0f) {
            return 0.05f
        }
        val distance = world.distanceTo(cameraPosition).toFloat()
        return (2f * distance / (projectionM11 * screenHeight)).coerceAtLeast(1.0e-5f)
    }
}
