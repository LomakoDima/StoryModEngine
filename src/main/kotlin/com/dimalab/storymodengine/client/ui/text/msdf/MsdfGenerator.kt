package com.dimalab.storymodengine.client.ui.text.msdf

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

internal class MsdfBitmap(
    val width: Int,
    val height: Int,
    val originX: Double,
    val originY: Double,
    val pixelsPerEm: Double,
    val rgb: ByteArray,
)

internal object MsdfGenerator {

    private const val CORNER_ANGLE = 3.0

    fun colorEdges(shape: MsdfShape) {
        val crossThreshold = sin(CORNER_ANGLE)
        val seed = LongArray(1)
        for (contour in shape.contours) {
            val edges = contour.edges
            if (edges.isEmpty()) continue
            val corners = ArrayList<Int>()
            var prevX = edges.last().directionX(1.0)
            var prevY = edges.last().directionY(1.0)
            for ((index, edge) in edges.withIndex()) {
                if (isCorner(prevX, prevY, edge.directionX(0.0), edge.directionY(0.0), crossThreshold)) {
                    corners += index
                }
                prevX = edge.directionX(1.0)
                prevY = edge.directionY(1.0)
            }

            when {
                corners.isEmpty() -> edges.forEach { it.color = EdgeColor.WHITE }
                corners.size == 1 -> colorTeardrop(contour, corners[0], seed)
                else -> {
                    val count = edges.size
                    val start = corners[0]
                    var spline = 0
                    var color = switchColor(EdgeColor.WHITE, seed)
                    val initial = color
                    for (i in 0 until count) {
                        val index = (start + i) % count
                        if (spline + 1 < corners.size && corners[spline + 1] == index) {
                            spline++
                            color = switchColor(color, seed, if (spline == corners.size - 1) initial else EdgeColor.BLACK)
                        }
                        edges[index].color = color
                    }
                }
            }
        }
    }

    private fun colorTeardrop(contour: MsdfContour, corner: Int, seed: LongArray) {
        val colors = IntArray(3)
        colors[0] = switchColor(EdgeColor.WHITE, seed)
        colors[1] = EdgeColor.WHITE
        colors[2] = switchColor(colors[0], seed)
        val edges = contour.edges
        if (edges.size >= 3) {
            val count = edges.size
            for (i in 0 until count) {
                edges[(corner + i) % count].color = colors[1 + symmetricalTrichotomy(i, count)]
            }
        } else {
            val parts = ArrayList<EdgeSegment>(6)
            for (edge in edges) parts += edge.splitInThirds()
            if (edges.size == 1) {
                parts[0].color = colors[0]
                parts[1].color = colors[1]
                parts[2].color = colors[2]
            } else {
                parts[0].color = colors[0]
                parts[1].color = colors[0]
                parts[2].color = colors[1]
                parts[3].color = colors[1]
                parts[4].color = colors[2]
                parts[5].color = colors[2]
            }
            edges.clear()
            val offset = 3 * corner
            for (i in parts.indices) edges += parts[(offset + i) % parts.size]
        }
    }

    private fun symmetricalTrichotomy(position: Int, count: Int): Int =
        (3.0 + 2.875 * position / (count - 1) - 1.4375 + 0.5).toInt() - 3

    private fun isCorner(ax: Double, ay: Double, bx: Double, by: Double, crossThreshold: Double): Boolean {
        val (anx, any) = normalized(ax, ay)
        val (bnx, bny) = normalized(bx, by)
        return anx * bnx + any * bny <= 0.0 || abs(anx * bny - any * bnx) > crossThreshold
    }

    private fun switchColor(color: Int, seed: LongArray, banned: Int = EdgeColor.BLACK): Int {
        val combined = color and banned
        if (combined == EdgeColor.RED || combined == EdgeColor.GREEN || combined == EdgeColor.BLUE) {
            return combined xor EdgeColor.WHITE
        }
        if (color == EdgeColor.BLACK || color == EdgeColor.WHITE) {
            val start = intArrayOf(EdgeColor.CYAN, EdgeColor.MAGENTA, EdgeColor.YELLOW)
            val next = start[(seed[0] % 3).toInt()]
            seed[0] = seed[0] / 3
            return next
        }
        val shifted = color shl (1 + (seed[0] and 1).toInt())
        seed[0] = seed[0] shr 1
        return (shifted or (shifted shr 3)) and EdgeColor.WHITE
    }

    fun generate(shape: MsdfShape, pixelsPerEm: Double, rangePx: Double): MsdfBitmap? {
        val bounds = shape.bounds() ?: return null
        val padEm = rangePx / 2.0 / pixelsPerEm
        val left = floor((bounds[0] - padEm) * pixelsPerEm) / pixelsPerEm
        val top = ceil((bounds[3] + padEm) * pixelsPerEm) / pixelsPerEm
        val width = ceil((bounds[2] + padEm) * pixelsPerEm - left * pixelsPerEm).toInt().coerceAtLeast(1)
        val height = ceil(top * pixelsPerEm - (bounds[1] - padEm) * pixelsPerEm).toInt().coerceAtLeast(1)
        val rangeEm = rangePx / pixelsPerEm

        val field = FloatArray(width * height * 3)
        val edges = shape.contours.flatMap { it.edges }
        val red = SignedDistance()
        val green = SignedDistance()
        val blue = SignedDistance()
        val candidate = SignedDistance()
        for (row in 0 until height) {
            val y = top - (row + 0.5) / pixelsPerEm
            for (column in 0 until width) {
                val x = left + (column + 0.5) / pixelsPerEm
                red.set(-Double.MAX_VALUE, 1.0)
                green.set(-Double.MAX_VALUE, 1.0)
                blue.set(-Double.MAX_VALUE, 1.0)
                var redEdge: EdgeSegment? = null
                var greenEdge: EdgeSegment? = null
                var blueEdge: EdgeSegment? = null
                var redParam = 0.0
                var greenParam = 0.0
                var blueParam = 0.0
                for (edge in edges) {
                    val param = edge.signedDistance(x, y, candidate)
                    if (edge.color and EdgeColor.RED != 0 && candidate.lessThan(red)) {
                        red.set(candidate); redEdge = edge; redParam = param
                    }
                    if (edge.color and EdgeColor.GREEN != 0 && candidate.lessThan(green)) {
                        green.set(candidate); greenEdge = edge; greenParam = param
                    }
                    if (edge.color and EdgeColor.BLUE != 0 && candidate.lessThan(blue)) {
                        blue.set(candidate); blueEdge = edge; blueParam = param
                    }
                }
                redEdge?.toPseudoDistance(red, x, y, redParam)
                greenEdge?.toPseudoDistance(green, x, y, greenParam)
                blueEdge?.toPseudoDistance(blue, x, y, blueParam)
                val base = (row * width + column) * 3
                field[base] = (red.distance / rangeEm + 0.5).toFloat()
                field[base + 1] = (green.distance / rangeEm + 0.5).toFloat()
                field[base + 2] = (blue.distance / rangeEm + 0.5).toFloat()
            }
        }

        correctSigns(shape, field, width, height, left, top, pixelsPerEm)
        correctClashes(field, width, height, rangePx)

        val rgb = ByteArray(field.size)
        for (i in field.indices) {
            rgb[i] = (field[i].coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()
        }
        return MsdfBitmap(width, height, left, top, pixelsPerEm, rgb)
    }

    private fun correctSigns(shape: MsdfShape, field: FloatArray, width: Int, height: Int, left: Double, top: Double, pixelsPerEm: Double) {
        for (row in 0 until height) {
            val y = top - (row + 0.5) / pixelsPerEm
            for (column in 0 until width) {
                val x = left + (column + 0.5) / pixelsPerEm
                val base = (row * width + column) * 3
                val inside = shape.windingAt(x, y) != 0
                val median = median(field[base], field[base + 1], field[base + 2])
                if ((median > 0.5f) != inside) {
                    field[base] = 1f - field[base]
                    field[base + 1] = 1f - field[base + 1]
                    field[base + 2] = 1f - field[base + 2]
                }
            }
        }
    }

    private fun correctClashes(field: FloatArray, width: Int, height: Int, rangePx: Double) {
        val threshold = (EDGE_THRESHOLD / rangePx).toFloat()
        val diagonal = (EDGE_THRESHOLD * sqrt(2.0) / rangePx).toFloat()
        val flagged = BooleanArray(width * height)
        for (row in 0 until height) {
            for (column in 0 until width) {
                val index = row * width + column
                if ((column > 0 && clashes(field, index, index - 1, threshold)) ||
                    (column < width - 1 && clashes(field, index, index + 1, threshold)) ||
                    (row > 0 && clashes(field, index, index - width, threshold)) ||
                    (row < height - 1 && clashes(field, index, index + width, threshold)) ||
                    (column > 0 && row > 0 && clashes(field, index, index - width - 1, diagonal)) ||
                    (column < width - 1 && row > 0 && clashes(field, index, index - width + 1, diagonal)) ||
                    (column > 0 && row < height - 1 && clashes(field, index, index + width - 1, diagonal)) ||
                    (column < width - 1 && row < height - 1 && clashes(field, index, index + width + 1, diagonal))
                ) {
                    flagged[index] = true
                }
            }
        }
        for (index in flagged.indices) {
            if (!flagged[index]) continue
            val base = index * 3
            val median = median(field[base], field[base + 1], field[base + 2])
            field[base] = median
            field[base + 1] = median
            field[base + 2] = median
        }
    }

    private fun clashes(field: FloatArray, a: Int, b: Int, threshold: Float): Boolean {
        var a1 = field[a * 3]
        var a2 = field[a * 3 + 1]
        var a3 = field[a * 3 + 2]
        var b1 = field[b * 3]
        var b2 = field[b * 3 + 1]
        var b3 = field[b * 3 + 2]
        if (abs(b1 - a1) < abs(b2 - a2)) {
            var t = a1; a1 = a2; a2 = t
            t = b1; b1 = b2; b2 = t
        }
        if (abs(b2 - a2) < abs(b3 - a3)) {
            var t = a2; a2 = a3; a3 = t
            t = b2; b2 = b3; b3 = t
            if (abs(b1 - a1) < abs(b2 - a2)) {
                t = a1; a1 = a2; a2 = t
                t = b1; b1 = b2; b2 = t
            }
        }
        return abs(b2 - a2) >= threshold &&
            !(b1 == b2 && b2 == b3) &&
            abs(a3 - 0.5f) >= abs(b3 - 0.5f)
    }

    private fun median(a: Float, b: Float, c: Float): Float = max(min(a, b), min(max(a, b), c))

    private const val EDGE_THRESHOLD = 1.001
}
