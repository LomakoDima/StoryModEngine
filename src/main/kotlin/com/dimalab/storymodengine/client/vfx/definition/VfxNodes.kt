package com.dimalab.storymodengine.client.vfx.definition

import com.google.gson.JsonObject

enum class VfxNodeKind(val title: String, val icon: String) {
    EFFECT("Эффект", "vfx"),
    EMITTER("Эмиттер", "particle"),
    SPAWN("Спавн", "add"),
    SHAPE("Форма", "zone"),
    INIT("Начальные", "keyframe"),
    MODULE("Модуль", "script"),
    RENDERER("Рендер", "material"),
}

class VfxNode(
    val id: String,
    val label: String,
    val kind: VfxNodeKind,
    val json: JsonObject,
    val parent: String?,
)

object VfxNodes {

    const val EFFECT = "effect"

    fun emitter(name: String): String = "emitter:$name"

    fun child(emitterName: String, part: String): String = "${emitter(emitterName)}/$part"

    fun module(emitterName: String, type: String, ordinal: Int): String =
        child(emitterName, if (ordinal == 0) "module:$type" else "module:$type#$ordinal")

    fun emitterOf(nodeId: String): String? {
        if (!nodeId.startsWith("emitter:")) return null
        return nodeId.removePrefix("emitter:").substringBefore('/')
    }

    fun rename(nodeId: String, from: String, to: String): String {
        val prefix = emitter(from)
        if (nodeId != prefix && !nodeId.startsWith("$prefix/")) return nodeId
        return emitter(to) + nodeId.removePrefix(prefix)
    }

    fun emitterObjects(root: JsonObject): List<JsonObject> {
        val out = ArrayList<JsonObject>()
        val tree = root.get("nodes")?.takeIf { it.isJsonArray }?.asJsonArray
        if (tree != null) {
            collectEmitters(tree, out)
            return out
        }
        val legacy = root.get("emitters")?.takeIf { it.isJsonArray }?.asJsonArray ?: return out
        for (index in 0 until legacy.size()) {
            legacy.get(index).takeIf { it.isJsonObject }?.let { out += it.asJsonObject }
        }
        return out
    }

    private fun collectEmitters(array: com.google.gson.JsonArray, out: MutableList<JsonObject>) {
        for (index in 0 until array.size()) {
            val node = array.get(index).takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val type = node.get("type")?.takeIf { it.isJsonPrimitive }?.asString ?: "group"
            if (type == VfxObjectKind.EMITTER.id) out += node
            node.get("children")?.takeIf { it.isJsonArray }?.let { collectEmitters(it.asJsonArray, out) }
        }
    }

    fun walk(root: JsonObject): List<VfxNode> {
        val nodes = ArrayList<VfxNode>()
        nodes += VfxNode(EFFECT, "Эффект", VfxNodeKind.EFFECT, root, null)
        val emitters = emitterObjects(root)
        for (index in emitters.indices) {
            val emitter = emitters[index]
            val name = emitter.get("name")?.takeIf { it.isJsonPrimitive }?.asString ?: "emitter$index"
            val emitterId = emitter(name)
            nodes += VfxNode(emitterId, name, VfxNodeKind.EMITTER, emitter, EFFECT)
            section(emitter, "spawn")?.let { nodes += VfxNode(child(name, "spawn"), "Спавн", VfxNodeKind.SPAWN, it, emitterId) }
            section(emitter, "shape")?.let { nodes += VfxNode(child(name, "shape"), "Форма", VfxNodeKind.SHAPE, it, emitterId) }
            section(emitter, "init")?.let { nodes += VfxNode(child(name, "init"), "Начальные", VfxNodeKind.INIT, it, emitterId) }
            val modules = emitter.get("modules")?.takeIf { it.isJsonArray }?.asJsonArray
            if (modules != null) {
                val seen = HashMap<String, Int>()
                for (moduleIndex in 0 until modules.size()) {
                    val module = modules.get(moduleIndex).takeIf { it.isJsonObject }?.asJsonObject ?: continue
                    val type = module.get("type")?.takeIf { it.isJsonPrimitive }?.asString ?: "module"
                    val ordinal = seen.getOrDefault(type, 0)
                    seen[type] = ordinal + 1
                    nodes += VfxNode(module(name, type, ordinal), type, VfxNodeKind.MODULE, module, emitterId)
                }
            }
            section(emitter, "renderer")?.let { nodes += VfxNode(child(name, "renderer"), "Рендер", VfxNodeKind.RENDERER, it, emitterId) }
        }
        return nodes
    }

    fun find(root: JsonObject, nodeId: String): VfxNode? = walk(root).firstOrNull { it.id == nodeId }

    private fun section(owner: JsonObject, key: String): JsonObject? =
        owner.get(key)?.takeIf { it.isJsonObject }?.asJsonObject
}
