package com.dimalab.storymodengine.client.ui.text.font

import com.dimalab.storymodengine.client.ui.UiTextEffects
import com.dimalab.storymodengine.client.ui.render.UiTexturedBatch
import org.joml.Matrix4f

internal class MsdfFontFace(
    private val file: StbFontFile,
    private val atlas: UiGlyphAtlas,
    private val syntheticBold: Boolean,
    private val syntheticItalic: Boolean,
    private val fallback: VanillaFontFace,
) : UiFontFace {

    private val unitsPerEm: Float = CAP_HEIGHT / (file.outline('H'.code)?.bounds()?.get(3)?.toFloat()?.takeIf { it > 0.1f } ?: 0.7f)

    private val covered = HashMap<Int, Boolean>()

    private fun covers(codePoint: Int): Boolean = covered.getOrPut(codePoint) { file.glyphIndex(codePoint) != 0 }

    private val boldEm: Float = if (syntheticBold) SYNTHETIC_BOLD else 0f

    private val advances = HashMap<Int, Float>()
    private val kernings = HashMap<Long, Float>()

    override val isVanilla: Boolean get() = false

    override val ascent: Float get() = BASELINE

    override fun advance(codePoint: Int): Float =
        advances.getOrPut(codePoint) {
            if (covers(codePoint)) (file.advance(codePoint) + boldEm) * unitsPerEm else fallback.advance(codePoint)
        }

    override fun kerning(left: Int, right: Int): Float =
        kernings.getOrPut((left.toLong() shl 32) or (right.toLong() and 0xFFFFFFFFL)) {
            if (covers(left) && covers(right)) file.kerning(left, right) * unitsPerEm else 0f
        }

    override fun width(text: String, start: Int, end: Int): Float {
        var width = 0f
        var previous = -1
        var i = start
        while (i < end) {
            val codePoint = text.codePointAt(i)
            if (previous >= 0) width += kerning(previous, codePoint)
            width += advance(codePoint)
            previous = codePoint
            i += Character.charCount(codePoint)
        }
        return width
    }

    override fun splitLines(text: String, wrapWidth: Float, line: (start: Int, end: Int) -> Unit) {
        var lineStart = 0
        var x = 0f
        var previous = -1
        var lastSpace = -1
        var i = 0
        while (i < text.length) {
            val codePoint = text.codePointAt(i)
            val size = Character.charCount(codePoint)
            if (codePoint == '\n'.code) {
                line(lineStart, i)
                lineStart = i + size
                x = 0f
                previous = -1
                lastSpace = -1
                i += size
                continue
            }
            val step = advance(codePoint) + if (previous >= 0) kerning(previous, codePoint) else 0f
            if (codePoint == ' '.code) {
                lastSpace = i
            } else if (x + step > wrapWidth && i > lineStart) {
                if (lastSpace >= lineStart) {
                    line(lineStart, lastSpace)
                    lineStart = lastSpace + 1
                    i = lineStart
                } else {
                    line(lineStart, i)
                    lineStart = i
                }
                x = 0f
                previous = -1
                lastSpace = -1
                continue
            }
            x += step
            previous = codePoint
            i += size
        }
        if (lineStart < text.length) {
            line(lineStart, text.length)
        }
    }

    override fun indexAtWidth(text: String, width: Float): Int {
        var x = 0f
        var previous = -1
        var i = 0
        while (i < text.length) {
            val codePoint = text.codePointAt(i)
            val step = advance(codePoint) + if (previous >= 0) kerning(previous, codePoint) else 0f
            if (x + step > width) return i
            x += step
            previous = codePoint
            i += Character.charCount(codePoint)
        }
        return text.length
    }

    override fun draw(pose: Matrix4f, text: String, start: Int, end: Int, x: Float, y: Float, scale: Float, color: Int, effects: UiTextEffects?) {
        if (end <= start) return
        val baseline = y + ascent * scale
        if (effects != null) {
            if (effects.shadowColor != null && effects.shadowColor ushr 24 >= 4) {
                pass(pose, text, start, end, x + effects.shadowX, baseline + effects.shadowY, scale,
                    withAlphaOf(effects.shadowColor, color), 0f, effects.shadowSoftness)
            }
            if (effects.outlineColor != null && effects.outlineColor ushr 24 >= 4 && effects.outlineWidth > 0f) {
                pass(pose, text, start, end, x, baseline, scale, withAlphaOf(effects.outlineColor, color), effects.outlineWidth, 0f)
            }
        }
        pass(pose, text, start, end, x, baseline, scale, color, 0f, 0f)
        drawMissing(pose, text, start, end, x, y, scale, color)
    }

    private fun drawMissing(pose: Matrix4f, text: String, start: Int, end: Int, x: Float, y: Float, scale: Float, color: Int) {
        var pen = 0f
        var previous = -1
        var i = start
        while (i < end) {
            val codePoint = text.codePointAt(i)
            val size = Character.charCount(codePoint)
            if (previous >= 0) pen += kerning(previous, codePoint)
            if (!covers(codePoint)) {
                val glyph = String(Character.toChars(codePoint))
                fallback.draw(pose, glyph, 0, glyph.length, x + pen * scale, y + (BASELINE - fallback.ascent) * scale, scale, color, null)
            }
            pen += advance(codePoint)
            previous = codePoint
            i += size
        }
    }

    private fun pass(pose: Matrix4f, text: String, start: Int, end: Int, x: Float, baseline: Float, scale: Float, color: Int, expand: Float, softness: Float) {
        drawGlyphs(pose, x, baseline, scale, color, expand, softness) { consumer ->
            var pen = 0f
            var previous = -1
            var i = start
            while (i < end) {
                val codePoint = text.codePointAt(i)
                if (previous >= 0) pen += kerning(previous, codePoint)
                consumer(codePoint, pen)
                pen += advance(codePoint)
                previous = codePoint
                i += Character.charCount(codePoint)
            }
        }
    }

    fun drawGlyph(pose: Matrix4f, codePoint: Int, x: Float, baseline: Float, scale: Float, color: Int, expand: Float, softness: Float) {
        drawGlyphs(pose, x, baseline, scale, color, expand, softness) { consumer -> consumer(codePoint, 0f) }
    }

    private inline fun drawGlyphs(
        pose: Matrix4f, x: Float, baseline: Float, scale: Float, color: Int, expand: Float, softness: Float,
        glyphs: ((Int, Float) -> Unit) -> Unit,
    ) {
        val emToScreen = unitsPerEm * scale
        if (emToScreen <= 0f) return
        val rangeEm = (atlas.rangePx / atlas.pixelsPerEm).toFloat()
        val fieldPerUnit = 1f / (rangeEm * emToScreen)
        val expandField = (expand * fieldPerUnit + boldEm / 2f / rangeEm).coerceIn(-MAX_FIELD, MAX_FIELD)
        val softField = (softness * fieldPerUnit).coerceIn(0f, (MAX_FIELD - expandField).coerceAtLeast(0f) * 2f)
        val unitRange = (atlas.rangePx / UiGlyphAtlas.PAGE_SIZE).toFloat()
        val shear = if (syntheticItalic) ITALIC_SHEAR else 0f
        glyphs { codePoint, pen ->
            if (!covers(codePoint)) return@glyphs
            val glyph = atlas.glyph(codePoint) ?: return@glyphs
            val originX = x + pen * scale
            val left = originX + glyph.left * emToScreen
            val right = originX + glyph.right * emToScreen
            val top = baseline - glyph.top * emToScreen
            val bottom = baseline - glyph.bottom * emToScreen
            UiTexturedBatch.glyph(
                pose, glyph.textureId,
                left + (baseline - top) * shear, top,
                left + (baseline - bottom) * shear, bottom,
                right + (baseline - bottom) * shear, bottom,
                right + (baseline - top) * shear, top,
                glyph.u0, glyph.v0, glyph.u1, glyph.v1,
                color, unitRange, expandField, softField,
            )
        }
    }

    private companion object {
        const val CAP_HEIGHT = 6.6f

        const val BASELINE = 7f

        const val SYNTHETIC_BOLD = 0.035f
        const val ITALIC_SHEAR = 0.21f

        const val MAX_FIELD = 0.48f
    }
}
