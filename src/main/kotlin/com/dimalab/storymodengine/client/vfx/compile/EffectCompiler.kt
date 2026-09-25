package com.dimalab.storymodengine.client.vfx.compile

import com.dimalab.storymodengine.api.math.interp.Easing
import com.dimalab.storymodengine.client.vfx.definition.ColorDef
import com.dimalab.storymodengine.client.vfx.definition.CurveKey
import com.dimalab.storymodengine.client.vfx.definition.DirectionMode
import com.dimalab.storymodengine.client.vfx.definition.EffectDefinition
import com.dimalab.storymodengine.client.vfx.definition.EmitterDef
import com.dimalab.storymodengine.client.vfx.definition.EventTrigger
import com.dimalab.storymodengine.client.vfx.definition.GradientKey
import com.dimalab.storymodengine.client.vfx.definition.ParamKind
import com.dimalab.storymodengine.client.vfx.definition.ScalarDef
import com.dimalab.storymodengine.client.vfx.definition.VectorDef
import com.dimalab.storymodengine.client.vfx.definition.VfxDefinitionException
import com.dimalab.storymodengine.client.vfx.ir.Appearance
import com.dimalab.storymodengine.client.vfx.ir.BurstIR
import com.dimalab.storymodengine.client.vfx.ir.ColorIR
import com.dimalab.storymodengine.client.vfx.ir.ColorLut
import com.dimalab.storymodengine.client.vfx.ir.CompiledEffect
import com.dimalab.storymodengine.client.vfx.ir.CompiledEmitter
import com.dimalab.storymodengine.client.vfx.ir.EvalContext
import com.dimalab.storymodengine.client.vfx.ir.EventIR
import com.dimalab.storymodengine.client.vfx.ir.VfxExpression
import com.dimalab.storymodengine.client.vfx.ir.VfxExpressionException
import com.dimalab.storymodengine.client.vfx.ir.FloatLut
import com.dimalab.storymodengine.client.vfx.ir.InitIR
import com.dimalab.storymodengine.client.vfx.ir.ParamTable
import com.dimalab.storymodengine.client.vfx.ir.ScalarIR
import com.dimalab.storymodengine.client.vfx.ir.VectorIR
import com.dimalab.storymodengine.client.vfx.render.VfxRenderers
import com.dimalab.storymodengine.client.vfx.sim.ModulePhase
import com.dimalab.storymodengine.client.vfx.sim.ParticleModule
import com.dimalab.storymodengine.client.vfx.sim.VfxModules
import com.dimalab.storymodengine.client.vfx.sim.VfxShapes
import kotlin.math.sqrt

class EmitterCompileContext(private val params: ParamTable, private val path: String) {

    var sizeOverLife: FloatLut? = null
    var colorOverLife: ColorLut? = null
    var alphaOverLife: FloatLut? = null
    var speedOverLife: FloatLut? = null
    var collision = false
        private set
    var trailLength = 0
    var trailEvery = 1

    fun markCollision() {
        collision = true
    }

    fun fail(key: String?, message: String): Nothing =
        throw VfxDefinitionException(if (key == null) "$path: $message" else "$path.$key: $message")

    private fun floatSlot(name: String): Int {
        val slot = params.slotOf(name)
        if (slot < 0) fail(null, "unknown parameter '$name' (declared: ${params.names.joinToString().ifEmpty { "none" }})")
        if (params.kindOf(name) != ParamKind.FLOAT) fail(null, "parameter '$name' is a color, a number is expected here")
        return slot
    }

    fun scalar(def: ScalarDef): ScalarIR = when (def) {
        is ScalarDef.Constant -> ScalarIR.Const(def.value)
        is ScalarDef.Range -> if (def.min == def.max) ScalarIR.Const(def.min) else ScalarIR.Range(def.min, def.max)
        is ScalarDef.Curve -> ScalarIR.Curve(lut(def.keys))
        is ScalarDef.Param -> ScalarIR.Param(floatSlot(def.name), def.scale, def.offset)
        is ScalarDef.Mul -> ScalarIR.Mul(scalar(def.inner), floatSlot(def.param))
        is ScalarDef.Expr -> expression(def.source)
    }

    fun expression(source: String): ScalarIR {
        val compiled = try {
            VfxExpression.compile(source) { name ->
                val slot = params.slotOf(name)
                when {
                    slot < 0 -> null
                    params.kindOf(name) != ParamKind.FLOAT -> fail(null, "parameter '$name' is a color and cannot be used in an expression")
                    else -> slot
                }
            }
        } catch (e: VfxExpressionException) {
            fail(null, e.message ?: "bad expression")
        }
        return if (compiled.isConstant) ScalarIR.Const(compiled.eval(EvalContext(params.defaults.copyOf()), java.util.SplittableRandom(0))) else compiled
    }

    fun vector(def: VectorDef): VectorIR = VectorIR(scalar(def.x), scalar(def.y), scalar(def.z))

    fun color(def: ColorDef): ColorIR = when (def) {
        is ColorDef.Constant -> ColorIR.Const(
            (def.argb shr 16 and 0xFF) / 255f, (def.argb shr 8 and 0xFF) / 255f, (def.argb and 0xFF) / 255f, (def.argb ushr 24 and 0xFF) / 255f,
        )
        is ColorDef.Param -> {
            val slot = params.slotOf(def.name)
            if (slot < 0) fail(null, "unknown color parameter '${def.name}'")
            if (params.kindOf(def.name) != ParamKind.COLOR) fail(null, "parameter '${def.name}' is a number, a color is expected here")
            ColorIR.Param(slot)
        }
        is ColorDef.Between -> ColorIR.Between(color(def.from), color(def.to))
        is ColorDef.Choice -> ColorIR.Choice(def.options.map { color(it) })
    }

    fun lut(keys: List<CurveKey>): FloatLut {
        if (keys.isEmpty()) fail(null, "empty curve")
        val sorted = keys.sortedBy { it.t }
        val samples = FloatArray(FloatLut.SIZE)
        for (s in samples.indices) {
            val t = s / (FloatLut.SIZE - 1f)
            samples[s] = sampleKeys(sorted, t)
        }
        return FloatLut(samples)
    }

    private fun sampleKeys(keys: List<CurveKey>, t: Float): Float {
        if (t <= keys.first().t) return keys.first().value
        if (t >= keys.last().t) return keys.last().value
        for (i in 0 until keys.size - 1) {
            val a = keys[i]
            val b = keys[i + 1]
            if (t <= b.t) {
                val span = (b.t - a.t).coerceAtLeast(1e-6f)
                val u = easing(b.ease).apply((t - a.t) / span)
                return a.value + (b.value - a.value) * u
            }
        }
        return keys.last().value
    }

    fun gradient(keys: List<GradientKey>): ColorLut {
        val sorted = keys.sortedBy { it.t }
        fun channel(shift: Int) = lut(sorted.map { CurveKey(it.t, (it.argb ushr shift and 0xFF) / 255f) })
        return ColorLut(channel(16), channel(8), channel(0), channel(24))
    }

    private fun easing(name: String?): Easing = when (name?.lowercase()?.replace('-', '_')) {
        null, "linear" -> Easing.LINEAR
        "in_quad" -> Easing.EASE_IN_QUAD
        "out_quad" -> Easing.EASE_OUT_QUAD
        "in_out_quad" -> Easing.EASE_IN_OUT_QUAD
        "in_cubic" -> Easing.EASE_IN_CUBIC
        "out_cubic" -> Easing.EASE_OUT_CUBIC
        "in_out_cubic" -> Easing.EASE_IN_OUT_CUBIC
        "in_sine" -> Easing.EASE_IN_SINE
        "out_sine" -> Easing.EASE_OUT_SINE
        "in_out_sine" -> Easing.EASE_IN_OUT_SINE
        "in_expo" -> Easing.EASE_IN_EXPO
        "out_expo" -> Easing.EASE_OUT_EXPO
        "in_back" -> Easing.EASE_IN_BACK
        "out_back" -> Easing.EASE_OUT_BACK
        "step" -> Easing { if (it >= 1f) 1f else 0f }
        else -> fail(null, "unknown ease '$name'")
    }
}

object EffectCompiler {

    private const val HARD_MAX = 20_000

    fun compile(def: EffectDefinition): CompiledEffect {
        val params = paramTable(def)
        val names = HashMap<String, Int>()
        def.emitters.forEachIndexed { index, emitter ->
            if (names.put(emitter.name, index) != null) throw VfxDefinitionException("${def.id}: two emitters are named '${emitter.name}'")
        }
        val emitters = def.emitters.mapIndexed { index, emitter -> compileEmitter(def, emitter, index, params) }
        val events = def.events.mapIndexed { index, event ->
            val path = "${def.id}.events[$index]"
            val source = names[event.source] ?: throw VfxDefinitionException("$path: no emitter named '${event.source}'")
            val target = event.emitter?.let { names[it] ?: throw VfxDefinitionException("$path: no emitter named '$it'") } ?: -1
            if (target == source && event.on == EventTrigger.SPAWN) throw VfxDefinitionException("$path: an emitter cannot spawn into itself on spawn")
            val ctx = EmitterCompileContext(params, path)
            EventIR(event.on, source, target, event.effect, event.chance.coerceIn(0f, 1f), ctx.scalar(event.count), event.inheritVelocity, event.limitPerStep.coerceAtLeast(1))
        }
        for (emitter in emitters) {
            val own = events.filter { it.source == emitter.index }
            emitter.onSpawn = own.filter { it.trigger == EventTrigger.SPAWN }
            emitter.onDeath = own.filter { it.trigger == EventTrigger.DEATH }
            emitter.onCollide = own.filter { it.trigger == EventTrigger.COLLIDE }
        }
        val lod = def.lod.sortedBy { it.distance }
        val bounds = def.emitters.zip(emitters).maxOf { (source, compiled) -> VfxShapes.extent(source.shape) + compiled.maxSize } + 1f
        return CompiledEffect(
            id = def.id,
            params = params,
            emitters = emitters,
            cullDistance = def.cullDistance.coerceAtLeast(4f),
            lodDistances = FloatArray(lod.size) { lod[it].distance },
            lodSpawn = FloatArray(lod.size) { lod[it].spawn.coerceIn(0f, 1f) },
            priority = def.priority,
            simulate = def.simulate,
            maxParticles = def.maxParticles.coerceIn(1, HARD_MAX),
            boundsHint = bounds,
        )
    }

    private fun paramTable(def: EffectDefinition): ParamTable {
        val names = ArrayList<String>()
        val kinds = ArrayList<ParamKind>()
        val slots = ArrayList<Int>()
        val defaults = ArrayList<Float>()
        for (param in def.parameters) {
            names += param.name
            kinds += param.kind
            slots += defaults.size
            when (param.kind) {
                ParamKind.FLOAT -> defaults += param.value
                ParamKind.COLOR -> {
                    val c = param.color
                    defaults += (c shr 16 and 0xFF) / 255f
                    defaults += (c shr 8 and 0xFF) / 255f
                    defaults += (c and 0xFF) / 255f
                    defaults += (c ushr 24 and 0xFF) / 255f
                }
            }
        }
        return ParamTable(names, kinds, slots.toIntArray(), defaults.toFloatArray())
    }

    private fun compileEmitter(effect: EffectDefinition, def: EmitterDef, index: Int, params: ParamTable): CompiledEmitter {
        val ctx = EmitterCompileContext(params, "${effect.id}.emitters[$index:${def.name}]")
        if (def.max < 1 || def.max > HARD_MAX) ctx.fail("max", "must be between 1 and $HARD_MAX")
        if (def.loop && def.duration <= 0f) ctx.fail("duration", "a looping emitter needs a positive duration")
        val shape = VfxShapes.compile(def.shape, ctx)
        val velocity = def.init.velocity
        val direction = FloatArray(3)
        if (velocity.mode == DirectionMode.VECTOR) {
            val v = velocity.direction
            val x = constant(v.x, ctx, "init.velocity.direction")
            val y = constant(v.y, ctx, "init.velocity.direction")
            val z = constant(v.z, ctx, "init.velocity.direction")
            val length = sqrt(x * x + y * y + z * z)
            if (length < 1e-6f) ctx.fail("init.velocity.direction", "the direction vector is zero")
            direction[0] = x / length; direction[1] = y / length; direction[2] = z / length
        }
        val init = InitIR(
            lifetime = ctx.scalar(def.init.lifetime),
            mode = velocity.mode,
            direction = direction,
            coneRadians = Math.toRadians(velocity.cone.toDouble().coerceIn(0.0, 180.0)).toFloat(),
            speed = ctx.scalar(velocity.speed),
            add = ctx.vector(velocity.add),
            inherit = velocity.inherit,
            size = ctx.scalar(def.init.size),
            rotationDegrees = ctx.scalar(def.init.rotation),
            angularVelocityDegrees = ctx.scalar(def.init.angularVelocity),
            color = ctx.color(def.init.color),
            alpha = ctx.scalar(def.init.alpha),
        )
        val initModules = ArrayList<ParticleModule>()
        val updateModules = ArrayList<ParticleModule>()
        val postModules = ArrayList<ParticleModule>()
        for (module in def.modules) {
            val type = VfxModules.get(module.type) ?: ctx.fail("modules", "unknown module '${module.type}'")
            val compiled = type.compile(module, ctx) ?: continue
            when (compiled.phase) {
                ModulePhase.INIT -> initModules += compiled
                ModulePhase.UPDATE -> updateModules += compiled
                ModulePhase.POST -> postModules += compiled
            }
        }
        val rendererType = VfxRenderers.get(def.renderer.type) ?: ctx.fail("renderer.type", "unknown renderer '${def.renderer.type}'")
        val renderer = rendererType.compile(def.renderer, ctx)
        val sizeMax = init.size.maxEstimate(params.defaults) * (ctx.sizeOverLife?.samples?.max()?.coerceAtLeast(0f) ?: 1f)
        return CompiledEmitter(
            index = index,
            name = def.name,
            delay = def.delay.coerceAtLeast(0f),
            duration = def.duration,
            loop = def.loop,
            max = def.max,
            space = def.space,
            rate = if (def.enabled) def.spawn.rate?.let { ctx.scalar(it) } else null,
            bursts = if (def.enabled) def.spawn.bursts.map { BurstIR(it.time.coerceAtLeast(0f), ctx.scalar(it.count), it.cycles.coerceAtLeast(1), it.interval.coerceAtLeast(0f)) } else emptyList(),
            shape = shape,
            init = init,
            initModules = initModules,
            updateModules = updateModules,
            postModules = postModules,
            appearance = Appearance(ctx.sizeOverLife, ctx.colorOverLife, ctx.alphaOverLife, ctx.speedOverLife),
            renderer = renderer,
            sort = def.sort,
            maxSize = maxOf(sizeMax, renderer.extent * 0.5f).coerceAtLeast(0.05f),
            trailLength = ctx.trailLength,
            trailEvery = ctx.trailEvery.coerceAtLeast(1),
        )
    }

    private fun constant(def: ScalarDef, ctx: EmitterCompileContext, key: String): Float {
        (def as? ScalarDef.Constant)?.let { return it.value }
        if (def is ScalarDef.Expr) {
            val ir = ctx.scalar(def)
            if (ir is ScalarIR.Const) return ir.value
        }
        ctx.fail(key, "must be a constant number")
    }
}
