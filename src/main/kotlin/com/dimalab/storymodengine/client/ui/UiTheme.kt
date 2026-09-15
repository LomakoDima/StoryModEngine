package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import com.dimalab.storymodengine.client.ui.motion.UiEasing

/** Every colour the built-in widgets paint with, ARGB. */
data class UiThemeColors(
    val surface: Int,
    val surfaceRaised: Int,
    val surfaceHover: Int,
    val surfacePressed: Int,
    val border: Int,
    val borderHover: Int,
    val text: Int,
    val textMuted: Int,
    val accent: Int,
    val accentHover: Int,
    val accentPressed: Int,
    val onAccent: Int,
    val danger: Int,
    val dangerHover: Int,
    val dangerPressed: Int,
    val track: Int,
    val focusRing: Int,
    val selection: Int,
    val caret: Int,
    val tooltip: Int,
)

/**
 * How the built-in widgets look. Every widget builds its default look from the theme in [LocalUiTheme] and applies the
 * caller's `modifier` after it, so any property — hover and focus looks included — can still be overridden per widget;
 * [UiThemeProvider] changes it for a whole subtree.
 */
data class UiTheme(
    val colors: UiThemeColors,
    val radius: Float = 4f,
    val transitionMillis: Long = 120L,
    val disabledOpacity: Float = 0.45f,
) {
    companion object {
        val Dark = UiTheme(
            UiThemeColors(
                surface = 0xFF1E2127.toInt(),
                surfaceRaised = 0xFF2A2E36.toInt(),
                surfaceHover = 0xFF343944.toInt(),
                surfacePressed = 0xFF23272E.toInt(),
                border = 0xFF4A5160.toInt(),
                borderHover = 0xFF6A7385.toInt(),
                text = 0xFFE3E8F0.toInt(),
                textMuted = 0xFF8A94A6.toInt(),
                accent = 0xFF4F8FE6.toInt(),
                accentHover = 0xFF6AA6F2.toInt(),
                accentPressed = 0xFF3C77C4.toInt(),
                onAccent = 0xFFFFFFFF.toInt(),
                danger = 0xFFD9534F.toInt(),
                dangerHover = 0xFFE56B67.toInt(),
                dangerPressed = 0xFFB94541.toInt(),
                track = 0xFF3A404C.toInt(),
                focusRing = 0xFF8FB8FF.toInt(),
                selection = 0x735F8CCD,
                caret = 0xFFF0F6FF.toInt(),
                tooltip = 0xF2141821.toInt(),
            ),
        )
    }
}

val LocalUiTheme = staticCompositionLocalOf { UiTheme.Dark }

/** Gives [content] a different [theme]. */
@Composable
fun UiThemeProvider(theme: UiTheme, content: UiContent) {
    CompositionLocalProvider(LocalUiTheme provides theme, content = content)
}

/** A ring around a control focused from the keyboard. */
internal fun UiTheme.focusRing(radius: Float = this.radius): Modifier =
    Modifier.focusVisible { border(1.5f, colors.focusRing, radius) }

/** A control that cannot be used: faded, with the not-allowed pointer. */
internal fun UiTheme.disabledLook(): Modifier =
    Modifier.disabled { opacity(disabledOpacity).cursor(UiCursorShape.NOT_ALLOWED) }

/** The theme's timing for the given transition names. */
internal fun UiTheme.transitions(vararg properties: String): Modifier =
    Modifier.transition(*properties.map { UiTransitionSpec(it, transitionMillis, UiEasing.EASE_OUT) }.toTypedArray())

/** Straight-alpha ARGB interpolation, channel by channel. */
fun lerpColor(from: Int, to: Int, t: Float): Int {
    val clamped = t.coerceIn(0f, 1f)
    fun channel(shift: Int): Int {
        val a = (from ushr shift) and 0xFF
        val b = (to ushr shift) and 0xFF
        return (a + (b - a) * clamped).toInt().coerceIn(0, 255) shl shift
    }
    return channel(24) or channel(16) or channel(8) or channel(0)
}

/** [color] with its alpha replaced by [alpha] (0–255). */
fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)
