package com.dimalab.storymodengine.client.ui.render

import com.mojang.blaze3d.platform.GlStateManager
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.Tesselator
import com.mojang.blaze3d.vertex.VertexFormat
import net.minecraft.client.renderer.GameRenderer
import org.joml.Matrix4f

object UiStrokeBatch {

    private const val FLOATS_PER_VERTEX = 6
    private const val INITIAL_VERTICES = 1024

    private var data = FloatArray(INITIAL_VERTICES * FLOATS_PER_VERTEX)
    private var vertexCount = 0

    val pendingBounds = UiBatchBounds()

    fun reserve(minX: Float, minY: Float, maxX: Float, maxY: Float) {
        if (UiRectBatch.pendingBounds.overlaps(minX, minY, maxX, maxY)) {
            UiRectBatch.draw()
        }
        if (UiTexturedBatch.pendingBounds.overlaps(minX, minY, maxX, maxY)) {
            UiTexturedBatch.draw()
        }
        pendingBounds.add(minX, minY, maxX, maxY)
    }

    fun vertex(pose: Matrix4f, x: Float, y: Float, red: Float, green: Float, blue: Float, alpha: Float) {
        ensureCapacity()
        val offset = vertexCount * FLOATS_PER_VERTEX
        data[offset] = pose.m00() * x + pose.m10() * y + pose.m30()
        data[offset + 1] = pose.m01() * x + pose.m11() * y + pose.m31()
        data[offset + 2] = red
        data[offset + 3] = green
        data[offset + 4] = blue
        data[offset + 5] = alpha
        vertexCount++
    }

    fun draw() {
        val count = vertexCount
        vertexCount = 0
        pendingBounds.clear()
        if (count < 3) {
            return
        }
        com.dimalab.storymodengine.client.ui.UiFrameStats.batches++
        RenderSystem.enableBlend()
        RenderSystem.blendFuncSeparate(
            GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
            GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
        )
        RenderSystem.disableCull()
        RenderSystem.disableDepthTest()
        RenderSystem.setShader(GameRenderer::getPositionColorShader)
        val tesselator = Tesselator.getInstance()
        val builder = tesselator.builder
        builder.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR)
        for (index in 0 until count) {
            val offset = index * FLOATS_PER_VERTEX
            builder.vertex(data[offset].toDouble(), data[offset + 1].toDouble(), 0.0)
                .color(data[offset + 2], data[offset + 3], data[offset + 4], data[offset + 5])
                .endVertex()
        }
        tesselator.end()
        com.dimalab.storymodengine.client.ui.UiFrameStats.drawCalls++
        RenderSystem.enableCull()
        RenderSystem.enableDepthTest()
        RenderSystem.defaultBlendFunc()
    }

    private fun ensureCapacity() {
        val needed = (vertexCount + 1) * FLOATS_PER_VERTEX
        if (needed <= data.size) {
            return
        }
        data = data.copyOf(maxOf(data.size * 2, needed))
    }
}
