package com.dimalab.storymodengine.client.vfx.sim

import com.dimalab.storymodengine.client.vfx.ir.CompiledNode
import com.dimalab.storymodengine.client.vfx.ir.EvalContext
import java.util.SplittableRandom
import kotlin.math.cos
import kotlin.math.sin

class NodeTransforms(private val count: Int) {

    private val data = FloatArray(count * 12)
    private val flags = BooleanArray(count)
    private val alpha = FloatArray(count) { 1f }
    private val scratch = FloatArray(3)

    val size: Int get() = count

    fun identity(index: Int) {
        val base = index * 12
        data[base] = 1f; data[base + 1] = 0f; data[base + 2] = 0f
        data[base + 3] = 0f; data[base + 4] = 1f; data[base + 5] = 0f
        data[base + 6] = 0f; data[base + 7] = 0f; data[base + 8] = 1f
        data[base + 9] = 0f; data[base + 10] = 0f; data[base + 11] = 0f
        flags[index] = true
    }

    fun isIdentity(index: Int): Boolean = index < 0 || index >= count || flags[index]

    fun alphaOf(index: Int): Float = if (index in 0 until count) alpha[index] else 1f

    fun evaluate(nodes: List<CompiledNode>, eval: EvalContext, rng: SplittableRandom) {
        for (node in nodes) {
            val index = node.index
            val own = node.timeAlpha?.eval(eval, rng)?.coerceAtLeast(0f) ?: 1f
            alpha[index] = if (node.parent >= 0) own * alpha[node.parent] else own
            if (node.identity) {
                if (node.parent < 0) {
                    identity(index)
                } else {
                    copy(node.parent, index)
                }
                continue
            }
            val px = node.transform.position.x.eval(eval, rng)
            val py = node.transform.position.y.eval(eval, rng)
            val pz = node.transform.position.z.eval(eval, rng)
            val rx = Math.toRadians(node.transform.rotation.x.eval(eval, rng).toDouble()).toFloat()
            val ry = Math.toRadians(node.transform.rotation.y.eval(eval, rng).toDouble()).toFloat()
            val rz = Math.toRadians(node.transform.rotation.z.eval(eval, rng).toDouble()).toFloat()
            val grow = node.timeScale?.eval(eval, rng) ?: 1f
            val sx = node.transform.scale.x.eval(eval, rng) * grow
            val sy = node.transform.scale.y.eval(eval, rng) * grow
            val sz = node.transform.scale.z.eval(eval, rng) * grow
            local(index, px, py, pz, rx, ry, rz, sx, sy, sz)
            if (node.parent >= 0) combine(node.parent, index)
            flags[index] = false
        }
    }

    private fun copy(from: Int, to: Int) {
        val a = from * 12
        val b = to * 12
        for (i in 0 until 12) data[b + i] = data[a + i]
        flags[to] = flags[from]
    }

    private fun local(
        index: Int,
        px: Float, py: Float, pz: Float,
        rx: Float, ry: Float, rz: Float,
        sx: Float, sy: Float, sz: Float,
    ) {
        val cx = cos(rx); val snx = sin(rx)
        val cy = cos(ry); val sny = sin(ry)
        val cz = cos(rz); val snz = sin(rz)
        val m00 = cy * cz + sny * snx * snz
        val m01 = -cy * snz + sny * snx * cz
        val m02 = sny * cx
        val m10 = cx * snz
        val m11 = cx * cz
        val m12 = -snx
        val m20 = -sny * cz + cy * snx * snz
        val m21 = sny * snz + cy * snx * cz
        val m22 = cy * cx
        val base = index * 12
        data[base] = m00 * sx; data[base + 1] = m01 * sy; data[base + 2] = m02 * sz
        data[base + 3] = m10 * sx; data[base + 4] = m11 * sy; data[base + 5] = m12 * sz
        data[base + 6] = m20 * sx; data[base + 7] = m21 * sy; data[base + 8] = m22 * sz
        data[base + 9] = px; data[base + 10] = py; data[base + 11] = pz
    }

    private fun combine(parent: Int, index: Int) {
        val p = parent * 12
        val c = index * 12
        val r = FloatArray(12)
        for (row in 0 until 3) {
            for (col in 0 until 3) {
                var sum = 0f
                for (k in 0 until 3) sum += data[p + row * 3 + k] * data[c + k * 3 + col]
                r[row * 3 + col] = sum
            }
        }
        val tx = data[c + 9]
        val ty = data[c + 10]
        val tz = data[c + 11]
        r[9] = data[p] * tx + data[p + 1] * ty + data[p + 2] * tz + data[p + 9]
        r[10] = data[p + 3] * tx + data[p + 4] * ty + data[p + 5] * tz + data[p + 10]
        r[11] = data[p + 6] * tx + data[p + 7] * ty + data[p + 8] * tz + data[p + 11]
        for (i in 0 until 12) data[c + i] = r[i]
    }

    fun point(index: Int, out: FloatArray) {
        if (isIdentity(index)) return
        val base = index * 12
        val x = out[0]; val y = out[1]; val z = out[2]
        out[0] = data[base] * x + data[base + 1] * y + data[base + 2] * z + data[base + 9]
        out[1] = data[base + 3] * x + data[base + 4] * y + data[base + 5] * z + data[base + 10]
        out[2] = data[base + 6] * x + data[base + 7] * y + data[base + 8] * z + data[base + 11]
    }

    fun direction(index: Int, out: FloatArray) {
        if (isIdentity(index)) return
        val base = index * 12
        val x = out[0]; val y = out[1]; val z = out[2]
        var nx = data[base] * x + data[base + 1] * y + data[base + 2] * z
        var ny = data[base + 3] * x + data[base + 4] * y + data[base + 5] * z
        var nz = data[base + 6] * x + data[base + 7] * y + data[base + 8] * z
        val length = kotlin.math.sqrt(nx * nx + ny * ny + nz * nz)
        if (length > 1e-5f) {
            nx /= length; ny /= length; nz /= length
        }
        out[0] = nx; out[1] = ny; out[2] = nz
        scratch[0] = length
    }

    fun read(index: Int, out: FloatArray): Boolean {
        if (index < 0 || index >= count) return false
        if (flags[index]) {
            for (i in 0 until 12) out[i] = 0f
            out[0] = 1f; out[4] = 1f; out[8] = 1f
            return true
        }
        val base = index * 12
        for (i in 0 until 12) out[i] = data[base + i]
        return true
    }

    fun originOf(index: Int, out: FloatArray) {
        if (isIdentity(index)) {
            out[0] = 0f; out[1] = 0f; out[2] = 0f
            return
        }
        val base = index * 12
        out[0] = data[base + 9]; out[1] = data[base + 10]; out[2] = data[base + 11]
    }
}
