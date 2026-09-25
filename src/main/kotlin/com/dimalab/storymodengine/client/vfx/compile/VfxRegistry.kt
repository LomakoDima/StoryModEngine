package com.dimalab.storymodengine.client.vfx.compile

import com.dimalab.storymodengine.client.vfx.VfxEngine
import com.dimalab.storymodengine.client.vfx.definition.EffectDefinition
import com.dimalab.storymodengine.client.vfx.definition.VfxDefinitionException
import com.dimalab.storymodengine.client.vfx.definition.VfxJson
import com.dimalab.storymodengine.client.vfx.ir.CompiledEffect
import com.dimalab.storymodengine.client.vfx.render.TextureRequest
import com.dimalab.storymodengine.client.vfx.render.VfxAtlas
import com.dimalab.storymodengine.common.logging.EngineLog
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.resources.ResourceManager
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener
import net.minecraft.util.profiling.ProfilerFiller

object VfxRegistry : SimpleJsonResourceReloadListener(Gson(), "sme_vfx") {

    private var effects: Map<ResourceLocation, CompiledEffect> = emptyMap()
    private var failures: Map<ResourceLocation, String> = emptyMap()
    private val runtime = LinkedHashMap<ResourceLocation, EffectDefinition>()

    fun get(id: ResourceLocation): CompiledEffect? = effects[id]

    fun ids(): Collection<ResourceLocation> = effects.keys

    fun count(): Int = effects.size

    fun errors(): Map<ResourceLocation, String> = failures

    override fun apply(resources: MutableMap<ResourceLocation, JsonElement>, manager: ResourceManager, profiler: ProfilerFiller) {
        val definitions = LinkedHashMap<ResourceLocation, EffectDefinition>()
        val errors = LinkedHashMap<ResourceLocation, String>()
        for ((id, json) in resources) {
            try {
                if (json !is JsonObject) throw VfxDefinitionException("$id: the root must be an object")
                definitions[id] = VfxJson.parse(id, json)
            } catch (e: VfxDefinitionException) {
                errors[id] = e.message ?: e.toString()
            } catch (e: Exception) {
                errors[id] = "$id: ${e}"
            }
        }
        definitions.putAll(runtime)
        install(definitions, errors, manager)
    }

    fun register(definition: EffectDefinition) {
        runtime[definition.id] = definition
        val compiled = HashMap(effects)
        try {
            compiled[definition.id] = EffectCompiler.compile(definition)
        } catch (e: VfxDefinitionException) {
            EngineLog.channel("Vfx").error("VFX {} failed to compile: {}", definition.id, e.message)
            return
        }
        effects = compiled
        rebuildAtlas(Minecraft.getInstance().resourceManager)
    }

    private fun install(definitions: Map<ResourceLocation, EffectDefinition>, errors: MutableMap<ResourceLocation, String>, manager: ResourceManager) {
        val compiled = LinkedHashMap<ResourceLocation, CompiledEffect>()
        for ((id, definition) in definitions) {
            try {
                compiled[id] = EffectCompiler.compile(definition)
            } catch (e: VfxDefinitionException) {
                errors[id] = e.message ?: e.toString()
            } catch (e: Exception) {
                errors[id] = "$id: ${e}"
            }
        }
        VfxEngine.clear()
        effects = compiled
        failures = errors
        rebuildAtlas(manager)
        for ((_, message) in errors) EngineLog.channel("Vfx").error("VFX skipped — {}", message)
        EngineLog.channel("Vfx").info("Compiled {} VFX effect(s), {} failed, atlas {} page(s)", compiled.size, errors.size, VfxAtlas.pages.size)
    }

    private fun rebuildAtlas(manager: ResourceManager) {
        val requests = LinkedHashSet<TextureRequest>()
        for (effect in effects.values) {
            for (emitter in effect.emitters) requests += emitter.renderer.textures
        }
        VfxAtlas.rebuild(requests, manager)
        for (effect in effects.values) {
            for (emitter in effect.emitters) emitter.renderer.bind()
        }
    }
}
