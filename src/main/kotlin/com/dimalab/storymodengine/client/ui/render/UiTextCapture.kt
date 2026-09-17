package com.dimalab.storymodengine.client.ui.render

import com.mojang.blaze3d.vertex.VertexConsumer
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.RenderType

object UiTextCapture : MultiBufferSource {

    override fun getBuffer(renderType: RenderType): VertexConsumer {
        UiTexturedBatch.useRenderType(renderType)
        return Consumer
    }

    private object Consumer : VertexConsumer {

        private var x = 0f
        private var y = 0f
        private var z = 0f
        private var red = 1f
        private var green = 1f
        private var blue = 1f
        private var alpha = 1f
        private var u = 0f
        private var v = 0f

        override fun vertex(pX: Double, pY: Double, pZ: Double): VertexConsumer {
            x = pX.toFloat()
            y = pY.toFloat()
            z = pZ.toFloat()
            return this
        }

        override fun color(pRed: Int, pGreen: Int, pBlue: Int, pAlpha: Int): VertexConsumer {
            red = pRed / 255f
            green = pGreen / 255f
            blue = pBlue / 255f
            alpha = pAlpha / 255f
            return this
        }

        override fun uv(pU: Float, pV: Float): VertexConsumer {
            u = pU
            v = pV
            return this
        }

        override fun overlayCoords(pU: Int, pV: Int): VertexConsumer = this

        override fun uv2(pU: Int, pV: Int): VertexConsumer = this

        override fun normal(pX: Float, pY: Float, pZ: Float): VertexConsumer = this

        override fun endVertex() {
            UiTexturedBatch.corner(x, y, z, red, green, blue, alpha, u, v)
        }

        override fun defaultColor(pRed: Int, pGreen: Int, pBlue: Int, pAlpha: Int) = Unit

        override fun unsetDefaultColor() = Unit
    }
}
