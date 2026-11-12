package com.dimalab.storymodengine.client.vfx.sim

import com.dimalab.storymodengine.client.vfx.compile.EmitterCompileContext
import com.dimalab.storymodengine.client.vfx.definition.ShapeDef
import com.dimalab.storymodengine.client.vfx.ir.EvalContext
import com.dimalab.storymodengine.client.vfx.ir.ScalarIR
import org.joml.Quaternionf
import org.joml.Vector3f
import java.util.SplittableRandom
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

fun interface SpawnShape {
    fun sample(rng: SplittableRandom, ctx: EvalContext, position: FloatArray, direction: FloatArray)
}

class ShapeType(val name: String, val extent: (ShapeDef) -> Float, val compile: (ShapeDef, EmitterCompileContext) -> SpawnShape)

object VfxShapes {

    private val types = LinkedHashMap<String, ShapeType>()

    fun register(type: ShapeType) {
        types[type.name] = type
    }

    fun get(name: String): ShapeType? = types[name]

    fun names(): Collection<String> = types.keys

    init {
        register(ShapeType("point", { 0f }) { _, _ ->
            SpawnShape { rng, _, p, d ->
                p[0] = 0f; p[1] = 0f; p[2] = 0f
                EmitterInstance.randomUnit(rng, d)
            }
        })
        register(ShapeType("box", { maxOf(it.size.x.const(), it.size.y.const(), it.size.z.const()) }) { def, ctx ->
            val size = ctx.vector(def.size)
            val half = FloatArray(3)
            SpawnShape { rng, eval, p, d ->
                size.eval(eval, rng, half)
                if (def.surface) {
                    val face = (rng.nextDouble() * 6).toInt()
                    for (k in 0 until 3) p[k] = (rng.nextDouble().toFloat() - 0.5f) * half[k]
                    val axis = face / 2
                    val sign = if (face % 2 == 0) 1f else -1f
                    p[axis] = sign * half[axis] * 0.5f
                    d[0] = 0f; d[1] = 0f; d[2] = 0f
                    d[axis] = sign
                } else {
                    for (k in 0 until 3) p[k] = (rng.nextDouble().toFloat() - 0.5f) * half[k]
                    EmitterInstance.randomUnit(rng, d)
                }
            }
        })
        register(ShapeType("box_edges", { maxOf(it.size.x.const(), it.size.y.const(), it.size.z.const()) }) { def, ctx ->
            val size = ctx.vector(def.size)
            val extents = FloatArray(3)
            val axes = when (def.edges.lowercase()) {
                "all" -> intArrayOf(0, 1, 2)
                "horizontal", "top", "bottom" -> intArrayOf(0, 2)
                "vertical" -> intArrayOf(1)
                else -> ctx.fail("shape.edges", "unknown edges '${def.edges}', expected all, horizontal, vertical, top or bottom")
            }
            val onlyTop = def.edges.equals("top", true)
            val onlyBottom = def.edges.equals("bottom", true)
            val lengths = FloatArray(axes.size)
            SpawnShape { rng, eval, p, d ->
                size.eval(eval, rng, extents)
                val hx = extents[0] * 0.5f
                val hy = extents[1] * 0.5f
                val hz = extents[2] * 0.5f
                var total = 0f
                for (k in axes.indices) {
                    lengths[k] = extents[axes[k]].coerceAtLeast(0f)
                    total += lengths[k]
                }
                var pick = rng.nextDouble().toFloat() * (if (total > 0f) total else 1f)
                var axis = axes[0]
                for (k in axes.indices) {
                    if (pick <= lengths[k] || k == axes.lastIndex) {
                        axis = axes[k]
                        break
                    }
                    pick -= lengths[k]
                }
                val sa = if (rng.nextBoolean()) 1f else -1f
                val sb = when {
                    onlyTop -> 1f
                    onlyBottom -> -1f
                    rng.nextBoolean() -> 1f
                    else -> -1f
                }
                val t = rng.nextDouble().toFloat() * 2f - 1f
                when (axis) {
                    0 -> { p[0] = t * hx; p[1] = sb * hy; p[2] = sa * hz }
                    1 -> { p[0] = sa * hx; p[1] = t * hy; p[2] = sb * hz }
                    else -> { p[0] = sa * hx; p[1] = sb * hy; p[2] = t * hz }
                }
                val len = sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2])
                if (len > 1e-5f) {
                    d[0] = p[0] / len; d[1] = p[1] / len; d[2] = p[2] / len
                } else {
                    d[0] = 0f; d[1] = 1f; d[2] = 0f
                }
            }
        })
        register(ShapeType("box_corners", { maxOf(it.size.x.const(), it.size.y.const(), it.size.z.const()) }) { def, ctx ->
            val size = ctx.vector(def.size)
            val extents = FloatArray(3)
            SpawnShape { rng, eval, p, d ->
                size.eval(eval, rng, extents)
                p[0] = (if (rng.nextBoolean()) 0.5f else -0.5f) * extents[0]
                p[1] = (if (rng.nextBoolean()) 0.5f else -0.5f) * extents[1]
                p[2] = (if (rng.nextBoolean()) 0.5f else -0.5f) * extents[2]
                val len = sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2]).coerceAtLeast(1e-5f)
                d[0] = p[0] / len; d[1] = p[1] / len; d[2] = p[2] / len
            }
        })
        register(
            ShapeType("points", { def ->
                var extent = 0f
                var index = 0
                while (index + 2 < def.points.size) {
                    val x = def.points[index]
                    val y = def.points[index + 1]
                    val z = def.points[index + 2]
                    extent = maxOf(extent, sqrt(x * x + y * y + z * z))
                    index += 3
                }
                extent * def.radius.const().coerceAtLeast(1f)
            }) { def, ctx ->
                val data = def.points
                val count = data.size / 3
                val scale = ctx.scalar(def.radius)
                val jitter = def.innerRadius
                SpawnShape { rng, eval, p, d ->
                    if (count == 0) {
                        p[0] = 0f; p[1] = 0f; p[2] = 0f
                        d[0] = 0f; d[1] = 1f; d[2] = 0f
                    } else {
                        val base = rng.nextInt(count) * 3
                        val factor = scale.eval(eval, rng).let { if (it == 0f) 1f else it }
                        p[0] = data[base] * factor + ((rng.nextDouble() * 2.0 - 1.0).toFloat()) * jitter
                        p[1] = data[base + 1] * factor + ((rng.nextDouble() * 2.0 - 1.0).toFloat()) * jitter
                        p[2] = data[base + 2] * factor + ((rng.nextDouble() * 2.0 - 1.0).toFloat()) * jitter
                        val len = sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2])
                        if (len > 1e-4f) {
                            d[0] = p[0] / len; d[1] = p[1] / len; d[2] = p[2] / len
                        } else {
                            d[0] = 0f; d[1] = 1f; d[2] = 0f
                        }
                    }
                }
            },
        )
        register(ShapeType("lightning", { it.length }) { def, ctx -> LightningShape(def, ctx) })
        MeshShape.register()
        register(ShapeType("sphere", { it.radius.const() }) { def, ctx ->
            val radius = ctx.scalar(def.radius)
            SpawnShape { rng, eval, p, d ->
                EmitterInstance.randomUnit(rng, d)
                val r = radius.eval(eval, rng)
                val t = if (def.surface) 1.0 else Math.cbrt(lerp(def.innerRadius.toDouble() / maxOf(r, 1e-4f), 1.0, rng.nextDouble()))
                val distance = (r * t).toFloat()
                p[0] = d[0] * distance; p[1] = d[1] * distance; p[2] = d[2] * distance
            }
        })
        register(ShapeType("hemisphere", { it.radius.const() }) { def, ctx ->
            val radius = ctx.scalar(def.radius)
            SpawnShape { rng, eval, p, d ->
                EmitterInstance.randomUnit(rng, d)
                if (d[1] < 0f) d[1] = -d[1]
                val r = radius.eval(eval, rng)
                val t = if (def.surface) 1.0 else Math.cbrt(rng.nextDouble())
                val distance = (r * t).toFloat()
                p[0] = d[0] * distance; p[1] = d[1] * distance; p[2] = d[2] * distance
            }
        })
        register(ShapeType("circle", { it.radius.const() }) { def, ctx ->
            val radius = ctx.scalar(def.radius)
            SpawnShape { rng, eval, p, d ->
                val angle = rng.nextDouble() * Math.PI * 2.0
                val r = radius.eval(eval, rng)
                val inner = (def.innerRadius / maxOf(r, 1e-4f)).coerceIn(0f, 1f)
                val t = if (def.surface) 1.0 else sqrt(lerp((inner * inner).toDouble(), 1.0, rng.nextDouble()))
                val c = cos(angle).toFloat()
                val s = sin(angle).toFloat()
                p[0] = c * r * t.toFloat(); p[1] = 0f; p[2] = s * r * t.toFloat()
                d[0] = c; d[1] = 0f; d[2] = s
            }
        })
        register(ShapeType("sector", { it.radius.const() }) { def, ctx ->
            val radius = ctx.scalar(def.radius)
            val half = Math.toRadians(def.angle.toDouble().coerceIn(1.0, 360.0) / 2.0)
            SpawnShape { rng, eval, p, d ->
                val r = radius.eval(eval, rng)
                val inner = def.innerRadius.coerceIn(0f, r)
                val theta: Double
                val distance: Double
                if (def.surface) {
                    val side = (r - inner).toDouble()
                    val arc = 2.0 * half * r
                    val perimeter = side * 2.0 + arc
                    val pick = rng.nextDouble() * perimeter
                    when {
                        perimeter <= 1.0e-6 -> {
                            theta = 0.0
                            distance = r.toDouble()
                        }
                        pick < side -> {
                            theta = -half
                            distance = inner + pick
                        }
                        pick < side * 2.0 -> {
                            theta = half
                            distance = inner + (pick - side)
                        }
                        else -> {
                            theta = -half + (pick - side * 2.0) / arc * half * 2.0
                            distance = r.toDouble()
                        }
                    }
                } else {
                    theta = (rng.nextDouble() * 2.0 - 1.0) * half
                    distance = sqrt(lerp((inner * inner).toDouble(), (r * r).toDouble(), rng.nextDouble()))
                }
                val s = sin(theta).toFloat()
                val c = cos(theta).toFloat()
                p[0] = s * distance.toFloat(); p[1] = 0f; p[2] = c * distance.toFloat()
                d[0] = s; d[1] = 0f; d[2] = c
            }
        })
        register(ShapeType("cone", { maxOf(it.radius.const(), it.length) }) { def, ctx ->
            val radius = ctx.scalar(def.radius)
            val spread = tan(Math.toRadians(def.angle.toDouble().coerceIn(0.0, 89.0))).toFloat()
            SpawnShape { rng, eval, p, d ->
                val angle = rng.nextDouble() * Math.PI * 2.0
                val r = radius.eval(eval, rng)
                val t = if (def.surface) 1f else sqrt(rng.nextDouble()).toFloat()
                val c = cos(angle).toFloat()
                val s = sin(angle).toFloat()
                val along = if (def.length > 0f) rng.nextDouble().toFloat() * def.length else 0f
                val ring = r * t + along * spread
                p[0] = c * ring; p[1] = along; p[2] = s * ring
                val dx = c * spread * t
                val dz = s * spread * t
                val len = sqrt(dx * dx + 1f + dz * dz)
                d[0] = dx / len; d[1] = 1f / len; d[2] = dz / len
            }
        })
    }

    fun compile(def: ShapeDef, ctx: EmitterCompileContext): SpawnShape {
        val type = get(def.type) ?: ctx.fail("shape.type", "unknown shape '${def.type}', known: ${names().joinToString()}")
        val base = type.compile(def, ctx)
        val offset = ctx.vector(def.offset)
        val pitchIr = ctx.scalar(def.pitch)
        val yawIr = ctx.scalar(def.yaw)
        val staticRotation = pitchIr is ScalarIR.Const && yawIr is ScalarIR.Const
        val rotated = !(staticRotation && (pitchIr as ScalarIR.Const).value == 0f && (yawIr as ScalarIR.Const).value == 0f)
        val offsetConstant = def.offset == com.dimalab.storymodengine.client.vfx.definition.VectorDef.ZERO
        if (!rotated && offsetConstant) return base
        val rotation = Quaternionf()
        if (staticRotation) {
            rotation.rotateY(Math.toRadians(-(yawIr as ScalarIR.Const).value.toDouble()).toFloat())
                .rotateX(Math.toRadians((pitchIr as ScalarIR.Const).value.toDouble()).toFloat())
        }
        val scratch = Vector3f()
        val shift = FloatArray(3)
        return SpawnShape { rng, eval, p, d ->
            base.sample(rng, eval, p, d)
            if (rotated) {
                if (!staticRotation) {
                    rotation.identity()
                        .rotateY(Math.toRadians(-yawIr.eval(eval, rng).toDouble()).toFloat())
                        .rotateX(Math.toRadians(pitchIr.eval(eval, rng).toDouble()).toFloat())
                }
                scratch.set(p[0], p[1], p[2]).rotate(rotation)
                p[0] = scratch.x; p[1] = scratch.y; p[2] = scratch.z
                scratch.set(d[0], d[1], d[2]).rotate(rotation)
                d[0] = scratch.x; d[1] = scratch.y; d[2] = scratch.z
            }
            if (!offsetConstant) {
                offset.eval(eval, rng, shift)
                p[0] += shift[0]; p[1] += shift[1]; p[2] += shift[2]
            }
        }
    }

    fun extent(def: ShapeDef): Float = get(def.type)?.extent?.invoke(def) ?: 0f

    private fun lerp(a: Double, b: Double, t: Double) = a + (b - a) * t
}

private fun com.dimalab.storymodengine.client.vfx.definition.ScalarDef.const(): Float = when (this) {
    is com.dimalab.storymodengine.client.vfx.definition.ScalarDef.Constant -> value
    is com.dimalab.storymodengine.client.vfx.definition.ScalarDef.Range -> maxOf(min, max)
    is com.dimalab.storymodengine.client.vfx.definition.ScalarDef.Track -> inner.const()
    else -> 1f
}
