package com.dimalab.storymodengine.client.editor.assetedit.vfx

import com.dimalab.storymodengine.client.editor.assetedit.viewport3d.OrbitCamera
import com.dimalab.storymodengine.client.editor.gizmo.GizmoColors
import com.dimalab.storymodengine.client.editor.gizmo.GizmoDrag
import com.dimalab.storymodengine.client.editor.gizmo.GizmoEditMode
import com.dimalab.storymodengine.client.editor.gizmo.GizmoGeometry
import com.dimalab.storymodengine.client.editor.gizmo.GizmoHandle
import com.dimalab.storymodengine.client.editor.gizmo.GizmoHandleId
import com.dimalab.storymodengine.client.editor.gizmo.GizmoManipulator
import com.dimalab.storymodengine.client.editor.gizmo.GizmoPicker
import com.dimalab.storymodengine.client.editor.gizmo.GizmoProjector
import com.dimalab.storymodengine.client.editor.gizmo.GizmoRenderer
import com.dimalab.storymodengine.client.editor.gizmo.GizmoSnapSettings
import com.dimalab.storymodengine.client.editor.gizmo.GizmoTransformValues
import com.dimalab.storymodengine.client.editor.gizmo.GizmoUiCanvas
import com.dimalab.storymodengine.client.editor.gizmo.mode
import com.dimalab.storymodengine.client.ui.UiCanvas
import com.dimalab.storymodengine.client.ui.render.UiPoint
import com.dimalab.storymodengine.client.vfx.preview.PreviewFrame
import com.dimalab.storymodengine.client.vfx.preview.VfxPreviewRenderer
import com.dimalab.storymodengine.client.vfx.preview.VfxPreviewScene
import net.minecraft.world.phys.Vec3
import org.joml.Matrix4f
import org.joml.Quaternionf
import org.joml.Vector3f
import java.util.Locale
import kotlin.math.abs

class VfxGizmoSettings : GizmoSnapSettings() {
    var modes = setOf(GizmoEditMode.TRANSLATE)
    var wireframe = true

    init {
        translation = 0.25
        rotation = 15.0
        scale = 0.1
    }

    fun toggle(mode: GizmoEditMode) {
        modes = if (mode in modes) modes - mode else modes + mode
    }
}

class VfxGizmoDrag(val handleId: GizmoHandleId, val drag: GizmoDrag, val scalar: VfxScalarHandle?)

class VfxGizmoView(
    val target: VfxGizmoTarget?,
    val transformHandles: List<GizmoHandle>,
    val scalarHandles: List<Pair<VfxScalarHandle, GizmoHandle>>,
    val wire: List<Pair<UiPoint, UiPoint>>,
    val wireFaint: List<Pair<UiPoint, UiPoint>>,
    val origin: UiPoint?,
    val locked: Boolean,
    val width: Float,
    val height: Float,
) {
    val empty: Boolean get() = transformHandles.isEmpty() && scalarHandles.isEmpty() && wire.isEmpty() && wireFaint.isEmpty()

    companion object {
        val EMPTY = VfxGizmoView(null, emptyList(), emptyList(), emptyList(), emptyList(), null, false, 0f, 0f)
    }
}

class VfxGizmo(private val settings: VfxGizmoSettings) {

    private val projector = GizmoProjector()
    private val geometry = GizmoGeometry(projector)
    private val manipulator = GizmoManipulator(projector, settings)
    private val matrix = FloatArray(12)

    fun build(
        scene: VfxPreviewScene,
        camera: OrbitCamera,
        target: VfxGizmoTarget?,
        width: Float,
        height: Float,
    ): VfxGizmoView {
        if (target == null || width < 16f || height < 16f) {
            return VfxGizmoView.EMPTY
        }
        val frame = VfxPreviewRenderer.projectorFrame(camera, width / height)
        val ownWorld = worldMatrix(scene, target, own = true)
        val parentWorld = worldMatrix(scene, target, own = false)
        val values = valuesOf(target)
        val available = settings.modes.filterTo(HashSet()) { editable(target, it) }
        val locked = available.isEmpty() && settings.modes.isNotEmpty()

        capture(frame, if (target.transformOwnFrame) ownWorld else parentWorld, width, height)
        var origin: UiPoint? = null
        val transformHandles = if (available.isEmpty()) {
            emptyList()
        } else {
            val projected = projector.project(values.translation)
            if (projected.onScreen) origin = UiPoint(projected.x, projected.y)
            geometry.buildHandles(values.translation, values.rotation, available)
        }

        capture(frame, ownWorld, width, height)
        val base = target.scalarBase()
        val rotation = target.scalarRotation()
        val scalarHandles = target.scalars.mapNotNull { handle ->
            val anchor = local(handle.origin, rotation, base)
            val axis = direction(handle.axis, rotation)
            val floor = projector.worldPerPixel(anchor) * MIN_SCALAR_PX
            geometry.buildScalarHandle(handle.id, anchor, axis, drawn(handle.ref.distance(), floor), handle.color)
                ?.let { handle to it }
        }
        if (origin == null) {
            val projected = projector.project(local(ZERO, rotation, base))
            if (projected.onScreen) origin = UiPoint(projected.x, projected.y)
        }

        val wire = ArrayList<Pair<UiPoint, UiPoint>>()
        val wireFaint = ArrayList<Pair<UiPoint, UiPoint>>()
        val shape = target.shape
        if (settings.wireframe && shape != null) {
            for (segment in VfxShapeWire.build(shape)) {
                val projected = geometry.projectClipped(segment.from, segment.to) ?: continue
                if (segment.faint) wireFaint += projected else wire += projected
            }
        }
        return VfxGizmoView(target, transformHandles, scalarHandles, wire, wireFaint, origin, locked, width, height)
    }

    fun pick(view: VfxGizmoView, x: Float, y: Float): GizmoHandleId? {
        val scalar = GizmoPicker.pick(view.scalarHandles.map { it.second }, x, y)
        val transform = GizmoPicker.pick(view.transformHandles, x, y)
        if (scalar != null && transform != null) {
            return if (scalar.depth <= transform.depth) scalar.id else transform.id
        }
        return scalar?.id ?: transform?.id
    }

    fun begin(view: VfxGizmoView, handleId: GizmoHandleId, x: Float, y: Float): VfxGizmoDrag? {
        val target = view.target ?: return null
        val scalar = view.scalarHandles.firstOrNull { it.second.id == handleId }
        if (scalar != null) {
            return VfxGizmoDrag(handleId, manipulator.beginScalar(scalar.second, scalar.first.ref.distance(), x, y), scalar.first)
        }
        val handle = view.transformHandles.firstOrNull { it.id == handleId } ?: return null
        return VfxGizmoDrag(handleId, manipulator.begin(handle, valuesOf(target), x, y), null)
    }

    fun update(view: VfxGizmoView, session: VfxGizmoDrag, x: Float, y: Float, modifiers: Int): Boolean {
        val target = view.target ?: return false
        val scalar = session.scalar
        if (scalar != null) {
            val value = manipulator.updateScalar(session.drag, x, y, modifiers) ?: return false
            scalar.ref.writeDistance(value)
            return true
        }
        val values = manipulator.update(session.drag, x, y, modifiers) ?: return false
        return apply(target, session.handleId.mode, values)
    }

    fun draw(canvas: UiCanvas, view: VfxGizmoView, session: VfxGizmoDrag?, hovered: GizmoHandleId?) {
        if (view.empty) {
            return
        }
        val sink = GizmoUiCanvas(canvas)
        for (segment in view.wireFaint) {
            GizmoRenderer.stroke(sink, listOf(segment.first, segment.second), GizmoColors.SHAPE_FAINT, 1f, closed = false)
        }
        for (segment in view.wire) {
            GizmoRenderer.stroke(sink, listOf(segment.first, segment.second), GizmoColors.SHAPE, 1.3f, closed = false)
        }
        if (session != null && session.scalar == null) {
            GizmoRenderer.drawRotationSector(sink, geometry, projector, session.drag)
        }
        val handles = ArrayList<GizmoHandle>(view.transformHandles.size + view.scalarHandles.size)
        handles += view.transformHandles
        for (entry in view.scalarHandles) handles += entry.second
        GizmoRenderer.drawHandles(sink, handles, if (session == null) hovered else null, session?.handleId)
        val origin = view.origin
        if (session != null && origin != null) {
            sink.drawLabel(readout(session), origin.x + 10f, origin.y - 20f)
        } else if (view.locked && origin != null) {
            sink.drawLabel("выражение", origin.x + 10f, origin.y - 20f)
        }
    }

    private fun readout(session: VfxGizmoDrag): String {
        val value = session.drag.labelValue
        val scalar = session.scalar
        if (scalar != null) {
            return scalar.title + " " + number(value)
        }
        return when (session.handleId.mode) {
            GizmoEditMode.TRANSLATE -> axisName(session.handleId) + " " + signed(value)
            GizmoEditMode.ROTATE -> axisName(session.handleId) + " " + signed(value) + "°"
            GizmoEditMode.SCALE -> axisName(session.handleId) + " ×" + number(value)
        }
    }

    private fun capture(frame: PreviewFrame, world: Matrix4f, width: Float, height: Float) {
        val linear = Matrix4f(world).setTranslation(0f, 0f, 0f)
        val view = Matrix4f(frame.rotation).mul(linear)
        val eye = Matrix4f(world).invertAffine().transformPosition(Vector3f(frame.eye))
        projector.capture(view, frame.projection, Vec3(eye.x.toDouble(), eye.y.toDouble(), eye.z.toDouble()), width, height)
    }

    private fun worldMatrix(scene: VfxPreviewScene, target: VfxGizmoTarget, own: Boolean): Matrix4f {
        val instance = scene.instances.firstOrNull()
            ?: return Matrix4f().translation(scene.originX.toFloat(), scene.originY.toFloat(), scene.originZ.toFloat())
        val base = Matrix4f().translation(instance.originX.toFloat(), instance.originY.toFloat(), instance.originZ.toFloat())
        val node = instance.effect.nodes.firstOrNull { it.index == target.nodeIndex } ?: return base
        val index = if (own) node.index else node.parent
        if (index < 0 || !instance.transforms.read(index, matrix)) {
            return base
        }
        return base.mul(affine(matrix))
    }

    private fun affine(data: FloatArray): Matrix4f = Matrix4f(
        data[0], data[3], data[6], 0f,
        data[1], data[4], data[7], 0f,
        data[2], data[5], data[8], 0f,
        data[9], data[10], data[11], 1f,
    )

    private fun local(point: FloatArray, rotation: Quaternionf, base: FloatArray): Vec3 {
        val rotated = Vector3f(point[0], point[1], point[2]).rotate(rotation)
        return Vec3((rotated.x + base[0]).toDouble(), (rotated.y + base[1]).toDouble(), (rotated.z + base[2]).toDouble())
    }

    private fun direction(axis: Vec3, rotation: Quaternionf): Vec3 {
        val rotated = Vector3f(axis.x.toFloat(), axis.y.toFloat(), axis.z.toFloat()).rotate(rotation)
        return Vec3(rotated.x.toDouble(), rotated.y.toDouble(), rotated.z.toDouble())
    }

    private fun valuesOf(target: VfxGizmoTarget): GizmoTransformValues {
        val position = target.position?.read() ?: floatArrayOf(0f, 0f, 0f)
        val rotation = target.rotation?.read() ?: floatArrayOf(0f, 0f, 0f)
        val scale = target.scale?.read() ?: floatArrayOf(1f, 1f, 1f)
        return GizmoTransformValues(
            VfxGizmoTargets.vec3(position),
            VfxGizmoTargets.quaternionOf(rotation),
            VfxGizmoTargets.vectorOf(scale),
        )
    }

    private fun slot(target: VfxGizmoTarget, mode: GizmoEditMode): VfxVectorRef? = when (mode) {
        GizmoEditMode.TRANSLATE -> target.position
        GizmoEditMode.ROTATE -> target.rotation
        GizmoEditMode.SCALE -> target.scale
    }

    private fun editable(target: VfxGizmoTarget, mode: GizmoEditMode): Boolean {
        val slot = slot(target, mode) ?: return false
        return !slot.locked
    }

    private fun apply(target: VfxGizmoTarget, mode: GizmoEditMode, values: GizmoTransformValues): Boolean {
        val slot = slot(target, mode) ?: return false
        if (slot.locked) {
            return false
        }
        when (mode) {
            GizmoEditMode.TRANSLATE -> slot.write(
                floatArrayOf(values.translation.x.toFloat(), values.translation.y.toFloat(), values.translation.z.toFloat()),
            )
            GizmoEditMode.ROTATE -> slot.write(VfxGizmoTargets.eulerOf(Quaternionf(values.rotation).normalize()))
            GizmoEditMode.SCALE -> slot.write(VfxGizmoTargets.arrayOf3(values.scale))
        }
        return true
    }

    private fun drawn(distance: Double, floor: Float): Double {
        if (abs(distance) >= floor) {
            return distance
        }
        return if (distance < 0.0) -floor.toDouble() else floor.toDouble()
    }

    private fun axisName(id: GizmoHandleId): String = when (id) {
        GizmoHandleId.AXIS_X, GizmoHandleId.SCALE_X, GizmoHandleId.ROTATE_X, GizmoHandleId.DISTANCE_X -> "X"
        GizmoHandleId.AXIS_Y, GizmoHandleId.SCALE_Y, GizmoHandleId.ROTATE_Y, GizmoHandleId.DISTANCE_Y -> "Y"
        GizmoHandleId.AXIS_Z, GizmoHandleId.SCALE_Z, GizmoHandleId.ROTATE_Z, GizmoHandleId.DISTANCE_Z -> "Z"
        GizmoHandleId.PLANE_X -> "YZ"
        GizmoHandleId.PLANE_Y -> "XZ"
        GizmoHandleId.PLANE_Z -> "XY"
        else -> "XYZ"
    }

    private fun signed(value: Double): String = (if (value >= 0.0) "+" else "") + number(value)

    private fun number(value: Double): String {
        val precision = when {
            abs(value) >= 100.0 -> 1
            abs(value) >= 1.0 -> 2
            else -> 3
        }
        return String.format(Locale.ROOT, "%.${precision}f", value)
    }

    companion object {
        private const val MIN_SCALAR_PX = 15f
        private val ZERO = floatArrayOf(0f, 0f, 0f)

        fun title(mode: GizmoEditMode): String = when (mode) {
            GizmoEditMode.TRANSLATE -> "Перемещение"
            GizmoEditMode.ROTATE -> "Поворот"
            GizmoEditMode.SCALE -> "Масштаб"
        }
    }
}
