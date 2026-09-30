package com.dimalab.storymodengine.client.editor.gizmo

import net.minecraft.client.Minecraft
import net.minecraft.world.phys.Vec3
import org.joml.Matrix4f
import org.joml.Vector4f

data class ScreenPoint(val x: Float, val y: Float, val depth: Float, val onScreen: Boolean)

data class WorldRay(val origin: Vec3, val direction: Vec3)

open class GizmoProjector {

    private val combined = Matrix4f()
    private val inverse = Matrix4f()
    private val scratch = Vector4f()
    private var camX = 0.0
    private var camY = 0.0
    private var camZ = 0.0
    private var projectionM11 = 1f
    private var logicalWidth = 1f
    private var logicalHeight = 1f

    private var forward: Vec3? = null

    var isCaptured = false
        private set

    fun capture(view: Matrix4f, projection: Matrix4f, cameraPosition: Vec3, width: Float, height: Float) {
        combined.set(projection).mul(view)
        combined.invert(inverse)
        camX = cameraPosition.x
        camY = cameraPosition.y
        camZ = cameraPosition.z
        projectionM11 = projection.m11()
        logicalWidth = width.coerceAtLeast(1f)
        logicalHeight = height.coerceAtLeast(1f)
        forward = null
        isCaptured = true
    }

    val width: Float get() = logicalWidth
    val height: Float get() = logicalHeight
    val cameraPosition: Vec3 get() = Vec3(camX, camY, camZ)

    fun screenCenter(): Pair<Float, Float> = logicalWidth * 0.5f to logicalHeight * 0.5f

    fun project(world: Vec3): ScreenPoint = project(world.x, world.y, world.z)

    fun project(worldX: Double, worldY: Double, worldZ: Double): ScreenPoint {
        scratch.set((worldX - camX).toFloat(), (worldY - camY).toFloat(), (worldZ - camZ).toFloat(), 1f)
        combined.transform(scratch)
        val w = scratch.w
        if (!w.isFinite() || w <= NEAR_PLANE_EPSILON) {
            return ScreenPoint(0f, 0f, w, onScreen = false)
        }
        val screenX = (scratch.x / w * 0.5f + 0.5f) * logicalWidth
        val screenY = (0.5f - scratch.y / w * 0.5f) * logicalHeight
        if (!screenX.isFinite() || !screenY.isFinite()) {
            return ScreenPoint(0f, 0f, w, onScreen = false)
        }
        return ScreenPoint(screenX, screenY, depth = w, onScreen = true)
    }

    fun screenRay(screenX: Float, screenY: Float): WorldRay? {
        val ndcX = screenX / logicalWidth * 2f - 1f
        val ndcY = 1f - screenY / logicalHeight * 2f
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

    fun viewForward(): Vec3 {
        forward?.let { return it }
        val ray = screenRay(logicalWidth * 0.5f, logicalHeight * 0.5f)
        val direction = ray?.direction ?: Vec3(0.0, 0.0, 1.0)
        forward = direction
        return direction
    }

    fun worldPerPixel(world: Vec3): Float {
        if (logicalHeight <= 0f) {
            return 0.05f
        }
        val distance = world.distanceTo(cameraPosition).toFloat()
        return (2f * distance / (projectionM11 * logicalHeight)).coerceAtLeast(1.0e-5f)
    }

    companion object {
        const val NEAR_PLANE_EPSILON = 0.05f
    }
}

object WorldToScreenProjector : GizmoProjector() {
    fun capture(view: Matrix4f, projection: Matrix4f, cameraPosition: Vec3) {
        val window = Minecraft.getInstance().window
        capture(view, projection, cameraPosition, window.guiScaledWidth.toFloat(), window.guiScaledHeight.toFloat())
    }
}
