package com.dimalab.storymodengine.client.editor.gizmo

import com.dimalab.storymodengine.client.ui.render.UiPoint
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import org.joml.Quaternionf
import org.joml.Vector3f
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

enum class GizmoEditMode { TRANSLATE, ROTATE, SCALE }

enum class GizmoHandleId {
    AXIS_X, AXIS_Y, AXIS_Z,
    PLANE_X, PLANE_Y, PLANE_Z,
    ROTATE_X, ROTATE_Y, ROTATE_Z,
    SCALE_X, SCALE_Y, SCALE_Z,
    CENTER, SCALE_UNIFORM,
    DISTANCE_X, DISTANCE_Y, DISTANCE_Z,
}

val GizmoHandleId.mode: GizmoEditMode
    get() = when (this) {
        GizmoHandleId.ROTATE_X, GizmoHandleId.ROTATE_Y, GizmoHandleId.ROTATE_Z -> GizmoEditMode.ROTATE
        GizmoHandleId.SCALE_X, GizmoHandleId.SCALE_Y, GizmoHandleId.SCALE_Z, GizmoHandleId.SCALE_UNIFORM -> GizmoEditMode.SCALE
        else -> GizmoEditMode.TRANSLATE
    }

val GizmoHandleId.isRotation: Boolean
    get() = this == GizmoHandleId.ROTATE_X || this == GizmoHandleId.ROTATE_Y || this == GizmoHandleId.ROTATE_Z

val GizmoHandleId.isSolid: Boolean
    get() = when (this) {
        GizmoHandleId.AXIS_X, GizmoHandleId.AXIS_Y, GizmoHandleId.AXIS_Z,
        GizmoHandleId.SCALE_X, GizmoHandleId.SCALE_Y, GizmoHandleId.SCALE_Z, GizmoHandleId.SCALE_UNIFORM,
        GizmoHandleId.DISTANCE_X, GizmoHandleId.DISTANCE_Y, GizmoHandleId.DISTANCE_Z -> true
        else -> false
    }

sealed interface PickPrimitive {
    data class Line(val points: List<UiPoint>, val closed: Boolean) : PickPrimitive
    data class Polygon(val points: List<UiPoint>) : PickPrimitive
    data class Disc(val center: UiPoint, val radius: Float) : PickPrimitive
}

data class GizmoStroke(val points: List<UiPoint>, val closed: Boolean = false, val emphasis: Float = 1f)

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
    val emphasis: Float = 1f,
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

    const val SHAPE = 0xE6FAC759.toInt()
    const val SHAPE_FAINT = 0x73FAC759
    const val SHAPE_HANDLE = 0xFFFFE68C.toInt()
    const val SHAPE_ANGLE = 0xFFBF8CFF.toInt()

    fun highlighted(color: Int): Int {
        val boost = 71
        val red = (((color ushr 16) and 0xFF) + boost).coerceAtMost(255)
        val green = (((color ushr 8) and 0xFF) + boost).coerceAtMost(255)
        val blue = ((color and 0xFF) + boost).coerceAtMost(255)
        return (color and 0xFF000000.toInt()) or (red shl 16) or (green shl 8) or blue
    }

    fun withAlpha(color: Int, alpha: Float): Int =
        (color and 0x00FFFFFF) or ((alpha.coerceIn(0f, 1f) * 255f).toInt() shl 24)

    fun scaleAlpha(color: Int, factor: Float): Int =
        withAlpha(color, ((color ushr 24) and 0xFF) / 255f * factor)
}

class GizmoGeometry(private val projector: GizmoProjector) {

    fun buildHandles(
        translation: Vec3,
        rotation: Quaternionf,
        modes: Set<GizmoEditMode>,
        basisOverride: Quaternionf? = null,
    ): List<GizmoHandle> {
        if (modes.isEmpty()) {
            return emptyList()
        }
        val origin = translation
        val perPixel = projector.worldPerPixel(origin)
        val originScreen = projector.project(origin)
        if (!originScreen.onScreen) {
            return emptyList()
        }
        val originPoint = UiPoint(originScreen.x, originScreen.y)
        val local = basisOverride ?: rotation
        val lx = Vector3f(1f, 0f, 0f).rotate(local)
        val ly = Vector3f(0f, 1f, 0f).rotate(local)
        val lz = Vector3f(0f, 0f, 1f).rotate(local)
        val move = basisOverride ?: Quaternionf()
        val mx = Vector3f(1f, 0f, 0f).rotate(move)
        val my = Vector3f(0f, 1f, 0f).rotate(move)
        val mz = Vector3f(0f, 0f, 1f).rotate(move)
        val translate = GizmoEditMode.TRANSLATE in modes
        val combined = modes.size > 1

        return buildList {
            if (translate) {
                axisArrow(GizmoHandleId.AXIS_X, origin, mx, perPixel, GizmoColors.AXIS_X)?.let(::add)
                axisArrow(GizmoHandleId.AXIS_Y, origin, my, perPixel, GizmoColors.AXIS_Y)?.let(::add)
                axisArrow(GizmoHandleId.AXIS_Z, origin, mz, perPixel, GizmoColors.AXIS_Z)?.let(::add)
                planeQuad(GizmoHandleId.PLANE_X, origin, mx, my, mz, perPixel, GizmoColors.AXIS_X)?.let(::add)
                planeQuad(GizmoHandleId.PLANE_Y, origin, my, mz, mx, perPixel, GizmoColors.AXIS_Y)?.let(::add)
                planeQuad(GizmoHandleId.PLANE_Z, origin, mz, mx, my, perPixel, GizmoColors.AXIS_Z)?.let(::add)
                add(discHandle(GizmoHandleId.CENTER, origin, originPoint, CENTER_RADIUS_PX, GizmoColors.CENTER, originScreen.depth))
            }

            if (GizmoEditMode.ROTATE in modes) {
                val radius = if (combined) COMBINED_RING_RADIUS_PX else RING_RADIUS_PX
                rotationRing(GizmoHandleId.ROTATE_X, origin, lx, ly, lz, perPixel, radius, GizmoColors.AXIS_X)?.let(::add)
                rotationRing(GizmoHandleId.ROTATE_Y, origin, ly, lz, lx, perPixel, radius, GizmoColors.AXIS_Y)?.let(::add)
                rotationRing(GizmoHandleId.ROTATE_Z, origin, lz, lx, ly, perPixel, radius, GizmoColors.AXIS_Z)?.let(::add)
            }

            if (GizmoEditMode.SCALE in modes) {
                val basis = Triple(lx, ly, lz)
                scaleAxis(GizmoHandleId.SCALE_X, origin, lx, basis, perPixel, translate, GizmoColors.AXIS_X)?.let(::add)
                scaleAxis(GizmoHandleId.SCALE_Y, origin, ly, basis, perPixel, translate, GizmoColors.AXIS_Y)?.let(::add)
                scaleAxis(GizmoHandleId.SCALE_Z, origin, lz, basis, perPixel, translate, GizmoColors.AXIS_Z)?.let(::add)
                if (!translate) {
                    cubeHandle(GizmoHandleId.SCALE_UNIFORM, origin, basis, perPixel * (SCALE_CUBE_PX + 1.5f), GizmoColors.CENTER)?.let(::add)
                }
            }
        }
    }

    fun buildScalarHandle(id: GizmoHandleId, origin: Vec3, axis: Vec3, distance: Double, color: Int): GizmoHandle? {
        val tip = origin.add(axis.x * distance, axis.y * distance, axis.z * distance)
        val start = projector.project(origin)
        val end = projector.project(tip)
        if (!start.onScreen || !end.onScreen) {
            return null
        }
        val perPixel = projector.worldPerPixel(tip)
        val cube = projectedCube(tip, UNIT_BASIS, perPixel * SCALE_CUBE_PX) ?: return null
        val startPoint = UiPoint(start.x, start.y)
        val endPoint = UiPoint(end.x, end.y)
        return GizmoHandle(
            id, origin, axis,
            listOf(GizmoStroke(listOf(startPoint, endPoint)), GizmoStroke(cube, closed = true)),
            fillPolygon = cube, color = color, width = AXIS_WIDTH, depth = end.depth,
            pick = PickPrimitive.Polygon(cube),
            emphasis = facingEmphasis(origin, axis),
        )
    }

    private fun axisArrow(id: GizmoHandleId, origin: Vec3, axis: Vector3f, perPixel: Float, color: Int): GizmoHandle? {
        val direction = worldVec(axis)
        val length = (perPixel * AXIS_LENGTH_PX).toDouble()
        val tip = origin.add(direction.scale(length))
        val coneBase = origin.add(direction.scale(length - perPixel * CONE_LENGTH_PX))
        val start = projector.project(origin)
        val end = projector.project(tip)
        val shaftEnd = projector.project(coneBase)
        if (!start.onScreen || !end.onScreen || !shaftEnd.onScreen) {
            return null
        }
        val cone = cone(tip, direction, perPixel) ?: return null
        val startPoint = UiPoint(start.x, start.y)
        val endPoint = UiPoint(end.x, end.y)
        return GizmoHandle(
            id, origin, direction,
            listOf(GizmoStroke(listOf(startPoint, UiPoint(shaftEnd.x, shaftEnd.y))), GizmoStroke(cone, closed = true)),
            fillPolygon = cone, color = color, width = AXIS_WIDTH, depth = end.depth,
            pick = PickPrimitive.Line(listOf(startPoint, endPoint), closed = false),
            emphasis = facingEmphasis(origin, direction),
        )
    }

    private fun cone(tip: Vec3, axis: Vec3, perPixel: Float): List<UiPoint>? {
        val base = tip.subtract(axis.scale((perPixel * CONE_LENGTH_PX).toDouble()))
        val radius = (perPixel * CONE_RADIUS_PX).toDouble()
        val u = perpendicular(axis)
        val v = axis.cross(u)
        val apex = projector.project(tip)
        if (!apex.onScreen) {
            return null
        }
        val points = ArrayList<UiPoint>(CONE_SEGMENTS + 1)
        points += UiPoint(apex.x, apex.y)
        for (i in 0 until CONE_SEGMENTS) {
            val angle = i.toDouble() / CONE_SEGMENTS * Math.PI * 2.0
            val world = base.add(u.scale(cos(angle) * radius)).add(v.scale(sin(angle) * radius))
            val projected = projector.project(world)
            if (!projected.onScreen) {
                return null
            }
            points += UiPoint(projected.x, projected.y)
        }
        return convexHull(points)
    }

    private fun planeQuad(
        id: GizmoHandleId, origin: Vec3, normal: Vector3f, spanA: Vector3f, spanB: Vector3f, perPixel: Float, color: Int,
    ): GizmoHandle? {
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
        val facing = abs(viewFacing(origin, worldVec(normal)))
        return GizmoHandle(
            id, origin, worldVec(normal), listOf(GizmoStroke(points, closed = true)), fillPolygon = points,
            color = color, width = AXIS_WIDTH, depth = screen.map { it.depth }.average().toFloat(),
            pick = PickPrimitive.Polygon(points),
            emphasis = EDGE_ON_PLANE_EMPHASIS + (1f - EDGE_ON_PLANE_EMPHASIS) * facing,
        )
    }

    private fun cornerWorld(center: Vec3, a: Vector3f, b: Vector3f, ka: Float, kb: Float): Vec3 =
        center.add((a.x * ka + b.x * kb).toDouble(), (a.y * ka + b.y * kb).toDouble(), (a.z * ka + b.z * kb).toDouble())

    private fun rotationRing(
        id: GizmoHandleId, origin: Vec3, axis: Vector3f, u: Vector3f, v: Vector3f,
        perPixel: Float, radiusPx: Float, color: Int,
    ): GizmoHandle? {
        val radius = perPixel * radiusPx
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
        val faceOn = toCamera.length() < 1e-6 || abs(viewFacing(origin, worldVec(axis))) > 0.9
        if (faceOn) {
            return GizmoHandle(
                id, origin, worldVec(axis), listOf(GizmoStroke(points, closed = true)), fillPolygon = null,
                color = color, width = RING_WIDTH, depth = depthMean, pick = pick,
            )
        }
        val front = BooleanArray(RING_SEGMENTS + 1) { worldPoints[it].subtract(origin).dot(toCamera) > 0.0 }
        val arcs = ArrayList<GizmoStroke>()
        var run = ArrayList<UiPoint>().apply { add(points[0]) }
        var runFront = front[0] && front[1]
        for (i in 0 until RING_SEGMENTS) {
            val segmentFront = front[i] && front[i + 1]
            if (segmentFront != runFront) {
                arcs += GizmoStroke(run, emphasis = if (runFront) 1f else RING_BACK_EMPHASIS)
                run = arrayListOf(points[i])
                runFront = segmentFront
            }
            run += points[i + 1]
        }
        arcs += GizmoStroke(run, emphasis = if (runFront) 1f else RING_BACK_EMPHASIS)
        arcs.sortBy { it.emphasis }
        return GizmoHandle(
            id, origin, worldVec(axis), arcs, fillPolygon = null, color = color,
            width = RING_WIDTH, depth = depthMean, pick = pick,
        )
    }

    private fun scaleAxis(
        id: GizmoHandleId, origin: Vec3, axis: Vector3f, basis: Triple<Vector3f, Vector3f, Vector3f>,
        perPixel: Float, besideArrows: Boolean, color: Int,
    ): GizmoHandle? {
        val direction = worldVec(axis)
        val length = perPixel * if (besideArrows) COMBINED_SCALE_LENGTH_PX else AXIS_LENGTH_PX
        val tip = origin.add(direction.scale(length.toDouble()))
        val start = projector.project(origin)
        val end = projector.project(tip)
        if (!start.onScreen || !end.onScreen) {
            return null
        }
        val cube = projectedCube(tip, basis, perPixel * SCALE_CUBE_PX) ?: return null
        val startPoint = UiPoint(start.x, start.y)
        val endPoint = UiPoint(end.x, end.y)
        val lines = buildList {
            if (!besideArrows) add(GizmoStroke(listOf(startPoint, endPoint)))
            add(GizmoStroke(cube, closed = true))
        }
        return GizmoHandle(
            id, origin, direction, lines, fillPolygon = cube, color = color, width = AXIS_WIDTH, depth = end.depth,
            pick = if (besideArrows) PickPrimitive.Polygon(cube) else PickPrimitive.Line(listOf(startPoint, endPoint), closed = false),
            emphasis = facingEmphasis(origin, direction),
        )
    }

    private fun cubeHandle(
        id: GizmoHandleId, origin: Vec3, basis: Triple<Vector3f, Vector3f, Vector3f>, half: Float, color: Int,
    ): GizmoHandle? {
        val screen = projector.project(origin)
        if (!screen.onScreen) {
            return null
        }
        val cube = projectedCube(origin, basis, half) ?: return null
        return GizmoHandle(
            id, origin, worldAxis = null, listOf(GizmoStroke(cube, closed = true)), fillPolygon = cube,
            color = color, width = RING_WIDTH, depth = screen.depth, pick = PickPrimitive.Polygon(cube),
        )
    }

    private fun projectedCube(center: Vec3, basis: Triple<Vector3f, Vector3f, Vector3f>, half: Float): List<UiPoint>? {
        val (a, b, c) = basis
        val points = ArrayList<UiPoint>(8)
        for (sa in SIGNS) for (sb in SIGNS) for (sc in SIGNS) {
            val world = center.add(
                ((a.x * sa + b.x * sb + c.x * sc) * half).toDouble(),
                ((a.y * sa + b.y * sb + c.y * sc) * half).toDouble(),
                ((a.z * sa + b.z * sb + c.z * sc) * half).toDouble(),
            )
            val projected = projector.project(world)
            if (!projected.onScreen) {
                return null
            }
            points += UiPoint(projected.x, projected.y)
        }
        return convexHull(points)
    }

    private fun discHandle(id: GizmoHandleId, origin: Vec3, center: UiPoint, radius: Float, color: Int, depth: Float): GizmoHandle =
        GizmoHandle(
            id, origin, worldAxis = null, listOf(GizmoStroke(screenCircle(center, radius), closed = true)),
            fillPolygon = null, color = color, width = 2f, depth = depth, pick = PickPrimitive.Disc(center, radius),
        )

    private fun viewFacing(origin: Vec3, direction: Vec3): Float {
        val toCamera = projector.cameraPosition.subtract(origin)
        val length = toCamera.length() * direction.length()
        if (length < 1e-9) {
            return 1f
        }
        return (direction.dot(toCamera) / length).toFloat()
    }

    private fun facingEmphasis(origin: Vec3, direction: Vec3): Float =
        1f - AWAY_DIMMING * (-viewFacing(origin, direction)).coerceAtLeast(0f)

    fun buildRotationSector(origin: Vec3, axis: Vec3, startAngle: Double, endAngle: Double, perPixel: Float): List<UiPoint>? {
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

    fun buildBoundsEdges(bounds: AABB): List<List<UiPoint>> {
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

    fun projectClipped(from: Vec3, to: Vec3): Pair<UiPoint, UiPoint>? {
        var a = from
        var b = to
        val forward = projector.viewForward()
        val da = a.subtract(projector.cameraPosition).dot(forward) - NEAR_CLIP
        val db = b.subtract(projector.cameraPosition).dot(forward) - NEAR_CLIP
        if (da < 0.0 && db < 0.0) {
            return null
        }
        if (da < 0.0 || db < 0.0) {
            val t = da / (da - db)
            val cut = a.add(b.subtract(a).scale(t))
            if (da < 0.0) a = cut else b = cut
        }
        val start = projector.project(a)
        val end = projector.project(b)
        if (!start.onScreen || !end.onScreen) {
            return null
        }
        return UiPoint(start.x, start.y) to UiPoint(end.x, end.y)
    }

    companion object {
        val World = GizmoGeometry(WorldToScreenProjector)

        const val NEAR_CLIP = 0.06

        private const val AXIS_LENGTH_PX = 38f
        private const val PLANE_OFFSET = 0.36f
        private const val PLANE_HALF = 0.17f
        private const val RING_RADIUS_PX = 36f
        private const val COMBINED_RING_RADIUS_PX = 52f
        private const val RING_SEGMENTS = 72
        private const val CENTER_RADIUS_PX = 7f
        private const val SCALE_CUBE_PX = 4.5f
        private const val COMBINED_SCALE_LENGTH_PX = 24f
        private const val CIRCLE_SEGMENTS = 48
        private const val CONE_LENGTH_PX = 10f
        private const val CONE_RADIUS_PX = 3.6f
        private const val CONE_SEGMENTS = 16
        private const val AWAY_DIMMING = 0.6f
        private const val RING_BACK_EMPHASIS = 0.3f
        private const val EDGE_ON_PLANE_EMPHASIS = 0.35f
        private const val AXIS_WIDTH = 1.7f
        private const val RING_WIDTH = 1.7f

        private val SIGNS = floatArrayOf(-1f, 1f)
        private val UNIT_BASIS = Triple(Vector3f(1f, 0f, 0f), Vector3f(0f, 1f, 0f), Vector3f(0f, 0f, 1f))

        fun perpendicular(normal: Vec3): Vec3 {
            val reference = if (abs(normal.y) < 0.99) Vec3(0.0, 1.0, 0.0) else Vec3(1.0, 0.0, 0.0)
            return normal.cross(reference).normalize()
        }

        fun boxCorners(bounds: AABB): Array<Vec3> = arrayOf(
            Vec3(bounds.minX, bounds.minY, bounds.minZ), Vec3(bounds.maxX, bounds.minY, bounds.minZ),
            Vec3(bounds.maxX, bounds.minY, bounds.maxZ), Vec3(bounds.minX, bounds.minY, bounds.maxZ),
            Vec3(bounds.minX, bounds.maxY, bounds.minZ), Vec3(bounds.maxX, bounds.maxY, bounds.minZ),
            Vec3(bounds.maxX, bounds.maxY, bounds.maxZ), Vec3(bounds.minX, bounds.maxY, bounds.maxZ),
        )

        private fun worldVec(v: Vector3f): Vec3 = Vec3(v.x.toDouble(), v.y.toDouble(), v.z.toDouble())

        private fun screenCircle(center: UiPoint, radius: Float): List<UiPoint> =
            (0..CIRCLE_SEGMENTS).map { i ->
                val angle = i.toDouble() / CIRCLE_SEGMENTS * Math.PI * 2.0
                UiPoint(center.x + cos(angle).toFloat() * radius, center.y + sin(angle).toFloat() * radius)
            }

        private fun convexHull(points: List<UiPoint>): List<UiPoint> {
            if (points.size < 3) return points
            val sorted = points.sortedWith(compareBy<UiPoint> { it.x }.thenBy { it.y })
            fun cross(o: UiPoint, a: UiPoint, b: UiPoint) = (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)
            val hull = ArrayList<UiPoint>(sorted.size + 1)
            for (point in sorted) {
                while (hull.size >= 2 && cross(hull[hull.size - 2], hull[hull.size - 1], point) <= 0f) hull.removeAt(hull.size - 1)
                hull += point
            }
            val lowerSize = hull.size + 1
            for (i in sorted.size - 2 downTo 0) {
                val point = sorted[i]
                while (hull.size >= lowerSize && cross(hull[hull.size - 2], hull[hull.size - 1], point) <= 0f) hull.removeAt(hull.size - 1)
                hull += point
            }
            hull.removeAt(hull.size - 1)
            return hull
        }
    }
}
