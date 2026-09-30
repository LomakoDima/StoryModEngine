package com.dimalab.storymodengine.client.postfx

import net.minecraft.client.gui.GuiGraphics
import kotlin.math.max
import kotlin.math.min

object PostFxFallback {

    fun draw(graphics: GuiGraphics) {
        val pending = PostFxStack.pendingFallbacks()
        if (pending.isEmpty()) return
        val width = graphics.guiWidth()
        val height = graphics.guiHeight()
        for (request in pending) {
            val kind = PostFxRegistry.of(request.effect)?.fallback ?: continue
            if (kind == PostFxFallbackKind.NONE) continue
            val alpha = (request.strength * 255f).toInt().coerceIn(0, 255)
            val color = (alpha shl 24) or (request.color and 0xFFFFFF)
            if (kind == PostFxFallbackKind.VIGNETTE) {
                val band = max(8, min(width, height) / 4)
                graphics.fillGradient(0, 0, width, band, color, color and 0xFFFFFF)
                graphics.fillGradient(0, height - band, width, height, color and 0xFFFFFF, color)
                graphics.fillGradient(0, band, band, height - band, color, color and 0xFFFFFF)
                graphics.fillGradient(width - band, band, width, height - band, color and 0xFFFFFF, color)
            } else {
                graphics.fill(0, 0, width, height, color)
            }
        }
    }
}
