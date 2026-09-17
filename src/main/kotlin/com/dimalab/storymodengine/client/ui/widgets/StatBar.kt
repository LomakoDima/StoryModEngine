package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin

enum class UiStatBarVariant { NORMAL, BOSS, COMPACT }

private class StatBarAnimation {
    var shown = Float.NaN
    var ghost = Float.NaN
    var lastTarget = Float.NaN
    var ghostHold = 0f
    var flash = 0f
}

@Composable
fun StatBar(
    value: Float,
    max: Float,
    color: Int,
    variant: UiStatBarVariant = UiStatBarVariant.NORMAL,
    segments: Int = 0,
    label: String? = null,
    showNumbers: Boolean = true,
    length: Float = 120f,
    id: String? = null,
    modifier: Modifier = Modifier,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val anim = remember { StatBarAnimation() }
    val fraction = if (max <= 0f) 0f else (value / max).coerceIn(0f, 1f)
    val barHeight = when (variant) {
        UiStatBarVariant.NORMAL -> 8f
        UiStatBarVariant.BOSS -> 10f
        UiStatBarVariant.COMPACT -> 3f
    }
    val barWidth = if (variant == UiStatBarVariant.BOSS) length * 1.6f else length

    Column(id = id, modifier = Modifier.gap(2f).then(modifier)) {
        if (variant != UiStatBarVariant.COMPACT && (label != null || showNumbers)) {
            Row(modifier = Modifier.width(UiLength.Px(barWidth)).alignItems(UiAlign.SPACE_BETWEEN, UiAlign.CENTER)) {
                Text(label ?: "", modifier = Modifier.textWrap(false).foreground(colors.text).then(if (variant == UiStatBarVariant.BOSS) Modifier.fontStyle(bold = true) else Modifier))
                if (showNumbers) {
                    Text(
                        "${formatStat(value)} / ${formatStat(max)}",
                        modifier = Modifier.textWrap(false).foreground(colors.textMuted),
                    )
                }
            }
        }
        Canvas(modifier = Modifier.size(UiLength.Px(barWidth), UiLength.Px(barHeight))) {
            val dt = deltaSeconds
            if (anim.shown.isNaN()) {
                anim.shown = fraction
                anim.ghost = fraction
                anim.lastTarget = fraction
            }
            if (fraction < anim.lastTarget - 0.0001f) {
                anim.ghost = kotlin.math.max(anim.ghost, anim.shown)
                anim.ghostHold = GHOST_HOLD
            } else if (fraction > anim.lastTarget + 0.0001f) {
                anim.flash = 1f
            }
            anim.lastTarget = fraction
            anim.shown += (fraction - anim.shown) * (1f - exp(-dt / 0.04f))
            if (abs(anim.shown - fraction) < 0.0005f) anim.shown = fraction
            if (anim.ghostHold > 0f) {
                anim.ghostHold -= dt
            } else {
                anim.ghost += (fraction - anim.ghost) * (1f - exp(-dt / 0.15f))
            }
            if (anim.ghost < anim.shown) anim.ghost = anim.shown
            anim.flash = (anim.flash - dt / FLASH_TIME).coerceAtLeast(0f)

            val radius = barHeight / 2f
            rect(0f, 0f, width, height, withAlpha(0xFF000000.toInt(), 0xA0), radius = radius, borderWidth = 1f, borderColor = withAlpha(colors.border, 0xC0))
            val inset = 1f
            val innerW = width - inset * 2f
            val innerH = height - inset * 2f
            if (anim.ghost > anim.shown) {
                rect(inset, inset, innerW * anim.ghost, innerH, lerpColor(color, 0xFFFFFFFF.toInt(), 0.55f), radius = radius - inset)
            }
            if (anim.shown > 0f) {
                val low = fraction < 0.25f
                val pulse = if (low) 0.75f + 0.25f * sin(seconds * 8f) else 1f
                val fill = withAlphaFraction(color, pulse)
                if (variant == UiStatBarVariant.BOSS) {
                    rect(inset, inset, innerW * anim.shown, innerH, lerpColor(color, 0xFFFFFFFF.toInt(), 0.25f), radius = radius - inset, gradientTo = fill, gradientAngle = 90f)
                } else {
                    rect(inset, inset, innerW * anim.shown, innerH, fill, radius = radius - inset)
                }
                rect(inset, inset, innerW * anim.shown, innerH * 0.4f, withAlpha(0xFFFFFFFF.toInt(), 0x30), radius = radius - inset)
            }
            if (anim.flash > 0f) {
                rect(inset, inset, innerW * anim.shown, innerH, withAlpha(0xFFFFFFFF.toInt(), (anim.flash * 170f).toInt()), radius = radius - inset)
            }
            if (segments > 1) {
                for (i in 1 until segments) {
                    val x = inset + innerW * i / segments
                    rect(floor(x), inset, 1f, innerH, withAlpha(0xFF000000.toInt(), 0x80))
                }
            }
        }
    }
}

private fun withAlphaFraction(color: Int, alpha: Float): Int = UiCanvas.withAlphaFraction(color, alpha)

private fun formatStat(value: Float): String =
    if (value == floor(value)) value.toInt().toString() else String.format(Locale.ROOT, "%.1f", value)

private const val GHOST_HOLD = 0.4f
private const val FLASH_TIME = 0.3f
