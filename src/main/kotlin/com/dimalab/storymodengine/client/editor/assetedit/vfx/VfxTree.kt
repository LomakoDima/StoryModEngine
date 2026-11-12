package com.dimalab.storymodengine.client.editor.assetedit.vfx

import com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive

object VfxTree {

    fun array(owner: JsonObject, key: String): JsonArray {
        val existing = owner.get(key)
        if (existing != null && existing.isJsonArray) return existing.asJsonArray
        val created = JsonArray()
        owner.add(key, created)
        return created
    }

    fun obj(owner: JsonObject, key: String): JsonObject {
        val existing = owner.get(key)
        if (existing != null && existing.isJsonObject) return existing.asJsonObject
        val created = JsonObject()
        owner.add(key, created)
        return created
    }

    fun objOrNull(owner: JsonObject, key: String): JsonObject? = owner.get(key)?.takeIf { it.isJsonObject }?.asJsonObject

    fun emitters(root: JsonObject): JsonArray = array(root, "emitters")

    fun emitterList(root: JsonObject): List<JsonObject> =
        com.dimalab.storymodengine.client.vfx.definition.VfxNodes.emitterObjects(root)

    fun emitterArray(root: JsonObject): JsonArray? =
        root.get("emitters")?.takeIf { it.isJsonArray }?.asJsonArray

    fun modules(emitter: JsonObject): JsonArray = array(emitter, "modules")

    fun moduleList(emitter: JsonObject): List<JsonObject> =
        modules(emitter).mapNotNull { it.takeIf { item -> item.isJsonObject }?.asJsonObject }

    fun name(emitter: JsonObject): String = emitter.get("name")?.takeIf { it.isJsonPrimitive }?.asString ?: "emitter"

    fun moduleType(module: JsonObject): String = module.get("type")?.takeIf { it.isJsonPrimitive }?.asString ?: "?"

    fun shape(emitter: JsonObject): JsonObject = obj(emitter, "shape")

    fun init(emitter: JsonObject): JsonObject = obj(emitter, "init")

    fun spawn(emitter: JsonObject): JsonObject = obj(emitter, "spawn")

    fun renderer(emitter: JsonObject): JsonObject = obj(emitter, "renderer")

    fun parameters(root: JsonObject): JsonObject = obj(root, "parameters")

    fun uniqueName(root: JsonObject, base: String): String {
        val used = emitterList(root).map { name(it) }.toHashSet()
        if (!used.contains(base)) return base
        var index = 2
        while (used.contains("$base$index")) index++
        return "$base$index"
    }

    fun removeAt(array: JsonArray, index: Int) {
        if (index in 0 until array.size()) array.remove(index)
    }

    fun move(array: JsonArray, from: Int, to: Int) {
        if (from == to) return
        val items = ArrayList<JsonElement>(array.size())
        for (i in 0 until array.size()) items += array.get(i)
        if (from !in items.indices) return
        val element = items.removeAt(from)
        items.add(to.coerceIn(0, items.size), element)
        while (array.size() > 0) array.remove(0)
        for (item in items) array.add(item)
    }

    fun number(owner: JsonObject, key: String, fallback: Double): Double {
        val value = owner.get(key) ?: return fallback
        return if (value.isJsonPrimitive && value.asJsonPrimitive.isNumber) value.asDouble else fallback
    }

    fun bool(owner: JsonObject, key: String, fallback: Boolean): Boolean {
        val value = owner.get(key) ?: return fallback
        return if (value.isJsonPrimitive && value.asJsonPrimitive.isBoolean) value.asBoolean else fallback
    }

    fun string(owner: JsonObject, key: String, fallback: String): String {
        val value = owner.get(key) ?: return fallback
        return if (value.isJsonPrimitive && value.asJsonPrimitive.isString) value.asString else fallback
    }

    fun put(owner: JsonObject, key: String, value: JsonElement?) {
        if (value == null) owner.remove(key) else owner.add(key, value)
    }

    fun putNumber(owner: JsonObject, key: String, value: Double) {
        owner.add(key, JsonPrimitive(trim(value)))
    }

    fun trim(value: Double): Number {
        val rounded = Math.round(value * 10000.0) / 10000.0
        return if (rounded == Math.floor(rounded) && Math.abs(rounded) < 1.0e9) rounded.toInt() else rounded
    }

    fun vector(owner: JsonObject, key: String, fallback: FloatArray): FloatArray {
        val value = owner.get(key) ?: return fallback
        if (value.isJsonArray && value.asJsonArray.size() == 3) {
            val array = value.asJsonArray
            return FloatArray(3) { index -> array.get(index).takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asFloat ?: fallback[index] }
        }
        if (value.isJsonPrimitive && value.asJsonPrimitive.isNumber) {
            val single = value.asFloat
            return floatArrayOf(single, single, single)
        }
        return fallback
    }

    fun putVector(owner: JsonObject, key: String, value: FloatArray) {
        val array = JsonArray()
        for (component in value) array.add(trim(component.toDouble()))
        owner.add(key, array)
    }

    fun previewCopy(root: JsonObject, mutedEmitters: Set<String>, solo: String?, mutedModules: Set<String>): JsonObject {
        val copy = root.deepCopy()
        for (emitter in emitterList(copy)) {
            val emitterName = name(emitter)
            val visible = if (solo != null) solo == emitterName else !mutedEmitters.contains(emitterName)
            if (!visible) {
                emitter.addProperty("enabled", false)
                continue
            }
            val modules = modules(emitter)
            var moduleIndex = modules.size() - 1
            while (moduleIndex >= 0) {
                if (mutedModules.contains(moduleKey(emitterName, moduleIndex))) modules.remove(moduleIndex)
                moduleIndex--
            }
        }
        return copy
    }

    fun moduleKey(emitter: String, index: Int): String = "$emitter#$index"
}

class VfxObjectRow(
    val path: String,
    val name: String,
    val kind: VfxObjectKind,
    val depth: Int,
    val json: JsonObject,
    val owner: JsonArray,
    val index: Int,
)

object VfxObjectTree {

    fun nodes(root: JsonObject): JsonArray? = root.get("nodes")?.takeIf { it.isJsonArray }?.asJsonArray

    fun ensureTree(root: JsonObject): JsonArray {
        nodes(root)?.let { return it }
        val created = JsonArray()
        val legacy = root.get("emitters")?.takeIf { it.isJsonArray }?.asJsonArray
        if (legacy != null) {
            for (item in legacy) {
                val emitter = item.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                emitter.addProperty("type", VfxObjectKind.EMITTER.id)
                created.add(emitter)
            }
        }
        root.remove("emitters")
        root.add("nodes", created)
        return created
    }

    fun rows(root: JsonObject): List<VfxObjectRow> {
        val out = ArrayList<VfxObjectRow>()
        val tree = nodes(root)
        if (tree != null) {
            collect(tree, "node", 0, out)
            return out
        }
        val legacy = root.get("emitters")?.takeIf { it.isJsonArray }?.asJsonArray ?: return out
        for (index in 0 until legacy.size()) {
            val emitter = legacy.get(index).takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val name = VfxTree.name(emitter)
            out += VfxObjectRow("node/$index:$name", name, VfxObjectKind.EMITTER, 0, emitter, legacy, index)
        }
        return out
    }

    private fun collect(array: JsonArray, parentPath: String, depth: Int, out: MutableList<VfxObjectRow>) {
        for (index in 0 until array.size()) {
            val node = array.get(index).takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val kind = VfxObjectKind.of(node.get("type")?.takeIf { it.isJsonPrimitive }?.asString ?: "group")
                ?: VfxObjectKind.GROUP
            val name = node.get("name")?.takeIf { it.isJsonPrimitive }?.asString ?: kind.title
            val path = "$parentPath/$index:$name"
            out += VfxObjectRow(path, name, kind, depth, node, array, index)
            val children = node.get("children")?.takeIf { it.isJsonArray }?.asJsonArray
            if (children != null) collect(children, path, depth + 1, out)
        }
    }

    fun childrenOf(node: JsonObject): JsonArray {
        node.get("children")?.takeIf { it.isJsonArray }?.let { return it.asJsonArray }
        val created = JsonArray()
        node.add("children", created)
        return created
    }

    fun uniqueName(root: JsonObject, base: String): String {
        val taken = rows(root).map { it.name }.toHashSet()
        if (base !in taken) return base
        var index = 2
        while ("$base $index" in taken) index++
        return "$base $index"
    }

    fun add(root: JsonObject, parent: VfxObjectRow?, kind: VfxObjectKind): String {
        val tree = ensureTree(root)
        val target = if (parent != null && parent.kind == VfxObjectKind.GROUP) childrenOf(parent.json) else tree
        val node = template(kind, uniqueName(root, kind.title))
        target.add(node)
        return node.get("name").asString
    }

    fun remove(row: VfxObjectRow) {
        VfxTree.removeAt(row.owner, row.index)
    }

    fun removeEverywhere(root: JsonObject, row: VfxObjectRow) {
        val names = ArrayList<String>()
        fun collect(node: JsonObject) {
            if (VfxTree.string(node, "type", VfxObjectKind.EMITTER.id) == VfxObjectKind.EMITTER.id) names += VfxTree.string(node, "name", "")
            node.get("children")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { child -> child.takeIf { it.isJsonObject }?.asJsonObject?.let { collect(it) } }
        }
        collect(row.json)
        remove(row)
        for (name in names) VfxSubEmitters.dropTarget(root, name)
    }

    fun rename(row: VfxObjectRow, name: String) {
        row.json.addProperty("name", name)
    }

    fun renameEverywhere(root: JsonObject, row: VfxObjectRow, raw: String): String {
        val clean = raw.trim()
        if (clean.isEmpty() || clean == row.name) return row.name
        val taken = rows(root).any { it.name == clean && it.json !== row.json }
        val name = if (taken) uniqueName(root, clean) else clean
        val old = row.name
        row.json.addProperty("name", name)
        if (row.kind != VfxObjectKind.EMITTER) return name
        for (emitter in VfxTree.emitterList(root)) {
            for (module in VfxTree.moduleList(emitter)) {
                if (VfxTree.moduleType(module) == "sub_emitter" && VfxTree.string(module, "emitter", "") == old) {
                    module.addProperty("emitter", name)
                }
            }
        }
        VfxSubEmitters.renameTarget(root, old, name)
        root.get("events")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { element ->
            val event = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            if (VfxTree.string(event, "emitter", "") == old) event.addProperty("emitter", name)
            if (VfxTree.string(event, "spawn", "") == old) event.addProperty("spawn", name)
        }
        val tracks = root.get("timeline")?.takeIf { it.isJsonObject }?.asJsonObject
            ?.get("tracks")?.takeIf { it.isJsonArray }?.asJsonArray
        tracks?.forEach { element ->
            val track = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            val node = VfxTree.string(track, "node", "")
            val renamed = com.dimalab.storymodengine.client.vfx.definition.VfxNodes.rename(node, old, name)
            if (renamed != node) track.addProperty("node", renamed)
        }
        return name
    }

    fun duplicate(root: JsonObject, row: VfxObjectRow): String {
        val copy = row.json.deepCopy()
        val name = uniqueName(root, row.name)
        copy.addProperty("name", name)
        row.owner.add(copy)
        VfxTree.move(row.owner, row.owner.size() - 1, row.index + 1)
        return name
    }

    private fun template(kind: VfxObjectKind, name: String): JsonObject {
        val node = JsonObject()
        node.addProperty("type", kind.id)
        node.addProperty("name", name)
        when (kind) {
            VfxObjectKind.GROUP -> node.add("children", JsonArray())
            VfxObjectKind.EMITTER -> {
                node.addProperty("duration", 1.0)
                node.addProperty("max", 200)
                val spawn = JsonObject()
                spawn.addProperty("rate", 60)
                node.add("spawn", spawn)
                val shape = JsonObject()
                shape.addProperty("type", "point")
                node.add("shape", shape)
                val init = JsonObject()
                init.addProperty("lifetime", 1.2)
                init.addProperty("size", 0.3)
                node.add("init", init)
                val renderer = JsonObject()
                renderer.addProperty("type", "sprite")
                renderer.addProperty("texture", "storymodengine:vfx/soft_glow")
                renderer.addProperty("blend", "additive")
                renderer.addProperty("emissive", true)
                node.add("renderer", renderer)
            }
            VfxObjectKind.PLANE -> {
                node.add("size", vec(2f, 2f, 0f))
                node.add("material", material())
            }
            VfxObjectKind.CUBE -> {
                node.add("size", vec(1f, 1f, 1f))
                node.add("material", material())
            }
            VfxObjectKind.SPHERE -> {
                node.addProperty("radius", 1.0)
                node.addProperty("segments", 24)
                node.addProperty("rings", 12)
                node.add("material", material())
            }
            VfxObjectKind.CYLINDER -> {
                node.addProperty("radius", 1.0)
                node.addProperty("height", 2.0)
                node.addProperty("segments", 24)
                node.addProperty("caps", true)
                node.add("material", material())
            }
            VfxObjectKind.MODEL -> {
                node.addProperty("model", "")
                node.addProperty("scale", 1.0)
            }
            VfxObjectKind.TRAIL -> {
                node.addProperty("length", 24)
                node.addProperty("width", 0.4)
                node.add("material", material())
            }
            VfxObjectKind.BEAM -> {
                node.add("target", vec(0f, 4f, 0f))
                node.addProperty("width", 0.5)
                node.add("material", material())
            }
            VfxObjectKind.SCREEN -> {
                node.addProperty("effect", "vignette")
                node.addProperty("strength", 0.6)
                node.addProperty("radius", 12.0)
                node.addProperty("fade", 0.35)
                val params = JsonObject()
                params.addProperty("color", "#FF000000")
                params.addProperty("softness", 0.45)
                params.addProperty("roundness", 1.0)
                node.add("params", params)
            }
            VfxObjectKind.SHAKE -> {
                node.addProperty("amplitude", 1.5)
                node.addProperty("frequency", 14.0)
                node.addProperty("radius", 16.0)
            }
        }
        return node
    }

    private fun material(): JsonObject {
        val material = JsonObject()
        material.addProperty("texture", "storymodengine:vfx/soft_glow")
        material.addProperty("blend", "additive")
        material.addProperty("color", "#FFFFFF")
        material.addProperty("alpha", 1.0)
        material.addProperty("emissive", true)
        return material
    }

    private fun vec(x: Float, y: Float, z: Float): JsonArray {
        val array = JsonArray()
        array.add(x)
        array.add(y)
        array.add(z)
        return array
    }
}

class VfxBurstMark(val index: Int, val cycle: Int, val time: Float)

object VfxTimelineOps {

    const val MIN_DURATION = 0.05

    fun delay(emitter: JsonObject): Float = delayRange(emitter).first

    fun delayRange(emitter: JsonObject): Pair<Float, Float> {
        val raw = emitter.get("delay")
        if (raw != null && raw.isJsonArray && raw.asJsonArray.size() == 2) {
            val a = raw.asJsonArray[0].takeIf { it.isJsonPrimitive }?.asFloat ?: 0f
            val b = raw.asJsonArray[1].takeIf { it.isJsonPrimitive }?.asFloat ?: a
            return minOf(a, b).coerceAtLeast(0f) to maxOf(a, b).coerceAtLeast(0f)
        }
        val value = VfxTree.number(emitter, "delay", 0.0).toFloat().coerceAtLeast(0f)
        return value to value
    }

    fun duration(emitter: JsonObject): Float = VfxTree.number(emitter, "duration", 1.0).toFloat()

    fun loop(emitter: JsonObject): Boolean = VfxTree.bool(emitter, "loop", false)

    fun enabled(emitter: JsonObject): Boolean = VfxTree.bool(emitter, "enabled", true)

    fun rateLabel(emitter: JsonObject): String? {
        val rate = VfxTree.objOrNull(emitter, "spawn")?.get("rate") ?: return null
        if (rate.isJsonPrimitive && rate.asJsonPrimitive.isNumber) {
            val value = rate.asDouble
            if (value <= 0.0) return null
            return VfxTree.trim(value).toString() + "/с"
        }
        if (rate.isJsonArray) return "~/с"
        return "ƒ/с"
    }

    fun setDelay(emitter: JsonObject, seconds: Double) {
        val (low, high) = delayRange(emitter)
        val start = seconds.coerceAtLeast(0.0)
        if (high > low) {
            val array = JsonArray()
            array.add(VfxTree.trim(start))
            array.add(VfxTree.trim(start + (high - low)))
            emitter.add("delay", array)
        } else {
            VfxTree.putNumber(emitter, "delay", start)
        }
    }

    fun setDuration(emitter: JsonObject, seconds: Double) {
        VfxTree.putNumber(emitter, "duration", seconds.coerceAtLeast(MIN_DURATION))
    }

    fun setLoop(emitter: JsonObject, value: Boolean) {
        emitter.addProperty("loop", value)
        if (value && duration(emitter) < MIN_DURATION) setDuration(emitter, 1.0)
    }

    fun bursts(emitter: JsonObject): JsonArray? =
        VfxTree.objOrNull(emitter, "spawn")?.get("bursts")?.takeIf { it.isJsonArray }?.asJsonArray

    fun marks(emitter: JsonObject): List<VfxBurstMark> {
        val start = delay(emitter)
        val result = ArrayList<VfxBurstMark>()
        val spawn = VfxTree.objOrNull(emitter, "spawn")
        if (spawn != null && spawn.has("burst")) result += VfxBurstMark(-1, 0, start)
        val array = bursts(emitter) ?: return result
        for (index in 0 until array.size()) {
            val burst = array.get(index).takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val time = VfxTree.number(burst, "time", 0.0).toFloat()
            val cycles = VfxTree.number(burst, "cycles", 1.0).toInt().coerceIn(1, 64)
            val interval = VfxTree.number(burst, "interval", 0.0).toFloat()
            for (cycle in 0 until cycles) result += VfxBurstMark(index, cycle, start + time + interval * cycle)
        }
        return result
    }

    fun addBurst(emitter: JsonObject, absoluteTime: Double, count: Double = 10.0): Int {
        val array = VfxTree.array(VfxTree.spawn(emitter), "bursts")
        val burst = JsonObject()
        VfxTree.putNumber(burst, "time", (absoluteTime - delay(emitter)).coerceAtLeast(0.0))
        VfxTree.putNumber(burst, "count", count)
        array.add(burst)
        return array.size() - 1
    }

    fun moveBurst(emitter: JsonObject, mark: VfxBurstMark, absoluteTime: Double) {
        if (mark.index < 0) {
            val spawn = VfxTree.spawn(emitter)
            val count = spawn.remove("burst") ?: return
            val array = VfxTree.array(spawn, "bursts")
            val burst = JsonObject()
            VfxTree.putNumber(burst, "time", (absoluteTime - delay(emitter)).coerceAtLeast(0.0))
            burst.add("count", count)
            array.add(burst)
            return
        }
        val burst = bursts(emitter)?.get(mark.index)?.takeIf { it.isJsonObject }?.asJsonObject ?: return
        val interval = VfxTree.number(burst, "interval", 0.0)
        val time = absoluteTime - delay(emitter) - interval * mark.cycle
        VfxTree.putNumber(burst, "time", time.coerceAtLeast(0.0))
    }

    fun removeBurst(emitter: JsonObject, mark: VfxBurstMark) {
        if (mark.index < 0) {
            VfxTree.objOrNull(emitter, "spawn")?.remove("burst")
            return
        }
        val array = bursts(emitter) ?: return
        VfxTree.removeAt(array, mark.index)
    }

    fun end(emitter: JsonObject): Float {
        var end = delay(emitter) + duration(emitter)
        for (mark in marks(emitter)) end = maxOf(end, mark.time)
        return end
    }

    fun legacyTrackCount(root: JsonObject): Int =
        VfxTree.objOrNull(root, "timeline")?.get("tracks")?.takeIf { it.isJsonArray }?.asJsonArray?.size() ?: 0

    fun removeLegacyTracks(root: JsonObject) {
        root.remove("timeline")
    }

    fun snap(seconds: Double, free: Boolean): Double = if (free) seconds else Math.round(seconds * 20.0) / 20.0
}

object VfxTemplateImport {

    fun insert(root: JsonObject, template: JsonObject): List<String> {
        val tree = VfxObjectTree.ensureTree(root)
        val prepared = template.deepCopy()
        VfxSubEmitters.migrate(prepared)
        val source = prepared.get("nodes")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: prepared.get("emitters")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: return emptyList()
        val renamed = HashMap<String, String>()
        val added = ArrayList<JsonObject>()
        for (element in source) {
            val node = element.takeIf { it.isJsonObject }?.asJsonObject?.deepCopy() ?: continue
            if (!node.has("type")) node.addProperty("type", VfxObjectKind.EMITTER.id)
            rename(root, node, renamed)
            added += node
        }
        for (node in added) relink(node, renamed)
        for (node in added) tree.add(node)
        val parameters = prepared.get("parameters")?.takeIf { it.isJsonObject }?.asJsonObject
        if (parameters != null) {
            val target = VfxTree.parameters(root)
            for ((key, value) in parameters.entrySet()) if (!target.has(key)) target.add(key, value.deepCopy())
        }
        return added.map { VfxTree.string(it, "name", "") }
    }

    private fun rename(root: JsonObject, node: JsonObject, renamed: MutableMap<String, String>) {
        val kind = VfxObjectKind.of(VfxTree.string(node, "type", "group")) ?: VfxObjectKind.GROUP
        val old = VfxTree.string(node, "name", kind.title)
        val taken = VfxObjectTree.rows(root).map { it.name }.toHashSet() + renamed.values
        var name = old
        var index = 2
        while (name in taken) name = "$old ${index++}"
        node.addProperty("name", name)
        if (kind == VfxObjectKind.EMITTER) renamed[old] = name
        node.get("children")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { child ->
            child.takeIf { it.isJsonObject }?.asJsonObject?.let { rename(root, it, renamed) }
        }
    }

    private fun relink(node: JsonObject, renamed: Map<String, String>) {
        VfxSubEmitters.relink(node, renamed)
        node.get("modules")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { element ->
            val module = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            if (VfxTree.moduleType(module) == "sub_emitter") {
                val target = VfxTree.string(module, "emitter", "")
                renamed[target]?.let { module.addProperty("emitter", it) }
            }
        }
        node.get("children")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { child ->
            child.takeIf { it.isJsonObject }?.asJsonObject?.let { relink(it, renamed) }
        }
    }
}
