package com.dimalab.storymodengine.client.editor.gizmo

import net.minecraft.client.Minecraft
import net.minecraft.world.phys.Vec3
import org.joml.Matrix4f
import org.joml.Vector4f

/** A world point projected into GUI coordinates; [depth] is the clip-space w (distance along the view). */
data class ScreenPoint(val x: Float, val y: Float, val depth: Float, val onScreen: Boolean)

/** A world-space ray reconstructed by un-projecting a screen point. */
data class WorldRay(val origin: Vec3, val direction: Vec3)

/**
 * World ↔ screen for the gizmo — a port of HollowEngine's `WorldToScreenProjector`. The camera is captured at
 * `RenderLevelStageEvent.AFTER_WEATHER` (projection, camera rotation, camera position) and used while the GUI draws the
 * same frame, in GUI-scaled coordinates — the units `RenderGuiEvent` paints in.
 */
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

    /** [view] is the camera's rotation only; world points are made camera-relative before it applies. */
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

    /** Un-projects a GUI point into a world-space ray starting on the near plane. */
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

    /** World units covered by one GUI unit at [world]'s distance — what keeps handles a constant size on screen. */
    fun worldPerPixel(world: Vec3): Float {
        val screenHeight = height
        if (screenHeight <= 0f) {
            return 0.05f
        }
        val distance = world.distanceTo(cameraPosition).toFloat()
        // A perspective projection's m11 is 1 / tan(fovY / 2), so this is 2·tan(fovY/2)·distance / height.
        return (2f * distance / (projectionM11 * screenHeight)).coerceAtLeast(1.0e-5f)
    }
}
