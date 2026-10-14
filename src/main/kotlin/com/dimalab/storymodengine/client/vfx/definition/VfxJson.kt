package com.dimalab.storymodengine.client.vfx.definition

import com.dimalab.storymodengine.client.vfx.render.VfxRenderers
import com.dimalab.storymodengine.client.vfx.sim.VfxModules
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import net.minecraft.resources.ResourceLocation
import java.util.Locale

class VfxDefinitionException(message: String) : RuntimeException(message)

class VfxReader(val obj: JsonObject, val path: String) {

    fun fail(key: String?, message: String): Nothing =
        throw VfxDefinitionException(if (key == null) "$path: $message" else "$path.$key: $message")

    fun has(key: String): Boolean = obj.has(key) && !obj.get(key).isJsonNull

    private fun element(key: String): JsonElement? = obj.get(key)?.takeIf { !it.isJsonNull }

    fun float(key: String, default: Float): Float {
        val e = element(key) ?: return default
        if (e is JsonPrimitive && e.isNumber) return e.asFloat
        fail(key, "expected a number, got $e")
    }

    fun int(key: String, default: Int): Int {
        val e = element(key) ?: return default
        if (e is JsonPrimitive && e.isNumber) return e.asInt
        fail(key, "expected an integer, got $e")
    }

    fun bool(key: String, default: Boolean): Boolean {
        val e = element(key) ?: return default
        if (e is JsonPrimitive && e.isBoolean) return e.asBoolean
        fail(key, "expected true/false, got $e")
    }

    fun string(key: String, default: String): String = stringOrNull(key) ?: default

    fun stringOrNull(key: String): String? {
        val e = element(key) ?: return null
        if (e is JsonPrimitive && e.isString) return e.asString
        fail(key, "expected a string, got $e")
    }

    fun <E : Enum<E>> enum(key: String, default: E): E {
        val raw = stringOrNull(key) ?: return default
        return default.declaringJavaClass.enumConstants.firstOrNull { it.name.equals(raw.replace('-', '_'), ignoreCase = true) }
            ?: fail(key, "unknown value '$raw', expected one of ${default.declaringJavaClass.enumConstants.joinToString { it.name.lowercase(Locale.ROOT) }}")
    }

    fun strings(key: String): List<String> {
        val e = element(key) ?: return emptyList()
        if (e is JsonPrimitive && e.isString) return listOf(e.asString)
        if (e !is JsonArray) fail(key, "expected a string or an array of strings")
        return e.map { item ->
            if (item !is JsonPrimitive || !item.isString) fail(key, "expected strings")
            item.asString
        }
    }

    fun floats(key: String): FloatArray {
        val e = element(key) ?: return FloatArray(0)
        if (e !is JsonArray) fail(key, "expected an array of numbers")
        val values = ArrayList<Float>(e.size() * 3)
        for (item in e) {
            when {
                item is JsonPrimitive && item.isNumber -> values += item.asFloat
                item is JsonArray -> for (part in item) {
                    if (part !is JsonPrimitive || !part.isNumber) fail(key, "expected numbers")
                    values += part.asFloat
                }
                else -> fail(key, "expected numbers or arrays of numbers")
            }
        }
        return FloatArray(values.size) { values[it] }
    }

    fun obj(key: String): VfxReader? {
        val e = element(key) ?: return null
        if (e is JsonObject) return VfxReader(e, "$path.$key")
        fail(key, "expected an object")
    }

    fun objects(key: String): List<VfxReader> {
        val e = element(key) ?: return emptyList()
        if (e !is JsonArray) fail(key, "expected an array")
        return e.mapIndexed { index, item ->
            if (item !is JsonObject) fail("$key[$index]", "expected an object")
            VfxReader(item, "$path.$key[$index]")
        }
    }

    fun scalar(key: String, default: ScalarDef): ScalarDef {
        val e = element(key) ?: return default
        return parseScalar(e, key)
    }

    fun scalarOrNull(key: String): ScalarDef? = element(key)?.let { parseScalar(it, key) }

    private fun parseScalar(e: JsonElement, key: String): ScalarDef {
        if (e is JsonPrimitive && e.isNumber) return ScalarDef.Constant(e.asFloat)
        if (e is JsonPrimitive && e.isString) {
            val raw = e.asString.trim()
            if (raw.startsWith("=")) return ScalarDef.Expr(raw.substring(1))
            if (raw.startsWith("$") && raw.substring(1).all { it.isLetterOrDigit() || it == '_' }) return ScalarDef.Param(raw.substring(1))
            return ScalarDef.Expr(raw)
        }
        if (e is JsonArray) {
            if (e.size() != 2 || !e.all { it is JsonPrimitive && it.isNumber }) fail(key, "a range must be [min, max]")
            return ScalarDef.Range(e[0].asFloat, e[1].asFloat)
        }
        if (e is JsonObject) {
            val reader = VfxReader(e, "$path.$key")
            val base: ScalarDef = when {
                reader.has("expr") -> ScalarDef.Expr(reader.string("expr", "0"))
                reader.has("curve") -> ScalarDef.Curve(reader.curve("curve") ?: emptyList())
                reader.has("param") -> ScalarDef.Param(reader.string("param", ""), reader.float("scale", 1f), reader.float("offset", 0f))
                reader.has("min") || reader.has("max") -> ScalarDef.Range(reader.float("min", 0f), reader.float("max", 0f))
                reader.has("value") -> reader.scalar("value", ScalarDef.Constant(0f))
                else -> fail(key, "expected a number, [min, max], \"=expression\", {expr}, {curve}, {param} or {value, mul}")
            }
            val mul = reader.stringOrNull("mul")
            return if (mul != null) ScalarDef.Mul(base, mul.removePrefix("$")) else base
        }
        fail(key, "cannot read a value from $e")
    }

    fun vector(key: String, default: VectorDef): VectorDef {
        val e = element(key) ?: return default
        if (e is JsonArray) {
            if (e.size() != 3) fail(key, "a vector must have 3 components")
            return VectorDef(parseScalar(e[0], "$key[0]"), parseScalar(e[1], "$key[1]"), parseScalar(e[2], "$key[2]"))
        }
        if (e is JsonObject) {
            val reader = VfxReader(e, "$path.$key")
            return VectorDef(
                reader.scalar("x", ScalarDef.Constant(0f)),
                reader.scalar("y", ScalarDef.Constant(0f)),
                reader.scalar("z", ScalarDef.Constant(0f)),
            )
        }
        if (e is JsonPrimitive && e.isNumber) return VectorDef(ScalarDef.Constant(e.asFloat), ScalarDef.Constant(e.asFloat), ScalarDef.Constant(e.asFloat))
        fail(key, "expected [x, y, z]")
    }

    fun color(key: String, default: ColorDef): ColorDef {
        val e = element(key) ?: return default
        return parseColor(e, key)
    }

    private fun parseColor(e: JsonElement, key: String): ColorDef {
        if (e is JsonPrimitive && e.isString) {
            val raw = e.asString
            if (raw.startsWith("$")) return ColorDef.Param(raw.substring(1))
            return ColorDef.Constant(parseHex(raw) ?: fail(key, "bad color '$raw'"))
        }
        if (e is JsonArray && (e.size() == 3 || e.size() == 4) && e.all { it is JsonPrimitive && it.isNumber }) {
            val alpha = if (e.size() == 4) e[3].asFloat else 1f
            return ColorDef.Constant(packFloats(e[0].asFloat, e[1].asFloat, e[2].asFloat, alpha))
        }
        if (e is JsonObject && e.has("pick")) {
            val options = e.getAsJsonArray("pick")
            if (options.size() == 0) fail(key, "pick needs at least one color")
            return ColorDef.Choice(options.mapIndexed { index, item -> parseColor(item, "$key.pick[$index]") })
        }
        if (e is JsonObject && e.has("random")) {
            val range = e.getAsJsonArray("random")
            if (range.size() != 2) fail(key, "random color needs two colors")
            return ColorDef.Between(parseColor(range[0], "$key.random[0]"), parseColor(range[1], "$key.random[1]"))
        }
        fail(key, "expected \"#RRGGBB\", \"\$param\", [r, g, b(, a)], {random: [a, b]} or {pick: [a, b, ...]}")
    }

    fun curve(key: String): List<CurveKey>? {
        val e = element(key) ?: return null
        if (e !is JsonArray || e.size() == 0) fail(key, "a curve must be a non-empty array of [t, value]")
        return e.mapIndexed { index, item ->
            when {
                item is JsonArray && item.size() >= 2 -> CurveKey(item[0].asFloat, item[1].asFloat, if (item.size() > 2) item[2].asString else null)
                item is JsonObject -> CurveKey(item.get("t").asFloat, item.get("v").asFloat, item.get("ease")?.asString)
                item is JsonPrimitive && item.isNumber && e.size() == 1 -> CurveKey(0f, item.asFloat)
                else -> fail("$key[$index]", "expected [t, value] or [t, value, \"ease\"]")
            }
        }
    }

    fun gradient(key: String): List<GradientKey>? {
        val e = element(key) ?: return null
        if (e !is JsonArray || e.size() == 0) fail(key, "a gradient must be a non-empty array of [t, color]")
        return e.mapIndexed { index, item ->
            if (item !is JsonArray || item.size() != 2) fail("$key[$index]", "expected [t, \"#RRGGBB\"]")
            val color = parseColor(item[1], "$key[$index]") as? ColorDef.Constant ?: fail("$key[$index]", "gradient colors must be constant")
            GradientKey(item[0].asFloat, color.argb)
        }
    }

    companion object {
        fun parseHex(raw: String): Int? {
            val hex = raw.removePrefix("#")
            val value = hex.toLongOrNull(16) ?: return null
            return when (hex.length) {
                3 -> {
                    val r = (value shr 8 and 0xF).toInt() * 17
                    val g = (value shr 4 and 0xF).toInt() * 17
                    val b = (value and 0xF).toInt() * 17
                    (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
                6 -> (0xFF000000L or value).toInt()
                8 -> value.toInt()
                else -> null
            }
        }

        fun packFloats(r: Float, g: Float, b: Float, a: Float): Int {
            fun c(v: Float) = (v.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
            return (c(a) shl 24) or (c(r) shl 16) or (c(g) shl 8) or c(b)
        }
    }
}

object VfxJson {

    fun parse(id: ResourceLocation, root: JsonObject): EffectDefinition {
        val reader = VfxReader(root, id.toString())
        val params = reader.obj("parameters")?.let { parameters ->
            parameters.obj.entrySet().map { (name, value) ->
                when {
                    value is JsonPrimitive && value.isNumber -> ParamDef(name, ParamKind.FLOAT, value = value.asFloat)
                    value is JsonPrimitive && value.isString -> ParamDef(
                        name, ParamKind.COLOR,
                        color = VfxReader.parseHex(value.asString) ?: parameters.fail(name, "a color parameter needs a \"#RRGGBB\" default"),
                    )
                    else -> parameters.fail(name, "a parameter default must be a number or a color")
                }
            }
        } ?: emptyList()
        val collected = ArrayList<EmitterDef>()
        val nodes = if (reader.has("nodes")) {
            reader.objects("nodes").mapIndexed { index, node -> parseNode(node, collected, "node", index) }
        } else {
            emptyList()
        }
        val emitters = if (nodes.isEmpty()) reader.objects("emitters").map { parseEmitter(it) } else collected
        val drawable = VfxObjects.flatten(nodes).any { it.kind != VfxObjectKind.EMITTER && it.kind != VfxObjectKind.GROUP }
        if (emitters.isEmpty() && !drawable) {
            reader.fail(if (nodes.isEmpty()) "emitters" else "nodes", "an effect needs at least one emitter or a drawable node")
        }
        val tree = nodes.ifEmpty { VfxObjects.legacy(emitters) }
        val cull = reader.obj("cull")
        val lod = if (reader.has("lod")) {
            val array = root.getAsJsonArray("lod")
            array.mapIndexed { index, item ->
                if (item !is JsonArray || item.size() != 2) reader.fail("lod[$index]", "expected [distance, spawnMultiplier]")
                LodLevel(item[0].asFloat, item[1].asFloat)
            }
        } else emptyList()
        return EffectDefinition(
            id = id,
            parameters = params,
            emitters = emitters,
            events = reader.objects("events").map { parseEvent(it) },
            cullDistance = cull?.float("distance", 96f) ?: 96f,
            lod = lod,
            priority = reader.enum("priority", VfxPriority.NORMAL),
            simulate = cull?.enum("simulate", SimulateMode.NEAR) ?: SimulateMode.NEAR,
            maxParticles = reader.int("max", 4000),
            timeline = parseTimeline(root),
            nodes = tree,
        )
    }

    private fun parseNode(reader: VfxReader, collected: MutableList<EmitterDef>, parentPath: String, index: Int): NodeDef {
        val typeId = reader.string("type", "group")
        val kind = VfxObjectKind.of(typeId)
            ?: reader.fail("type", "unknown node type '$typeId', known: ${VfxObjectKind.names()}")
        val name = reader.string("name", kind.title)
        val path = "$parentPath/$index:$name"
        var emitterIndex = -1
        if (kind == VfxObjectKind.EMITTER) {
            emitterIndex = collected.size
            collected += parseEmitter(reader, name)
        }
        val children = reader.objects("children").mapIndexed { child, node -> parseNode(node, collected, path, child) }
        return NodeDef(
            kind = kind,
            name = name,
            path = path,
            enabled = reader.bool("enabled", true),
            transform = reader.obj("transform")?.let { parseTransform(it) } ?: TransformDef.IDENTITY,
            emitterIndex = emitterIndex,
            children = children,
            source = reader.obj,
        )
    }

    fun transformOf(json: JsonObject): TransformDef = parseTransform(VfxReader(json, "transform"))

    private fun parseTransform(reader: VfxReader) = TransformDef(
        position = reader.vector("position", VectorDef.ZERO),
        rotation = reader.vector("rotation", VectorDef.ZERO),
        scale = reader.vector("scale", VectorDef.of(1f, 1f, 1f)),
    )

    private fun parseTimeline(root: JsonObject): TimelineDef {
        val block = root.get("timeline")?.takeIf { it.isJsonObject }?.asJsonObject ?: return TimelineDef.EMPTY
        val tracks = ArrayList<VfxTrackDef>()
        val array = block.get("tracks")?.takeIf { it.isJsonArray }?.asJsonArray
        if (array != null) {
            for (index in 0 until array.size()) {
                val entry = array.get(index).takeIf { it.isJsonObject }?.asJsonObject ?: continue
                val node = entry.get("node")?.takeIf { it.isJsonPrimitive }?.asString ?: continue
                val property = entry.get("property")?.takeIf { it.isJsonPrimitive }?.asString ?: continue
                val curves = ArrayList<VfxChannelDef>()
                val curveArray = entry.get("curves")?.takeIf { it.isJsonArray }?.asJsonArray
                if (curveArray != null) {
                    for (curveIndex in 0 until curveArray.size()) {
                        val curve = curveArray.get(curveIndex).takeIf { it.isJsonObject }?.asJsonObject ?: continue
                        val keys = ArrayList<VfxKeyDef>()
                        val keyArray = curve.get("keys")?.takeIf { it.isJsonArray }?.asJsonArray
                        if (keyArray != null) {
                            for (keyIndex in 0 until keyArray.size()) {
                                val key = keyArray.get(keyIndex).takeIf { it.isJsonObject }?.asJsonObject ?: continue
                                keys += VfxKeyDef(
                                    time = key.get("t")?.asFloat ?: 0f,
                                    value = key.get("v")?.asFloat ?: 0f,
                                    interp = when (key.get("i")?.takeIf { it.isJsonPrimitive }?.asString) {
                                        "constant" -> VfxKeyInterp.CONSTANT
                                        "linear" -> VfxKeyInterp.LINEAR
                                        else -> VfxKeyInterp.BEZIER
                                    },
                                    inTime = key.get("it")?.asFloat ?: -0.1f,
                                    inValue = key.get("iv")?.asFloat ?: 0f,
                                    outTime = key.get("ot")?.asFloat ?: 0.1f,
                                    outValue = key.get("ov")?.asFloat ?: 0f,
                                )
                            }
                        }
                        curves += VfxChannelDef(
                            channel = curve.get("channel")?.asInt ?: 0,
                            visible = curve.get("visible")?.asBoolean ?: true,
                            keys = keys.sortedBy { it.time },
                        )
                    }
                }
                if (curves.isNotEmpty()) tracks += VfxTrackDef(node, property, curves)
            }
        }
        return TimelineDef(
            duration = block.get("duration")?.asFloat ?: 0f,
            loop = block.get("loop")?.asBoolean ?: true,
            tracks = tracks,
        )
    }

    private fun parseEmitter(reader: VfxReader, override: String? = null): EmitterDef {
        val name = override ?: reader.stringOrNull("name") ?: reader.fail("name", "every emitter needs a name")
        val spawn = reader.obj("spawn")?.let { spawn ->
            SpawnDef(
                rate = spawn.scalarOrNull("rate"),
                bursts = spawn.objects("bursts").map {
                    BurstDef(it.float("time", 0f), it.scalar("count", ScalarDef.Constant(10f)), it.int("cycles", 1), it.float("interval", 0f))
                } + (spawn.scalarOrNull("burst")?.let { listOf(BurstDef(0f, it)) } ?: emptyList()),
            )
        } ?: SpawnDef()
        val shape = reader.obj("shape")?.let { parseShape(it) } ?: ShapeDef()
        val init = reader.obj("init")?.let { parseInit(it) } ?: InitDef()
        val modules = reader.objects("modules").map { module ->
            val type = module.stringOrNull("type") ?: module.fail("type", "a module needs a type")
            val kind = VfxModules.get(type) ?: module.fail("type", "unknown module '$type', known: ${VfxModules.names().joinToString()}")
            kind.parse(module)
        }
        val rendererReader = reader.obj("renderer") ?: reader.fail("renderer", "every emitter needs a renderer")
        val rendererType = rendererReader.string("type", "sprite")
        val rendererKind = VfxRenderers.get(rendererType) ?: rendererReader.fail("type", "unknown renderer '$rendererType', known: ${VfxRenderers.names().joinToString()}")
        return EmitterDef(
            name = name,
            enabled = reader.bool("enabled", true),
            delay = reader.float("delay", 0f),
            duration = reader.float("duration", 1f),
            loop = reader.bool("loop", false),
            max = reader.int("max", 500),
            space = reader.enum("space", SimulationSpace.WORLD),
            spawn = spawn,
            shape = shape,
            init = init,
            modules = modules,
            renderer = rendererKind.parse(rendererReader),
            sort = reader.bool("sort", false),
            simulation = reader.enum("simulation", SimulationBackend.AUTO),
        )
    }

    private fun parseShape(reader: VfxReader) = ShapeDef(
        type = reader.string("type", "point"),
        radius = reader.scalar("radius", ScalarDef.Constant(0f)),
        innerRadius = reader.float("inner_radius", 0f),
        size = reader.vector("size", VectorDef.of(1f, 1f, 1f)),
        angle = reader.float("angle", 25f),
        length = reader.float("length", 0f),
        surface = reader.bool("surface", false),
        offset = reader.vector("offset", VectorDef.ZERO),
        pitch = reader.scalar("pitch", ScalarDef.Constant(0f)),
        yaw = reader.scalar("yaw", ScalarDef.Constant(0f)),
        edges = reader.string("edges", "all"),
        points = reader.floats("points"),
        seed = reader.scalar("seed", ScalarDef.Constant(0f)),
        segments = reader.int("segments", 24),
        branches = reader.int("branches", 0),
        source = reader.string("source", "attached"),
        model = reader.string("model", ""),
        nodes = reader.strings("nodes"),
    )

    private fun parseInit(reader: VfxReader): InitDef {
        val velocity = reader.obj("velocity")?.let { v ->
            val direction = v.obj.get("direction")
            val mode = when {
                direction == null -> DirectionMode.SHAPE
                direction is JsonPrimitive && direction.isString -> v.enum("direction", DirectionMode.SHAPE)
                else -> DirectionMode.VECTOR
            }
            VelocityDef(
                mode = mode,
                direction = if (mode == DirectionMode.VECTOR) v.vector("direction", VectorDef.of(0f, 1f, 0f)) else VectorDef.of(0f, 1f, 0f),
                cone = v.float("cone", 0f),
                speed = v.scalar("speed", ScalarDef.Constant(0f)),
                add = v.vector("add", VectorDef.ZERO),
                inherit = v.float("inherit", 0f),
            )
        } ?: VelocityDef()
        return InitDef(
            lifetime = reader.scalar("lifetime", ScalarDef.Constant(1f)),
            velocity = velocity,
            size = reader.scalar("size", ScalarDef.Constant(0.25f)),
            rotation = reader.scalar("rotation", ScalarDef.Constant(0f)),
            angularVelocity = reader.scalar("angular_velocity", ScalarDef.Constant(0f)),
            color = reader.color("color", ColorDef.WHITE),
            alpha = reader.scalar("alpha", ScalarDef.Constant(1f)),
        )
    }

    private fun parseEvent(reader: VfxReader): EventDef {
        val effect = reader.stringOrNull("effect")?.let { ResourceLocation.tryParse(it) ?: reader.fail("effect", "bad id '$it'") }
        val emitter = reader.stringOrNull("spawn")
        if (effect == null && emitter == null) reader.fail(null, "an event needs \"spawn\" (emitter name) or \"effect\" (effect id)")
        return EventDef(
            on = reader.enum("on", EventTrigger.DEATH),
            source = reader.stringOrNull("emitter") ?: reader.fail("emitter", "an event needs the source emitter name"),
            emitter = emitter,
            effect = effect,
            chance = reader.float("chance", 1f),
            count = reader.scalar("count", ScalarDef.Constant(1f)),
            inheritVelocity = reader.float("inherit_velocity", 0f),
            limitPerStep = reader.int("limit", 64),
        )
    }
}
