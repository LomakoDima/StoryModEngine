package com.dimalab.storymodengine.client.editor.assetedit.vfx

import com.google.gson.JsonObject
import net.minecraft.world.phys.Vec3
import org.joml.Quaternionf
import org.joml.Vector3f
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

class VfxWireSegment(val from: Vec3, val to: Vec3, val faint: Boolean)

object VfxShapeWire {

    private const val SEGMENTS = 48
    private const val CROSS = 0.08f
    const val CONE_PREVIEW_HEIGHT = 1f

    fun rotation(shape: JsonObject): Quaternionf {
        val yaw = VfxTree.number(shape, "yaw", 0.0).toFloat()
        val pitch = VfxTree.number(shape, "pitch", 0.0).toFloat()
        return Quaternionf()
            .rotateY(Math.toRadians(-yaw.toDouble()).toFloat())
            .rotateX(Math.toRadians(pitch.toDouble()).toFloat())
    }

    fun offset(shape: JsonObject): FloatArray = VfxTree.vector(shape, "offset", floatArrayOf(0f, 0f, 0f))

    fun coneTopRadius(shape: JsonObject): Float {
        val radius = VfxTree.number(shape, "radius", 0.5).toFloat()
        val angle = VfxTree.number(shape, "angle", 25.0).toFloat().coerceIn(0f, 89f)
        val height = coneHeight(shape)
        return radius + tan(Math.toRadians(angle.toDouble())).toFloat() * height
    }

    fun coneHeight(shape: JsonObject): Float {
        val length = VfxTree.number(shape, "length", 0.0).toFloat()
        return if (length > 0f) length else CONE_PREVIEW_HEIGHT
    }

    fun build(shape: JsonObject): List<VfxWireSegment> {
        val type = VfxTree.string(shape, "type", "point")
        val radius = VfxTree.number(shape, "radius", 1.0).toFloat()
        val inner = VfxTree.number(shape, "inner_radius", 0.0).toFloat()
        val builder = Builder(rotation(shape), offset(shape))
        when (type) {
            "sphere" -> {
                builder.circle(radius, PLANE_XZ, 0f, false)
                builder.circle(radius, PLANE_XY, 0f, false)
                builder.circle(radius, PLANE_YZ, 0f, false)
                if (inner > 0.001f && inner < radius) builder.circle(inner, PLANE_XZ, 0f, true)
            }

            "hemisphere" -> {
                builder.circle(radius, PLANE_XZ, 0f, false)
                builder.arc(radius, PLANE_XY, 0.0, PI, false)
                builder.arc(radius, PLANE_YZ, -PI / 2.0, PI / 2.0, false)
            }

            "circle" -> {
                builder.circle(radius, PLANE_XZ, 0f, false)
                if (inner > 0.001f && inner < radius) builder.circle(inner, PLANE_XZ, 0f, true)
            }

            "sector" -> {
                val half = Math.toRadians(VfxTree.number(shape, "angle", 60.0).coerceIn(1.0, 360.0) / 2.0)
                builder.sectorArc(radius, -half, half, false)
                if (inner > 0.001f && inner < radius) builder.sectorArc(inner, -half, half, true)
                builder.segment(builder.sectorPoint(inner, -half), builder.sectorPoint(radius, -half), false)
                builder.segment(builder.sectorPoint(inner, half), builder.sectorPoint(radius, half), false)
            }

            "cone" -> {
                val height = coneHeight(shape)
                val top = coneTopRadius(shape)
                builder.circle(radius, PLANE_XZ, 0f, false)
                builder.circle(top, PLANE_XZ, height, true)
                for (index in 0 until 4) {
                    val around = index * (PI / 2.0)
                    builder.segment(
                        Vector3f(cos(around).toFloat() * radius, 0f, sin(around).toFloat() * radius),
                        Vector3f(cos(around).toFloat() * top, height, sin(around).toFloat() * top),
                        true,
                    )
                }
            }

            "box", "box_edges", "box_corners" -> {
                val size = VfxTree.vector(shape, "size", floatArrayOf(1f, 1f, 1f))
                builder.box(size[0] * 0.5f, size[1] * 0.5f, size[2] * 0.5f)
            }

            "lightning" -> {
                val length = VfxTree.number(shape, "length", 16.0).toFloat()
                builder.segment(Vector3f(0f, length, 0f), Vector3f(0f, 0f, 0f), false)
                builder.cross(CROSS)
            }

            else -> builder.cross(CROSS)
        }
        return builder.segments
    }

    private const val PLANE_XZ = 0
    private const val PLANE_XY = 1
    private const val PLANE_YZ = 2

    private class Builder(private val rotation: Quaternionf, private val offset: FloatArray) {

        val segments = ArrayList<VfxWireSegment>()

        fun place(point: Vector3f): Vec3 {
            val rotated = Vector3f(point).rotate(rotation)
            return Vec3(
                (rotated.x + offset[0]).toDouble(),
                (rotated.y + offset[1]).toDouble(),
                (rotated.z + offset[2]).toDouble(),
            )
        }

        fun segment(from: Vector3f, to: Vector3f, faint: Boolean) {
            segments += VfxWireSegment(place(from), place(to), faint)
        }

        fun sectorPoint(distance: Float, theta: Double): Vector3f =
            Vector3f(sin(theta).toFloat() * distance, 0f, cos(theta).toFloat() * distance)

        fun sectorArc(radius: Float, from: Double, to: Double, faint: Boolean) {
            var previous = sectorPoint(radius, from)
            for (index in 1..SEGMENTS) {
                val theta = from + (to - from) * (index.toDouble() / SEGMENTS)
                val next = sectorPoint(radius, theta)
                segment(previous, next, faint)
                previous = next
            }
        }

        fun arc(radius: Float, plane: Int, from: Double, to: Double, faint: Boolean) {
            var previous = point(radius, plane, 0f, from)
            for (index in 1..SEGMENTS) {
                val angle = from + (to - from) * (index.toDouble() / SEGMENTS)
                val next = point(radius, plane, 0f, angle)
                segment(previous, next, faint)
                previous = next
            }
        }

        fun circle(radius: Float, plane: Int, height: Float, faint: Boolean) {
            var previous = point(radius, plane, height, 0.0)
            for (index in 1..SEGMENTS) {
                val angle = index.toDouble() / SEGMENTS * PI * 2.0
                val next = point(radius, plane, height, angle)
                segment(previous, next, faint)
                previous = next
            }
        }

        fun box(hx: Float, hy: Float, hz: Float) {
            val corners = arrayOf(
                Vector3f(-hx, -hy, -hz), Vector3f(hx, -hy, -hz), Vector3f(hx, -hy, hz), Vector3f(-hx, -hy, hz),
                Vector3f(-hx, hy, -hz), Vector3f(hx, hy, -hz), Vector3f(hx, hy, hz), Vector3f(-hx, hy, hz),
            )
            val edges = intArrayOf(0, 1, 1, 2, 2, 3, 3, 0, 4, 5, 5, 6, 6, 7, 7, 4, 0, 4, 1, 5, 2, 6, 3, 7)
            var index = 0
            while (index < edges.size) {
                segment(corners[edges[index]], corners[edges[index + 1]], false)
                index += 2
            }
        }

        fun cross(size: Float) {
            segment(Vector3f(-size, 0f, 0f), Vector3f(size, 0f, 0f), false)
            segment(Vector3f(0f, -size, 0f), Vector3f(0f, size, 0f), false)
            segment(Vector3f(0f, 0f, -size), Vector3f(0f, 0f, size), false)
        }

        private fun point(radius: Float, plane: Int, height: Float, angle: Double): Vector3f {
            val u = cos(angle).toFloat() * radius
            val v = sin(angle).toFloat() * radius
            return when (plane) {
                PLANE_XZ -> Vector3f(u, height, v)
                PLANE_XY -> Vector3f(u, v, height)
                else -> Vector3f(height, u, v)
            }
        }
    }
}
