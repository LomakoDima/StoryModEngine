package com.dimalab.storymodengine.client.editor.gizmo

import com.dimalab.storymodengine.client.ui.render.UiPoint
import kotlin.math.abs
import kotlin.math.sqrt

/** Screen-space picking for gizmo handles — a port of HollowEngine's `GizmoPicker`. */
object GizmoPicker {

    private const val LINE_THRESHOLD_PX = 5f

    /** The handle under (x, y): the closest one, ties going to the one nearer the camera. */
    fun pick(handles: List<GizmoHandle>, x: Float, y: Float): GizmoHandle? {
        var best: GizmoHandle? = null
        var bestScore = Float.POSITIVE_INFINITY
        var bestDepth = Float.POSITIVE_INFINITY
        for (handle in handles) {
            val score = distanceTo(handle.pick, x, y) ?: continue
            if (score < bestScore - 0.001f || (abs(score - bestScore) <= 0.001f && handle.depth < bestDepth)) {
                best = handle
                bestScore = score
                bestDepth = handle.depth
            }
        }
        return best
    }

    private fun distanceTo(primitive: PickPrimitive, x: Float, y: Float): Float? = when (primitive) {
        is PickPrimitive.Line -> {
            val points = if (primitive.closed && primitive.points.isNotEmpty()) primitive.points + primitive.points.first() else primitive.points
            polylineDistance(points, x, y).takeIf { it <= LINE_THRESHOLD_PX }
        }
        is PickPrimitive.Polygon ->
            if (pointInPolygon(primitive.points, x, y)) {
                -1f
            } else {
                polylineDistance(primitive.points + primitive.points.first(), x, y).takeIf { it <= LINE_THRESHOLD_PX }
            }
        is PickPrimitive.Disc -> {
            val dx = x - primitive.center.x
            val dy = y - primitive.center.y
            val distance = sqrt(dx * dx + dy * dy)
            if (distance <= primitive.radius) distance - primitive.radius else null
        }
    }

    private fun polylineDistance(points: List<UiPoint>, x: Float, y: Float): Float {
        if (points.isEmpty()) {
            return Float.POSITIVE_INFINITY
        }
        if (points.size == 1) {
            val dx = x - points[0].x
            val dy = y - points[0].y
            return sqrt(dx * dx + dy * dy)
        }
        var min = Float.POSITIVE_INFINITY
        for (i in 0 until points.size - 1) {
            min = minOf(min, segmentDistance(points[i], points[i + 1], x, y))
        }
        return min
    }

    private fun segmentDistance(a: UiPoint, b: UiPoint, x: Float, y: Float): Float {
        val abx = b.x - a.x
        val aby = b.y - a.y
        val lengthSq = abx * abx + aby * aby
        val t = if (lengthSq < 1e-6f) 0f else (((x - a.x) * abx + (y - a.y) * aby) / lengthSq).coerceIn(0f, 1f)
        val dx = x - (a.x + abx * t)
        val dy = y - (a.y + aby * t)
        return sqrt(dx * dx + dy * dy)
    }

    private fun pointInPolygon(points: List<UiPoint>, x: Float, y: Float): Boolean {
        var inside = false
        var j = points.size - 1
        for (i in points.indices) {
            val pi = points[i]
            val pj = points[j]
            if ((pi.y > y) != (pj.y > y) && x < (pj.x - pi.x) * (y - pi.y) / (pj.y - pi.y) + pi.x) {
                inside = !inside
            }
            j = i
        }
        return inside
    }
}
