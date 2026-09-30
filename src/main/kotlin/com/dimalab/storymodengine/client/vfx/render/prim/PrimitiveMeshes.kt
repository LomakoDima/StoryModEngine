package com.dimalab.storymodengine.client.vfx.render.prim

import com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind
import kotlin.math.cos
import kotlin.math.sin

class PrimitiveMesh(val positions: FloatArray, val uvs: FloatArray, val normals: FloatArray) {
    val quads: Int get() = positions.size / 12
}

object PrimitiveMeshes {

    private val cache = HashMap<String, PrimitiveMesh>()

    fun of(kind: VfxObjectKind, sx: Float, sy: Float, sz: Float, segments: Int, rings: Int, caps: Boolean): PrimitiveMesh {
        val key = "${kind.id}|$sx|$sy|$sz|$segments|$rings|$caps"
        return cache.getOrPut(key) {
            when (kind) {
                VfxObjectKind.PLANE -> plane(sx, sy)
                VfxObjectKind.CUBE -> cube(sx, sy, sz)
                VfxObjectKind.SPHERE -> sphere(sx, segments, rings)
                VfxObjectKind.CYLINDER -> cylinder(sx, sy, segments, caps)
                else -> plane(sx, sy)
            }
        }
    }

    fun clear() {
        cache.clear()
    }

    private class Builder {
        val positions = ArrayList<Float>()
        val uvs = ArrayList<Float>()
        val normals = ArrayList<Float>()

        fun quad(
            ax: Float, ay: Float, az: Float,
            bx: Float, by: Float, bz: Float,
            cx: Float, cy: Float, cz: Float,
            dx: Float, dy: Float, dz: Float,
            u0: Float, v0: Float, u1: Float, v1: Float,
            nx: Float, ny: Float, nz: Float,
        ) {
            positions.add(ax); positions.add(ay); positions.add(az)
            positions.add(bx); positions.add(by); positions.add(bz)
            positions.add(cx); positions.add(cy); positions.add(cz)
            positions.add(dx); positions.add(dy); positions.add(dz)
            uvs.add(u0); uvs.add(v1)
            uvs.add(u0); uvs.add(v0)
            uvs.add(u1); uvs.add(v0)
            uvs.add(u1); uvs.add(v1)
            repeat(4) {
                normals.add(nx); normals.add(ny); normals.add(nz)
            }
        }

        fun build() = PrimitiveMesh(positions.toFloatArray(), uvs.toFloatArray(), normals.toFloatArray())
    }

    private fun plane(width: Float, height: Float): PrimitiveMesh {
        val hx = width * 0.5f
        val hy = height * 0.5f
        val builder = Builder()
        builder.quad(-hx, -hy, 0f, -hx, hy, 0f, hx, hy, 0f, hx, -hy, 0f, 0f, 0f, 1f, 1f, 0f, 0f, 1f)
        return builder.build()
    }

    private fun cube(width: Float, height: Float, depth: Float): PrimitiveMesh {
        val hx = width * 0.5f
        val hy = height * 0.5f
        val hz = depth * 0.5f
        val builder = Builder()
        builder.quad(-hx, -hy, hz, -hx, hy, hz, hx, hy, hz, hx, -hy, hz, 0f, 0f, 1f, 1f, 0f, 0f, 1f)
        builder.quad(hx, -hy, -hz, hx, hy, -hz, -hx, hy, -hz, -hx, -hy, -hz, 0f, 0f, 1f, 1f, 0f, 0f, -1f)
        builder.quad(hx, -hy, hz, hx, hy, hz, hx, hy, -hz, hx, -hy, -hz, 0f, 0f, 1f, 1f, 1f, 0f, 0f)
        builder.quad(-hx, -hy, -hz, -hx, hy, -hz, -hx, hy, hz, -hx, -hy, hz, 0f, 0f, 1f, 1f, -1f, 0f, 0f)
        builder.quad(-hx, hy, hz, -hx, hy, -hz, hx, hy, -hz, hx, hy, hz, 0f, 0f, 1f, 1f, 0f, 1f, 0f)
        builder.quad(-hx, -hy, -hz, -hx, -hy, hz, hx, -hy, hz, hx, -hy, -hz, 0f, 0f, 1f, 1f, 0f, -1f, 0f)
        return builder.build()
    }

    private fun sphere(radius: Float, segments: Int, rings: Int): PrimitiveMesh {
        val cols = segments.coerceIn(3, 64)
        val rows = rings.coerceIn(2, 48)
        val builder = Builder()
        for (row in 0 until rows) {
            val v0 = row / rows.toFloat()
            val v1 = (row + 1) / rows.toFloat()
            val phi0 = (v0 * Math.PI).toFloat()
            val phi1 = (v1 * Math.PI).toFloat()
            for (col in 0 until cols) {
                val u0 = col / cols.toFloat()
                val u1 = (col + 1) / cols.toFloat()
                val theta0 = (u0 * Math.PI * 2.0).toFloat()
                val theta1 = (u1 * Math.PI * 2.0).toFloat()
                val p00 = point(radius, phi0, theta0)
                val p01 = point(radius, phi1, theta0)
                val p11 = point(radius, phi1, theta1)
                val p10 = point(radius, phi0, theta1)
                builder.quad(
                    p00[0], p00[1], p00[2], p01[0], p01[1], p01[2],
                    p11[0], p11[1], p11[2], p10[0], p10[1], p10[2],
                    u0, v0, u1, v1,
                    p00[0] / radius, p00[1] / radius, p00[2] / radius,
                )
            }
        }
        return builder.build()
    }

    private fun point(radius: Float, phi: Float, theta: Float): FloatArray {
        val sp = sin(phi)
        return floatArrayOf(radius * sp * cos(theta), radius * cos(phi), radius * sp * sin(theta))
    }

    private fun cylinder(radius: Float, height: Float, segments: Int, caps: Boolean): PrimitiveMesh {
        val cols = segments.coerceIn(3, 64)
        val hy = height * 0.5f
        val builder = Builder()
        for (col in 0 until cols) {
            val u0 = col / cols.toFloat()
            val u1 = (col + 1) / cols.toFloat()
            val a0 = (u0 * Math.PI * 2.0).toFloat()
            val a1 = (u1 * Math.PI * 2.0).toFloat()
            val x0 = cos(a0) * radius
            val z0 = sin(a0) * radius
            val x1 = cos(a1) * radius
            val z1 = sin(a1) * radius
            builder.quad(
                x0, -hy, z0, x0, hy, z0, x1, hy, z1, x1, -hy, z1,
                u0, 0f, u1, 1f,
                cos(a0), 0f, sin(a0),
            )
            if (caps) {
                builder.quad(
                    0f, hy, 0f, x0, hy, z0, x1, hy, z1, 0f, hy, 0f,
                    u0, 0f, u1, 1f, 0f, 1f, 0f,
                )
                builder.quad(
                    0f, -hy, 0f, x1, -hy, z1, x0, -hy, z0, 0f, -hy, 0f,
                    u0, 0f, u1, 1f, 0f, -1f, 0f,
                )
            }
        }
        return builder.build()
    }
}
