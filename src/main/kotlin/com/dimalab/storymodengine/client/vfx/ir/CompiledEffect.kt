package com.dimalab.storymodengine.client.vfx.ir

import com.dimalab.storymodengine.client.vfx.definition.DirectionMode
import com.dimalab.storymodengine.client.vfx.definition.EventTrigger
import com.dimalab.storymodengine.client.vfx.definition.ParamKind
import com.dimalab.storymodengine.client.vfx.definition.SimulateMode
import com.dimalab.storymodengine.client.vfx.definition.SimulationSpace
import com.dimalab.storymodengine.client.vfx.definition.VfxPriority
import com.dimalab.storymodengine.client.vfx.render.ParticleRenderer
import com.dimalab.storymodengine.client.vfx.sim.ParticleModule
import com.dimalab.storymodengine.client.vfx.sim.SpawnShape
import net.minecraft.resources.ResourceLocation

class ParamTable(val names: List<String>, val kinds: List<ParamKind>, val slots: IntArray, val defaults: FloatArray) {

    private val index = names.withIndex().associate { it.value to it.index }

    fun indexOf(name: String): Int = index[name] ?: -1

    fun slotOf(name: String): Int = indexOf(name).let { if (it < 0) -1 else slots[it] }

    fun kindOf(name: String): ParamKind? = indexOf(name).let { if (it < 0) null else kinds[it] }

    val size: Int get() = defaults.size

    companion object {
        val EMPTY = ParamTable(emptyList(), emptyList(), IntArray(0), FloatArray(0))
    }
}

class Appearance(
    val sizeOverLife: FloatLut?,
    val colorOverLife: ColorLut?,
    val alphaOverLife: FloatLut?,
    val speedOverLife: FloatLut?,
)

class BurstIR(val time: Float, val count: ScalarIR, val cycles: Int, val interval: Float)

class InitIR(
    val lifetime: ScalarIR,
    val mode: DirectionMode,
    val direction: FloatArray,
    val coneRadians: Float,
    val speed: ScalarIR,
    val add: VectorIR,
    val inherit: Float,
    val size: ScalarIR,
    val rotationDegrees: ScalarIR,
    val angularVelocityDegrees: ScalarIR,
    val color: ColorIR,
    val alpha: ScalarIR,
)

class EventIR(
    val trigger: EventTrigger,
    val source: Int,
    val targetEmitter: Int,
    val effect: ResourceLocation?,
    val chance: Float,
    val count: ScalarIR,
    val inheritVelocity: Float,
    val limitPerStep: Int,
)

class CompiledEmitter(
    val index: Int,
    val name: String,
    val delay: Float,
    val duration: Float,
    val loop: Boolean,
    val max: Int,
    val space: SimulationSpace,
    val rate: ScalarIR?,
    val bursts: List<BurstIR>,
    val shape: SpawnShape,
    val init: InitIR,
    val initModules: List<ParticleModule>,
    val updateModules: List<ParticleModule>,
    val postModules: List<ParticleModule>,
    val appearance: Appearance,
    val renderer: ParticleRenderer,
    val sort: Boolean,
    val maxSize: Float,
    val trailLength: Int = 0,
    val trailEvery: Int = 1,
    val shaded: Boolean = false,
    var nodeIndex: Int = -1,
    val simulation: com.dimalab.storymodengine.client.vfx.definition.SimulationBackend = com.dimalab.storymodengine.client.vfx.definition.SimulationBackend.AUTO,
) {
    var onSpawn: List<EventIR> = emptyList()
        internal set
    var onDeath: List<EventIR> = emptyList()
        internal set
    var onCollide: List<EventIR> = emptyList()
        internal set
    val eventOnly: Boolean get() = rate == null && bursts.isEmpty()
}

class CompiledEffect(
    val id: ResourceLocation,
    val params: ParamTable,
    val emitters: List<CompiledEmitter>,
    val cullDistance: Float,
    val lodDistances: FloatArray,
    val lodSpawn: FloatArray,
    val priority: VfxPriority,
    val simulate: SimulateMode,
    val maxParticles: Int,
    val boundsHint: Float,
    val timeline: CompiledTimeline = CompiledTimeline.EMPTY,
    val nodes: List<CompiledNode> = emptyList(),
) {
    fun nodeTextures(): List<com.dimalab.storymodengine.client.vfx.render.TextureRequest> {
        if (nodes.isEmpty()) return emptyList()
        val out = ArrayList<com.dimalab.storymodengine.client.vfx.render.TextureRequest>()
        for (node in nodes) {
            val material = node.primitive?.material ?: node.beam?.material ?: node.trail?.material ?: continue
            out += com.dimalab.storymodengine.client.vfx.render.TextureRequest(material.texture, material.linear)
        }
        return out
    }

    fun spawnScaleAt(distance: Float): Float {
        if (distance > cullDistance) return 0f
        if (lodDistances.isEmpty()) return 1f
        for (i in lodDistances.indices) {
            if (distance <= lodDistances[i]) return lodSpawn[i]
        }
        return lodSpawn.last()
    }
}
