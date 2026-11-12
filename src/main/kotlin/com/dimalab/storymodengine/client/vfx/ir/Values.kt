package com.dimalab.storymodengine.client.vfx.ir

import java.util.SplittableRandom

class EvalContext(val params: FloatArray) {
    var emitterProgress = 0f
    var time = 0f
    var effectTime = 0f
    var seed = 0f
    var owner: Any? = null
    var tracks: Map<String, FloatArray>? = null
}

class FloatLut(val samples: FloatArray) {

    fun sample(t: Float): Float {
        val last = samples.size - 1
        val f = (if (t < 0f) 0f else if (t > 1f) 1f else t) * last
        val i = f.toInt()
        if (i >= last) return samples[last]
        val frac = f - i
        return samples[i] + (samples[i + 1] - samples[i]) * frac
    }

    companion object {
        const val SIZE = 64
        fun constant(value: Float) = FloatLut(FloatArray(2) { value })
    }
}

class ColorLut(val r: FloatLut, val g: FloatLut, val b: FloatLut, val a: FloatLut)

sealed interface ScalarIR {
    fun eval(ctx: EvalContext, rng: SplittableRandom): Float
    val isConstant: Boolean get() = false
    fun maxEstimate(defaults: FloatArray): Float

    class Const(val value: Float) : ScalarIR {
        override fun eval(ctx: EvalContext, rng: SplittableRandom) = value
        override val isConstant: Boolean get() = true
        override fun maxEstimate(defaults: FloatArray) = value
    }

    class Range(val min: Float, val max: Float) : ScalarIR {
        override fun eval(ctx: EvalContext, rng: SplittableRandom) = min + (max - min) * rng.nextDouble().toFloat()
        override fun maxEstimate(defaults: FloatArray) = maxOf(min, max)
    }

    class Curve(val lut: FloatLut) : ScalarIR {
        override fun eval(ctx: EvalContext, rng: SplittableRandom) = lut.sample(ctx.emitterProgress)
        override fun maxEstimate(defaults: FloatArray) = lut.samples.max()
    }

    class SourceCurve(val lut: FloatLut, val source: com.dimalab.storymodengine.client.vfx.definition.CurveSource, val span: Float) : ScalarIR {
        override fun eval(ctx: EvalContext, rng: SplittableRandom): Float = lut.sample(
            when (source) {
                com.dimalab.storymodengine.client.vfx.definition.CurveSource.CYCLE -> ctx.emitterProgress
                com.dimalab.storymodengine.client.vfx.definition.CurveSource.EMITTER_AGE -> ctx.time / span
                com.dimalab.storymodengine.client.vfx.definition.CurveSource.EFFECT_TIME -> ctx.effectTime / span
                com.dimalab.storymodengine.client.vfx.definition.CurveSource.LIFE -> 0f
            },
        )
        override fun maxEstimate(defaults: FloatArray) = lut.samples.max()
    }

    class Param(val slot: Int, val scale: Float, val offset: Float) : ScalarIR {
        override fun eval(ctx: EvalContext, rng: SplittableRandom) = ctx.params[slot] * scale + offset
        override fun maxEstimate(defaults: FloatArray) = defaults[slot] * scale + offset
    }

    class Mul(val inner: ScalarIR, val slot: Int) : ScalarIR {
        override fun eval(ctx: EvalContext, rng: SplittableRandom) = inner.eval(ctx, rng) * ctx.params[slot]
        override fun maxEstimate(defaults: FloatArray) = inner.maxEstimate(defaults) * defaults[slot]
    }

    class Track(val key: String, val channel: Int, val fallback: ScalarIR) : ScalarIR {
        override fun eval(ctx: EvalContext, rng: SplittableRandom): Float {
            val values = ctx.tracks?.get(key) ?: return fallback.eval(ctx, rng)
            return if (channel < values.size) values[channel] else fallback.eval(ctx, rng)
        }
        override fun maxEstimate(defaults: FloatArray) = fallback.maxEstimate(defaults)
    }
}

class VectorIR(val x: ScalarIR, val y: ScalarIR, val z: ScalarIR) {
    fun eval(ctx: EvalContext, rng: SplittableRandom, out: FloatArray) {
        out[0] = x.eval(ctx, rng)
        out[1] = y.eval(ctx, rng)
        out[2] = z.eval(ctx, rng)
    }

    companion object {
        val ZERO = VectorIR(ScalarIR.Const(0f), ScalarIR.Const(0f), ScalarIR.Const(0f))
    }
}

sealed interface ColorIR {
    fun eval(ctx: EvalContext, rng: SplittableRandom, out: FloatArray)

    class Const(val r: Float, val g: Float, val b: Float, val a: Float) : ColorIR {
        override fun eval(ctx: EvalContext, rng: SplittableRandom, out: FloatArray) {
            out[0] = r; out[1] = g; out[2] = b; out[3] = a
        }
    }

    class Between(val from: ColorIR, val to: ColorIR) : ColorIR {
        private val scratch = FloatArray(4)
        override fun eval(ctx: EvalContext, rng: SplittableRandom, out: FloatArray) {
            val t = rng.nextDouble().toFloat()
            from.eval(ctx, rng, out)
            to.eval(ctx, rng, scratch)
            for (i in 0 until 4) out[i] += (scratch[i] - out[i]) * t
        }
    }

    class Choice(val options: List<ColorIR>) : ColorIR {
        override fun eval(ctx: EvalContext, rng: SplittableRandom, out: FloatArray) {
            options[rng.nextInt(options.size)].eval(ctx, rng, out)
        }
    }

    class Track(val key: String, val fallback: ColorIR) : ColorIR {
        override fun eval(ctx: EvalContext, rng: SplittableRandom, out: FloatArray) {
            val values = ctx.tracks?.get(key)
            if (values == null || values.size < 4) {
                fallback.eval(ctx, rng, out)
                return
            }
            out[0] = values[0]; out[1] = values[1]; out[2] = values[2]; out[3] = values[3]
        }
    }

    class Param(val slot: Int) : ColorIR {
        override fun eval(ctx: EvalContext, rng: SplittableRandom, out: FloatArray) {
            out[0] = ctx.params[slot]; out[1] = ctx.params[slot + 1]; out[2] = ctx.params[slot + 2]; out[3] = ctx.params[slot + 3]
        }
    }

    companion object {
        val WHITE = Const(1f, 1f, 1f, 1f)
    }
}
