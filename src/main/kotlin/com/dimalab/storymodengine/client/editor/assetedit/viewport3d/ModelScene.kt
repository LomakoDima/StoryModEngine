package com.dimalab.storymodengine.client.editor.assetedit.viewport3d

import com.dimalab.storymodengine.client.model.ModelInstance
import com.dimalab.storymodengine.client.model.ModelPreviewControl
import com.dimalab.storymodengine.client.model.ModelRenderer
import com.dimalab.storymodengine.client.model.gpu.InstanceFlush
import com.dimalab.storymodengine.common.model.ModelDefinition
import com.dimalab.storymodengine.common.model.physics.ModelBounds
import com.mojang.blaze3d.platform.Lighting
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.BufferBuilder
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.Tesselator
import com.mojang.blaze3d.vertex.VertexFormat
import com.mojang.blaze3d.vertex.VertexSorting
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.GameRenderer
import net.minecraft.client.renderer.LightTexture
import net.minecraft.client.renderer.texture.OverlayTexture
import org.joml.Matrix4f
import org.joml.Vector3f
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

enum class ViewPreset(val title: String, val yaw: Float, val pitch: Float) {
    PERSPECTIVE("Перспектива", 35f, 22f),
    FRONT("Спереди", 0f, 0f),
    BACK("Сзади", 180f, 0f),
    RIGHT("Справа", -90f, 0f),
    LEFT("Слева", 90f, 0f),
    TOP("Сверху", 0f, 89.9f),
}

class OrbitCamera {
    var yaw = ViewPreset.PERSPECTIVE.yaw
    var pitch = ViewPreset.PERSPECTIVE.pitch
    var distance = 4f
    var fov = 50f
    val target = Vector3f()

    fun view(): Matrix4f = Matrix4f()
        .translation(0f, 0f, -distance)
        .rotateX(Math.toRadians(pitch.toDouble()).toFloat())
        .rotateY(Math.toRadians(yaw.toDouble()).toFloat())
        .translate(-target.x, -target.y, -target.z)

    fun rotation(): Matrix4f = Matrix4f()
        .rotationX(Math.toRadians(pitch.toDouble()).toFloat())
        .rotateY(Math.toRadians(yaw.toDouble()).toFloat())

    fun orbit(dx: Float, dy: Float) {
        yaw = (yaw + dx * 0.6f) % 360f
        pitch = (pitch + dy * 0.5f).coerceIn(-89.9f, 89.9f)
    }

    fun pan(dx: Float, dy: Float) {
        val inverse = rotation().transpose()
        val right = inverse.transformDirection(Vector3f(1f, 0f, 0f))
        val up = inverse.transformDirection(Vector3f(0f, 1f, 0f))
        val scale = distance * 0.0035f
        target.add(right.mul(-dx * scale)).add(up.mul(dy * scale))
    }

    fun zoom(steps: Float) {
        distance = (distance * 0.87f.pow(steps)).coerceIn(0.05f, 500f)
    }

    fun frame(bounds: ModelBounds) {
        if (bounds.isEmpty) {
            target.set(0f, 0.5f, 0f)
            distance = 4f
            return
        }
        bounds.center(target)
        val radius = sqrt(bounds.sizeX() * bounds.sizeX() + bounds.sizeY() * bounds.sizeY() + bounds.sizeZ() * bounds.sizeZ()) / 2f
        val half = Math.toRadians(fov / 2.0).toFloat()
        distance = (radius / kotlin.math.sin(half) * 1.1f).coerceIn(0.3f, 500f)
    }

    fun apply(preset: ViewPreset) {
        yaw = preset.yaw
        pitch = preset.pitch
    }
}

class ModelScene(val definition: ModelDefinition, val bounds: ModelBounds) {

    val camera = OrbitCamera()
    val control = ModelPreviewControl()
    var showGrid = true
    var showAxes = true
    var showBounds = false
    var turntable = false
    var editingClip: com.dimalab.storymodengine.common.model.AnimationClip? = null
    var editTime = 0f

    private val instance = ModelInstance(definition)
    private val renderer = ModelRenderer()
    private var lastNanos = 0L

    val triangles: Int = definition.allNodes().sumOf { node -> node.mesh()?.primitives()?.sumOf { it.indices().size / 3 } ?: 0 }

    init {
        camera.frame(bounds)
    }

    fun dispose() {
        instance.destroyGpuResources()
    }

    fun render(widthPx: Int, heightPx: Int) {
        val now = System.nanoTime()
        if (turntable && lastNanos != 0L) camera.yaw = (camera.yaw + (now - lastNanos) / 1_000_000_000f * 25f) % 360f
        lastNanos = now
        val aspect = widthPx / heightPx.toFloat().coerceAtLeast(1f)
        val near = (camera.distance * 0.01f).coerceIn(0.005f, 0.5f)
        RenderSystem.setProjectionMatrix(
            Matrix4f().setPerspective(Math.toRadians(camera.fov.toDouble()).toFloat(), aspect, near, camera.distance * 20f + 100f),
            VertexSorting.DISTANCE_TO_ORIGIN,
        )
        val view = camera.view()
        Lighting.setupLevel(camera.rotation())
        val edited = editingClip
        if (edited != null) {
            for (root in instance.roots()) root.resetPoseRecursive()
            com.dimalab.storymodengine.client.model.AnimationPose.sample(edited, editTime, null)
                .applyTo(instance.nodesByIndex(), com.dimalab.storymodengine.api.model.LayerBlendMode.OVERRIDE, 1f)
            for (root in instance.roots()) root.updateHierarchy()
        } else {
            control.drive(instance)
        }
        val poseStack = PoseStack()
        poseStack.last().pose().set(view)
        poseStack.last().normal().set(org.joml.Matrix3f(camera.rotation()))
        val buffers = Minecraft.getInstance().renderBuffers().bufferSource()
        renderer.render(instance, poseStack, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, "", mapOf())
        buffers.endBatch()
        InstanceFlush.flushPending()
        drawHelpers(view)
    }

    private fun drawHelpers(view: Matrix4f) {
        RenderSystem.enableBlend()
        RenderSystem.defaultBlendFunc()
        RenderSystem.enableDepthTest()
        RenderSystem.depthMask(false)
        RenderSystem.setShader { GameRenderer.getPositionColorShader() }
        val tesselator = Tesselator.getInstance()
        val builder = tesselator.builder
        builder.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR)
        if (showGrid) grid(builder, view)
        if (showBounds && !bounds.isEmpty) box(builder, view, bounds.min(), bounds.max(), 0xFFF0B84A.toInt())
        tesselator.end()
        if (showAxes) {
            RenderSystem.disableDepthTest()
            builder.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR)
            val length = max(0.5f, camera.distance * 0.08f)
            line(builder, view, 0f, 0f, 0f, length, 0f, 0f, 0xFFE5534B.toInt())
            line(builder, view, 0f, 0f, 0f, 0f, length, 0f, 0xFF6BD68A.toInt())
            line(builder, view, 0f, 0f, 0f, 0f, 0f, length, 0xFF5B9BF0.toInt())
            tesselator.end()
        }
        RenderSystem.depthMask(true)
        RenderSystem.enableDepthTest()
    }

    private fun grid(builder: BufferBuilder, view: Matrix4f) {
        val step = gridStep()
        val extent = (camera.distance * 2.5f).coerceAtLeast(step * 10f)
        val count = (extent / step).toInt().coerceAtMost(200)
        val cx = floor(camera.target.x / step) * step
        val cz = floor(camera.target.z / step) * step
        for (i in -count..count) {
            val x = cx + i * step
            val z = cz + i * step
            val majorX = abs((x / step).toInt()) % 10 == 0
            val majorZ = abs((z / step).toInt()) % 10 == 0
            val colorX = if (abs(x) < step * 0.01f) 0xC05B9BF0.toInt() else if (majorX) 0x50FFFFFF else 0x22FFFFFF
            val colorZ = if (abs(z) < step * 0.01f) 0xC0E5534B.toInt() else if (majorZ) 0x50FFFFFF else 0x22FFFFFF
            line(builder, view, x, 0f, cz - count * step, x, 0f, cz + count * step, colorX)
            line(builder, view, cx - count * step, 0f, z, cx + count * step, 0f, z, colorZ)
        }
    }

    fun gridStep(): Float {
        val raw = camera.distance / 12f
        return when {
            raw < 0.08f -> 1f / 16f
            raw < 0.3f -> 0.25f
            raw < 2f -> 1f
            raw < 12f -> 8f
            else -> 16f
        }
    }

    private fun box(builder: BufferBuilder, view: Matrix4f, min: Vector3f, max: Vector3f, color: Int) {
        val xs = floatArrayOf(min.x, max.x)
        val ys = floatArrayOf(min.y, max.y)
        val zs = floatArrayOf(min.z, max.z)
        for (a in 0..1) for (b in 0..1) {
            line(builder, view, xs[0], ys[a], zs[b], xs[1], ys[a], zs[b], color)
            line(builder, view, xs[a], ys[0], zs[b], xs[a], ys[1], zs[b], color)
            line(builder, view, xs[a], ys[b], zs[0], xs[a], ys[b], zs[1], color)
        }
    }

    private fun line(builder: BufferBuilder, view: Matrix4f, x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float, color: Int) {
        val a = color ushr 24 and 0xFF
        val r = color ushr 16 and 0xFF
        val g = color ushr 8 and 0xFF
        val b = color and 0xFF
        builder.vertex(view, x1, y1, z1).color(r, g, b, a).endVertex()
        builder.vertex(view, x2, y2, z2).color(r, g, b, a).endVertex()
    }

    fun axisScreen(): List<Triple<Float, Float, Int>> {
        val rotation = camera.rotation()
        return listOf(
            Vector3f(1f, 0f, 0f) to 0xFFE5534B.toInt(),
            Vector3f(0f, 1f, 0f) to 0xFF6BD68A.toInt(),
            Vector3f(0f, 0f, 1f) to 0xFF5B9BF0.toInt(),
        ).map { (axis, color) ->
            val projected = rotation.transformDirection(axis)
            Triple(projected.x, -projected.y, color)
        }
    }

    companion object {
        const val RAD = (PI / 180.0).toFloat()
    }
}
