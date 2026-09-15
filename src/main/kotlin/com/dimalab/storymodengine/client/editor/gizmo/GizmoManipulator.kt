package com.dimalab.storymodengine.client.editor.gizmo

import net.minecraft.world.phys.Vec3
import org.joml.Quaternionf
import org.joml.Vector3f
import org.lwjgl.glfw.GLFW
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.round
import kotlin.math.sqrt

/** A prop's world transform as the gizmo edits it: position of its pivot, rotation, per-axis scale. */
data class GizmoTransformValues(val translation: Vec3, val rotation: Quaternionf, val scale: Vector3f)

/**
 * One drag in progress, created by [GizmoManipulator.begin] and advanced by [GizmoManipulator.update]. It keeps what
 * was under the pointer at grab time, so motion is measured from the first contact point rather than from the handle.
 */
class GizmoDrag internal constructor(
    val handleId: GizmoHandleId,
    internal val origin: Vec3,
    internal val axis: Vec3?,
    internal val start: GizmoTransformValues,
) {
    internal var referenceParam = 0.0
    internal var referenceHit: Vec3? = null
    internal var planeNormal: Vec3? = null
    internal var referenceAngle = 0.0
    internal var currentAngle = 0.0
    internal var referenceDistance = 0f
    internal var valid = false

    /** Rotation drag start/current angle (radians) in the handle plane, for the sector readout. */
    val startAngle: Double get() = referenceAngle
    val angle: Double get() = currentAngle

    /** Size of the current change for the on-screen label: blocks, degrees or a scale factor. */
    var labelValue: Double = 0.0
        internal set
}

/**
 * Screen-to-world manipulation maths — a port of HollowEngine's `GizmoManipulator`. Shift makes a drag ten times finer;
 * Ctrl snaps it to 1 block / 5° / 0.1 (0.1 block / 1° / 0.01 with Shift).
 */
object GizmoManipulator {

    fun begin(handle: GizmoHandle, values: GizmoTransformValues, pointerX: Float, pointerY: Float): GizmoDrag {
        val axis = handle.worldAxis?.normalize()
        val drag = GizmoDrag(handle.id, handle.worldOrigin, axis, values)
        val ray = WorldToScreenProjector.screenRay(pointerX, pointerY)
        when (handle.id) {
            GizmoHandleId.AXIS_X, GizmoHandleId.AXIS_Y, GizmoHandleId.AXIS_Z,
            GizmoHandleId.SCALE_X, GizmoHandleId.SCALE_Y, GizmoHandleId.SCALE_Z -> {
                if (ray != null && axis != null) {
                    closestParamOnAxis(ray, handle.worldOrigin, axis)?.let {
                        drag.referenceParam = it
                        drag.valid = true
                    }
                }
            }

            GizmoHandleId.PLANE_X, GizmoHandleId.PLANE_Y, GizmoHandleId.PLANE_Z -> {
                if (ray != null && axis != null) {
                    rayPlane(ray, handle.worldOrigin, axis)?.let {
                        drag.referenceHit = it
                        drag.valid = true
                    }
                }
            }

            GizmoHandleId.ROTATE_X, GizmoHandleId.ROTATE_Y, GizmoHandleId.ROTATE_Z -> {
                if (ray != null && axis != null) {
                    anglePlane(ray, handle.worldOrigin, axis)?.let {
                        drag.referenceAngle = it
                        drag.currentAngle = it
                        drag.valid = true
                    }
                }
            }

            GizmoHandleId.CENTER -> {
                val toCamera = WorldToScreenProjector.cameraPosition.subtract(handle.worldOrigin)
                val length = toCamera.length()
                if (ray != null && length > 1e-6) {
                    val normal = toCamera.scale(1.0 / length)
                    drag.planeNormal = normal
                    rayPlane(ray, handle.worldOrigin, normal)?.let {
                        drag.referenceHit = it
                        drag.valid = true
                    }
                }
            }

            GizmoHandleId.SCALE_UNIFORM -> {
                val originScreen = WorldToScreenProjector.project(handle.worldOrigin)
                if (originScreen.onScreen) {
                    drag.referenceDistance = distance(originScreen.x, originScreen.y, pointerX, pointerY)
                    drag.valid = drag.referenceDistance > 1e-3f
                }
            }
        }
        return drag
    }

    /** Advances [drag] to the pointer and returns the new transform, or null when nothing can be measured. */
    fun update(drag: GizmoDrag, pointerX: Float, pointerY: Float, modifiers: Int): GizmoTransformValues? {
        if (!drag.valid) {
            return null
        }
        val fine = (modifiers and GLFW.GLFW_MOD_SHIFT) != 0
        val snap = (modifiers and GLFW.GLFW_MOD_CONTROL) != 0
        val speed = if (fine) 0.1 else 1.0
        return when (drag.handleId) {
            GizmoHandleId.AXIS_X, GizmoHandleId.AXIS_Y, GizmoHandleId.AXIS_Z -> updateAxis(drag, pointerX, pointerY, speed, snap, fine)
            GizmoHandleId.PLANE_X, GizmoHandleId.PLANE_Y, GizmoHandleId.PLANE_Z -> updatePlane(drag, drag.axis, pointerX, pointerY, speed, snap, fine)
            GizmoHandleId.CENTER -> updatePlane(drag, drag.planeNormal, pointerX, pointerY, speed, snap, fine)
            GizmoHandleId.ROTATE_X, GizmoHandleId.ROTATE_Y, GizmoHandleId.ROTATE_Z -> updateRotate(drag, pointerX, pointerY, speed, snap, fine)
            GizmoHandleId.SCALE_X, GizmoHandleId.SCALE_Y, GizmoHandleId.SCALE_Z -> updateScaleAxis(drag, pointerX, pointerY, speed, snap, fine)
            GizmoHandleId.SCALE_UNIFORM -> updateScale(drag, pointerX, pointerY, speed, snap, fine)
        }
    }

    private fun updateAxis(drag: GizmoDrag, x: Float, y: Float, speed: Double, snap: Boolean, fine: Boolean): GizmoTransformValues? {
        val axis = drag.axis ?: return null
        val ray = WorldToScreenProjector.screenRay(x, y) ?: return null
        val t = closestParamOnAxis(ray, drag.origin, axis) ?: return null
        var delta = (t - drag.referenceParam) * speed
        if (snap) {
            delta = round(delta / translationTick(fine)) * translationTick(fine)
        }
        drag.labelValue = delta
        return drag.start.copy(translation = drag.start.translation.add(axis.x * delta, axis.y * delta, axis.z * delta))
    }

    /** Movement within a plane: an axis plane's, or the camera-facing plane through the origin for the centre handle. */
    private fun updatePlane(drag: GizmoDrag, normal: Vec3?, x: Float, y: Float, speed: Double, snap: Boolean, fine: Boolean): GizmoTransformValues? {
        normal ?: return null
        val reference = drag.referenceHit ?: return null
        val ray = WorldToScreenProjector.screenRay(x, y) ?: return null
        val hit = rayPlane(ray, drag.origin, normal) ?: return null
        var dx = (hit.x - reference.x) * speed
        var dy = (hit.y - reference.y) * speed
        var dz = (hit.z - reference.z) * speed
        if (snap) {
            val tick = translationTick(fine)
            dx = round(dx / tick) * tick
            dy = round(dy / tick) * tick
            dz = round(dz / tick) * tick
        }
        drag.labelValue = sqrt(dx * dx + dy * dy + dz * dz)
        return drag.start.copy(translation = drag.start.translation.add(dx, dy, dz))
    }

    private fun updateRotate(drag: GizmoDrag, x: Float, y: Float, speed: Double, snap: Boolean, fine: Boolean): GizmoTransformValues? {
        val axis = drag.axis ?: return null
        val ray = WorldToScreenProjector.screenRay(x, y) ?: return null
        val angle = anglePlane(ray, drag.origin, axis) ?: return null
        val turn = shortestAngle(angle - drag.referenceAngle)
        drag.currentAngle = drag.referenceAngle + turn
        var deltaDegrees = Math.toDegrees(turn) * speed
        if (snap) {
            deltaDegrees = round(deltaDegrees / rotationTick(fine)) * rotationTick(fine)
        }
        drag.labelValue = deltaDegrees
        // Applied in world space on top of the rotation the drag started from.
        val delta = Quaternionf().rotateAxis(Math.toRadians(deltaDegrees).toFloat(), axis.x.toFloat(), axis.y.toFloat(), axis.z.toFloat())
        return drag.start.copy(rotation = delta.mul(drag.start.rotation, Quaternionf()).normalize())
    }

    private fun updateScale(drag: GizmoDrag, x: Float, y: Float, speed: Double, snap: Boolean, fine: Boolean): GizmoTransformValues? {
        val originScreen = WorldToScreenProjector.project(drag.origin)
        if (!originScreen.onScreen || drag.referenceDistance <= 1e-3f) {
            return null
        }
        var factor = (distance(originScreen.x, originScreen.y, x, y) / drag.referenceDistance).toDouble()
        factor = 1.0 + (factor - 1.0) * speed
        if (snap) {
            factor = (round(factor / scaleTick(fine)) * scaleTick(fine)).coerceAtLeast(scaleTick(fine))
        }
        factor = factor.coerceIn(0.01, 100.0)
        drag.labelValue = factor
        return drag.start.copy(scale = Vector3f(drag.start.scale).mul(factor.toFloat()))
    }

    private fun updateScaleAxis(drag: GizmoDrag, x: Float, y: Float, speed: Double, snap: Boolean, fine: Boolean): GizmoTransformValues? {
        val axis = drag.axis ?: return null
        if (abs(drag.referenceParam) < 1e-4) {
            return null
        }
        val ray = WorldToScreenProjector.screenRay(x, y) ?: return null
        val t = closestParamOnAxis(ray, drag.origin, axis) ?: return null
        var factor = t / drag.referenceParam
        factor = 1.0 + (factor - 1.0) * speed
        if (snap) {
            factor = round(factor / scaleTick(fine)) * scaleTick(fine)
        }
        factor = factor.coerceIn(0.01, 100.0)
        drag.labelValue = factor
        val scale = Vector3f(drag.start.scale)
        when (drag.handleId) {
            GizmoHandleId.SCALE_X -> scale.x *= factor.toFloat()
            GizmoHandleId.SCALE_Y -> scale.y *= factor.toFloat()
            GizmoHandleId.SCALE_Z -> scale.z *= factor.toFloat()
            else -> return null
        }
        return drag.start.copy(scale = scale)
    }

    private fun closestParamOnAxis(ray: WorldRay, origin: Vec3, axis: Vec3): Double? {
        val r = ray.origin.subtract(origin)
        val b = ray.direction.dot(axis)
        val denominator = 1.0 - b * b
        if (abs(denominator) < 1e-6) {
            return null
        }
        return (axis.dot(r) - b * ray.direction.dot(r)) / denominator
    }

    private fun rayPlane(ray: WorldRay, origin: Vec3, normal: Vec3): Vec3? {
        val denominator = ray.direction.dot(normal)
        if (abs(denominator) < 1e-6) {
            return null
        }
        val t = origin.subtract(ray.origin).dot(normal) / denominator
        if (t < 0) {
            return null
        }
        return ray.origin.add(ray.direction.scale(t))
    }

    private fun anglePlane(ray: WorldRay, origin: Vec3, normal: Vec3): Double? {
        val radial = (rayPlane(ray, origin, normal) ?: return null).subtract(origin)
        val u = GizmoGeometry.perpendicular(normal)
        val v = normal.cross(u)
        val cu = radial.dot(u)
        val cv = radial.dot(v)
        if (abs(cu) < 1e-9 && abs(cv) < 1e-9) {
            return null
        }
        return atan2(cv, cu)
    }

    private fun shortestAngle(angle: Double): Double {
        var a = angle
        while (a > Math.PI) a -= Math.PI * 2
        while (a < -Math.PI) a += Math.PI * 2
        return a
    }

    private fun distance(ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = ax - bx
        val dy = ay - by
        return sqrt(dx * dx + dy * dy)
    }

    private fun translationTick(fine: Boolean) = if (fine) 0.1 else 1.0
    private fun rotationTick(fine: Boolean) = if (fine) 1.0 else 5.0
    private fun scaleTick(fine: Boolean) = if (fine) 0.01 else 0.1
}
