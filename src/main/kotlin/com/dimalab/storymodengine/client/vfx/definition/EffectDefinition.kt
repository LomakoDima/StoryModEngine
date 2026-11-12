package com.dimalab.storymodengine.client.vfx.definition

import net.minecraft.resources.ResourceLocation

sealed interface ScalarDef {
    data class Constant(val value: Float) : ScalarDef
    data class Range(val min: Float, val max: Float) : ScalarDef
    data class Curve(val keys: List<CurveKey>, val source: CurveSource = CurveSource.CYCLE, val span: Float = 1f) : ScalarDef
    data class Param(val name: String, val scale: Float = 1f, val offset: Float = 0f) : ScalarDef
    data class Mul(val inner: ScalarDef, val param: String) : ScalarDef
    data class Expr(val source: String) : ScalarDef
    data class Track(val key: String, val channel: Int, val inner: ScalarDef) : ScalarDef

    companion object {
        fun of(value: Float): ScalarDef = Constant(value)
        fun range(min: Float, max: Float): ScalarDef = Range(min, max)
    }
}

data class CurveKey(val t: Float, val value: Float, val ease: String? = null)

enum class CurveSource(val id: String) {
    LIFE("life"),
    CYCLE("cycle"),
    EMITTER_AGE("emitter_age"),
    EFFECT_TIME("effect_time");

    val seconds: Boolean get() = this == EMITTER_AGE || this == EFFECT_TIME

    companion object {
        fun of(id: String?): CurveSource = entries.firstOrNull { it.id == id } ?: CYCLE
    }
}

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
    data class Track(val key: String, val inner: ColorDef) : ColorDef

    companion object {
        val WHITE: ColorDef = Constant(-1)
    }
}

data class GradientKey(val t: Float, val argb: Int)

enum class ParamKind { FLOAT, COLOR }

data class ParamDef(val name: String, val kind: ParamKind, val value: Float = 0f, val color: Int = -1)

data class BurstDef(val time: Float, val count: ScalarDef, val cycles: Int = 1, val interval: Float = 0f, val chance: Float = 1f)

data class SpawnDef(
    val rate: ScalarDef? = null,
    val bursts: List<BurstDef> = emptyList(),
    val rateOverDistance: ScalarDef? = null,
    val self: Boolean = false,
)

enum class SubTrigger(val id: String) {
    BIRTH("birth"),
    DEATH("death"),
    COLLISION("collision"),
    OVER_TIME("over_time"),
    OVER_DISTANCE("over_distance");

    val continuous: Boolean get() = this == OVER_TIME || this == OVER_DISTANCE

    companion object {
        fun of(id: String?): SubTrigger? = entries.firstOrNull { it.id == id }
    }
}

enum class SubOrient(val id: String) {
    WORLD("world"),
    VELOCITY("velocity"),
    REVERSE("reverse");

    companion object {
        fun of(id: String?): SubOrient = entries.firstOrNull { it.id == id } ?: WORLD
    }
}

data class SubInheritDef(
    val velocity: Float = 0f,
    val color: Float = 0f,
    val size: Float = 0f,
    val alpha: Float = 0f,
    val rotation: Float = 0f,
    val lifetime: Float = 0f,
) {
    val any: Boolean get() = velocity != 0f || color != 0f || size != 0f || alpha != 0f || rotation != 0f || lifetime != 0f
}

data class SubEmitterDef(
    val on: SubTrigger,
    val emitter: String? = null,
    val effect: ResourceLocation? = null,
    val count: ScalarDef = ScalarDef.Constant(1f),
    val chance: Float = 1f,
    val limit: Int = 4096,
    val maxPerParent: Int = 64,
    val spacing: Float = 0f,
    val orient: SubOrient = SubOrient.WORLD,
    val inherit: SubInheritDef = SubInheritDef(),
    val enabled: Boolean = true,
)

enum class StopMode { FINISH, CLEAR }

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
    val delayMax: Float = delay,
    val duration: Float = 1f,
    val loop: Boolean = false,
    val loopCount: Int = 0,
    val loopDelay: ScalarDef? = null,
    val prewarm: Float = 0f,
    val onStop: StopMode = StopMode.FINISH,
    val subEmitters: List<SubEmitterDef> = emptyList(),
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
    val cullDistance: Float = 96f,
    val lod: List<LodLevel> = emptyList(),
    val priority: VfxPriority = VfxPriority.NORMAL,
    val simulate: SimulateMode = SimulateMode.NEAR,
    val maxParticles: Int = 4000,
    val timeline: TimelineDef = TimelineDef.EMPTY,
    val nodes: List<NodeDef> = emptyList(),
)
