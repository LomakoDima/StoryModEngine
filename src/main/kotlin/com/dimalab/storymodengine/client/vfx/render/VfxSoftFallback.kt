package com.dimalab.storymodengine.client.vfx.render

import com.dimalab.storymodengine.client.vfx.sim.ParticleBuffer
import com.mojang.blaze3d.vertex.BufferBuilder
import net.minecraft.core.BlockPos
import net.minecraft.world.level.Level
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sqrt

object VfxSoftFallback {

    private const val REFRESH = 0.08f
    private const val GRID = 4
    private const val MAX_CELLS = 64

    var enabled = true

    private val cursor = BlockPos.MutableBlockPos()
    private val fades = FloatArray((GRID + 1) * (GRID + 1))

    fun active(soft: Float): Boolean = enabled && soft > 0f && !VfxParticleShader.usable()

    fun interface Solid {
        fun at(x: Int, y: Int, z: Int): Boolean
    }

    private var level: Level? = null
    private val levelSolid = Solid { x, y, z ->
        val current = level
        if (current == null) {
            false
        } else {
            cursor.set(x, y, z)
            current.getBlockState(cursor).isSolidRender(current, cursor)
        }
    }

    fun clearance(
        level: Level,
        ox: Double, oy: Double, oz: Double,
        dx: Double, dy: Double, dz: Double,
        limit: Double,
    ): Float {
        this.level = level
        return march(levelSolid, ox, oy, oz, dx, dy, dz, limit)
    }

    fun march(
        solid: Solid,
        ox: Double, oy: Double, oz: Double,
        dx: Double, dy: Double, dz: Double,
        limit: Double,
    ): Float {
        if (limit <= 0.0) return 1f
        var cx = floor(ox).toInt()
        var cy = floor(oy).toInt()
        var cz = floor(oz).toInt()
        if (solid.at(cx, cy, cz)) return 0f
        val stepX = if (dx > 0.0) 1 else -1
        val stepY = if (dy > 0.0) 1 else -1
        val stepZ = if (dz > 0.0) 1 else -1
        val deltaX = if (dx != 0.0) abs(1.0 / dx) else Double.MAX_VALUE
        val deltaY = if (dy != 0.0) abs(1.0 / dy) else Double.MAX_VALUE
        val deltaZ = if (dz != 0.0) abs(1.0 / dz) else Double.MAX_VALUE
        var maxX = if (dx > 0.0) (cx + 1 - ox) * deltaX else if (dx < 0.0) (ox - cx) * deltaX else Double.MAX_VALUE
        var maxY = if (dy > 0.0) (cy + 1 - oy) * deltaY else if (dy < 0.0) (oy - cy) * deltaY else Double.MAX_VALUE
        var maxZ = if (dz > 0.0) (cz + 1 - oz) * deltaZ else if (dz < 0.0) (oz - cz) * deltaZ else Double.MAX_VALUE
        var cells = 0
        while (cells < MAX_CELLS) {
            val t: Double
            if (maxX <= maxY && maxX <= maxZ) {
                t = maxX
                cx += stepX
                maxX += deltaX
            } else if (maxY <= maxZ) {
                t = maxY
                cy += stepY
                maxY += deltaY
            } else {
                t = maxZ
                cz += stepZ
                maxZ += deltaZ
            }
            if (t >= limit) return 1f
            if (solid.at(cx, cy, cz)) return (t / limit).toFloat().coerceIn(0f, 1f)
            cells++
        }
        return 1f
    }

    private fun clearanceAt(
        level: Level,
        camX: Double, camY: Double, camZ: Double,
        rx: Float, ry: Float, rz: Float,
        limit: Double,
    ): Float {
        val length = sqrt((rx * rx + ry * ry + rz * rz).toDouble())
        if (length < 1e-4) return 1f
        return clearance(level, camX + rx, camY + ry, camZ + rz, rx / length, ry / length, rz / length, limit)
    }

    fun nearGeometry(
        buf: ParticleBuffer,
        index: Int,
        level: Level,
        camX: Double, camY: Double, camZ: Double,
        x: Float, y: Float, z: Float,
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float,
        distance: Float,
    ): Boolean {
        val age = buf.age[index]
        if (buf.softAge[index] >= 0f && age - buf.softAge[index] < REFRESH) return buf.soft[index] < 0.999f
        val limit = distance.toDouble()
        var least = clearanceAt(level, camX, camY, camZ, x, y, z, limit)
        if (least >= 0.999f) least = minOf(least, clearanceAt(level, camX, camY, camZ, x - ax - bx, y - ay - by, z - az - bz, limit))
        if (least >= 0.999f) least = minOf(least, clearanceAt(level, camX, camY, camZ, x - ax + bx, y - ay + by, z - az + bz, limit))
        if (least >= 0.999f) least = minOf(least, clearanceAt(level, camX, camY, camZ, x + ax + bx, y + ay + by, z + az + bz, limit))
        if (least >= 0.999f) least = minOf(least, clearanceAt(level, camX, camY, camZ, x + ax - bx, y + ay - by, z + az - bz, limit))
        buf.soft[index] = least
        buf.softAge[index] = age
        return least < 0.999f
    }

    fun grid(
        builder: BufferBuilder,
        entity: Boolean,
        level: Level,
        camX: Double, camY: Double, camZ: Double,
        x: Float, y: Float, z: Float,
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float,
        u0: Float, v0: Float, u1: Float, v1: Float,
        r: Int, g: Int, b: Int, alpha: Float,
        light: Int,
        nx: Float, ny: Float, nz: Float,
        distance: Float,
    ): Int {
        val limit = distance.toDouble()
        val side = GRID + 1
        var visible = false
        for (j in 0..GRID) {
            val t = -1f + 2f * j / GRID
            for (i in 0..GRID) {
                val s = -1f + 2f * i / GRID
                val fade = clearanceAt(
                    level, camX, camY, camZ,
                    x + s * ax + t * bx, y + s * ay + t * by, z + s * az + t * bz,
                    limit,
                )
                fades[j * side + i] = fade
                if (fade > 0f) visible = true
            }
        }
        if (!visible) return 0
        var quads = 0
        for (j in 0 until GRID) {
            val t0 = -1f + 2f * j / GRID
            val t1 = -1f + 2f * (j + 1) / GRID
            for (i in 0 until GRID) {
                val f00 = fades[j * side + i]
                val f01 = fades[(j + 1) * side + i]
                val f11 = fades[(j + 1) * side + i + 1]
                val f10 = fades[j * side + i + 1]
                if (f00 <= 0f && f01 <= 0f && f11 <= 0f && f10 <= 0f) continue
                val s0 = -1f + 2f * i / GRID
                val s1 = -1f + 2f * (i + 1) / GRID
                corner(builder, entity, x, y, z, ax, ay, az, bx, by, bz, s0, t0, u0, v0, u1, v1, r, g, b, alpha * f00, light, nx, ny, nz)
                corner(builder, entity, x, y, z, ax, ay, az, bx, by, bz, s0, t1, u0, v0, u1, v1, r, g, b, alpha * f01, light, nx, ny, nz)
                corner(builder, entity, x, y, z, ax, ay, az, bx, by, bz, s1, t1, u0, v0, u1, v1, r, g, b, alpha * f11, light, nx, ny, nz)
                corner(builder, entity, x, y, z, ax, ay, az, bx, by, bz, s1, t0, u0, v0, u1, v1, r, g, b, alpha * f10, light, nx, ny, nz)
                quads++
            }
        }
        return quads
    }

    private fun corner(
        builder: BufferBuilder,
        entity: Boolean,
        x: Float, y: Float, z: Float,
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float,
        s: Float, t: Float,
        u0: Float, v0: Float, u1: Float, v1: Float,
        r: Int, g: Int, b: Int, alpha: Float,
        light: Int,
        nx: Float, ny: Float, nz: Float,
    ) {
        val u = u0 + (u1 - u0) * (s + 1f) * 0.5f
        val v = v1 + (v0 - v1) * (t + 1f) * 0.5f
        VfxVertexWriter.vertex(
            builder, entity,
            x + s * ax + t * bx, y + s * ay + t * by, z + s * az + t * bz,
            u, v, r, g, b, (alpha.coerceIn(0f, 1f) * 255f).toInt(), light, nx, ny, nz,
        )
    }
}
