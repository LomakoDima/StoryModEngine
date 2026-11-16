package com.dimalab.storymodengine.client.postfx

import com.dimalab.storymodengine.common.logging.EngineLog
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.resources.ResourceManager

object PostFxDiscovery {

    private val AUTO = setOf("ProjMat", "InSize", "OutSize", "Time", "ScreenSize")
    private val RESERVED = setOf("Strength", "FxTime")

    fun rescan() {
        val manager = Minecraft.getInstance().resourceManager ?: return
        val builtin = PostFxRegistry.builtinChains()
        val found = ArrayList<PostFxEffect>()
        val files = try {
            manager.listResources("shaders/post") { it.path.endsWith(".json") }
        } catch (e: Exception) {
            EngineLog.channel("PostFx").warn("Could not enumerate post-processing chains: {}", e.toString())
            return
        }
        for (id in files.keys.sortedBy { it.toString() }) {
            if (id.namespace == "minecraft" || id in builtin) continue
            val effect = read(manager, id) ?: continue
            found += effect
        }
        PostFxRegistry.replaceDiscovered(found)
        if (found.isNotEmpty()) {
            EngineLog.channel("PostFx").info("Custom post-processing chains found: {}", found.size)
        }
    }

    private fun read(manager: ResourceManager, id: ResourceLocation): PostFxEffect? {
        val chain = parse(manager, id) ?: return null
        val params = LinkedHashMap<String, PostFxParam>()
        val passes = chain.get("passes")?.takeIf { it.isJsonArray }?.asJsonArray ?: return null
        for (element in passes) {
            val pass = element.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val program = pass.get("name")?.takeIf { it.isJsonPrimitive }?.asString ?: continue
            val programId = ResourceLocation.tryParse(program) ?: continue
            if (programId.namespace == "minecraft") continue
            val json = parse(manager, ResourceLocation(programId.namespace, "shaders/program/" + programId.path + ".json"))
                ?: continue
            collect(json, params)
        }
        val name = id.path.removePrefix("shaders/post/").removeSuffix(".json")
        return PostFxEffect(
            id.namespace + ":" + name,
            name,
            null,
            id,
            params.values.toList(),
            PostFxFallbackKind.NONE,
            builtin = false,
        )
    }

    private fun collect(program: JsonObject, out: MutableMap<String, PostFxParam>) {
        val uniforms = program.get("uniforms")?.takeIf { it.isJsonArray }?.asJsonArray ?: return
        for (element in uniforms) {
            val uniform = element.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val name = uniform.get("name")?.takeIf { it.isJsonPrimitive }?.asString ?: continue
            if (name in AUTO || name in RESERVED || name.startsWith("AuxSize")) continue
            if (out.containsKey(name)) continue
            val type = uniform.get("type")?.takeIf { it.isJsonPrimitive }?.asString ?: "float"
            if (type != "float" && type != "int") continue
            val values = uniform.get("values")?.takeIf { it.isJsonArray }?.asJsonArray
            val count = uniform.get("count")?.takeIf { it.isJsonPrimitive }?.asInt ?: values?.size() ?: 1
            val defaults = FloatArray(count) { index ->
                values?.get(index)?.takeIf { it.isJsonPrimitive }?.asFloat ?: 0f
            }
            val kind = when (count) {
                1 -> PostFxParamType.FLOAT
                2 -> PostFxParamType.VEC2
                3, 4 -> PostFxParamType.COLOR
                else -> continue
            }
            out[name] = PostFxParam(name, name, name, kind, defaults, 0f, 8f)
        }
    }

    private fun parse(manager: ResourceManager, id: ResourceLocation): JsonObject? {
        val resource = manager.getResource(id).orElse(null) ?: return null
        return try {
            resource.open().use {
                JsonParser.parseString(String(it.readAllBytes(), Charsets.UTF_8)).asJsonObject
            }
        } catch (e: Exception) {
            EngineLog.channel("PostFx").warn("Chain {} could not be parsed: {}", id, e.toString())
            null
        }
    }
}
