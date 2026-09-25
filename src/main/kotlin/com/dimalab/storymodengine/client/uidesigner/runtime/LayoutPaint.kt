package com.dimalab.storymodengine.client.uidesigner.runtime

import com.dimalab.storymodengine.client.ui.render.UiImageTextures
import com.dimalab.storymodengine.client.ui.render.UiRectBatch
import com.dimalab.storymodengine.client.uidesigner.model.BackgroundStyle
import com.dimalab.storymodengine.client.uidesigner.model.ButtonSkin
import com.dimalab.storymodengine.client.uidesigner.model.ImageFit
import com.dimalab.storymodengine.client.uidesigner.model.SkinType
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractButton
import net.minecraft.util.Mth
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

object LayoutPaint {

    fun rect(
        graphics: GuiGraphics, x: Float, y: Float, w: Float, h: Float, fill: Int,
        border: Int = 0, borderWidth: Float = 0f, radius: Float = 0f, gradient: Int? = null, angle: Float = 90f,
    ) {
        if (w <= 0f || h <= 0f) return
        if (!UiRectBatch.isAvailable()) {
            graphics.fill(x.toInt(), y.toInt(), (x + w).toInt(), (y + h).toInt(), fill)
            return
        }
        graphics.flush()
        val radians = Math.toRadians(angle.toDouble())
        UiRectBatch.append(
            graphics.pose().last().pose(), x, y, w, h, fill, border, borderWidth, radius,
            gradient ?: 0, if (gradient != null) cos(radians).toFloat() else 0f, if (gradient != null) sin(radians).toFloat() else 0f,
        )
        UiRectBatch.draw()
    }

    fun image(graphics: GuiGraphics, source: String, x: Int, y: Int, w: Int, h: Int, fit: ImageFit = ImageFit.STRETCH, tint: Int = -1): Boolean {
        val resolved = UiImageTextures.resolve(source) ?: return false
        val texW = resolved.width.coerceAtLeast(1)
        val texH = resolved.height.coerceAtLeast(1)
        applyTint(graphics, tint)
        RenderSystem.enableBlend()
        when (fit) {
            ImageFit.STRETCH -> graphics.blit(resolved.location, x, y, w, h, 0f, 0f, texW, texH, texW, texH)
            ImageFit.TILE -> graphics.blit(resolved.location, x, y, 0f, 0f, w, h, texW, texH)
            ImageFit.COVER -> {
                val scale = max(w / texW.toFloat(), h / texH.toFloat())
                val regionW = (w / scale).toInt().coerceIn(1, texW)
                val regionH = (h / scale).toInt().coerceIn(1, texH)
                val u = (texW - regionW) / 2f
                val v = (texH - regionH) / 2f
                graphics.blit(resolved.location, x, y, w, h, u, v, regionW, regionH, texW, texH)
            }
        }
        graphics.setColor(1f, 1f, 1f, 1f)
        return true
    }

    fun nineSlice(graphics: GuiGraphics, source: String, x: Int, y: Int, w: Int, h: Int, slice: Int, tint: Int = -1): Boolean {
        val resolved = UiImageTextures.resolve(source) ?: return false
        val tw = resolved.width.coerceAtLeast(1)
        val th = resolved.height.coerceAtLeast(1)
        val s = slice.coerceIn(0, minOf(tw, th) / 2)
        val b = minOf(s, w / 2, h / 2)
        applyTint(graphics, tint)
        RenderSystem.enableBlend()
        val location = resolved.location
        val xs = intArrayOf(x, x + b, x + w - b)
        val ws = intArrayOf(b, w - 2 * b, b)
        val us = intArrayOf(0, s, tw - s)
        val uws = intArrayOf(s, tw - 2 * s, s)
        val ys = intArrayOf(y, y + b, y + h - b)
        val hs = intArrayOf(b, h - 2 * b, b)
        val vs = intArrayOf(0, s, th - s)
        val vhs = intArrayOf(s, th - 2 * s, s)
        for (row in 0..2) for (column in 0..2) {
            if (ws[column] <= 0 || hs[row] <= 0 || uws[column] <= 0 || vhs[row] <= 0) continue
            graphics.blit(location, xs[column], ys[row], ws[column], hs[row], us[column].toFloat(), vs[row].toFloat(), uws[column], vhs[row], tw, th)
        }
        graphics.setColor(1f, 1f, 1f, 1f)
        return true
    }

    private fun applyTint(graphics: GuiGraphics, tint: Int) {
        val a = (tint ushr 24 and 0xFF) / 255f
        val r = (tint ushr 16 and 0xFF) / 255f
        val g = (tint ushr 8 and 0xFF) / 255f
        val b = (tint and 0xFF) / 255f
        graphics.setColor(r, g, b, a)
    }

    fun background(graphics: GuiGraphics, style: BackgroundStyle, width: Int, height: Int) {
        val drewImage = style.image.isNotBlank() && image(graphics, style.image, 0, 0, width, height, style.fit)
        if (!drewImage) {
            val gradient = style.gradient
            if (gradient != null) graphics.fillGradient(0, 0, width, height, style.color, gradient) else graphics.fill(0, 0, width, height, style.color)
        }
        if (style.dim > 0f) {
            val alpha = (style.dim.coerceIn(0f, 1f) * 255f).toInt()
            graphics.fill(0, 0, width, height, alpha shl 24)
        }
    }

    @JvmStatic
    fun button(graphics: GuiGraphics, button: AbstractButton, skin: ButtonSkin, alpha: Float) {
        val hovered = button.isHoveredOrFocused && button.active
        val x = button.x
        val y = button.y
        val w = button.width
        val h = button.height
        val drawn = when (skin.type) {
            SkinType.TEXTURE -> {
                val texture = if (hovered && skin.hoverTexture.isNotBlank()) skin.hoverTexture else skin.texture
                texture.isNotBlank() && nineSlice(graphics, texture, x, y, w, h, skin.slice, withAlphaFactor(if (button.active) -1 else 0xFFA0A0A0.toInt(), alpha))
            }
            SkinType.FLAT -> false
        }
        if (!drawn) {
            val fill = if (hovered) skin.hoverFill else skin.fill
            rect(
                graphics, x.toFloat(), y.toFloat(), w.toFloat(), h.toFloat(),
                withAlphaFactor(if (button.active) fill else darken(fill), alpha),
                withAlphaFactor(skin.border, alpha), skin.borderWidth, skin.radius,
            )
        }
        val textColor = if (!button.active) 0xFFA0A0A0.toInt() else if (hovered) skin.hoverTextColor else skin.textColor
        val font = Minecraft.getInstance().font
        val color = (textColor and 0xFFFFFF) or (Mth.ceil(alpha * ((textColor ushr 24) and 0xFF)) shl 24)
        graphics.drawCenteredString(font, button.message, x + w / 2, y + (h - 8) / 2, color)
    }

    private fun darken(color: Int): Int {
        val r = (color ushr 16 and 0xFF) / 2
        val g = (color ushr 8 and 0xFF) / 2
        val b = (color and 0xFF) / 2
        return (color and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
    }

    fun withAlphaFactor(color: Int, factor: Float): Int {
        val a = ((color ushr 24 and 0xFF) * factor.coerceIn(0f, 1f)).toInt()
        return (color and 0xFFFFFF) or (a shl 24)
    }
}
