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
        com.dimalab.storymodengine.client.vfx.format.VfxEmbeddedTextures.clear()
        loadContainers(manager, definitions, errors)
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

    private fun loadContainers(
        manager: ResourceManager,
        definitions: MutableMap<ResourceLocation, EffectDefinition>,
        errors: MutableMap<ResourceLocation, String>,
    ) {
        val suffix = ".${com.dimalab.storymodengine.client.vfx.format.SmeVfx.EXTENSION}"
        for ((location, resource) in manager.listResources("sme_vfx") { it.path.endsWith(suffix) }) {
            val id = ResourceLocation(
                location.namespace,
                location.path.removePrefix("sme_vfx/").removeSuffix(suffix),
            )
            try {
                val bytes = resource.open().use { it.readBytes() }
                val root = if (com.dimalab.storymodengine.client.vfx.format.SmeVfx.isContainer(bytes)) {
                    val file = com.dimalab.storymodengine.client.vfx.format.SmeVfx.decode(bytes)
                    com.dimalab.storymodengine.client.vfx.format.VfxEmbeddedTextures.put(file.textures)
                    file.root
                } else {
                    com.google.gson.JsonParser.parseString(String(bytes, Charsets.UTF_8)).asJsonObject
                }
                definitions[id] = VfxJson.parse(id, root)
            } catch (e: VfxDefinitionException) {
                errors[id] = e.message ?: e.toString()
            } catch (e: Exception) {
                errors[id] = "$id: $e"
            }
        }
    }

    fun remember(definition: EffectDefinition) {
        runtime[definition.id] = definition
    }

    fun publishLive(id: ResourceLocation, compiled: CompiledEffect) {
        val next = HashMap(effects)
        next[id] = compiled
        effects = next
        ensureTextures(compiled)
        com.dimalab.storymodengine.client.vfx.sim.VfxSimulator.rebind(id, compiled)
    }

    fun restore(id: ResourceLocation) {
        val definition = runtime[id]
        if (definition == null) {
            val next = HashMap(effects)
            next.remove(id)
            effects = next
            com.dimalab.storymodengine.client.vfx.sim.VfxSimulator.discard(id)
            return
        }
        register(definition)
    }

    fun register(definition: EffectDefinition): String? {
        runtime[definition.id] = definition
        val compiled = HashMap(effects)
        val effect = try {
            EffectCompiler.compile(definition)
        } catch (e: VfxDefinitionException) {
            EngineLog.channel("Vfx").error("VFX {} failed to compile: {}", definition.id, e.message)
            return "VFX не компилируется: ${e.message}"
        }
        compiled[definition.id] = effect
        effects = compiled
        val nextFailures = HashMap(failures)
        nextFailures.remove(definition.id)
        failures = nextFailures
        rebuildAtlas(Minecraft.getInstance().resourceManager)
        val swapped = com.dimalab.storymodengine.client.vfx.sim.VfxSimulator.rebind(definition.id, effect)
        if (swapped > 0) EngineLog.channel("Vfx").info("VFX {}: {} живых эффектов переключены на новую версию", definition.id, swapped)
        return null
    }

    fun unregister(id: ResourceLocation) {
        runtime.remove(id)
        val next = HashMap(effects)
        next.remove(id)
        effects = next
        com.dimalab.storymodengine.client.vfx.sim.VfxSimulator.discard(id)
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

    fun ensureTextures(effect: com.dimalab.storymodengine.client.vfx.ir.CompiledEffect) {
        val wanted = LinkedHashSet<TextureRequest>()
        for (emitter in effect.emitters) wanted += emitter.renderer.textures
        wanted += effect.nodeTextures()
        if (wanted.isEmpty() || wanted.all { VfxAtlas.has(it) }) return
        val all = LinkedHashSet<TextureRequest>()
        for (registered in effects.values) {
            for (emitter in registered.emitters) all += emitter.renderer.textures
            all += registered.nodeTextures()
        }
        all += wanted
        VfxAtlas.rebuild(all, net.minecraft.client.Minecraft.getInstance().resourceManager)
        for (registered in effects.values) {
            for (emitter in registered.emitters) emitter.renderer.bind()
        }
        for (emitter in effect.emitters) emitter.renderer.bind()
    }

    fun refreshAtlas() {
        rebuildAtlas(net.minecraft.client.Minecraft.getInstance().resourceManager)
    }

    private fun rebuildAtlas(manager: ResourceManager) {
        val requests = LinkedHashSet<TextureRequest>()
        for (effect in effects.values) {
            for (emitter in effect.emitters) requests += emitter.renderer.textures
            requests += effect.nodeTextures()
        }
        VfxAtlas.rebuild(requests, manager)
        for (effect in effects.values) {
            for (emitter in effect.emitters) emitter.renderer.bind()
        }
    }
}
