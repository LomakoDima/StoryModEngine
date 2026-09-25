package com.dimalab.storymodengine.client.vfx.sim

import com.dimalab.storymodengine.client.vfx.compile.EmitterCompileContext
import com.dimalab.storymodengine.client.vfx.definition.ShapeDef
import com.dimalab.storymodengine.client.vfx.ir.EvalContext
import java.util.SplittableRandom
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

class LightningShape(def: ShapeDef, ctx: EmitterCompileContext) : SpawnShape {

    private val length = def.length.coerceAtLeast(0.5f)
    private val segments = def.segments.coerceIn(2, 128)
    private val branchCount = def.branches.coerceIn(0, 12)
    private val jitterIr = ctx.scalar(def.radius)
    private val seedIr = ctx.scalar(def.seed)
    private val branchSegments = (segments / 3).coerceAtLeast(2)

    private val main = FloatArray((segments + 1) * 3)
    private val mainLengths = FloatArray(segments)
    private var mainTotal = 0f
    private val branches = Array(branchCount) { FloatArray((branchSegments + 1) * 3) }
    private val branchLengths = Array(branchCount) { FloatArray(branchSegments) }
    private val branchTotals = FloatArray(branchCount)
    private var lastSeed = Int.MIN_VALUE
    private var lastJitter = Float.NaN
    private val mode = when (def.edges.lowercase()) {
        "points" -> Mode.POINTS
        "main" -> Mode.MAIN
        "branches" -> Mode.BRANCHES
        "all" -> Mode.ALL
        else -> ctx.fail("shape.edges", "lightning edges must be points, main, branches or all")
    }
    private var cursor = 0

    private enum class Mode { POINTS, MAIN, BRANCHES, ALL }

    private fun hash(seed: Int, index: Int, salt: Int): Float {
        var h = seed * 374761393 + index * 668265263 + salt * 1274126177
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0xFFFF) / 65535f * 2f - 1f
    }

    private fun build(seed: Int, jitter: Float) {
        lastSeed = seed
        lastJitter = jitter
        val step = length / segments
        var wx = 0f
        var wz = 0f
        for (i in 0..segments) {
            if (i > 0) {
                wx += hash(seed, i, 1) * jitter
                wz += hash(seed, i, 2) * jitter
            }
            main[i * 3] = wx
            main[i * 3 + 1] = length - i * step
            main[i * 3 + 2] = wz
        }
        val endX = main[segments * 3]
        val endZ = main[segments * 3 + 2]
        for (i in 0..segments) {
            val f = i.toFloat() / segments
            main[i * 3] -= endX * f
            main[i * 3 + 2] -= endZ * f
        }
        mainTotal = measure(main, segments, mainLengths)
        for (b in 0 until branchCount) {
            val start = (segments * (0.15f + 0.55f * (hash(seed, b, 7) * 0.5f + 0.5f))).toInt().coerceIn(1, segments - 1)
            val angle = (hash(seed, b, 8) * 0.5f + 0.5f) * (Math.PI * 2.0).toFloat()
            val dirX = cos(angle)
            val dirZ = sin(angle)
            val reach = length * (0.12f + 0.16f * (hash(seed, b, 9) * 0.5f + 0.5f))
            val points = branches[b]
            var px = main[start * 3]
            var py = main[start * 3 + 1]
            var pz = main[start * 3 + 2]
            val seg = reach / branchSegments
            for (k in 0..branchSegments) {
                if (k > 0) {
                    px += dirX * seg * 0.8f + hash(seed * 31 + b, k, 3) * jitter
                    py -= seg * 0.6f
                    pz += dirZ * seg * 0.8f + hash(seed * 31 + b, k, 4) * jitter
                }
                points[k * 3] = px
                points[k * 3 + 1] = py
                points[k * 3 + 2] = pz
            }
            branchTotals[b] = measure(points, branchSegments, branchLengths[b])
        }
    }

    private fun measure(points: FloatArray, count: Int, lengths: FloatArray): Float {
        var total = 0f
        for (i in 0 until count) {
            val dx = points[i * 3 + 3] - points[i * 3]
            val dy = points[i * 3 + 4] - points[i * 3 + 1]
            val dz = points[i * 3 + 5] - points[i * 3 + 2]
            lengths[i] = sqrt(dx * dx + dy * dy + dz * dz)
            total += lengths[i]
        }
        return total
    }

    private fun pick(points: FloatArray, lengths: FloatArray, total: Float, count: Int, rng: SplittableRandom, out: FloatArray, dir: FloatArray) {
        var target = rng.nextDouble().toFloat() * total
        var i = 0
        while (i < count - 1 && target > lengths[i]) {
            target -= lengths[i]
            i++
        }
        val f = if (lengths[i] > 0f) (target / lengths[i]).coerceIn(0f, 1f) else 0f
        val dx = points[i * 3 + 3] - points[i * 3]
        val dy = points[i * 3 + 4] - points[i * 3 + 1]
        val dz = points[i * 3 + 5] - points[i * 3 + 2]
        out[0] = points[i * 3] + dx * f
        out[1] = points[i * 3 + 1] + dy * f
        out[2] = points[i * 3 + 2] + dz * f
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-5f)
        dir[0] = dx / len; dir[1] = dy / len; dir[2] = dz / len
    }

    private fun segment(points: FloatArray, index: Int, position: FloatArray, direction: FloatArray) {
        val dx = points[index * 3 + 3] - points[index * 3]
        val dy = points[index * 3 + 4] - points[index * 3 + 1]
        val dz = points[index * 3 + 5] - points[index * 3 + 2]
        position[0] = points[index * 3] + dx * 0.5f
        position[1] = points[index * 3 + 1] + dy * 0.5f
        position[2] = points[index * 3 + 2] + dz * 0.5f
        direction[0] = dx
        direction[1] = dy
        direction[2] = dz
    }

    private fun sampleSegment(position: FloatArray, direction: FloatArray) {
        val mainCount = if (mode == Mode.BRANCHES) 0 else segments
        val branchTotal = if (mode == Mode.MAIN) 0 else branchCount * branchSegments
        val total = mainCount + branchTotal
        if (total == 0) {
            segment(main, 0, position, direction)
            return
        }
        val index = cursor % total
        cursor = (cursor + 1) % total
        if (index < mainCount) {
            segment(main, index, position, direction)
        } else {
            val local = index - mainCount
            segment(branches[local / branchSegments], local % branchSegments, position, direction)
        }
    }

    override fun sample(rng: SplittableRandom, ctx: EvalContext, position: FloatArray, direction: FloatArray) {
        val seed = floor(seedIr.eval(ctx, rng)).toInt()
        val jitter = jitterIr.eval(ctx, rng)
        if (seed != lastSeed || jitter != lastJitter) build(seed, jitter)
        if (mode != Mode.POINTS) {
            sampleSegment(position, direction)
            return
        }
        val branchWeight = branchTotals.sum()
        val total = mainTotal + branchWeight * 0.6f
        val roll = rng.nextDouble().toFloat() * total
        if (branchCount == 0 || roll < mainTotal) {
            pick(main, mainLengths, mainTotal, segments, rng, position, direction)
            return
        }
        var rest = (roll - mainTotal) / 0.6f
        for (b in 0 until branchCount) {
            if (rest <= branchTotals[b] || b == branchCount - 1) {
                pick(branches[b], branchLengths[b], branchTotals[b], branchSegments, rng, position, direction)
                return
            }
            rest -= branchTotals[b]
        }
    }
}
