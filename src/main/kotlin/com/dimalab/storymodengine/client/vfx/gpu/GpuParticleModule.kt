package com.dimalab.storymodengine.client.vfx.gpu

import com.dimalab.storymodengine.client.vfx.ir.FloatLut
import com.dimalab.storymodengine.client.vfx.sim.EmitterInstance

class GpuParams(private val base: Int) {
    operator fun get(index: Int): String = "P[${base + index}]"
    fun at(index: Int): Int = base + index
}

interface GpuParticleModule {
    val gpuSignature: String
    val gpuParamCount: Int
    val usesDepth: Boolean get() = false
    fun gpuCode(p: GpuParams): String
    fun gpuParams(emitter: EmitterInstance, dt: Float, out: FloatArray, at: Int)
}

object GpuLut {
    fun size(lut: FloatLut?): Int = if (lut == null) 0 else lut.samples.size + 1

    fun write(lut: FloatLut, out: FloatArray, at: Int) {
        out[at] = lut.samples.size.toFloat()
        System.arraycopy(lut.samples, 0, out, at + 1, lut.samples.size)
    }
}
