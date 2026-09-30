package com.dimalab.storymodengine.client.editor.gizmo

import net.minecraft.world.phys.Vec3
import org.joml.Quaternionf
import org.joml.Vector3f
import org.lwjgl.glfw.GLFW
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.round
import kotlin.math.sqrt

data class GizmoTransformValues(val translation: Vec3, val rotation: Quaternionf, val scale: Vector3f)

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
    internal var scalarStart = 0.0
    internal var valid = false

    val startAngle: Double get() = referenceAngle
    val angle: Double get() = currentAngle

    var labelValue: Double = 0.0
        internal set
}

open class GizmoSnapSettings {
    var enabled = false
    var translation = 0.5
    var rotation = 15.0
    var scale = 0.1
}

object GizmoSnap : GizmoSnapSettings()

class GizmoManipulator(private val projector: GizmoProjector, private val snapping: GizmoSnapSettings = GizmoSnap) {

    fun begin(handle: GizmoHandle, values: GizmoTransformValues, pointerX: Float, pointerY: Float): GizmoDrag {
        val axis = handle.worldAxis?.normalize()
        val drag = GizmoDrag(handle.id, handle.worldOrigin, axis, values)
        val ray = projector.screenRay(pointerX, pointerY)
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
                val toCamera = projector.cameraPosition.subtract(handle.worldOrigin)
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
                val originScreen = projector.project(handle.worldOrigin)
                if (originScreen.onScreen) {
                    drag.referenceDistance = distance(originScreen.x, originScreen.y, pointerX, pointerY)
                    drag.valid = drag.referenceDistance > 1e-3f
                }
            }

            GizmoHandleId.DISTANCE_X, GizmoHandleId.DISTANCE_Y, GizmoHandleId.DISTANCE_Z -> {
                if (ray != null && axis != null) {
                    closestParamOnAxis(ray, handle.worldOrigin, axis)?.let {
                        drag.referenceParam = it
                        drag.valid = true
                    }
                }
            }
        }
        return drag
    }

    fun beginScalar(handle: GizmoHandle, startValue: Double, pointerX: Float, pointerY: Float): GizmoDrag {
        val drag = begin(handle, GizmoTransformValues(handle.worldOrigin, Quaternionf(), Vector3f(1f)), pointerX, pointerY)
        drag.scalarStart = startValue
        drag.labelValue = startValue
        return drag
    }

    fun updateScalar(drag: GizmoDrag, pointerX: Float, pointerY: Float, modifiers: Int): Double? {
        if (!drag.valid) {
            return null
        }
        val axis = drag.axis ?: return null
        val fine = (modifiers and GLFW.GLFW_MOD_SHIFT) != 0
        val snap = (modifiers and GLFW.GLFW_MOD_CONTROL) != 0 || snapping.enabled
        val speed = if (fine) 0.1 else 1.0
        val ray = projector.screenRay(pointerX, pointerY) ?: return null
        val t = closestParamOnAxis(ray, drag.origin, axis) ?: return null
        var value = drag.scalarStart + (t - drag.referenceParam) * speed
        if (snap) {
            val tick = translationTick(fine)
            value = round(value / tick) * tick
        }
        drag.labelValue = value
        return value
    }

    fun update(drag: GizmoDrag, pointerX: Float, pointerY: Float, modifiers: Int): GizmoTransformValues? {
        if (!drag.valid) {
            return null
        }
        val fine = (modifiers and GLFW.GLFW_MOD_SHIFT) != 0
        val snap = (modifiers and GLFW.GLFW_MOD_CONTROL) != 0 || snapping.enabled
        val speed = if (fine) 0.1 else 1.0
        return when (drag.handleId) {
            GizmoHandleId.AXIS_X, GizmoHandleId.AXIS_Y, GizmoHandleId.AXIS_Z -> updateAxis(drag, pointerX, pointerY, speed, snap, fine)
            GizmoHandleId.PLANE_X, GizmoHandleId.PLANE_Y, GizmoHandleId.PLANE_Z -> updatePlane(drag, drag.axis, pointerX, pointerY, speed, snap, fine)
            GizmoHandleId.CENTER -> updatePlane(drag, drag.planeNormal, pointerX, pointerY, speed, snap, fine)
            GizmoHandleId.ROTATE_X, GizmoHandleId.ROTATE_Y, GizmoHandleId.ROTATE_Z -> updateRotate(drag, pointerX, pointerY, speed, snap, fine)
            GizmoHandleId.SCALE_X, GizmoHandleId.SCALE_Y, GizmoHandleId.SCALE_Z -> updateScaleAxis(drag, pointerX, pointerY, speed, snap, fine)
            GizmoHandleId.SCALE_UNIFORM -> updateScale(drag, pointerX, pointerY, speed, snap, fine)
            GizmoHandleId.DISTANCE_X, GizmoHandleId.DISTANCE_Y, GizmoHandleId.DISTANCE_Z -> null
        }
    }

    private fun updateAxis(drag: GizmoDrag, x: Float, y: Float, speed: Double, snap: Boolean, fine: Boolean): GizmoTransformValues? {
        val axis = drag.axis ?: return null
        val ray = projector.screenRay(x, y) ?: return null
        val t = closestParamOnAxis(ray, drag.origin, axis) ?: return null
        var delta = (t - drag.referenceParam) * speed
        if (snap) {
            delta = round(delta / translationTick(fine)) * translationTick(fine)
        }
        drag.labelValue = delta
        return drag.start.copy(translation = drag.start.translation.add(axis.x * delta, axis.y * delta, axis.z * delta))
    }

    private fun updatePlane(drag: GizmoDrag, normal: Vec3?, x: Float, y: Float, speed: Double, snap: Boolean, fine: Boolean): GizmoTransformValues? {
        normal ?: return null
        val reference = drag.referenceHit ?: return null
        val ray = projector.screenRay(x, y) ?: return null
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
        val ray = projector.screenRay(x, y) ?: return null
        val angle = anglePlane(ray, drag.origin, axis) ?: return null
        val turn = shortestAngle(angle - drag.referenceAngle)
        drag.currentAngle = drag.referenceAngle + turn
        var deltaDegrees = Math.toDegrees(turn) * speed
        if (snap) {
            deltaDegrees = round(deltaDegrees / rotationTick(fine)) * rotationTick(fine)
        }
        drag.labelValue = deltaDegrees
        val delta = Quaternionf().rotateAxis(Math.toRadians(deltaDegrees).toFloat(), axis.x.toFloat(), axis.y.toFloat(), axis.z.toFloat())
        return drag.start.copy(rotation = delta.mul(drag.start.rotation, Quaternionf()).normalize())
    }

    private fun updateScale(drag: GizmoDrag, x: Float, y: Float, speed: Double, snap: Boolean, fine: Boolean): GizmoTransformValues? {
        val originScreen = projector.project(drag.origin)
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
        val ray = projector.screenRay(x, y) ?: return null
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

    companion object {
        val World = GizmoManipulator(WorldToScreenProjector)
    }

    private fun translationTick(fine: Boolean) = (if (snapping.enabled) snapping.translation else 1.0) * (if (fine) 0.1 else 1.0)
    private fun rotationTick(fine: Boolean) = if (snapping.enabled) snapping.rotation * (if (fine) 0.2 else 1.0) else if (fine) 1.0 else 5.0
    private fun scaleTick(fine: Boolean) = (if (snapping.enabled) snapping.scale else 0.1) * (if (fine) 0.1 else 1.0)
}
