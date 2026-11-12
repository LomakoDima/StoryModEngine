package com.dimalab.storymodengine.client.editor.assetedit.vfx

import com.dimalab.storymodengine.client.editor.gizmo.GizmoColors
import com.dimalab.storymodengine.client.editor.gizmo.GizmoHandleId
import com.dimalab.storymodengine.client.vfx.definition.VfxNodeKind
import com.dimalab.storymodengine.client.vfx.definition.VfxNodes
import com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind
import com.dimalab.storymodengine.client.vfx.ir.CompiledEffect
import com.google.gson.JsonObject
import net.minecraft.world.phys.Vec3
import org.joml.Matrix3f
import org.joml.Quaternionf
import org.joml.Vector3f
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2

class VfxVectorRef(
    private val parent: JsonObject,
    private val section: String?,
    private val key: String,
    private val fallback: FloatArray,
) {

    private fun owner(): JsonObject? = if (section == null) parent else VfxTree.objOrNull(parent, section)

    private fun owner(create: Boolean): JsonObject =
        if (section == null) parent else if (create) VfxTree.obj(parent, section) else parent

    val locked: Boolean
        get() {
            val owner = owner() ?: return false
            val value = owner.get(key) ?: return false
            if (value.isJsonArray) {
                val array = value.asJsonArray
                for (index in 0 until array.size()) {
                    val item = array.get(index)
                    if (!item.isJsonPrimitive || !item.asJsonPrimitive.isNumber) return true
                }
                return false
            }
            return !(value.isJsonPrimitive && value.asJsonPrimitive.isNumber)
        }

    fun read(): FloatArray {
        val owner = owner() ?: return fallback.copyOf()
        return VfxTree.vector(owner, key, fallback.copyOf())
    }

    fun write(values: FloatArray) {
        if (locked) return
        VfxTree.putVector(owner(create = true), key, values)
    }
}

open class VfxScalarRef(
    private val owner: JsonObject,
    private val key: String,
    private val component: Int,
    private val fallback: Double,
    private val factor: Double,
    private val minimum: Double,
) {

    val locked: Boolean
        get() {
            val value = owner.get(key) ?: return false
            if (component >= 0) {
                if (!value.isJsonArray) return !(value.isJsonPrimitive && value.asJsonPrimitive.isNumber)
                val array = value.asJsonArray
                if (array.size() == 0) return false
                val item = array.get(component.coerceIn(0, array.size() - 1))
                return item == null || !item.isJsonPrimitive || !item.asJsonPrimitive.isNumber
            }
            return !(value.isJsonPrimitive && value.asJsonPrimitive.isNumber)
        }

    fun value(): Double {
        if (component < 0) return VfxTree.number(owner, key, fallback)
        val fill = fallback.toFloat()
        val vector = VfxTree.vector(owner, key, floatArrayOf(fill, fill, fill))
        return vector[component.coerceIn(0, 2)].toDouble()
    }

    open fun distance(): Double = value() * factor

    open fun writeDistance(distance: Double) {
        if (locked) return
        val next = (distance / factor).coerceAtLeast(minimum)
        if (component < 0) {
            VfxTree.putNumber(owner, key, next)
            return
        }
        val fill = fallback.toFloat()
        val vector = VfxTree.vector(owner, key, floatArrayOf(fill, fill, fill))
        vector[component.coerceIn(0, 2)] = next.toFloat()
        VfxTree.putVector(owner, key, vector)
    }
}

class VfxConeAngleRef(private val shape: JsonObject) : VfxScalarRef(shape, "angle", -1, 25.0, 1.0, 0.0) {

    override fun distance(): Double = VfxShapeWire.coneTopRadius(shape).toDouble()

    override fun writeDistance(distance: Double) {
        if (locked) return
        val radius = VfxTree.number(shape, "radius", 0.5)
        val height = VfxShapeWire.coneHeight(shape).toDouble()
        val spread = ((distance - radius) / height).coerceAtLeast(0.0)
        VfxTree.putNumber(shape, "angle", Math.toDegrees(kotlin.math.atan(spread)).coerceIn(0.0, 89.0))
    }
}

class VfxScalarHandle(
    val id: GizmoHandleId,
    val axis: Vec3,
    val ref: VfxScalarRef,
    val title: String,
    val origin: FloatArray = floatArrayOf(0f, 0f, 0f),
    tint: Int = 0,
) {
    val color: Int = if (tint != 0) tint else when (id) {
        GizmoHandleId.DISTANCE_Y -> GizmoColors.AXIS_Y
        GizmoHandleId.DISTANCE_Z -> GizmoColors.AXIS_Z
        else -> GizmoColors.AXIS_X
    }
}

class VfxGizmoTarget(
    val title: String,
    val nodeIndex: Int,
    val transformOwnFrame: Boolean,
    val position: VfxVectorRef?,
    val rotation: VfxVectorRef?,
    val scale: VfxVectorRef?,
    private val nodeJson: JsonObject?,
    val scalars: List<VfxScalarHandle>,
    val shape: JsonObject?,
    val emitter: JsonObject? = null,
) {
    fun transformJson(): JsonObject? = nodeJson?.let { VfxTree.objOrNull(it, "transform") }

    fun scalarRotation(): Quaternionf = if (shape != null) VfxShapeWire.rotation(shape) else Quaternionf()

    fun scalarBase(): FloatArray = when {
        shape != null -> VfxShapeWire.offset(shape)
        transformOwnFrame -> position?.read() ?: floatArrayOf(0f, 0f, 0f)
        else -> floatArrayOf(0f, 0f, 0f)
    }
}

object VfxGizmoTargets {

    private val AXIS_X = Vec3(1.0, 0.0, 0.0)
    private val AXIS_Y = Vec3(0.0, 1.0, 0.0)
    private val AXIS_Z = Vec3(0.0, 0.0, 1.0)

    fun resolve(root: JsonObject, effect: CompiledEffect?, selectedObject: String, selectedNode: String?): VfxGizmoTarget? {
        val shape = shapeNode(root, selectedNode)
        if (shape != null) {
            val owner = shape.first
            return VfxGizmoTarget(
                title = "Форма · " + VfxTree.name(owner),
                nodeIndex = compiledIndex(root, effect, owner),
                transformOwnFrame = true,
                position = VfxVectorRef(shape.second, null, "offset", floatArrayOf(0f, 0f, 0f)),
                rotation = null,
                scale = null,
                nodeJson = null,
                scalars = shapeScalars(shape.second),
                shape = shape.second,
                emitter = owner,
            )
        }
        val row = VfxObjectTree.rows(root).firstOrNull { it.path == selectedObject }
        if (row != null) {
            if (!row.kind.spatial) return null
            val index = effect?.nodes?.firstOrNull { it.path == row.path }?.index ?: -1
            return nodeTarget(row.json, row.name, row.kind, index)
        }
        val emitter = selectedNode?.let { VfxNodes.emitterOf(it) } ?: return null
        val json = VfxNodes.emitterObjects(root).firstOrNull { VfxTree.name(it) == emitter } ?: return null
        return nodeTarget(json, emitter, VfxObjectKind.EMITTER, compiledIndex(root, effect, json))
    }

    private fun nodeTarget(json: JsonObject, name: String, kind: VfxObjectKind, index: Int): VfxGizmoTarget {
        val shape = if (kind == VfxObjectKind.EMITTER) VfxTree.objOrNull(json, "shape") else null
        return VfxGizmoTarget(
            title = name + " · " + kind.title,
            nodeIndex = index,
            transformOwnFrame = false,
            position = VfxVectorRef(json, "transform", "position", floatArrayOf(0f, 0f, 0f)),
            rotation = VfxVectorRef(json, "transform", "rotation", floatArrayOf(0f, 0f, 0f)),
            scale = VfxVectorRef(json, "transform", "scale", floatArrayOf(1f, 1f, 1f)),
            nodeJson = json,
            scalars = if (shape != null) shapeScalars(shape) else nodeScalars(json, kind),
            shape = shape,
            emitter = if (kind == VfxObjectKind.EMITTER) json else null,
        )
    }

    fun emitterTarget(root: JsonObject, effect: CompiledEffect?, json: JsonObject): VfxGizmoTarget =
        nodeTarget(json, VfxTree.name(json), VfxObjectKind.EMITTER, compiledIndex(root, effect, json))

    private fun shapeNode(root: JsonObject, selectedNode: String?): Pair<JsonObject, JsonObject>? {
        val id = selectedNode ?: return null
        val node = VfxNodes.find(root, id) ?: return null
        if (node.kind != VfxNodeKind.SHAPE) return null
        val emitter = VfxNodes.emitterOf(id) ?: return null
        val owner = VfxNodes.emitterObjects(root).firstOrNull { VfxTree.name(it) == emitter } ?: return null
        return owner to node.json
    }

    private fun compiledIndex(root: JsonObject, effect: CompiledEffect?, emitter: JsonObject): Int {
        val nodes = effect?.nodes ?: return -1
        val row = VfxObjectTree.rows(root).firstOrNull { it.json === emitter }
        if (row != null) {
            nodes.firstOrNull { it.path == row.path }?.let { return it.index }
        }
        val name = VfxTree.name(emitter)
        return nodes.firstOrNull { it.kind == VfxObjectKind.EMITTER && it.name == name }?.index ?: -1
    }

    private fun nodeScalars(json: JsonObject, kind: VfxObjectKind): List<VfxScalarHandle> = when (kind) {
        VfxObjectKind.SPHERE -> listOf(radius(json, 1.0))
        VfxObjectKind.CYLINDER -> listOf(
            radius(json, 1.0),
            VfxScalarHandle(GizmoHandleId.DISTANCE_Y, AXIS_Y, VfxScalarRef(json, "height", -1, 2.0, 0.5, 0.01), "Высота"),
        )
        VfxObjectKind.PLANE -> listOf(
            size(json, 0, GizmoHandleId.DISTANCE_X, AXIS_X, "Ширина"),
            size(json, 1, GizmoHandleId.DISTANCE_Y, AXIS_Y, "Высота"),
        )
        VfxObjectKind.CUBE -> listOf(
            size(json, 0, GizmoHandleId.DISTANCE_X, AXIS_X, "Размер X"),
            size(json, 1, GizmoHandleId.DISTANCE_Y, AXIS_Y, "Размер Y"),
            size(json, 2, GizmoHandleId.DISTANCE_Z, AXIS_Z, "Размер Z"),
        )
        VfxObjectKind.BEAM -> listOf(
            VfxScalarHandle(GizmoHandleId.DISTANCE_X, AXIS_X, VfxScalarRef(json, "target", 0, 0.0, 1.0, -4096.0), "Цель X"),
            VfxScalarHandle(GizmoHandleId.DISTANCE_Y, AXIS_Y, VfxScalarRef(json, "target", 1, 4.0, 1.0, -4096.0), "Цель Y"),
            VfxScalarHandle(GizmoHandleId.DISTANCE_Z, AXIS_Z, VfxScalarRef(json, "target", 2, 0.0, 1.0, -4096.0), "Цель Z"),
        )
        VfxObjectKind.TRAIL -> listOf(
            VfxScalarHandle(GizmoHandleId.DISTANCE_X, AXIS_X, VfxScalarRef(json, "width", -1, 0.4, 1.0, 0.01), "Ширина"),
        )
        else -> emptyList()
    }

    private fun shapeScalars(shape: JsonObject): List<VfxScalarHandle> {
        val type = VfxTree.string(shape, "type", "point")
        val fields = VfxFieldSchema.shape(type)?.fields?.map { it.key }?.toHashSet() ?: return emptyList()
        val out = ArrayList<VfxScalarHandle>()
        if (fields.contains("radius")) out += radius(shape, if (type == "cone") 0.5 else 1.0)
        if (fields.contains("size")) {
            out += size(shape, 0, GizmoHandleId.DISTANCE_X, AXIS_X, "Размер X")
            out += size(shape, 1, GizmoHandleId.DISTANCE_Y, AXIS_Y, "Размер Y")
            out += size(shape, 2, GizmoHandleId.DISTANCE_Z, AXIS_Z, "Размер Z")
        }
        if (fields.contains("length")) {
            out += VfxScalarHandle(GizmoHandleId.DISTANCE_Y, AXIS_Y, VfxScalarRef(shape, "length", -1, 1.0, 1.0, 0.0), "Длина")
        }
        if (type == "cone" && fields.contains("angle")) {
            out += VfxScalarHandle(
                GizmoHandleId.DISTANCE_Z, AXIS_X, VfxConeAngleRef(shape), "Угол",
                origin = floatArrayOf(0f, VfxShapeWire.coneHeight(shape), 0f),
                tint = GizmoColors.SHAPE_ANGLE,
            )
        }
        return out
    }

    private fun radius(owner: JsonObject, fallback: Double) =
        VfxScalarHandle(GizmoHandleId.DISTANCE_X, AXIS_X, VfxScalarRef(owner, "radius", -1, fallback, 1.0, 0.0), "Радиус")

    private fun size(owner: JsonObject, component: Int, id: GizmoHandleId, axis: Vec3, title: String) =
        VfxScalarHandle(id, axis, VfxScalarRef(owner, "size", component, 1.0, 0.5, 0.0), title)

    fun quaternionOf(degrees: FloatArray): Quaternionf = Quaternionf()
        .rotateY(Math.toRadians(degrees[1].toDouble()).toFloat())
        .rotateX(Math.toRadians(degrees[0].toDouble()).toFloat())
        .rotateZ(Math.toRadians(degrees[2].toDouble()).toFloat())

    fun eulerOf(rotation: Quaternionf): FloatArray {
        val m = Matrix3f().set(rotation)
        val sinX = (-m.m21()).coerceIn(-1f, 1f)
        val x = asin(sinX)
        if (abs(sinX) > 0.99995f) {
            val y = atan2(m.m02(), m.m00())
            return floatArrayOf(Math.toDegrees(x.toDouble()).toFloat(), Math.toDegrees(y.toDouble()).toFloat(), 0f)
        }
        val y = atan2(m.m20(), m.m22())
        val z = atan2(m.m01(), m.m11())
        return floatArrayOf(
            Math.toDegrees(x.toDouble()).toFloat(),
            Math.toDegrees(y.toDouble()).toFloat(),
            Math.toDegrees(z.toDouble()).toFloat(),
        )
    }

    fun vectorOf(values: FloatArray): Vector3f = Vector3f(values[0], values[1], values[2])

    fun arrayOf3(values: Vector3f): FloatArray = floatArrayOf(values.x, values.y, values.z)

    fun vec3(values: FloatArray): Vec3 = Vec3(values[0].toDouble(), values[1].toDouble(), values[2].toDouble())
}
