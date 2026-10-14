package com.dimalab.storymodengine.client.vfx.definition

import net.minecraft.resources.ResourceLocation

sealed interface ScalarDef {
    data class Constant(val value: Float) : ScalarDef
    data class Range(val min: Float, val max: Float) : ScalarDef
    data class Curve(val keys: List<CurveKey>) : ScalarDef
    data class Param(val name: String, val scale: Float = 1f, val offset: Float = 0f) : ScalarDef
    data class Mul(val inner: ScalarDef, val param: String) : ScalarDef
    data class Expr(val source: String) : ScalarDef

    companion object {
        fun of(value: Float): ScalarDef = Constant(value)
        fun range(min: Float, max: Float): ScalarDef = Range(min, max)
    }
}

data class CurveKey(val t: Float, val value: Float, val ease: String? = null)

data class VectorDef(val x: ScalarDef, val y: ScalarDef, val z: ScalarDef) {
    companion object {
        fun of(x: Float, y: Float, z: Float) = VectorDef(ScalarDef.Constant(x), ScalarDef.Constant(y), ScalarDef.Constant(z))
        val ZERO = of(0f, 0f, 0f)
    }
}

sealed interface ColorDef {
    data class Constant(val argb: Int) : ColorDef
    data class Param(val name: String) : ColorDef
    data class Between(val from: ColorDef, val to: ColorDef) : ColorDef
    data class Choice(val options: List<ColorDef>) : ColorDef

    companion object {
        val WHITE: ColorDef = Constant(-1)
    }
}

data class GradientKey(val t: Float, val argb: Int)

enum class ParamKind { FLOAT, COLOR }

data class ParamDef(val name: String, val kind: ParamKind, val value: Float = 0f, val color: Int = -1)

data class BurstDef(val time: Float, val count: ScalarDef, val cycles: Int = 1, val interval: Float = 0f)

data class SpawnDef(val rate: ScalarDef? = null, val bursts: List<BurstDef> = emptyList())

data class ShapeDef(
    val type: String = "point",
    val radius: ScalarDef = ScalarDef.Constant(0f),
    val innerRadius: Float = 0f,
    val size: VectorDef = VectorDef.of(1f, 1f, 1f),
    val angle: Float = 25f,
    val length: Float = 0f,
    val surface: Boolean = false,
    val offset: VectorDef = VectorDef.ZERO,
    val pitch: ScalarDef = ScalarDef.Constant(0f),
    val yaw: ScalarDef = ScalarDef.Constant(0f),
    val edges: String = "all",
    val seed: ScalarDef = ScalarDef.Constant(0f),
    val segments: Int = 24,
    val branches: Int = 0,
    val source: String = "attached",
    val model: String = "",
    val nodes: List<String> = emptyList(),
    val points: FloatArray = FloatArray(0),
)

enum class DirectionMode { SHAPE, UP, VECTOR, RANDOM }

data class VelocityDef(
    val mode: DirectionMode = DirectionMode.SHAPE,
    val direction: VectorDef = VectorDef.of(0f, 1f, 0f),
    val cone: Float = 0f,
    val speed: ScalarDef = ScalarDef.Constant(0f),
    val add: VectorDef = VectorDef.ZERO,
    val inherit: Float = 0f,
)

data class InitDef(
    val lifetime: ScalarDef = ScalarDef.Constant(1f),
    val velocity: VelocityDef = VelocityDef(),
    val size: ScalarDef = ScalarDef.Constant(0.25f),
    val rotation: ScalarDef = ScalarDef.Constant(0f),
    val angularVelocity: ScalarDef = ScalarDef.Constant(0f),
    val color: ColorDef = ColorDef.WHITE,
    val alpha: ScalarDef = ScalarDef.Constant(1f),
)

interface ModuleDef {
    val type: String
}

interface RendererDef {
    val type: String
}

enum class SimulationSpace { WORLD, LOCAL }

data class EmitterDef(
    val name: String,
    val enabled: Boolean = true,
    val delay: Float = 0f,
    val duration: Float = 1f,
    val loop: Boolean = false,
    val max: Int = 500,
    val space: SimulationSpace = SimulationSpace.WORLD,
    val spawn: SpawnDef = SpawnDef(),
    val shape: ShapeDef = ShapeDef(),
    val init: InitDef = InitDef(),
    val modules: List<ModuleDef> = emptyList(),
    val renderer: RendererDef,
    val sort: Boolean = false,
    val simulation: SimulationBackend = SimulationBackend.AUTO,
)

enum class SimulationBackend { AUTO, CPU, GPU }

enum class EventTrigger { SPAWN, DEATH, COLLIDE }

data class EventDef(
    val on: EventTrigger,
    val source: String,
    val emitter: String? = null,
    val effect: ResourceLocation? = null,
    val chance: Float = 1f,
    val count: ScalarDef = ScalarDef.Constant(1f),
    val inheritVelocity: Float = 0f,
    val limitPerStep: Int = 64,
)

enum class VfxPriority { LOW, NORMAL, HIGH, CRITICAL }

enum class SimulateMode { NEAR, ALWAYS }

data class LodLevel(val distance: Float, val spawn: Float)

enum class VfxKeyInterp { CONSTANT, LINEAR, BEZIER }

data class VfxKeyDef(
    val time: Float,
    val value: Float,
    val interp: VfxKeyInterp = VfxKeyInterp.BEZIER,
    val inTime: Float = -0.1f,
    val inValue: Float = 0f,
    val outTime: Float = 0.1f,
    val outValue: Float = 0f,
)

data class VfxChannelDef(val channel: Int, val visible: Boolean = true, val keys: List<VfxKeyDef> = emptyList())

data class VfxTrackDef(val node: String, val property: String, val curves: List<VfxChannelDef> = emptyList())

data class TimelineDef(
    val duration: Float = 0f,
    val loop: Boolean = true,
    val tracks: List<VfxTrackDef> = emptyList(),
) {
    val isEmpty: Boolean get() = tracks.isEmpty()

    companion object {
        val EMPTY = TimelineDef()
    }
}

data class EffectDefinition(
    val id: ResourceLocation,
    val parameters: List<ParamDef> = emptyList(),
    val emitters: List<EmitterDef>,
    val events: List<EventDef> = emptyList(),
    val cullDistance: Float = 96f,
    val lod: List<LodLevel> = emptyList(),
    val priority: VfxPriority = VfxPriority.NORMAL,
    val simulate: SimulateMode = SimulateMode.NEAR,
    val maxParticles: Int = 4000,
    val timeline: TimelineDef = TimelineDef.EMPTY,
    val nodes: List<NodeDef> = emptyList(),
)
