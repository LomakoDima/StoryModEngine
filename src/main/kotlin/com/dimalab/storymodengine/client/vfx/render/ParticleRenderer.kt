package com.dimalab.storymodengine.client.vfx.render

import com.dimalab.storymodengine.client.vfx.compile.EmitterCompileContext
import com.dimalab.storymodengine.client.vfx.definition.RendererDef
import com.dimalab.storymodengine.client.vfx.definition.VfxReader
import com.dimalab.storymodengine.client.vfx.sim.EmitterInstance
import com.dimalab.storymodengine.client.vfx.sim.ParticleBuffer

enum class VfxBlend { ALPHA, ADDITIVE, CUTOUT }

interface ParticleRenderer {
    val textures: List<TextureRequest>
    val extent: Float get() = 0f
    fun bind()
    fun render(emitter: EmitterInstance, buf: ParticleBuffer, view: VfxView, batches: VfxBatches)
}

class RendererType(
    val name: String,
    val parse: (VfxReader) -> RendererDef,
    val compile: (RendererDef, EmitterCompileContext) -> ParticleRenderer,
)

object VfxRenderers {

    private val types = LinkedHashMap<String, RendererType>()

    fun register(type: RendererType) {
        types[type.name] = type
    }

    fun get(name: String): RendererType? = types[name]

    fun names(): Collection<String> = types.keys

    init {
        register(RendererType("sprite", SpriteRenderer::parse, SpriteRenderer::compile))
        register(RendererType("trail", TrailRenderer::parse, TrailRenderer::compile))
        register(RendererType("beam", BeamRenderer::parse, BeamRenderer::compile))
        register(RendererType("mesh", MeshParticleRenderer::parse, MeshParticleRenderer::compile))
    }
}
