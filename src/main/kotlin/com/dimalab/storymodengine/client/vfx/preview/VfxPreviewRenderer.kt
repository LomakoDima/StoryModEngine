package com.dimalab.storymodengine.client.vfx.preview

import com.dimalab.storymodengine.client.editor.assetedit.viewport3d.OrbitCamera
import com.dimalab.storymodengine.client.model.ModelRenderer
import com.dimalab.storymodengine.client.model.gpu.InstanceFlush
import com.dimalab.storymodengine.client.vfx.render.MeshParticleRenderer
import com.dimalab.storymodengine.client.vfx.render.VfxAtlas
import com.dimalab.storymodengine.client.vfx.render.VfxBatches
import com.dimalab.storymodengine.client.vfx.render.VfxView
import com.dimalab.storymodengine.client.vfx.sim.VfxSimulator
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.BufferBuilder
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.Tesselator
import com.mojang.blaze3d.vertex.VertexFormat
import com.mojang.blaze3d.vertex.VertexSorting
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.GameRenderer
import org.joml.Matrix3f
import org.joml.Matrix4f
import org.joml.Vector3f
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.tan

class PreviewFrame(val rotation: Matrix4f, val projection: Matrix4f, val eye: Vector3f)

object VfxPreviewRenderer {

    private val view = VfxView()
    private val batches = VfxBatches()
    private val eye = Vector3f()
    private val meshRenderer = ModelRenderer()

    var showGrid = true
    var showAxes = true
    var showBounds = false
    var lastVertices = 0
        private set
    var lastDrawCalls = 0
        private set
    var lastCoverage = 0f
        private set

    fun projectorFrame(camera: OrbitCamera, aspect: Float): PreviewFrame {
        val near = (camera.distance * 0.01f).coerceIn(0.005f, 0.5f)
        val far = camera.distance * 20f + 100f
        val projection = Matrix4f().setPerspective(Math.toRadians(camera.fov.toDouble()).toFloat(), aspect, near, far)
        val rotation = camera.rotation()
        val position = Vector3f(0f, 0f, camera.distance)
        Matrix4f(rotation).transpose().transformDirection(position)
        position.add(camera.target)
        return PreviewFrame(rotation, projection, position)
    }

    fun render(scene: VfxPreviewScene, camera: OrbitCamera, widthPx: Int, heightPx: Int) {
        com.dimalab.storymodengine.client.vfx.render.VfxSceneDepth.reset()
        val aspect = widthPx / heightPx.toFloat().coerceAtLeast(1f)
        val frame = projectorFrame(camera, aspect)
        RenderSystem.setProjectionMatrix(frame.projection, VertexSorting.DISTANCE_TO_ORIGIN)
        val rotation = frame.rotation
        val inverse = Matrix4f(rotation).transpose()
        eye.set(frame.eye)
        drawHelpers(camera, rotation)
        if (scene.instances.isEmpty() || VfxAtlas.pages.isEmpty()) {
            lastVertices = 0
            lastDrawCalls = 0
            lastCoverage = 0f
            return
        }
        view.camX = eye.x.toDouble()
        view.camY = eye.y.toDouble()
        view.camZ = eye.z.toDouble()
        val right = inverse.transformDirection(Vector3f(1f, 0f, 0f))
        val up = inverse.transformDirection(Vector3f(0f, 1f, 0f))
        view.rightX = right.x; view.rightY = right.y; view.rightZ = right.z
        view.upX = up.x; view.upY = up.y; view.upZ = up.z
        view.partial = scene.partial
        view.step = VfxSimulator.STEP
        view.level = null
        batches.vertices = 0

        val meshEmitters = ArrayList<Pair<MeshParticleRenderer, com.dimalab.storymodengine.client.vfx.sim.EmitterInstance>>()
        for (instance in scene.instances) {
            for (emitter in instance.emitters) {
                val buffer = emitter.buffer ?: continue
                if (buffer.count == 0) continue
                val renderer = emitter.def.renderer
                if (renderer is MeshParticleRenderer) {
                    meshEmitters += renderer to emitter
                    continue
                }
                renderer.render(emitter, buffer, view, batches)
            }
        }
        lastCoverage = coverage(scene, camera, heightPx)

        val poseStack = PoseStack()
        poseStack.last().pose().set(rotation)
        poseStack.last().normal().set(Matrix3f(rotation))
        if (meshEmitters.isNotEmpty()) {
            val buffers = Minecraft.getInstance().renderBuffers().bufferSource()
            var budget = 600
            for ((renderer, emitter) in meshEmitters) {
                val buffer = emitter.buffer ?: continue
                budget -= renderer.drawMeshes(emitter, buffer, view, poseStack, buffers, meshRenderer, budget)
                if (budget <= 0) break
            }
            buffers.endBatch()
            InstanceFlush.flushPending()
        }

        val modelView = RenderSystem.getModelViewStack()
        modelView.pushPose()
        modelView.mulPoseMatrix(rotation)
        RenderSystem.applyModelViewMatrix()
        val lightTexture = Minecraft.getInstance().gameRenderer.lightTexture()
        lightTexture.turnOnLightLayer()
        RenderSystem.setShader(GameRenderer::getParticleShader)
        RenderSystem.enableDepthTest()
        RenderSystem.disableCull()
        lastDrawCalls = batches.draw()
        lastVertices = batches.vertices
        if (batches.hasGlow()) {
            com.dimalab.storymodengine.client.vfx.render.VfxBloom.render { batches.drawGlow() }
        }
        RenderSystem.enableCull()
        RenderSystem.depthMask(true)
        RenderSystem.defaultBlendFunc()
        RenderSystem.disableBlend()
        lightTexture.turnOffLightLayer()
        modelView.popPose()
        RenderSystem.applyModelViewMatrix()
    }

    private fun coverage(scene: VfxPreviewScene, camera: OrbitCamera, heightPx: Int): Float {
        val half = tan(Math.toRadians(camera.fov / 2.0)).toFloat().coerceAtLeast(1e-4f)
        val pixels = heightPx.toFloat() / (2f * half)
        var total = 0.0
        for ((index, stats) in scene.emitterStats.withIndex()) {
            var area = 0.0
            for (instance in scene.instances) {
                val emitter = instance.emitters.getOrNull(index) ?: continue
                val buffer = emitter.buffer ?: continue
                val curve = emitter.def.appearance.sizeOverLife
                for (i in 0 until buffer.count) {
                    val dx = buffer.x[i] + instance.offsetX() - eye.x
                    val dy = buffer.y[i] + instance.offsetY() - eye.y
                    val dz = buffer.z[i] + instance.offsetZ() - eye.z
                    val distance = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.05f)
                    var size = buffer.size[i]
                    if (curve != null) size *= curve.sample(buffer.age[i] / buffer.life[i])
                    val side = size * pixels / distance
                    area += (side * side).toDouble()
                }
            }
            stats.screenCoverage = (area / maxOf(1.0, (heightPx * heightPx * 16.0 / 9.0))).toFloat()
            total += area
        }
        return (total / maxOf(1.0, heightPx * heightPx * 16.0 / 9.0)).toFloat()
    }

    private fun drawHelpers(camera: OrbitCamera, rotation: Matrix4f) {
        val viewMatrix = camera.view()
        RenderSystem.enableBlend()
        RenderSystem.defaultBlendFunc()
        RenderSystem.enableDepthTest()
        RenderSystem.depthMask(false)
        RenderSystem.setShader { GameRenderer.getPositionColorShader() }
        val tesselator = Tesselator.getInstance()
        val builder = tesselator.builder
        builder.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR)
        if (showGrid) grid(builder, viewMatrix, camera)
        tesselator.end()
        if (showAxes) {
            RenderSystem.disableDepthTest()
            builder.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR)
            val length = max(0.5f, camera.distance * 0.08f)
            line(builder, viewMatrix, 0f, 0f, 0f, length, 0f, 0f, 0xFFE5534B.toInt())
            line(builder, viewMatrix, 0f, 0f, 0f, 0f, length, 0f, 0xFF6BD68A.toInt())
            line(builder, viewMatrix, 0f, 0f, 0f, 0f, 0f, length, 0xFF5B9BF0.toInt())
            tesselator.end()
        }
        RenderSystem.depthMask(true)
        RenderSystem.enableDepthTest()
    }

    fun drawBounds(scene: VfxPreviewScene, camera: OrbitCamera) {
        if (!showBounds || scene.instances.isEmpty()) return
        val viewMatrix = camera.view()
        RenderSystem.setShader { GameRenderer.getPositionColorShader() }
        val tesselator = Tesselator.getInstance()
        val builder = tesselator.builder
        builder.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR)
        for (instance in scene.instances) {
            box(
                builder, viewMatrix,
                instance.boundsMinX, instance.boundsMinY, instance.boundsMinZ,
                instance.boundsMaxX, instance.boundsMaxY, instance.boundsMaxZ,
                0x80F0B84A.toInt(),
            )
        }
        tesselator.end()
    }

    private fun grid(builder: BufferBuilder, view: Matrix4f, camera: OrbitCamera) {
        val step = gridStep(camera)
        val extent = (camera.distance * 2.5f).coerceAtLeast(step * 10f)
        val count = (extent / step).toInt().coerceAtMost(160)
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

    fun gridStep(camera: OrbitCamera): Float {
        val raw = camera.distance / 12f
        return when {
            raw < 0.08f -> 1f / 16f
            raw < 0.3f -> 0.25f
            raw < 2f -> 1f
            raw < 12f -> 8f
            else -> 16f
        }
    }

    private fun box(builder: BufferBuilder, view: Matrix4f, minX: Float, minY: Float, minZ: Float, maxX: Float, maxY: Float, maxZ: Float, color: Int) {
        val xs = floatArrayOf(minX, maxX)
        val ys = floatArrayOf(minY, maxY)
        val zs = floatArrayOf(minZ, maxZ)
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
}
