package com.dimalab.storymodengine.client.editor.gizmo

import com.dimalab.storymodengine.client.ui.render.UiPoint
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import org.joml.Quaternionf
import org.joml.Vector3f
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

enum class GizmoEditMode { TRANSLATE, ROTATE, SCALE }

/** Which manipulator a screen handle drives. */
enum class GizmoHandleId {
    AXIS_X, AXIS_Y, AXIS_Z,
    PLANE_X, PLANE_Y, PLANE_Z,
    ROTATE_X, ROTATE_Y, ROTATE_Z,
    SCALE_X, SCALE_Y, SCALE_Z,
    CENTER, SCALE_UNIFORM,
}

/** The screen shape a handle is hit-tested against (see [GizmoPicker]). */
sealed interface PickPrimitive {
    data class Line(val points: List<UiPoint>, val closed: Boolean) : PickPrimitive
    data class Polygon(val points: List<UiPoint>) : PickPrimitive
    data class Disc(val center: UiPoint, val radius: Float) : PickPrimitive
}

data class GizmoStroke(val points: List<UiPoint>, val closed: Boolean = false)

/**
 * One interactive handle resolved into screen space for a frame: [renderLines] to stroke, an optional [fillPolygon]
 * (plane squares, scale cubes), and [worldOrigin]/[worldAxis] for the manipulator.
 */
data class GizmoHandle(
    val id: GizmoHandleId,
    val worldOrigin: Vec3,
    val worldAxis: Vec3?,
    val renderLines: List<GizmoStroke>,
    val fillPolygon: List<UiPoint>?,
    val color: Int,
    val width: Float,
    val depth: Float,
    val pick: PickPrimitive,
)

object GizmoColors {
    const val AXIS_X = 0xFFF54D47.toInt()
    const val AXIS_Y = 0xFF85CC52.toInt()
    const val AXIS_Z = 0xFF4794FA.toInt()
    const val CENTER = 0xFFF2F5FA.toInt()

    const val BOUNDS = 0x8CADB3BD.toInt()
    const val BOUNDS_HOVER = 0xD966E6FF.toInt()
    const val BOUNDS_ACTIVE = 0xF2FFCC40.toInt()

    const val SECTOR_FILL = 0x40FFD952
    const val SECTOR_STROKE = 0xE6FFDB57.toInt()

    fun highlighted(color: Int): Int {
        val boost = 71
        val red = (((color ushr 16) and 0xFF) + boost).coerceAtMost(255)
        val green = (((color ushr 8) and 0xFF) + boost).coerceAtMost(255)
        val blue = ((color and 0xFF) + boost).coerceAtMost(255)
        return (color and 0xFF000000.toInt()) or (red shl 16) or (green shl 8) or blue
    }

    fun withAlpha(color: Int, alpha: Float): Int =
        (color and 0x00FFFFFF) or ((alpha.coerceIn(0f, 1f) * 255f).toInt() shl 24)
}

/**
 * Builds the gizmo's screen-space geometry — a port of HollowEngine's `GizmoGeometry`. Sizes are GUI units (a
 * quarter smaller than HollowEngine's, whose overlay units are finer), turned into world lengths at the origin's
 * distance, so the gizmo keeps one size on screen however far the prop is.
 */
object GizmoGeometry {

    private const val AXIS_LENGTH_PX = 29f
    private const val ARROW_HEAD_PX = 6f
    private const val PLANE_OFFSET = 0.36f
    private const val PLANE_HALF = 0.17f
    private const val RING_RADIUS_PX = 27f
    private const val RING_SEGMENTS = 72
    private const val CENTER_RADIUS_PX = 5f
    private const val SCALE_CUBE_PX = 5f
    private const val CIRCLE_SEGMENTS = 48

    private const val AXIS_WIDTH = 1.3f
    private const val RING_WIDTH = 1.3f

    fun buildHandles(translation: Vec3, rotation: Quaternionf, mode: GizmoEditMode, cullRings: Boolean = true): List<GizmoHandle> {
        val projector = WorldToScreenProjector
        val origin = translation
        // Moving works along world axes, as in HollowEngine; turning and scaling follow the prop's own axes.
        val basis = if (mode == GizmoEditMode.TRANSLATE) Quaternionf() else rotation
        val ax = Vector3f(1f, 0f, 0f).rotate(basis)
        val ay = Vector3f(0f, 1f, 0f).rotate(basis)
        val az = Vector3f(0f, 0f, 1f).rotate(basis)
        val perPixel = projector.worldPerPixel(origin)
        val originScreen = projector.project(origin)
        if (!originScreen.onScreen) {
            return emptyList()
        }
        val originPoint = UiPoint(originScreen.x, originScreen.y)

        return when (mode) {
            GizmoEditMode.TRANSLATE -> buildList {
                axisArrow(GizmoHandleId.AXIS_X, origin, ax, perPixel, GizmoColors.AXIS_X)?.let { add(it) }
                axisArrow(GizmoHandleId.AXIS_Y, origin, ay, perPixel, GizmoColors.AXIS_Y)?.let { add(it) }
                axisArrow(GizmoHandleId.AXIS_Z, origin, az, perPixel, GizmoColors.AXIS_Z)?.let { add(it) }
                planeQuad(GizmoHandleId.PLANE_X, origin, ax, ay, az, perPixel, GizmoColors.AXIS_X)?.let { add(it) }
                planeQuad(GizmoHandleId.PLANE_Y, origin, ay, az, ax, perPixel, GizmoColors.AXIS_Y)?.let { add(it) }
                planeQuad(GizmoHandleId.PLANE_Z, origin, az, ax, ay, perPixel, GizmoColors.AXIS_Z)?.let { add(it) }
                add(discHandle(GizmoHandleId.CENTER, origin, originPoint, CENTER_RADIUS_PX, GizmoColors.CENTER, originScreen.depth))
            }

            GizmoEditMode.ROTATE -> buildList {
                rotationRing(GizmoHandleId.ROTATE_X, origin, ax, ay, az, perPixel, cullRings, GizmoColors.AXIS_X)?.let { add(it) }
                rotationRing(GizmoHandleId.ROTATE_Y, origin, ay, az, ax, perPixel, cullRings, GizmoColors.AXIS_Y)?.let { add(it) }
                rotationRing(GizmoHandleId.ROTATE_Z, origin, az, ax, ay, perPixel, cullRings, GizmoColors.AXIS_Z)?.let { add(it) }
            }

            GizmoEditMode.SCALE -> buildList {
                scaleAxis(GizmoHandleId.SCALE_X, origin, ax, perPixel, GizmoColors.AXIS_X)?.let { add(it) }
                scaleAxis(GizmoHandleId.SCALE_Y, origin, ay, perPixel, GizmoColors.AXIS_Y)?.let { add(it) }
                scaleAxis(GizmoHandleId.SCALE_Z, origin, az, perPixel, GizmoColors.AXIS_Z)?.let { add(it) }
                add(cubeHandle(GizmoHandleId.SCALE_UNIFORM, origin, originPoint, SCALE_CUBE_PX + 1.5f, GizmoColors.CENTER, originScreen.depth))
            }
        }
    }

    private fun axisArrow(id: GizmoHandleId, origin: Vec3, axis: Vector3f, perPixel: Float, color: Int): GizmoHandle? {
        val projector = WorldToScreenProjector
        val length = (perPixel * AXIS_LENGTH_PX).toDouble()
        val tip = origin.add(axis.x * length, axis.y * length, axis.z * length)
        val start = projector.project(origin)
        val end = projector.project(tip)
        if (!start.onScreen || !end.onScreen) {
            return null
        }
        val startPoint = UiPoint(start.x, start.y)
        val endPoint = UiPoint(end.x, end.y)
        val lines = listOf(GizmoStroke(listOf(startPoint, endPoint)), arrowHead(startPoint, endPoint))
        return GizmoHandle(
            id, origin, worldVec(axis), lines, fillPolygon = null, color = color,
            width = AXIS_WIDTH, depth = end.depth, pick = PickPrimitive.Line(listOf(startPoint, endPoint), closed = false),
        )
    }

    private fun arrowHead(start: UiPoint, end: UiPoint): GizmoStroke {
        val dx = end.x - start.x
        val dy = end.y - start.y
        val length = hypot(dx, dy)
        if (length < 1e-3f) {
            return GizmoStroke(emptyList())
        }
        val ux = dx / length
        val uy = dy / length
        val baseX = end.x - ux * ARROW_HEAD_PX
        val baseY = end.y - uy * ARROW_HEAD_PX
        val half = ARROW_HEAD_PX * 0.5f
        val left = UiPoint(baseX - uy * half, baseY + ux * half)
        val right = UiPoint(baseX + uy * half, baseY - ux * half)
        return GizmoStroke(listOf(left, end, right), closed = false)
    }

    private fun planeQuad(
        id: GizmoHandleId, origin: Vec3, normal: Vector3f, spanA: Vector3f, spanB: Vector3f, perPixel: Float, color: Int,
    ): GizmoHandle? {
        val projector = WorldToScreenProjector
        val length = perPixel * AXIS_LENGTH_PX
        val offset = (length * PLANE_OFFSET).toDouble()
        val half = length * PLANE_HALF
        val center = origin.add((spanA.x + spanB.x) * offset, (spanA.y + spanB.y) * offset, (spanA.z + spanB.z) * offset)
        val corners = listOf(
            cornerWorld(center, spanA, spanB, -half, -half),
            cornerWorld(center, spanA, spanB, half, -half),
            cornerWorld(center, spanA, spanB, half, half),
            cornerWorld(center, spanA, spanB, -half, half),
        )
        val screen = corners.map { projector.project(it) }
        if (screen.any { !it.onScreen }) {
            return null
        }
        val points = screen.map { UiPoint(it.x, it.y) }
        return GizmoHandle(
            id, origin, worldVec(normal), listOf(GizmoStroke(points, closed = true)), fillPolygon = points,
            color = color, width = AXIS_WIDTH, depth = screen.map { it.depth }.average().toFloat(),
            pick = PickPrimitive.Polygon(points),
        )
    }

    private fun cornerWorld(center: Vec3, a: Vector3f, b: Vector3f, ka: Float, kb: Float): Vec3 =
        center.add((a.x * ka + b.x * kb).toDouble(), (a.y * ka + b.y * kb).toDouble(), (a.z * ka + b.z * kb).toDouble())

    private fun rotationRing(
        id: GizmoHandleId, origin: Vec3, axis: Vector3f, u: Vector3f, v: Vector3f, perPixel: Float, cull: Boolean, color: Int,
    ): GizmoHandle? {
        val projector = WorldToScreenProjector
        val radius = perPixel * RING_RADIUS_PX
        val worldPoints = ArrayList<Vec3>(RING_SEGMENTS + 1)
        val points = ArrayList<UiPoint>(RING_SEGMENTS + 1)
        var depthSum = 0f
        for (i in 0..RING_SEGMENTS) {
            val angle = i.toDouble() / RING_SEGMENTS * Math.PI * 2.0
            val c = cos(angle).toFloat() * radius
            val s = sin(angle).toFloat() * radius
            val world = origin.add((u.x * c + v.x * s).toDouble(), (u.y * c + v.y * s).toDouble(), (u.z * c + v.z * s).toDouble())
            val projected = projector.project(world)
            if (!projected.onScreen) {
                return null
            }
            worldPoints += world
            points += UiPoint(projected.x, projected.y)
            depthSum += projected.depth
        }
        val depthMean = depthSum / points.size
        val pick = PickPrimitive.Line(points, closed = true)

        val toCamera = projector.cameraPosition.subtract(origin)
        val cameraDistance = toCamera.length()
        val faceOn = cameraDistance < 1e-6 || abs(worldVec(axis).dot(toCamera)) / cameraDistance > 0.9
        if (!cull || faceOn) {
            return GizmoHandle(
                id, origin, worldVec(axis), listOf(GizmoStroke(points, closed = true)), fillPolygon = null,
                color = color, width = RING_WIDTH, depth = depthMean, pick = pick,
            )
        }

        // Only the half of the ring facing the camera is drawn, as in HollowEngine; the back half would read as clutter.
        val front = BooleanArray(RING_SEGMENTS + 1) { worldPoints[it].subtract(origin).dot(toCamera) > 0.0 }
        val arcs = ArrayList<GizmoStroke>()
        var current: ArrayList<UiPoint>? = null
        for (i in 0 until RING_SEGMENTS) {
            if (front[i] && front[i + 1]) {
                val run = current ?: ArrayList<UiPoint>().also { current = it; it += points[i] }
                run += points[i + 1]
            } else {
                current?.let { arcs += GizmoStroke(it) }
                current = null
            }
        }
        current?.let { arcs += GizmoStroke(it) }
        return GizmoHandle(
            id, origin, worldVec(axis), arcs, fillPolygon = null, color = color,
            width = RING_WIDTH, depth = depthMean, pick = pick,
        )
    }

    private fun scaleAxis(id: GizmoHandleId, origin: Vec3, axis: Vector3f, perPixel: Float, color: Int): GizmoHandle? {
        val projector = WorldToScreenProjector
        val length = (perPixel * AXIS_LENGTH_PX).toDouble()
        val tip = origin.add(axis.x * length, axis.y * length, axis.z * length)
        val start = projector.project(origin)
        val end = projector.project(tip)
        if (!start.onScreen || !end.onScreen) {
            return null
        }
        val startPoint = UiPoint(start.x, start.y)
        val endPoint = UiPoint(end.x, end.y)
        val cube = squareAround(endPoint, SCALE_CUBE_PX)
        return GizmoHandle(
            id, origin, worldVec(axis),
            listOf(GizmoStroke(listOf(startPoint, endPoint)), GizmoStroke(cube, closed = true)),
            fillPolygon = cube, color = color, width = AXIS_WIDTH, depth = end.depth,
            pick = PickPrimitive.Line(listOf(startPoint, endPoint), closed = false),
        )
    }

    private fun cubeHandle(id: GizmoHandleId, origin: Vec3, center: UiPoint, half: Float, color: Int, depth: Float): GizmoHandle {
        val cube = squareAround(center, half)
        return GizmoHandle(
            id, origin, worldAxis = null, listOf(GizmoStroke(cube, closed = true)), fillPolygon = cube,
            color = color, width = RING_WIDTH, depth = depth, pick = PickPrimitive.Disc(center, half + 1.5f),
        )
    }

    private fun discHandle(id: GizmoHandleId, origin: Vec3, center: UiPoint, radius: Float, color: Int, depth: Float): GizmoHandle =
        GizmoHandle(
            id, origin, worldAxis = null, listOf(GizmoStroke(screenCircle(center, radius), closed = true)),
            fillPolygon = null, color = color, width = 1.5f, depth = depth, pick = PickPrimitive.Disc(center, radius),
        )

    private fun squareAround(center: UiPoint, half: Float): List<UiPoint> = listOf(
        UiPoint(center.x - half, center.y - half),
        UiPoint(center.x + half, center.y - half),
        UiPoint(center.x + half, center.y + half),
        UiPoint(center.x - half, center.y + half),
    )

    private fun screenCircle(center: UiPoint, radius: Float): List<UiPoint> =
        (0..CIRCLE_SEGMENTS).map { i ->
            val angle = i.toDouble() / CIRCLE_SEGMENTS * Math.PI * 2.0
            UiPoint(center.x + cos(angle).toFloat() * radius, center.y + sin(angle).toFloat() * radius)
        }

    /**
     * The filled sector between [startAngle] and [endAngle] (radians) in the plane perpendicular to [axis], fanned from the
     * origin — the rotation drag readout. Its basis matches [GizmoManipulator]'s angle measurement.
     */
    fun buildRotationSector(origin: Vec3, axis: Vec3, startAngle: Double, endAngle: Double, perPixel: Float): List<UiPoint>? {
        val projector = WorldToScreenProjector
        val radius = perPixel * RING_RADIUS_PX * 0.92f
        val u = perpendicular(axis)
        val v = axis.cross(u)
        val originScreen = projector.project(origin)
        if (!originScreen.onScreen) {
            return null
        }
        val steps = 48
        val points = ArrayList<UiPoint>(steps + 2)
        points += UiPoint(originScreen.x, originScreen.y)
        for (i in 0..steps) {
            val angle = startAngle + (endAngle - startAngle) * (i.toDouble() / steps)
            val c = cos(angle) * radius
            val s = sin(angle) * radius
            val projected = projector.project(origin.add(u.x * c + v.x * s, u.y * c + v.y * s, u.z * c + v.z * s))
            if (!projected.onScreen) {
                return null
            }
            points += UiPoint(projected.x, projected.y)
        }
        return points
    }

    fun perpendicular(normal: Vec3): Vec3 {
        val reference = if (abs(normal.y) < 0.99) Vec3(0.0, 1.0, 0.0) else Vec3(1.0, 0.0, 0.0)
        return normal.cross(reference).normalize()
    }

    private fun worldVec(v: Vector3f): Vec3 = Vec3(v.x.toDouble(), v.y.toDouble(), v.z.toDouble())

    /** The 12 edges of [bounds] projected to the screen, or none when any corner is behind the camera. */
    fun buildBoundsEdges(bounds: AABB): List<List<UiPoint>> {
        val projector = WorldToScreenProjector
        val corners = boxCorners(bounds)
        val screen = arrayOfNulls<UiPoint>(8)
        for (i in corners.indices) {
            val projected = projector.project(corners[i])
            if (!projected.onScreen) {
                return emptyList()
            }
            screen[i] = UiPoint(projected.x, projected.y)
        }
        val edges = intArrayOf(0, 1, 1, 2, 2, 3, 3, 0, 4, 5, 5, 6, 6, 7, 7, 4, 0, 4, 1, 5, 2, 6, 3, 7)
        return (edges.indices step 2).map { listOf(screen[edges[it]]!!, screen[edges[it + 1]]!!) }
    }

    fun boxCorners(bounds: AABB): Array<Vec3> = arrayOf(
        Vec3(bounds.minX, bounds.minY, bounds.minZ), Vec3(bounds.maxX, bounds.minY, bounds.minZ),
        Vec3(bounds.maxX, bounds.minY, bounds.maxZ), Vec3(bounds.minX, bounds.minY, bounds.maxZ),
        Vec3(bounds.minX, bounds.maxY, bounds.minZ), Vec3(bounds.maxX, bounds.maxY, bounds.minZ),
        Vec3(bounds.maxX, bounds.maxY, bounds.maxZ), Vec3(bounds.minX, bounds.maxY, bounds.maxZ),
    )
}
