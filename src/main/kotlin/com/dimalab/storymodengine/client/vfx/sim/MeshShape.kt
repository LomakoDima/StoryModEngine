package com.dimalab.storymodengine.client.vfx.sim

import com.dimalab.storymodengine.client.model.CpuSkinner
import com.dimalab.storymodengine.client.model.ModelInstance
import com.dimalab.storymodengine.client.model.ModelPoses
import com.dimalab.storymodengine.client.vfx.compile.EmitterCompileContext
import com.dimalab.storymodengine.client.vfx.definition.ShapeDef
import com.dimalab.storymodengine.client.vfx.ir.EvalContext
import com.dimalab.storymodengine.common.logging.EngineLog
import com.dimalab.storymodengine.common.model.ModelDefinition
import com.dimalab.storymodengine.common.model.Primitive
import com.dimalab.storymodengine.common.model.Skin
import com.dimalab.storymodengine.common.model.physics.ModelPhysics
import org.joml.Matrix4f
import org.joml.Vector3d
import org.joml.Vector3f
import java.util.IdentityHashMap
import java.util.SplittableRandom
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class MeshTriangles(definition: ModelDefinition, filter: Set<String>) {

    val nodes: IntArray
    val primitives: Array<Primitive>
    val v0: IntArray
    val v1: IntArray
    val v2: IntArray
    val cdf: FloatArray

    init {
        val nodeList = ArrayList<Int>()
        val primList = ArrayList<Primitive>()
        val a = ArrayList<Int>()
        val b = ArrayList<Int>()
        val c = ArrayList<Int>()
        val areas = ArrayList<Float>()
        for (node in definition.allNodes()) {
            val mesh = node.mesh() ?: continue
            if (filter.isNotEmpty() && !filter.contains(node.name())) continue
            for (primitive in mesh.primitives()) {
                val positions = primitive.vertices().positions()
                val indices = primitive.indices()
                val count = if (indices.isNotEmpty()) indices.size / 3 else primitive.vertices().vertexCount() / 3
                var step = 1
                if (count > MAX_TRIANGLES) step = count / MAX_TRIANGLES + 1
                var t = 0
                while (t < count) {
                    val i0 = if (indices.isNotEmpty()) indices[t * 3] else t * 3
                    val i1 = if (indices.isNotEmpty()) indices[t * 3 + 1] else t * 3 + 1
                    val i2 = if (indices.isNotEmpty()) indices[t * 3 + 2] else t * 3 + 2
                    if (i0 * 3 + 2 < positions.size && i1 * 3 + 2 < positions.size && i2 * 3 + 2 < positions.size) {
                        nodeList += node.index()
                        primList += primitive
                        a += i0
                        b += i1
                        c += i2
                        areas += area(positions, i0, i1, i2)
                    }
                    t += step
                }
            }
        }
        nodes = nodeList.toIntArray()
        primitives = primList.toTypedArray()
        v0 = a.toIntArray()
        v1 = b.toIntArray()
        v2 = c.toIntArray()
        cdf = FloatArray(areas.size)
        var total = 0f
        for (i in areas.indices) {
            total += areas[i].coerceAtLeast(1e-9f)
            cdf[i] = total
        }
        if (total > 0f) for (i in cdf.indices) cdf[i] /= total
    }

    val size: Int get() = nodes.size

    fun pick(u: Float): Int {
        var lo = 0
        var hi = cdf.size - 1
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (u <= cdf[mid]) hi = mid else lo = mid + 1
        }
        return lo
    }

    private fun area(positions: FloatArray, i0: Int, i1: Int, i2: Int): Float {
        val ax = positions[i1 * 3] - positions[i0 * 3]
        val ay = positions[i1 * 3 + 1] - positions[i0 * 3 + 1]
        val az = positions[i1 * 3 + 2] - positions[i0 * 3 + 2]
        val bx = positions[i2 * 3] - positions[i0 * 3]
        val by = positions[i2 * 3 + 1] - positions[i0 * 3 + 1]
        val bz = positions[i2 * 3 + 2] - positions[i0 * 3 + 2]
        val cx = ay * bz - az * by
        val cy = az * bx - ax * bz
        val cz = ax * by - ay * bx
        return 0.5f * sqrt(cx * cx + cy * cy + cz * cz)
    }

    companion object {
        private const val MAX_TRIANGLES = 6000
        private val CACHE = IdentityHashMap<ModelDefinition, MutableMap<Set<String>, MeshTriangles>>()

        fun of(definition: ModelDefinition, filter: Set<String>): MeshTriangles =
            CACHE.getOrPut(definition) { HashMap() }.getOrPut(filter) { MeshTriangles(definition, filter) }

        fun clear() {
            CACHE.clear()
        }
    }
}

class MeshShape(private val def: ShapeDef, ctx: EmitterCompileContext) : SpawnShape {

    private val attached = !def.source.equals("model", true) && def.model.isEmpty()
    private val modelName = def.model
    private val filter = def.nodes.toSet()
    private val vertexMode = def.edges.equals("vertices", true)
    private val scale = ctx.scalar(def.radius)

    private val bind = Vector3f()
    private val pa = Vector3f()
    private val pb = Vector3f()
    private val pc = Vector3f()
    private val scratch = Vector3f()
    private val world = Vector3d()
    private val skinCache = IdentityHashMap<Skin, Array<Matrix4f>>()
    private var skinInstance: ModelInstance? = null
    private var skinRevision = -1L
    private var stamp = 0L
    private var staticInstance: ModelInstance? = null
    private var warned = false

    override fun sample(rng: SplittableRandom, ctx: EvalContext, position: FloatArray, direction: FloatArray) {
        position[0] = 0f
        position[1] = 0f
        position[2] = 0f
        direction[0] = 0f
        direction[1] = 1f
        direction[2] = 0f
        val effect = ctx.owner as? EffectInstance ?: return
        val instance: ModelInstance
        val entry: ModelPoses.Entry?
        if (attached) {
            val attachTarget = effect.attach as? AttachTarget.ToEntity
            if (attachTarget == null) {
                warnOnce("the effect is not attached to an entity")
                return
            }
            entry = ModelPoses.entry(attachTarget.entityId) ?: return
            instance = entry.instance() ?: return
        } else {
            entry = null
            instance = staticModel() ?: return
        }
        stamp = entry?.revision() ?: 0L
        val triangles = MeshTriangles.of(instance.definition(), filter)
        if (triangles.size == 0) {
            warnOnce("the model has no triangles to sample")
            return
        }
        val index = triangles.pick(rng.nextDouble().toFloat())
        val node = instance.nodesByIndex()[triangles.nodes[index]] ?: return
        val primitive = triangles.primitives[index]
        posed(instance, node, primitive, triangles.v0[index], pa)
        posed(instance, node, primitive, triangles.v1[index], pb)
        posed(instance, node, primitive, triangles.v2[index], pc)
        var r1 = rng.nextDouble().toFloat()
        var r2 = rng.nextDouble().toFloat()
        if (vertexMode) {
            when (rng.nextInt(3)) {
                0 -> { r1 = 0f; r2 = 0f }
                1 -> { r1 = 1f; r2 = 0f }
                else -> { r1 = 0f; r2 = 1f }
            }
        } else if (r1 + r2 > 1f) {
            r1 = 1f - r1
            r2 = 1f - r2
        }
        scratch.set(pa).add((pb.x - pa.x) * r1 + (pc.x - pa.x) * r2, (pb.y - pa.y) * r1 + (pc.y - pa.y) * r2, (pb.z - pa.z) * r1 + (pc.z - pa.z) * r2)
        val nx = (pb.y - pa.y) * (pc.z - pa.z) - (pb.z - pa.z) * (pc.y - pa.y)
        val ny = (pb.z - pa.z) * (pc.x - pa.x) - (pb.x - pa.x) * (pc.z - pa.z)
        val nz = (pb.x - pa.x) * (pc.y - pa.y) - (pb.y - pa.y) * (pc.x - pa.x)
        val length = sqrt(nx * nx + ny * ny + nz * nz)
        val factor = scale.eval(ctx, rng).let { if (it == 0f) 1f else it }
        if (entry != null) {
            entry.toWorld(scratch, world)
            var dx = (world.x - effect.posX).toFloat()
            val dy = (world.y - effect.posY).toFloat()
            var dz = (world.z - effect.posZ).toFloat()
            val yaw = effect.yawRadians
            if (yaw != 0f) {
                val c = cos(yaw)
                val s = sin(yaw)
                val rx = dx * c - dz * s
                val rz = dx * s + dz * c
                dx = rx
                dz = rz
            }
            position[0] = dx * factor
            position[1] = dy * factor
            position[2] = dz * factor
            if (length > 1e-6f) {
                scratch.set(nx / length, ny / length, nz / length)
                entry.relative().transformDirection(scratch)
                direction[0] = scratch.x
                direction[1] = scratch.y
                direction[2] = scratch.z
            }
        } else {
            position[0] = scratch.x * factor
            position[1] = scratch.y * factor
            position[2] = scratch.z * factor
            if (length > 1e-6f) {
                direction[0] = nx / length
                direction[1] = ny / length
                direction[2] = nz / length
            }
        }
    }

    private fun posed(instance: ModelInstance, node: com.dimalab.storymodengine.client.model.RuntimeNode, primitive: Primitive, vertex: Int, out: Vector3f) {
        val positions = primitive.vertices().positions()
        bind.set(positions[vertex * 3], positions[vertex * 3 + 1], positions[vertex * 3 + 2])
        val skin = node.definition().skin()
        if (skin != null && primitive.vertices().hasSkin()) {
            val matrices = skinMatrices(instance, skin)
            CpuSkinner.skinPosition(matrices, bind, primitive.vertices().joints(), primitive.vertices().weights(), vertex, out, scratch)
        } else {
            node.globalMatrix().transformPosition(bind, out)
        }
    }

    private fun skinMatrices(instance: ModelInstance, skin: Skin): Array<Matrix4f> {
        if (instance !== skinInstance || stamp != skinRevision) {
            skinCache.clear()
            skinInstance = instance
            skinRevision = stamp
        }
        return skinCache.getOrPut(skin) { CpuSkinner.computeSkinMatrices(skin, instance.nodesByIndex(), null) }
    }

    private fun staticModel(): ModelInstance? {
        staticInstance?.let { return it }
        val definition: ModelDefinition? = ModelPhysics.resolve(modelName)
        if (definition == null) {
            warnOnce("unknown model '$modelName'")
            return null
        }
        val instance = ModelInstance(definition)
        instance.pose()
        staticInstance = instance
        return instance
    }

    private fun warnOnce(message: String) {
        if (!warned) {
            warned = true
            EngineLog.channel("Vfx").warn("mesh shape: {}", message)
        }
    }

    companion object {
        fun register() {
            VfxShapes.register(ShapeType("mesh", { 2f }) { def, ctx -> MeshShape(def, ctx) })
        }
    }
}
