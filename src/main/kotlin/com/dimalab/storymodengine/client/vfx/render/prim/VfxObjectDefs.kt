package com.dimalab.storymodengine.client.vfx.render.prim

class CompiledBeam(
    val targetX: Float,
    val targetY: Float,
    val targetZ: Float,
    val width: Float,
    val segments: Int,
    val material: PrimitiveMaterial,
)

class CompiledTrailObject(
    val length: Int,
    val width: Float,
    val every: Int,
    val material: PrimitiveMaterial,
)

class CompiledModelObject(
    val model: String,
    val scale: Float,
    val animation: String,
    val emissive: Boolean,
)

class CompiledScreen(
    val effect: String,
    val argb: Int,
    val params: Map<String, FloatArray>,
    val strength: Float,
    val radius: Float,
    val fade: Float,
)

class CompiledShake(
    val amplitude: Float,
    val frequency: Float,
    val radius: Float,
    val yaw: Boolean,
    val pitch: Boolean,
    val roll: Boolean,
)

class NodeTrail(val capacity: Int) {
    val x = FloatArray(capacity)
    val y = FloatArray(capacity)
    val z = FloatArray(capacity)
    var count = 0
        private set
    private var head = 0
    private var ticks = 0

    fun push(px: Float, py: Float, pz: Float, every: Int) {
        ticks++
        if (every > 1 && ticks % every != 0) return
        x[head] = px
        y[head] = py
        z[head] = pz
        head = (head + 1) % capacity
        if (count < capacity) count++
    }

    fun get(index: Int, out: FloatArray) {
        val slot = ((head - count + index) % capacity + capacity) % capacity
        out[0] = x[slot]
        out[1] = y[slot]
        out[2] = z[slot]
    }
}
