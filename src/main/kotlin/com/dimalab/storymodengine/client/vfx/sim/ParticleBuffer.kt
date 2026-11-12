package com.dimalab.storymodengine.client.vfx.sim

class ParticleBuffer(val capacity: Int) {

    var count = 0

    val x = FloatArray(capacity)
    val y = FloatArray(capacity)
    val z = FloatArray(capacity)
    val px = FloatArray(capacity)
    val py = FloatArray(capacity)
    val pz = FloatArray(capacity)
    val vx = FloatArray(capacity)
    val vy = FloatArray(capacity)
    val vz = FloatArray(capacity)
    val rot = FloatArray(capacity)
    val prot = FloatArray(capacity)
    val spin = FloatArray(capacity)
    val size = FloatArray(capacity)
    val r = FloatArray(capacity)
    val g = FloatArray(capacity)
    val b = FloatArray(capacity)
    val a = FloatArray(capacity)
    val age = FloatArray(capacity)
    val life = FloatArray(capacity)
    val seed = FloatArray(capacity)
    val light = IntArray(capacity)
    val lightAge = FloatArray(capacity)
    val soft = FloatArray(capacity)
    val softAge = FloatArray(capacity)
    val shade = FloatArray(capacity)
    val nx = FloatArray(capacity)
    val ny = FloatArray(capacity)
    val nz = FloatArray(capacity)
    val flags = IntArray(capacity)
    var trail: TrailHistory? = null
    val anchor = IntArray(capacity)
    val ax = FloatArray(capacity)
    val ay = FloatArray(capacity)
    val az = FloatArray(capacity)

    val free: Int get() = capacity - count

    private val extras = ArrayList<FloatArray>()

    fun extra(slot: Int): FloatArray {
        while (extras.size <= slot) extras += FloatArray(capacity)
        return extras[slot]
    }

    fun normalizedAge(i: Int): Float {
        val l = life[i]
        return if (l <= 0f) 1f else age[i] / l
    }

    fun remove(i: Int) {
        val last = count - 1
        if (i != last) {
            x[i] = x[last]; y[i] = y[last]; z[i] = z[last]
            px[i] = px[last]; py[i] = py[last]; pz[i] = pz[last]
            vx[i] = vx[last]; vy[i] = vy[last]; vz[i] = vz[last]
            rot[i] = rot[last]; prot[i] = prot[last]; spin[i] = spin[last]
            size[i] = size[last]
            r[i] = r[last]; g[i] = g[last]; b[i] = b[last]; a[i] = a[last]
            age[i] = age[last]; life[i] = life[last]; seed[i] = seed[last]
            light[i] = light[last]; lightAge[i] = lightAge[last]; flags[i] = flags[last]
            soft[i] = soft[last]; softAge[i] = softAge[last]; shade[i] = shade[last]
            nx[i] = nx[last]; ny[i] = ny[last]; nz[i] = nz[last]
            anchor[i] = anchor[last]; ax[i] = ax[last]; ay[i] = ay[last]; az[i] = az[last]
            for (column in extras) column[i] = column[last]
            trail?.move(last, i)
        }
        count = last
    }

    fun clear() {
        count = 0
    }

    companion object {
        const val FLAG_COLLIDED = 1
        const val FLAG_RESTING = 2
        const val FLAG_STUCK = 4
    }
}

object ParticleBufferPool {

    private val pools = HashMap<Int, ArrayDeque<ParticleBuffer>>()
    private const val KEEP_PER_BUCKET = 16

    private fun bucket(capacity: Int): Int {
        var size = 16
        while (size < capacity) size = size shl 1
        return size
    }

    fun acquire(capacity: Int): ParticleBuffer {
        val size = bucket(capacity)
        val buffer = pools[size]?.removeLastOrNull() ?: ParticleBuffer(size)
        buffer.clear()
        return buffer
    }

    fun release(buffer: ParticleBuffer) {
        buffer.trail = null
        val queue = pools.getOrPut(buffer.capacity) { ArrayDeque() }
        if (queue.size < KEEP_PER_BUCKET) {
            buffer.clear()
            queue.addLast(buffer)
        }
    }

    fun clear() {
        pools.clear()
    }
}

class TrailHistory(val capacity: Int, val length: Int) {

    val xs = FloatArray(capacity * length)
    val ys = FloatArray(capacity * length)
    val zs = FloatArray(capacity * length)
    val head = IntArray(capacity)
    val count = IntArray(capacity)

    fun reset(i: Int, x: Float, y: Float, z: Float) {
        head[i] = 0
        count[i] = 1
        val base = i * length
        xs[base] = x
        ys[base] = y
        zs[base] = z
    }

    fun push(i: Int, x: Float, y: Float, z: Float) {
        val h = if (head[i] + 1 >= length) 0 else head[i] + 1
        val index = i * length + h
        xs[index] = x
        ys[index] = y
        zs[index] = z
        head[i] = h
        if (count[i] < length) count[i]++
    }

    fun index(i: Int, k: Int): Int {
        var h = head[i] - k
        if (h < 0) h += length
        return i * length + h
    }

    fun move(from: Int, to: Int) {
        System.arraycopy(xs, from * length, xs, to * length, length)
        System.arraycopy(ys, from * length, ys, to * length, length)
        System.arraycopy(zs, from * length, zs, to * length, length)
        head[to] = head[from]
        count[to] = count[from]
    }
}
