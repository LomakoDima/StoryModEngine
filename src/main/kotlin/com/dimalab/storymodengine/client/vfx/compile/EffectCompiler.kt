package com.dimalab.storymodengine.client.vfx.compile

import com.dimalab.storymodengine.api.math.interp.Easing
import com.dimalab.storymodengine.client.vfx.definition.ColorDef
import com.dimalab.storymodengine.client.vfx.definition.CurveKey
import com.dimalab.storymodengine.client.vfx.definition.DirectionMode
import com.dimalab.storymodengine.client.vfx.definition.EffectDefinition
import com.dimalab.storymodengine.client.vfx.definition.NodeDef
import com.dimalab.storymodengine.client.vfx.definition.TransformDef
import com.dimalab.storymodengine.client.vfx.ir.CompiledNode
import com.dimalab.storymodengine.client.vfx.ir.CompiledTransform
import com.dimalab.storymodengine.client.vfx.definition.EmitterDef
import com.dimalab.storymodengine.client.vfx.definition.SubTrigger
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
import com.dimalab.storymodengine.client.vfx.ir.SubEmitterIR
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
    var shaded = false
        private set
    var trailLength = 0
    var trailEvery = 1

    fun markCollision() {
        collision = true
    }

    fun markShaded() {
        shaded = true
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
        is ScalarDef.Curve -> if (def.source == com.dimalab.storymodengine.client.vfx.definition.CurveSource.CYCLE) {
            ScalarIR.Curve(lut(def.keys))
        } else {
            ScalarIR.SourceCurve(lut(def.keys), def.source, def.span)
        }
        is ScalarDef.Param -> ScalarIR.Param(floatSlot(def.name), def.scale, def.offset)
        is ScalarDef.Mul -> ScalarIR.Mul(scalar(def.inner), floatSlot(def.param))
        is ScalarDef.Expr -> expression(def.source)
        is ScalarDef.Track -> ScalarIR.Track(def.key, def.channel, scalar(def.inner))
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
        is ColorDef.Track -> ColorIR.Track(def.key, color(def.inner))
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

    const val HARD_MAX = 20_000
    const val GPU_HARD_MAX = com.dimalab.storymodengine.client.vfx.gpu.GpuParticleSystem.MAX_CAPACITY

    fun compile(def: EffectDefinition): CompiledEffect {
        val params = paramTable(def)
        val names = HashMap<String, Int>()
        def.emitters.forEachIndexed { index, emitter ->
            if (names.put(emitter.name, index) != null) throw VfxDefinitionException("${def.id}: two emitters are named '${emitter.name}'")
        }
        val emitters = def.emitters.mapIndexed { index, emitter -> compileEmitter(def, emitter, index, params) }
        compileSubEmitters(def, emitters, names, params)
        val lod = def.lod.sortedBy { it.distance }
        val emitterBounds = def.emitters.zip(emitters)
            .maxOfOrNull { (source, compiled) -> VfxShapes.extent(source.shape) + compiled.maxSize } ?: 0f
        val bounds = maxOf(emitterBounds, treeExtent(def.nodes)) + 1f
        val nodes = compileNodes(def.nodes, params)
        for (node in nodes) {
            if (node.emitterIndex in emitters.indices) emitters[node.emitterIndex].nodeIndex = node.index
        }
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
            timeline = com.dimalab.storymodengine.client.vfx.ir.CompiledTimeline.compile(def.timeline),
            nodes = nodes,
        )
    }

    fun transformOf(json: com.google.gson.JsonObject, params: ParamTable): CompiledTransform {
        val def = com.dimalab.storymodengine.client.vfx.definition.VfxJson.transformOf(json)
        if (def == TransformDef.IDENTITY) return CompiledTransform.IDENTITY
        val ctx = EmitterCompileContext(params, "transform")
        return CompiledTransform(ctx.vector(def.position), ctx.vector(def.rotation), ctx.vector(def.scale))
    }

    private fun compileNodes(roots: List<NodeDef>, params: ParamTable): List<CompiledNode> {
        if (roots.isEmpty()) return emptyList()
        val out = ArrayList<CompiledNode>()
        fun walk(node: NodeDef, parent: Int) {
            val ctx = EmitterCompileContext(params, "node ${node.name}")
            val timeScale = node.timeScale?.takeUnless { it == ScalarDef.Constant(1f) }?.let { ctx.scalar(it) }
            val timeAlpha = node.timeAlpha?.takeUnless { it == ScalarDef.Constant(1f) }?.let { ctx.scalar(it) }
            val identity = node.transform == TransformDef.IDENTITY && timeScale == null
            val compiled = CompiledNode(
                index = out.size,
                parent = parent,
                kind = node.kind,
                name = node.name,
                path = node.path,
                enabled = node.enabled,
                transform = if (identity) CompiledTransform.IDENTITY else CompiledTransform(
                    ctx.vector(node.transform.position),
                    ctx.vector(node.transform.rotation),
                    ctx.vector(node.transform.scale),
                ),
                emitterIndex = node.emitterIndex,
                identity = identity && parent < 0,
                primitive = compilePrimitive(node),
                beam = compileBeam(node),
                trail = compileTrailObject(node),
                model = compileModelObject(node),
                screen = compileScreen(node),
                shake = compileShake(node),
                timeScale = timeScale,
                timeAlpha = timeAlpha,
            )
            out += compiled
            val self = compiled.index
            for (child in node.children) walk(child, self)
        }
        for (node in roots) walk(node, -1)
        return out
    }

    private fun constant(def: com.dimalab.storymodengine.client.vfx.definition.ScalarDef): Float = when (def) {
        is com.dimalab.storymodengine.client.vfx.definition.ScalarDef.Constant -> def.value
        is com.dimalab.storymodengine.client.vfx.definition.ScalarDef.Range -> maxOf(kotlin.math.abs(def.min), kotlin.math.abs(def.max))
        else -> 0f
    }

    private fun treeExtent(roots: List<NodeDef>): Float {
        var best = 0f
        fun walk(node: NodeDef, offset: Float) {
            val px = constant(node.transform.position.x)
            val py = constant(node.transform.position.y)
            val pz = constant(node.transform.position.z)
            val here = offset + kotlin.math.sqrt(px * px + py * py + pz * pz)
            val total = here + nodeExtent(node)
            if (total > best) best = total
            for (child in node.children) walk(child, here)
        }
        for (node in roots) walk(node, 0f)
        return best
    }

    private fun nodeExtent(node: NodeDef): Float {
        val source = node.source ?: return 0f
        val reader = com.dimalab.storymodengine.client.vfx.definition.VfxReader(source, "node ${node.name}")
        return when (node.kind) {
            com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.PLANE,
            com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.CUBE -> {
                val size = reader.floats("size")
                if (size.isEmpty()) 1f else (size.maxOrNull() ?: 1f) * 0.5f
            }
            com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.SPHERE -> reader.float("radius", 1f)
            com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.CYLINDER ->
                maxOf(reader.float("radius", 1f), reader.float("height", 2f) * 0.5f)
            com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.BEAM -> {
                val target = reader.floats("target")
                val length = if (target.size >= 3) {
                    kotlin.math.sqrt(target[0] * target[0] + target[1] * target[1] + target[2] * target[2])
                } else 4f
                length + reader.float("width", 0.5f)
            }
            com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.TRAIL -> reader.float("width", 0.4f) + 1f
            com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.MODEL -> reader.float("scale", 1f) * 2f
            else -> 0f
        }
    }

    private fun compilePrimitive(node: NodeDef): com.dimalab.storymodengine.client.vfx.render.prim.CompiledPrimitive? {
        val kind = node.kind
        if (kind != com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.PLANE &&
            kind != com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.CUBE &&
            kind != com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.SPHERE &&
            kind != com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.CYLINDER
        ) return null
        val source = node.source ?: return null
        val reader = com.dimalab.storymodengine.client.vfx.definition.VfxReader(source, "node ${node.name}")
        var sx: Float
        var sy: Float
        var sz: Float
        when (kind) {
            com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.SPHERE -> {
                sx = reader.float("radius", 1f)
                sy = sx
                sz = sx
            }
            com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.CYLINDER -> {
                sx = reader.float("radius", 1f)
                sy = reader.float("height", 2f)
                sz = sx
            }
            else -> {
                sx = 1f
                sy = 1f
                sz = if (kind == com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.PLANE) 0f else 1f
            }
        }
        if (reader.has("size")) {
            val floats = reader.floats("size")
            if (floats.size >= 2) {
                sx = floats[0]
                sy = floats[1]
                sz = if (floats.size >= 3) floats[2] else 0f
            }
        }
        val materialReader = reader.obj("material")
        val flipPrim = flipbookOf(materialReader)
        val texture = materialReader?.stringOrNull("texture")
            ?.let { net.minecraft.resources.ResourceLocation.tryParse(it) }
            ?: com.dimalab.storymodengine.client.vfx.render.VfxAtlas.MISSING
        val argb = materialReader?.stringOrNull("color")
            ?.let { com.dimalab.storymodengine.client.vfx.definition.VfxReader.parseHex(it) } ?: -1
        val material = com.dimalab.storymodengine.client.vfx.render.prim.PrimitiveMaterial(
            texture = texture,
            linear = (materialReader?.string("filter", "linear") ?: "linear") != "nearest",
            blend = materialReader?.enum("blend", com.dimalab.storymodengine.client.vfx.render.VfxBlend.ALPHA)
                ?: com.dimalab.storymodengine.client.vfx.render.VfxBlend.ALPHA,
            red = (argb shr 16 and 0xFF) / 255f,
            green = (argb shr 8 and 0xFF) / 255f,
            blue = (argb and 0xFF) / 255f,
            alpha = materialReader?.float("alpha", 1f) ?: 1f,
            emissive = materialReader?.bool("emissive", true) ?: true,
            soft = materialReader?.float("soft", 0f) ?: 0f,
            glow = materialReader?.float("glow", 0f) ?: 0f,
            tileU = materialReader?.float("tile_u", 1f) ?: 1f,
            tileV = materialReader?.float("tile_v", 1f) ?: 1f,
            scrollU = materialReader?.float("scroll_u", 0f) ?: 0f,
            scrollV = materialReader?.float("scroll_v", 0f) ?: 0f,
            columns = flipPrim.first,
            rows = flipPrim.second,
            frame = materialReader?.int("frame", 0) ?: 0,
            fps = materialReader?.float("fps", 0f) ?: 0f,
        )
        return com.dimalab.storymodengine.client.vfx.render.prim.CompiledPrimitive(
            kind = kind,
            sizeX = sx,
            sizeY = sy,
            sizeZ = sz,
            segments = reader.int("segments", 24),
            rings = reader.int("rings", 12),
            caps = reader.bool("caps", true),
            material = material,
        )
    }


    private fun nodeReader(node: NodeDef, kind: com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind): com.dimalab.storymodengine.client.vfx.definition.VfxReader? {
        if (node.kind != kind) return null
        val source = node.source ?: return null
        return com.dimalab.storymodengine.client.vfx.definition.VfxReader(source, "node ${node.name}")
    }

    private fun flipbookOf(material: com.dimalab.storymodengine.client.vfx.definition.VfxReader?): Pair<Int, Int> {
        if (material == null || !material.has("flipbook")) return 1 to 1
        val parts = material.floats("flipbook")
        if (parts.size < 2) return 1 to 1
        return parts[0].toInt().coerceAtLeast(1) to parts[1].toInt().coerceAtLeast(1)
    }

    private fun materialOf(reader: com.dimalab.storymodengine.client.vfx.definition.VfxReader): com.dimalab.storymodengine.client.vfx.render.prim.PrimitiveMaterial {
        val material = reader.obj("material")
        val flip = flipbookOf(material)
        val texture = material?.stringOrNull("texture")
            ?.let { net.minecraft.resources.ResourceLocation.tryParse(it) }
            ?: com.dimalab.storymodengine.client.vfx.render.VfxAtlas.MISSING
        val argb = material?.stringOrNull("color")
            ?.let { com.dimalab.storymodengine.client.vfx.definition.VfxReader.parseHex(it) } ?: -1
        return com.dimalab.storymodengine.client.vfx.render.prim.PrimitiveMaterial(
            texture = texture,
            linear = (material?.string("filter", "linear") ?: "linear") != "nearest",
            blend = material?.enum("blend", com.dimalab.storymodengine.client.vfx.render.VfxBlend.ALPHA)
                ?: com.dimalab.storymodengine.client.vfx.render.VfxBlend.ALPHA,
            red = (argb shr 16 and 0xFF) / 255f,
            green = (argb shr 8 and 0xFF) / 255f,
            blue = (argb and 0xFF) / 255f,
            alpha = material?.float("alpha", 1f) ?: 1f,
            emissive = material?.bool("emissive", true) ?: true,
            soft = material?.float("soft", 0f) ?: 0f,
            glow = material?.float("glow", 0f) ?: 0f,
            tileU = material?.float("tile_u", 1f) ?: 1f,
            tileV = material?.float("tile_v", 1f) ?: 1f,
            scrollU = material?.float("scroll_u", 0f) ?: 0f,
            scrollV = material?.float("scroll_v", 0f) ?: 0f,
            columns = flip.first,
            rows = flip.second,
            frame = material?.int("frame", 0) ?: 0,
            fps = material?.float("fps", 0f) ?: 0f,
        )
    }

    private fun compileBeam(node: NodeDef): com.dimalab.storymodengine.client.vfx.render.prim.CompiledBeam? {
        val reader = nodeReader(node, com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.BEAM) ?: return null
        val target = reader.floats("target")
        return com.dimalab.storymodengine.client.vfx.render.prim.CompiledBeam(
            targetX = if (target.size >= 3) target[0] else 0f,
            targetY = if (target.size >= 3) target[1] else 4f,
            targetZ = if (target.size >= 3) target[2] else 0f,
            width = reader.float("width", 0.5f),
            segments = reader.int("segments", 8).coerceIn(1, 64),
            material = materialOf(reader),
        )
    }

    private fun compileTrailObject(node: NodeDef): com.dimalab.storymodengine.client.vfx.render.prim.CompiledTrailObject? {
        val reader = nodeReader(node, com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.TRAIL) ?: return null
        return com.dimalab.storymodengine.client.vfx.render.prim.CompiledTrailObject(
            length = reader.int("length", 24).coerceIn(2, 256),
            width = reader.float("width", 0.4f),
            every = reader.int("sample_every", 1).coerceIn(1, 10),
            material = materialOf(reader),
        )
    }

    private fun compileModelObject(node: NodeDef): com.dimalab.storymodengine.client.vfx.render.prim.CompiledModelObject? {
        val reader = nodeReader(node, com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.MODEL) ?: return null
        val raw = reader.string("model", "")
        if (raw.isEmpty()) return null
        return com.dimalab.storymodengine.client.vfx.render.prim.CompiledModelObject(
            model = raw,
            scale = reader.float("scale", 1f),
            animation = reader.string("animation", ""),
            emissive = reader.bool("emissive", false),
        )
    }

    private fun compileScreen(node: NodeDef): com.dimalab.storymodengine.client.vfx.render.prim.CompiledScreen? {
        val reader = nodeReader(node, com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.SCREEN) ?: return null
        val argb = reader.stringOrNull("color")
            ?.let { com.dimalab.storymodengine.client.vfx.definition.VfxReader.parseHex(it) } ?: -16777216
        val effect = reader.stringOrNull("effect")
            ?: com.dimalab.storymodengine.client.postfx.PostFxRegistry.legacyMode(reader.stringOrNull("mode")).id
        return com.dimalab.storymodengine.client.vfx.render.prim.CompiledScreen(
            effect = effect,
            argb = argb,
            params = screenParams(effect, reader, argb),
            strength = reader.float("strength", 0.6f).coerceIn(0f, 1f),
            radius = reader.float("radius", 12f).coerceAtLeast(0.5f),
            fade = reader.float("fade", 0.35f).coerceIn(0f, 1f),
        )
    }

    private fun screenParams(
        effect: String,
        reader: com.dimalab.storymodengine.client.vfx.definition.VfxReader,
        argb: Int,
    ): Map<String, FloatArray> {
        val definition = com.dimalab.storymodengine.client.postfx.PostFxRegistry.of(effect) ?: return emptyMap()
        val block = reader.obj("params")
        val values = HashMap<String, FloatArray>()
        for (param in definition.params) {
            val read = block?.let { screenParam(it, param) }
            if (read != null) {
                values[param.key] = read
                continue
            }
            if (param.type == com.dimalab.storymodengine.client.postfx.PostFxParamType.COLOR && param.key == "color") {
                values[param.key] = rgbaOf(argb)
            }
        }
        return values
    }

    private fun screenParam(
        block: com.dimalab.storymodengine.client.vfx.definition.VfxReader,
        param: com.dimalab.storymodengine.client.postfx.PostFxParam,
    ): FloatArray? {
        if (!block.has(param.key)) return null
        return when (param.type) {
            com.dimalab.storymodengine.client.postfx.PostFxParamType.FLOAT ->
                floatArrayOf(block.float(param.key, param.default[0]))
            com.dimalab.storymodengine.client.postfx.PostFxParamType.COLOR -> {
                val text = runCatching { block.stringOrNull(param.key) }.getOrNull()
                if (text != null) {
                    com.dimalab.storymodengine.client.vfx.definition.VfxReader.parseHex(text)?.let { rgbaOf(it) }
                } else {
                    block.floats(param.key).takeIf { it.size >= 4 }
                }
            }
            com.dimalab.storymodengine.client.postfx.PostFxParamType.VEC2 ->
                block.floats(param.key).takeIf { it.size >= 2 }
        }
    }

    private fun rgbaOf(argb: Int): FloatArray = floatArrayOf(
        (argb shr 16 and 0xFF) / 255f,
        (argb shr 8 and 0xFF) / 255f,
        (argb and 0xFF) / 255f,
        (argb ushr 24 and 0xFF) / 255f,
    )

    private fun compileShake(node: NodeDef): com.dimalab.storymodengine.client.vfx.render.prim.CompiledShake? {
        val reader = nodeReader(node, com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.SHAKE) ?: return null
        return com.dimalab.storymodengine.client.vfx.render.prim.CompiledShake(
            amplitude = reader.float("amplitude", 1.5f),
            frequency = reader.float("frequency", 14f),
            radius = reader.float("radius", 16f).coerceAtLeast(0.5f),
            yaw = reader.bool("yaw", true),
            pitch = reader.bool("pitch", true),
            roll = reader.bool("roll", true),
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
        val maxLimit = if (def.simulation == com.dimalab.storymodengine.client.vfx.definition.SimulationBackend.CPU) HARD_MAX else GPU_HARD_MAX
        if (def.max < 1 || def.max > maxLimit) {
            ctx.fail("max", if (maxLimit == HARD_MAX) "must be between 1 and $HARD_MAX (GPU emitters allow up to $GPU_HARD_MAX)" else "must be between 1 and $maxLimit")
        }
        if (def.loop && def.duration <= 0f) ctx.fail("duration", "a looping emitter needs a positive duration")
        val animated = effect.timeline.tracks.mapTo(HashSet()) { "${it.node}|${it.property}" }
        val emitterNode = com.dimalab.storymodengine.client.vfx.definition.VfxNodes.emitter(def.name)
        val shapeKey = "$emitterNode/shape|"
        val initKey = "$emitterNode/init|"
        fun track(key: String, channel: Int, value: ScalarDef): ScalarDef =
            if (key in animated) ScalarDef.Track(key, channel, value) else value
        fun trackVector(key: String, value: com.dimalab.storymodengine.client.vfx.definition.VectorDef) =
            if (key in animated) {
                com.dimalab.storymodengine.client.vfx.definition.VectorDef(
                    ScalarDef.Track(key, 0, value.x), ScalarDef.Track(key, 1, value.y), ScalarDef.Track(key, 2, value.z),
                )
            } else {
                value
            }
        val shapeDef = def.shape.copy(
            radius = track(shapeKey + "radius", 0, def.shape.radius),
            size = trackVector(shapeKey + "size", def.shape.size),
            offset = trackVector(shapeKey + "offset", def.shape.offset),
            pitch = track(shapeKey + "rotation", 0, def.shape.pitch),
            yaw = track(shapeKey + "rotation", 1, def.shape.yaw),
        )
        val shape = VfxShapes.compile(shapeDef, ctx)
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
        val sizeLife = lifeCurve(def.init.size)
        val alphaLife = lifeCurve(def.init.alpha)
        val speedLife = lifeCurve(velocity.speed)
        val init = InitIR(
            lifetime = ctx.scalar(track(initKey + "lifetime", 0, def.init.lifetime)),
            mode = velocity.mode,
            direction = direction,
            coneRadians = Math.toRadians(velocity.cone.toDouble().coerceIn(0.0, 180.0)).toFloat(),
            speed = if (speedLife != null) ScalarIR.Const(1f) else ctx.scalar(velocity.speed),
            add = ctx.vector(velocity.add),
            inherit = velocity.inherit,
            size = if (sizeLife != null) ScalarIR.Const(1f) else ctx.scalar(track(initKey + "size", 0, def.init.size)),
            rotationDegrees = ctx.scalar(track(initKey + "rotation", 0, def.init.rotation)),
            angularVelocityDegrees = ctx.scalar(def.init.angularVelocity),
            color = ctx.color(if (initKey + "color" in animated) ColorDef.Track(initKey + "color", def.init.color) else def.init.color),
            alpha = if (alphaLife != null) ScalarIR.Const(1f) else ctx.scalar(track(initKey + "alpha", 0, def.init.alpha)),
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
        if (sizeLife != null) ctx.sizeOverLife = multiply(ctx.sizeOverLife, ctx.lut(sizeLife.keys))
        if (alphaLife != null) ctx.alphaOverLife = multiply(ctx.alphaOverLife, ctx.lut(alphaLife.keys))
        if (speedLife != null) ctx.speedOverLife = multiply(ctx.speedOverLife, ctx.lut(speedLife.keys))
        val sizeMax = init.size.maxEstimate(params.defaults) * (ctx.sizeOverLife?.samples?.max()?.coerceAtLeast(0f) ?: 1f)
        return CompiledEmitter(
            index = index,
            name = def.name,
            delay = def.delay.coerceAtLeast(0f),
            duration = def.duration,
            loop = def.loop,
            delayMax = maxOf(def.delay, def.delayMax).coerceAtLeast(0f),
            loopCount = def.loopCount.coerceAtLeast(0),
            loopDelay = def.loopDelay?.let { ctx.scalar(it) },
            prewarm = def.prewarm.coerceIn(0f, 5f),
            clearOnStop = def.onStop == com.dimalab.storymodengine.client.vfx.definition.StopMode.CLEAR,
            rateOverDistance = if (def.enabled) def.spawn.rateOverDistance?.let { ctx.scalar(it) } else null,
            max = def.max,
            space = def.space,
            rate = if (def.enabled) def.spawn.rate?.let { ctx.scalar(it) } else null,
            bursts = if (def.enabled) def.spawn.bursts.map { BurstIR(it.time.coerceAtLeast(0f), ctx.scalar(it.count), it.cycles.coerceAtLeast(1), it.interval.coerceAtLeast(0f), it.chance.coerceIn(0f, 1f)) } else emptyList(),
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
            shaded = ctx.shaded,
            simulation = def.simulation,
        )
    }

    private fun compileSubEmitters(def: EffectDefinition, emitters: List<CompiledEmitter>, names: Map<String, Int>, params: ParamTable) {
        val parents = Array(emitters.size) { ArrayList<Pair<Int, SubEmitterIR>>() }
        val edges = Array(emitters.size) { HashSet<Int>() }
        def.emitters.forEachIndexed { index, source ->
            val built = source.subEmitters.filter { it.enabled }.mapIndexed { r, rule ->
                val path = "${def.id}.emitters[$index:${source.name}].sub_emitters[$r]"
                val target = rule.emitter?.let { names[it] ?: throw VfxDefinitionException("$path: no emitter named '$it'") } ?: -1
                if (target < 0 && rule.effect == null) throw VfxDefinitionException("$path: a sub emitter needs a target emitter")
                if (target == index && !rule.on.selfAllowed()) throw VfxDefinitionException("$path: an emitter cannot spawn into itself on ${rule.on.id}")
                val ctx = EmitterCompileContext(params, path)
                val inherit = rule.inherit
                SubEmitterIR(
                    trigger = rule.on,
                    targetEmitter = target,
                    effect = if (target >= 0) null else rule.effect,
                    count = ctx.scalar(rule.count),
                    chance = rule.chance.coerceIn(0f, 1f),
                    limitPerStep = rule.limit.coerceAtLeast(1),
                    maxPerParent = rule.maxPerParent.coerceAtLeast(1),
                    spacing = rule.spacing.coerceAtLeast(0f),
                    orient = rule.orient,
                    inheritVelocity = inherit.velocity,
                    inheritColor = inherit.color.coerceIn(0f, 1f),
                    inheritSize = inherit.size.coerceIn(0f, 1f),
                    inheritAlpha = inherit.alpha.coerceIn(0f, 1f),
                    inheritRotation = inherit.rotation.coerceIn(0f, 1f),
                    inheritLifetime = inherit.lifetime.coerceIn(0f, 1f),
                )
            }
            val emitter = emitters[index]
            emitter.onBirth = built.filter { it.trigger == SubTrigger.BIRTH }
            emitter.onDeath = built.filter { it.trigger == SubTrigger.DEATH }
            emitter.onCollide = built.filter { it.trigger == SubTrigger.COLLISION }
            emitter.continuous = built.filter { it.trigger.continuous }
            emitter.continuous.forEachIndexed { k, rule -> rule.column = k * SUB_COLUMNS }
            for (rule in built) {
                if (rule.targetEmitter < 0) continue
                parents[rule.targetEmitter] += index to rule
                if (!rule.trigger.selfAllowed()) edges[index] += rule.targetEmitter
            }
        }
        val state = IntArray(emitters.size)
        fun visit(node: Int, trail: MutableList<Int>) {
            state[node] = 1
            trail += node
            for (next in edges[node]) {
                if (state[next] == 1) {
                    val loop = trail.subList(trail.indexOf(next), trail.size).map { emitters[it].name } + emitters[next].name
                    throw VfxDefinitionException("${def.id}.emitters[$next:${emitters[next].name}]: sub emitters form a loop: ${loop.joinToString(" → ")}")
                }
                if (state[next] == 0) visit(next, trail)
            }
            trail.removeAt(trail.size - 1)
            state[node] = 2
        }
        for (index in emitters.indices) if (state[index] == 0) visit(index, ArrayList())
        emitters.forEachIndexed { index, emitter ->
            emitter.parents = parents[index]
            emitter.subTarget = parents[index].isNotEmpty()
            emitter.selfSpawn = !emitter.subTarget || def.emitters[index].spawn.self
        }
    }

    private fun SubTrigger.selfAllowed(): Boolean = this == SubTrigger.DEATH || this == SubTrigger.COLLISION

    const val SUB_COLUMNS = 4

    private fun lifeCurve(def: ScalarDef): ScalarDef.Curve? =
        (def as? ScalarDef.Curve)?.takeIf { it.source == com.dimalab.storymodengine.client.vfx.definition.CurveSource.LIFE && it.keys.isNotEmpty() }

    private fun multiply(base: FloatLut?, extra: FloatLut): FloatLut {
        if (base == null) return extra
        val size = maxOf(base.samples.size, extra.samples.size)
        return FloatLut(FloatArray(size) { index ->
            val t = if (size <= 1) 0f else index / (size - 1f)
            base.sample(t) * extra.sample(t)
        })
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
