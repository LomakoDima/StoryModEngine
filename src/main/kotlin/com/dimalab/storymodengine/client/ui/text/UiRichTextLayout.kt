package com.dimalab.storymodengine.client.ui

import com.dimalab.storymodengine.common.text.RichTextDocument
import com.dimalab.storymodengine.common.text.RichTextEffect
import com.dimalab.storymodengine.client.ui.text.font.UiFontFace
import com.dimalab.storymodengine.client.ui.text.font.UiFonts
import com.dimalab.storymodengine.common.text.RichTextStyle
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Style
import net.minecraft.resources.ResourceLocation
import net.minecraft.util.FormattedCharSequence
import net.minecraft.world.item.ItemStack
import net.minecraftforge.registries.ForgeRegistries
import java.util.IdentityHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

internal class UiRichUnit(
    val index: Int,
    val codePoint: Int,
    val face: UiFontFace,
    val style: Style,
    val color: Int?,
    val effects: List<RichTextEffect>,
    val textEffects: UiTextEffects?,
    val icon: ItemStack?,
    val advance: Float,
    val gradientT: Float,
) {
    val isBreak: Boolean get() = codePoint == '\n'.code
    val isSpace: Boolean get() = codePoint == ' '.code

    val isStatic: Boolean get() = effects.isEmpty() && icon == null && !(style.isObfuscated && !face.isVanilla)
}

internal class UiRichLine(val units: IntArray, val xs: FloatArray, val width: Float)

internal class UiRichTextLayout(val units: List<UiRichUnit>, val lines: List<UiRichLine>, val width: Float) {

    companion object {

        fun units(document: RichTextDocument, family: String?, bold: Boolean, italic: Boolean, nodeEffects: UiTextEffects?): List<UiRichUnit> {
            val out = ArrayList<UiRichUnit>(document.unitCount() + 4)
            var unitIndex = 0
            val gradientCounts = IdentityHashMap<RichTextEffect.Gradient, IntArray>()
            for (span in document.spans()) {
                val gradients = span.style().effects().filterIsInstance<RichTextEffect.Gradient>()
                if (gradients.isEmpty()) continue
                val count = when (span) {
                    is RichTextDocument.Run -> span.text().codePoints().filter { it != '\n'.code }.count().toInt()
                    else -> 1
                }
                for (gradient in gradients) {
                    gradientCounts.getOrPut(gradient) { IntArray(1) }[0] += count
                }
            }
            val gradientSeen = IdentityHashMap<RichTextEffect.Gradient, IntArray>()

            fun gradientT(effects: List<RichTextEffect>): Float {
                val gradient = effects.lastOrNull { it is RichTextEffect.Gradient } as RichTextEffect.Gradient? ?: return 0f
                val total = gradientCounts[gradient]?.get(0) ?: 1
                val seen = gradientSeen.getOrPut(gradient) { IntArray(1) }
                val t = if (total <= 1) 0f else seen[0].toFloat() / (total - 1)
                seen[0]++
                return t
            }

            for (span in document.spans()) {
                val rich = span.style()
                val spanBold = bold || rich.bold()
                val spanItalic = italic || rich.italic()
                val face = UiFonts.face(rich.font() ?: family, spanBold, spanItalic)
                val style = Style.EMPTY
                    .withBold(spanBold)
                    .withItalic(spanItalic)
                    .withUnderlined(rich.underline())
                    .withStrikethrough(rich.strikethrough())
                    .withObfuscated(rich.obfuscated())
                val color = rich.color()
                val effects = rich.effects()
                val textEffects = mergeEffects(nodeEffects, rich)
                when (span) {
                    is RichTextDocument.Run -> {
                        span.text().codePoints().forEach { codePoint ->
                            if (codePoint == '\n'.code) {
                                out += UiRichUnit(-1, codePoint, face, style, color, effects, textEffects, null, 0f, 0f)
                            } else {
                                val advance = if (face.isVanilla) {
                                    Minecraft.getInstance().font.width(FormattedCharSequence.codepoint(codePoint, style)).toFloat()
                                } else {
                                    face.advance(codePoint)
                                }
                                out += UiRichUnit(unitIndex++, codePoint, face, style, color, effects, textEffects, null, advance, gradientT(effects))
                            }
                        }
                    }
                    is RichTextDocument.Icon -> {
                        val stack = iconStack(span.itemId(), span.count())
                        out += UiRichUnit(unitIndex++, RichTextDocument.ICON, face, style, color, effects, textEffects, stack, UiFontFace.LINE_HEIGHT + 1f, gradientT(effects))
                    }
                    else -> Unit
                }
            }
            for (i in 0 until out.size - 1) {
                val a = out[i]
                val b = out[i + 1]
                if (!a.face.isVanilla && a.face === b.face && a.icon == null && b.icon == null && !a.isBreak && !b.isBreak) {
                    val kerning = a.face.kerning(a.codePoint, b.codePoint)
                    if (kerning != 0f) {
                        out[i] = UiRichUnit(a.index, a.codePoint, a.face, a.style, a.color, a.effects, a.textEffects, a.icon, a.advance + kerning, a.gradientT)
                    }
                }
            }
            return out
        }

        private fun mergeEffects(node: UiTextEffects?, rich: RichTextStyle): UiTextEffects? {
            if (rich.outline() == null && rich.glow() == null && rich.shadow() == null) {
                return node
            }
            var effects = node ?: UiTextEffects()
            rich.outline()?.let { effects = effects.copy(outlineWidth = it.width(), outlineColor = it.color()) }
            rich.glow()?.let { effects = effects.copy(glowRadius = it.radius(), glowColor = it.color()) }
            rich.shadow()?.let { effects = effects.copy(shadowX = it.x(), shadowY = it.y(), shadowColor = it.color(), shadowSoftness = it.softness()) }
            return effects
        }

        fun build(units: List<UiRichUnit>, wrapWidth: Float): UiRichTextLayout {
            val lines = ArrayList<UiRichLine>()
            val lineUnits = ArrayList<Int>()
            val lineXs = ArrayList<Float>()
            var x = 0f
            var contentWidth = 0f

            fun finish() {
                lines += UiRichLine(lineUnits.toIntArray(), lineXs.toFloatArray(), contentWidth)
                lineUnits.clear()
                lineXs.clear()
                x = 0f
                contentWidth = 0f
            }

            fun place(index: Int) {
                val unit = units[index]
                lineUnits += index
                lineXs += x
                x += unit.advance
                if (!unit.isSpace) {
                    contentWidth = x
                }
            }

            var i = 0
            while (i < units.size) {
                val unit = units[i]
                when {
                    unit.isBreak -> {
                        finish()
                        i++
                    }
                    unit.isSpace -> {
                        place(i)
                        i++
                    }
                    else -> {
                        var end = i
                        var wordWidth = 0f
                        while (end < units.size && !units[end].isSpace && !units[end].isBreak) {
                            wordWidth += units[end].advance
                            end++
                        }
                        if (lineUnits.isNotEmpty() && x + wordWidth > wrapWidth) {
                            finish()
                        }
                        for (k in i until end) {
                            if (lineUnits.isNotEmpty() && x + units[k].advance > wrapWidth && wordWidth > wrapWidth) {
                                finish()
                            }
                            place(k)
                        }
                        i = end
                    }
                }
            }
            finish()
            return UiRichTextLayout(units, lines, lines.maxOfOrNull { it.width } ?: 0f)
        }

        private fun iconStack(rawId: String, count: Int): ItemStack {
            val id = ResourceLocation.tryParse(if (rawId.contains(":")) rawId else "minecraft:$rawId") ?: return ItemStack.EMPTY
            if (!ForgeRegistries.ITEMS.containsKey(id)) {
                return ItemStack.EMPTY
            }
            val item = ForgeRegistries.ITEMS.getValue(id) ?: return ItemStack.EMPTY
            return ItemStack(item, count)
        }
    }
}

internal class UiRichEffectResult {
    var dx = 0f
    var dy = 0f
    var color: Int? = null
    var alpha = 1f

    fun reset() {
        dx = 0f
        dy = 0f
        color = null
        alpha = 1f
    }
}

internal object UiRichEffects {

    fun evaluate(unit: UiRichUnit, seconds: Float, baseColor: Int, out: UiRichEffectResult) {
        out.reset()
        val index = unit.index.coerceAtLeast(0)
        for (effect in unit.effects) {
            when (effect) {
                is RichTextEffect.Wave ->
                    out.dy += sin(seconds * effect.speed() - index * effect.frequency()) * effect.amplitude()
                is RichTextEffect.Shake -> {
                    val step = floor(seconds * effect.speed()).toInt()
                    out.dx += hash(index, step, 17) * effect.amplitude()
                    out.dy += hash(index, step, 59) * effect.amplitude()
                }
                is RichTextEffect.Rainbow -> {
                    val hue = fract(index * effect.frequency() * 0.1f + seconds * effect.speed())
                    out.color = hsv(hue, 0.75f, 1f)
                }
                is RichTextEffect.Gradient -> {
                    var t = unit.gradientT
                    if (effect.speed() > 0f) {
                        val phase = fract(t * 0.5f + seconds * effect.speed() * 0.25f) * 2f
                        t = if (phase > 1f) 2f - phase else phase
                    }
                    out.color = lerpColor(effect.from(), effect.to(), t)
                }
                is RichTextEffect.Pulse -> {
                    val wave = 0.5f + 0.5f * cos((seconds * effect.speed() * 2f * PI.toFloat()) - index * 0.25f)
                    out.alpha *= effect.min() + (1f - effect.min()) * wave
                }
                else -> Unit
            }
        }
        if (out.color == null) {
            out.color = baseColor
        }
    }

    private fun hash(index: Int, step: Int, salt: Int): Float {
        var h = index * 374761393 + step * 668265263 + salt * 1013904223
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0xFFFF) / 32767.5f - 1f
    }

    private fun fract(value: Float): Float = value - floor(value)

    private fun hsv(hue: Float, saturation: Float, value: Float): Int {
        val h = hue * 6f
        val sector = floor(h).toInt() % 6
        val f = h - floor(h)
        val p = value * (1f - saturation)
        val q = value * (1f - f * saturation)
        val t = value * (1f - (1f - f) * saturation)
        val (r, g, b) = when (sector) {
            0 -> Triple(value, t, p)
            1 -> Triple(q, value, p)
            2 -> Triple(p, value, t)
            3 -> Triple(p, q, value)
            4 -> Triple(t, p, value)
            else -> Triple(value, p, q)
        }
        return (0xFF shl 24) or ((r * 255f).toInt() shl 16) or ((g * 255f).toInt() shl 8) or (b * 255f).toInt()
    }
}
