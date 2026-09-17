package com.dimalab.storymodengine.client.ui.text.font

import com.dimalab.storymodengine.client.ui.UiTextEffects
import com.dimalab.storymodengine.client.ui.render.UiTextCapture
import com.dimalab.storymodengine.client.ui.render.UiTexturedBatch
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.renderer.LightTexture
import net.minecraft.network.chat.Style
import net.minecraft.util.FormattedCharSequence
import org.joml.Matrix4f

interface UiFontFace {
    val isVanilla: Boolean

    val lineHeight: Float get() = LINE_HEIGHT

    val ascent: Float

    fun advance(codePoint: Int): Float

    fun kerning(left: Int, right: Int): Float

    fun width(text: String, start: Int = 0, end: Int = text.length): Float

    fun splitLines(text: String, wrapWidth: Float, line: (start: Int, end: Int) -> Unit)

    fun indexAtWidth(text: String, width: Float): Int

    fun draw(pose: Matrix4f, text: String, start: Int, end: Int, x: Float, y: Float, scale: Float, color: Int, effects: UiTextEffects?)

    companion object {
        const val LINE_HEIGHT = 9f
    }
}

internal class VanillaFontFace(bold: Boolean, italic: Boolean) : UiFontFace {
    val style: Style = Style.EMPTY.withBold(bold).withItalic(italic)

    private val font: Font get() = Minecraft.getInstance().font

    override val isVanilla: Boolean get() = true
    override val ascent: Float get() = VANILLA_ASCENT

    override fun advance(codePoint: Int): Float = font.width(FormattedCharSequence.codepoint(codePoint, style)).toFloat()

    override fun kerning(left: Int, right: Int): Float = 0f

    override fun width(text: String, start: Int, end: Int): Float =
        font.width(FormattedCharSequence.forward(text.substring(start, end), style)).toFloat()

    override fun splitLines(text: String, wrapWidth: Float, line: (start: Int, end: Int) -> Unit) {
        val width = if (wrapWidth.isFinite()) wrapWidth.toInt().coerceAtLeast(1) else Int.MAX_VALUE
        font.splitter.splitLines(text, width, style, false) { _, start, end -> line(start, end) }
    }

    override fun indexAtWidth(text: String, width: Float): Int =
        font.splitter.plainIndexAtWidth(text, width.toInt().coerceAtLeast(0), style).coerceIn(0, text.length)

    override fun draw(pose: Matrix4f, text: String, start: Int, end: Int, x: Float, y: Float, scale: Float, color: Int, effects: UiTextEffects?) {
        if (end <= start) return
        val sequence = FormattedCharSequence.forward(text.substring(start, end), style)
        val target = if (UiTexturedBatch.isAvailable()) UiTextCapture else Minecraft.getInstance().renderBuffers().bufferSource()
        val shadow = effects?.shadowColor
        if (shadow != null && shadow ushr 24 >= 4) {
            val matrix = Matrix4f(pose).translate(x + effects.shadowX, y + effects.shadowY, 0f).scale(scale, scale, 1f)
            font.drawInBatch(sequence, 0f, 0f, withAlphaOf(shadow, color), false, matrix, target, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT)
        }
        val matrix = Matrix4f(pose).translate(x, y, 0f).scale(scale, scale, 1f)
        font.drawInBatch(sequence, 0f, 0f, color, false, matrix, target, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT)
    }

    private companion object {
        const val VANILLA_ASCENT = 7f
    }
}

internal fun withAlphaOf(color: Int, reference: Int): Int {
    val alpha = ((color ushr 24) and 0xFF) * ((reference ushr 24) and 0xFF) / 255
    return (color and 0x00FFFFFF) or (alpha shl 24)
}
