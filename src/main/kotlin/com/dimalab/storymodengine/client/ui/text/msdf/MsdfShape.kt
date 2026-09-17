package com.dimalab.storymodengine.client.ui.text.msdf

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.sqrt

internal object EdgeColor {
    const val BLACK = 0
    const val RED = 1
    const val GREEN = 2
    const val YELLOW = 3
    const val BLUE = 4
    const val MAGENTA = 5
    const val CYAN = 6
    const val WHITE = 7
}

internal class SignedDistance(var distance: Double = -Double.MAX_VALUE, var dot: Double = 1.0) {
    fun lessThan(other: SignedDistance): Boolean =
        abs(distance) < abs(other.distance) || (abs(distance) == abs(other.distance) && dot < other.dot)

    fun set(distance: Double, dot: Double) {
        this.distance = distance
        this.dot = dot
    }

    fun set(other: SignedDistance) = set(other.distance, other.dot)
}

internal sealed class EdgeSegment(var color: Int) {
    abstract fun pointX(t: Double): Double
    abstract fun pointY(t: Double): Double
    abstract fun directionX(t: Double): Double
    abstract fun directionY(t: Double): Double

    abstract fun signedDistance(x: Double, y: Double, out: SignedDistance): Double

    abstract fun bound(bounds: DoubleArray)

    abstract fun splitInThirds(): List<EdgeSegment>

    fun toPseudoDistance(distance: SignedDistance, x: Double, y: Double, param: Double) {
        if (param < 0.0) {
            val (dx, dy) = normalized(directionX(0.0), directionY(0.0))
            val ax = x - pointX(0.0)
            val ay = y - pointY(0.0)
            if (ax * dx + ay * dy < 0.0) {
                val pseudo = ax * dy - ay * dx
                if (abs(pseudo) <= abs(distance.distance)) {
                    distance.set(pseudo, 0.0)
                }
            }
        } else if (param > 1.0) {
            val (dx, dy) = normalized(directionX(1.0), directionY(1.0))
            val bx = x - pointX(1.0)
            val by = y - pointY(1.0)
            if (bx * dx + by * dy > 0.0) {
                val pseudo = bx * dy - by * dx
                if (abs(pseudo) <= abs(distance.distance)) {
                    distance.set(pseudo, 0.0)
                }
            }
        }
    }

    protected fun boundPoint(bounds: DoubleArray, x: Double, y: Double) {
        if (x < bounds[0]) bounds[0] = x
        if (y < bounds[1]) bounds[1] = y
        if (x > bounds[2]) bounds[2] = x
        if (y > bounds[3]) bounds[3] = y
    }
}

internal class LinearSegment(
    val x0: Double, val y0: Double,
    val x1: Double, val y1: Double,
    color: Int = EdgeColor.WHITE,
) : EdgeSegment(color) {
    override fun pointX(t: Double) = x0 + (x1 - x0) * t
    override fun pointY(t: Double) = y0 + (y1 - y0) * t
    override fun directionX(t: Double) = x1 - x0
    override fun directionY(t: Double) = y1 - y0

    override fun signedDistance(x: Double, y: Double, out: SignedDistance): Double {
        val aqx = x - x0
        val aqy = y - y0
        val abx = x1 - x0
        val aby = y1 - y0
        val param = (aqx * abx + aqy * aby) / (abx * abx + aby * aby)
        val eqx = (if (param > 0.5) x1 else x0) - x
        val eqy = (if (param > 0.5) y1 else y0) - y
        val endpointDistance = sqrt(eqx * eqx + eqy * eqy)
        if (param > 0.0 && param < 1.0) {
            val length = sqrt(abx * abx + aby * aby)
            val orthoDistance = (aby * aqx - abx * aqy) / length
            if (abs(orthoDistance) < endpointDistance) {
                out.set(orthoDistance, 0.0)
                return param
            }
        }
        val (nx, ny) = normalized(abx, aby)
        val (ex, ey) = normalized(eqx, eqy)
        out.set(nonZeroSign(aqx * aby - aqy * abx) * endpointDistance, abs(nx * ex + ny * ey))
        return param
    }

    override fun bound(bounds: DoubleArray) {
        boundPoint(bounds, x0, y0)
        boundPoint(bounds, x1, y1)
    }

    override fun splitInThirds(): List<EdgeSegment> = listOf(
        LinearSegment(x0, y0, pointX(1.0 / 3.0), pointY(1.0 / 3.0), color),
        LinearSegment(pointX(1.0 / 3.0), pointY(1.0 / 3.0), pointX(2.0 / 3.0), pointY(2.0 / 3.0), color),
        LinearSegment(pointX(2.0 / 3.0), pointY(2.0 / 3.0), x1, y1, color),
    )
}

internal class QuadraticSegment(
    val x0: Double, val y0: Double,
    val x1: Double, val y1: Double,
    val x2: Double, val y2: Double,
    color: Int = EdgeColor.WHITE,
) : EdgeSegment(color) {
    override fun pointX(t: Double) = mix(mix(x0, x1, t), mix(x1, x2, t), t)
    override fun pointY(t: Double) = mix(mix(y0, y1, t), mix(y1, y2, t), t)

    override fun directionX(t: Double): Double {
        val d = mix(x1 - x0, x2 - x1, t)
        return if (d == 0.0 && directionY0(t) == 0.0) x2 - x0 else d
    }

    override fun directionY(t: Double): Double {
        val d = directionY0(t)
        return if (d == 0.0 && mix(x1 - x0, x2 - x1, t) == 0.0) y2 - y0 else d
    }

    private fun directionY0(t: Double) = mix(y1 - y0, y2 - y1, t)

    override fun signedDistance(x: Double, y: Double, out: SignedDistance): Double {
        val qax = x0 - x
        val qay = y0 - y
        val abx = x1 - x0
        val aby = y1 - y0
        val brx = x2 - x1 - abx
        val bry = y2 - y1 - aby
        val a = brx * brx + bry * bry
        val b = 3.0 * (abx * brx + aby * bry)
        val c = 2.0 * (abx * abx + aby * aby) + (qax * brx + qay * bry)
        val d = qax * abx + qay * aby
        val roots = DoubleArray(3)
        val count = solveCubic(roots, a, b, c, d)

        var dirX = directionX(0.0)
        var dirY = directionY(0.0)
        var minDistance = nonZeroSign(dirX * qay - dirY * qax) * sqrt(qax * qax + qay * qay)
        var param = -(qax * dirX + qay * dirY) / (dirX * dirX + dirY * dirY)
        run {
            dirX = directionX(1.0)
            dirY = directionY(1.0)
            val px = x2 - x
            val py = y2 - y
            val distance = sqrt(px * px + py * py)
            if (distance < abs(minDistance)) {
                minDistance = nonZeroSign(dirX * py - dirY * px) * distance
                param = ((x - x1) * dirX + (y - y1) * dirY) / (dirX * dirX + dirY * dirY)
            }
        }
        for (i in 0 until count) {
            val t = roots[i]
            if (t > 0.0 && t < 1.0) {
                val qex = qax + 2.0 * t * abx + t * t * brx
                val qey = qay + 2.0 * t * aby + t * t * bry
                val distance = sqrt(qex * qex + qey * qey)
                if (distance <= abs(minDistance)) {
                    val tx = abx + t * brx
                    val ty = aby + t * bry
                    minDistance = nonZeroSign(tx * qey - ty * qex) * distance
                    param = t
                }
            }
        }
        finish(out, minDistance, param, qax, qay, x2 - x, y2 - y)
        return param
    }

    override fun bound(bounds: DoubleArray) {
        boundPoint(bounds, x0, y0)
        boundPoint(bounds, x2, y2)
        val bx = (x1 - x0) - (x2 - x1)
        if (bx != 0.0) {
            val t = (x1 - x0) / bx
            if (t > 0.0 && t < 1.0) boundPoint(bounds, pointX(t), pointY(t))
        }
        val by = (y1 - y0) - (y2 - y1)
        if (by != 0.0) {
            val t = (y1 - y0) / by
            if (t > 0.0 && t < 1.0) boundPoint(bounds, pointX(t), pointY(t))
        }
    }

    override fun splitInThirds(): List<EdgeSegment> {
        val ax = pointX(1.0 / 3.0)
        val ay = pointY(1.0 / 3.0)
        val bx = pointX(2.0 / 3.0)
        val by = pointY(2.0 / 3.0)
        return listOf(
            QuadraticSegment(x0, y0, mix(x0, x1, 1.0 / 3.0), mix(y0, y1, 1.0 / 3.0), ax, ay, color),
            QuadraticSegment(
                ax, ay,
                mix(mix(x0, x1, 5.0 / 9.0), mix(x1, x2, 4.0 / 9.0), 0.5),
                mix(mix(y0, y1, 5.0 / 9.0), mix(y1, y2, 4.0 / 9.0), 0.5),
                bx, by, color,
            ),
            QuadraticSegment(bx, by, mix(x1, x2, 2.0 / 3.0), mix(y1, y2, 2.0 / 3.0), x2, y2, color),
        )
    }

    private fun finish(out: SignedDistance, minDistance: Double, param: Double, qax: Double, qay: Double, ex: Double, ey: Double) {
        if (param in 0.0..1.0) {
            out.set(minDistance, 0.0)
        } else if (param < 0.5) {
            val (dx, dy) = normalized(directionX(0.0), directionY(0.0))
            val (nx, ny) = normalized(qax, qay)
            out.set(minDistance, abs(dx * nx + dy * ny))
        } else {
            val (dx, dy) = normalized(directionX(1.0), directionY(1.0))
            val (nx, ny) = normalized(ex, ey)
            out.set(minDistance, abs(dx * nx + dy * ny))
        }
    }
}

internal class CubicSegment(
    val x0: Double, val y0: Double,
    val x1: Double, val y1: Double,
    val x2: Double, val y2: Double,
    val x3: Double, val y3: Double,
    color: Int = EdgeColor.WHITE,
) : EdgeSegment(color) {
    override fun pointX(t: Double): Double {
        val p12 = mix(x1, x2, t)
        return mix(mix(mix(x0, x1, t), p12, t), mix(p12, mix(x2, x3, t), t), t)
    }

    override fun pointY(t: Double): Double {
        val p12 = mix(y1, y2, t)
        return mix(mix(mix(y0, y1, t), p12, t), mix(p12, mix(y2, y3, t), t), t)
    }

    private fun rawDirectionX(t: Double) = mix(mix(x1 - x0, x2 - x1, t), mix(x2 - x1, x3 - x2, t), t)
    private fun rawDirectionY(t: Double) = mix(mix(y1 - y0, y2 - y1, t), mix(y2 - y1, y3 - y2, t), t)

    override fun directionX(t: Double): Double {
        val dx = rawDirectionX(t)
        if (dx == 0.0 && rawDirectionY(t) == 0.0) {
            if (t == 0.0) return x2 - x0
            if (t == 1.0) return x3 - x1
        }
        return dx
    }

    override fun directionY(t: Double): Double {
        val dy = rawDirectionY(t)
        if (dy == 0.0 && rawDirectionX(t) == 0.0) {
            if (t == 0.0) return y2 - y0
            if (t == 1.0) return y3 - y1
        }
        return dy
    }

    override fun signedDistance(x: Double, y: Double, out: SignedDistance): Double {
        val qax = x0 - x
        val qay = y0 - y
        val abx = x1 - x0
        val aby = y1 - y0
        val brx = x2 - x1 - abx
        val bry = y2 - y1 - aby
        val asx = (x3 - x2) - (x2 - x1) - brx
        val asy = (y3 - y2) - (y2 - y1) - bry

        var dirX = directionX(0.0)
        var dirY = directionY(0.0)
        var minDistance = nonZeroSign(dirX * qay - dirY * qax) * sqrt(qax * qax + qay * qay)
        var param = -(qax * dirX + qay * dirY) / (dirX * dirX + dirY * dirY)
        run {
            dirX = directionX(1.0)
            dirY = directionY(1.0)
            val px = x3 - x
            val py = y3 - y
            val distance = sqrt(px * px + py * py)
            if (distance < abs(minDistance)) {
                minDistance = nonZeroSign(dirX * py - dirY * px) * distance
                param = ((dirX - px) * dirX + (dirY - py) * dirY) / (dirX * dirX + dirY * dirY)
            }
        }
        for (start in 0..SEARCH_STARTS) {
            var t = start.toDouble() / SEARCH_STARTS
            var qex = qax + 3.0 * t * abx + 3.0 * t * t * brx + t * t * t * asx
            var qey = qay + 3.0 * t * aby + 3.0 * t * t * bry + t * t * t * asy
            for (step in 0 until SEARCH_STEPS) {
                val d1x = 3.0 * abx + 6.0 * t * brx + 3.0 * t * t * asx
                val d1y = 3.0 * aby + 6.0 * t * bry + 3.0 * t * t * asy
                val d2x = 6.0 * brx + 6.0 * t * asx
                val d2y = 6.0 * bry + 6.0 * t * asy
                val denominator = d1x * d1x + d1y * d1y + qex * d2x + qey * d2y
                if (denominator == 0.0) break
                t -= (qex * d1x + qey * d1y) / denominator
                if (t <= 0.0 || t >= 1.0) break
                qex = qax + 3.0 * t * abx + 3.0 * t * t * brx + t * t * t * asx
                qey = qay + 3.0 * t * aby + 3.0 * t * t * bry + t * t * t * asy
                val distance = sqrt(qex * qex + qey * qey)
                if (distance < abs(minDistance)) {
                    val tx = 3.0 * abx + 6.0 * t * brx + 3.0 * t * t * asx
                    val ty = 3.0 * aby + 6.0 * t * bry + 3.0 * t * t * asy
                    minDistance = nonZeroSign(tx * qey - ty * qex) * distance
                    param = t
                }
            }
        }
        if (param in 0.0..1.0) {
            out.set(minDistance, 0.0)
        } else if (param < 0.5) {
            val (dx, dy) = normalized(directionX(0.0), directionY(0.0))
            val (nx, ny) = normalized(qax, qay)
            out.set(minDistance, abs(dx * nx + dy * ny))
        } else {
            val (dx, dy) = normalized(directionX(1.0), directionY(1.0))
            val (nx, ny) = normalized(x3 - x, y3 - y)
            out.set(minDistance, abs(dx * nx + dy * ny))
        }
        return param
    }

    override fun bound(bounds: DoubleArray) {
        boundPoint(bounds, x0, y0)
        boundPoint(bounds, x3, y3)
        for (axis in 0..1) {
            val p0 = if (axis == 0) x0 else y0
            val p1 = if (axis == 0) x1 else y1
            val p2 = if (axis == 0) x2 else y2
            val p3 = if (axis == 0) x3 else y3
            val a0 = p1 - p0
            val a1 = 2.0 * (p2 - p1 - a0)
            val a2 = p3 - 3.0 * p2 + 3.0 * p1 - p0
            val roots = DoubleArray(2)
            val count = solveQuadratic(roots, a2, a1, a0)
            for (i in 0 until count) {
                val t = roots[i]
                if (t > 0.0 && t < 1.0) boundPoint(bounds, pointX(t), pointY(t))
            }
        }
    }

    override fun splitInThirds(): List<EdgeSegment> {
        val ax = pointX(1.0 / 3.0)
        val ay = pointY(1.0 / 3.0)
        val bx = pointX(2.0 / 3.0)
        val by = pointY(2.0 / 3.0)
        return listOf(
            CubicSegment(
                x0, y0,
                if (x0 == x1) x0 else mix(x0, x1, 1.0 / 3.0), if (y0 == y1) y0 else mix(y0, y1, 1.0 / 3.0),
                mix(mix(x0, x1, 1.0 / 3.0), mix(x1, x2, 1.0 / 3.0), 1.0 / 3.0),
                mix(mix(y0, y1, 1.0 / 3.0), mix(y1, y2, 1.0 / 3.0), 1.0 / 3.0),
                ax, ay, color,
            ),
            CubicSegment(
                ax, ay,
                mix(mix(mix(x0, x1, 1.0 / 3.0), mix(x1, x2, 1.0 / 3.0), 1.0 / 3.0), mix(mix(x1, x2, 1.0 / 3.0), mix(x2, x3, 1.0 / 3.0), 1.0 / 3.0), 2.0 / 3.0),
                mix(mix(mix(y0, y1, 1.0 / 3.0), mix(y1, y2, 1.0 / 3.0), 1.0 / 3.0), mix(mix(y1, y2, 1.0 / 3.0), mix(y2, y3, 1.0 / 3.0), 1.0 / 3.0), 2.0 / 3.0),
                mix(mix(mix(x0, x1, 2.0 / 3.0), mix(x1, x2, 2.0 / 3.0), 2.0 / 3.0), mix(mix(x1, x2, 2.0 / 3.0), mix(x2, x3, 2.0 / 3.0), 2.0 / 3.0), 1.0 / 3.0),
                mix(mix(mix(y0, y1, 2.0 / 3.0), mix(y1, y2, 2.0 / 3.0), 2.0 / 3.0), mix(mix(y1, y2, 2.0 / 3.0), mix(y2, y3, 2.0 / 3.0), 2.0 / 3.0), 1.0 / 3.0),
                bx, by, color,
            ),
            CubicSegment(
                bx, by,
                mix(mix(x1, x2, 2.0 / 3.0), mix(x2, x3, 2.0 / 3.0), 2.0 / 3.0),
                mix(mix(y1, y2, 2.0 / 3.0), mix(y2, y3, 2.0 / 3.0), 2.0 / 3.0),
                if (x2 == x3) x3 else mix(x2, x3, 2.0 / 3.0), if (y2 == y3) y3 else mix(y2, y3, 2.0 / 3.0),
                x3, y3, color,
            ),
        )
    }

    private companion object {
        const val SEARCH_STARTS = 4
        const val SEARCH_STEPS = 4
    }
}

internal class MsdfContour {
    val edges = ArrayList<EdgeSegment>()

    fun winding(): Double {
        var total = 0.0
        for (edge in edges) {
            val ax = edge.pointX(0.0)
            val ay = edge.pointY(0.0)
            val mx = edge.pointX(0.5)
            val my = edge.pointY(0.5)
            val bx = edge.pointX(1.0)
            val by = edge.pointY(1.0)
            total += ax * my - mx * ay + mx * by - bx * my
        }
        return total
    }
}

internal class MsdfShape {
    val contours = ArrayList<MsdfContour>()

    val isEmpty: Boolean get() = contours.all { it.edges.isEmpty() }

    fun bounds(): DoubleArray? {
        if (isEmpty) return null
        val bounds = doubleArrayOf(Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE)
        for (contour in contours) for (edge in contour.edges) edge.bound(bounds)
        return bounds
    }

    fun windingAt(x: Double, y: Double): Int {
        var winding = 0
        for (contour in contours) {
            for (edge in contour.edges) {
                val steps = when (edge) {
                    is LinearSegment -> 1
                    is QuadraticSegment -> FLATTEN_STEPS
                    is CubicSegment -> FLATTEN_STEPS * 2
                }
                var ax = edge.pointX(0.0)
                var ay = edge.pointY(0.0)
                for (i in 1..steps) {
                    val t = i.toDouble() / steps
                    val bx = edge.pointX(t)
                    val by = edge.pointY(t)
                    if ((ay <= y) != (by <= y)) {
                        val crossX = ax + (y - ay) / (by - ay) * (bx - ax)
                        if (crossX > x) {
                            winding += if (by > ay) 1 else -1
                        }
                    }
                    ax = bx
                    ay = by
                }
            }
        }
        return winding
    }

    private companion object {
        const val FLATTEN_STEPS = 12
    }
}

internal fun mix(a: Double, b: Double, t: Double) = a + (b - a) * t

internal fun nonZeroSign(value: Double): Double = if (value > 0.0) 1.0 else -1.0

internal fun normalized(x: Double, y: Double): Pair<Double, Double> {
    val length = sqrt(x * x + y * y)
    return if (length == 0.0) 0.0 to 1.0 else (x / length) to (y / length)
}

internal fun solveQuadratic(out: DoubleArray, a: Double, b: Double, c: Double): Int {
    if (a == 0.0 || abs(b) > 1e12 * abs(a)) {
        if (b == 0.0) {
            return if (c == 0.0) -1 else 0
        }
        out[0] = -c / b
        return 1
    }
    var discriminant = b * b - 4.0 * a * c
    if (discriminant > 0.0) {
        discriminant = sqrt(discriminant)
        out[0] = (-b + discriminant) / (2.0 * a)
        out[1] = (-b - discriminant) / (2.0 * a)
        return 2
    } else if (discriminant == 0.0) {
        out[0] = -b / (2.0 * a)
        return 1
    }
    return 0
}

private fun solveCubicNormed(out: DoubleArray, aIn: Double, b: Double, c: Double): Int {
    var a = aIn
    val a2 = a * a
    var q = (a2 - 3.0 * b) / 9.0
    val r = (a * (2.0 * a2 - 9.0 * b) + 27.0 * c) / 54.0
    val r2 = r * r
    val q3 = q * q * q
    a /= 3.0
    if (r2 < q3) {
        var t = r / sqrt(q3)
        if (t < -1.0) t = -1.0
        if (t > 1.0) t = 1.0
        t = acos(t)
        q = -2.0 * sqrt(q)
        out[0] = q * cos(t / 3.0) - a
        out[1] = q * cos((t + 2.0 * Math.PI) / 3.0) - a
        out[2] = q * cos((t - 2.0 * Math.PI) / 3.0) - a
        return 3
    }
    val u = (if (r < 0.0) 1.0 else -1.0) * cbrt(abs(r) + sqrt(r2 - q3))
    val v = if (u == 0.0) 0.0 else q / u
    out[0] = (u + v) - a
    if (u == v || abs(u - v) < 1e-12 * abs(u + v)) {
        out[1] = -0.5 * (u + v) - a
        return 2
    }
    return 1
}

internal fun solveCubic(out: DoubleArray, a: Double, b: Double, c: Double, d: Double): Int {
    if (a != 0.0) {
        val bn = b / a
        if (abs(bn) < 1e6) {
            return solveCubicNormed(out, bn, c / a, d / a)
        }
    }
    return solveQuadratic(out, b, c, d)
}
