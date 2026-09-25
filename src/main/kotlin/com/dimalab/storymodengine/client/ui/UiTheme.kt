package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import com.dimalab.storymodengine.client.ui.motion.UiEasing

data class UiThemeColors(
    val surface: Int,
    val surfaceSunken: Int,
    val surfaceRaised: Int,
    val surfaceOverlay: Int,
    val surfaceHover: Int,
    val surfacePressed: Int,
    val surfaceSelected: Int,
    val surfaceSelectedHover: Int,
    val border: Int,
    val borderSubtle: Int,
    val borderStrong: Int,
    val borderHover: Int,
    val text: Int,
    val textMuted: Int,
    val textDisabled: Int,
    val accent: Int,
    val accentHover: Int,
    val accentPressed: Int,
    val accentSubtle: Int,
    val onAccent: Int,
    val success: Int,
    val successSubtle: Int,
    val warning: Int,
    val warningSubtle: Int,
    val danger: Int,
    val dangerHover: Int,
    val dangerPressed: Int,
    val dangerSubtle: Int,
    val info: Int,
    val infoSubtle: Int,
    val track: Int,
    val focusRing: Int,
    val selection: Int,
    val caret: Int,
    val tooltip: Int,
    val scrim: Int,
)

data class UiTheme(
    val colors: UiThemeColors,
    val radius: Float = UiRadius.MD,
    val transitionMillis: Long = 120L,
    val disabledOpacity: Float = 0.45f,
    val fontFamily: String? = null,
    val density: UiDensity = UiDensity.COMFORTABLE,
) {
    val metrics: UiMetrics get() = UiMetrics.of(density)

    companion object {
        val Dark = UiTheme(
            UiThemeColors(
                surface = 0xFF1A1D22.toInt(),
                surfaceSunken = 0xFF121418.toInt(),
                surfaceRaised = 0xFF23272E.toInt(),
                surfaceOverlay = 0xFF2A2F37.toInt(),
                surfaceHover = 0xFF313842.toInt(),
                surfacePressed = 0xFF1B1F25.toInt(),
                surfaceSelected = 0xFF23405F.toInt(),
                surfaceSelectedHover = 0xFF2B4D71.toInt(),
                border = 0xFF343A44.toInt(),
                borderSubtle = 0xFF262A31.toInt(),
                borderStrong = 0xFF4A515E.toInt(),
                borderHover = 0xFF4A515E.toInt(),
                text = 0xFFE6EAF0.toInt(),
                textMuted = 0xFF98A1AF.toInt(),
                textDisabled = 0xFF5F6874.toInt(),
                accent = 0xFF3B82F6.toInt(),
                accentHover = 0xFF5B9BFF.toInt(),
                accentPressed = 0xFF2A6CD8.toInt(),
                accentSubtle = 0x333B82F6,
                onAccent = 0xFFFFFFFF.toInt(),
                success = 0xFF3FB950.toInt(),
                successSubtle = 0x333FB950,
                warning = 0xFFD29922.toInt(),
                warningSubtle = 0x33D29922,
                danger = 0xFFE5534B.toInt(),
                dangerHover = 0xFFF06B63.toInt(),
                dangerPressed = 0xFFBE423B.toInt(),
                dangerSubtle = 0x33E5534B,
                info = 0xFF58A6FF.toInt(),
                infoSubtle = 0x3358A6FF,
                track = 0xFF2C323B.toInt(),
                focusRing = 0xFF7FB3FF.toInt(),
                selection = 0x663B82F6,
                caret = 0xFFE6EAF0.toInt(),
                tooltip = 0xF2101317.toInt(),
                scrim = 0x99000000.toInt(),
            ),
        )
    }
}

val LocalUiTheme = staticCompositionLocalOf { UiTheme.Dark }

@Composable
fun UiThemeProvider(theme: UiTheme, content: UiContent) {
    val family = theme.fontFamily
    if (family == null) {
        CompositionLocalProvider(LocalUiTheme provides theme, content = content)
    } else {
        CompositionLocalProvider(LocalUiTheme provides theme) {
            Box(modifier = Modifier.fontFamily(family), content = content)
        }
    }
}

fun UiTheme.elevation(level: Int): Modifier = when {
    level <= 0 -> Modifier.shadows()
    level == 1 -> Modifier.shadow(offsetY = 1f, blur = 3f, color = 0x40000000)
    level == 2 -> Modifier.shadows(UiShadow(offsetY = 4f, blur = 10f, color = 0x55000000), UiShadow(offsetY = 1f, blur = 2f, color = 0x30000000))
    else -> Modifier.shadows(UiShadow(offsetY = 12f, blur = 32f, color = 0x70000000), UiShadow(offsetY = 2f, blur = 6f, color = 0x40000000))
}

internal fun UiTheme.focusRing(radius: Float = this.radius): Modifier =
    Modifier.focusVisible { border(1.5f, colors.focusRing, radius) }

internal fun UiTheme.disabledLook(): Modifier =
    Modifier.disabled { opacity(disabledOpacity).cursor(UiCursorShape.NOT_ALLOWED) }

internal fun UiTheme.transitions(vararg properties: String): Modifier =
    Modifier.transition(*properties.map { UiTransitionSpec(it, transitionMillis, UiEasing.EASE_OUT) }.toTypedArray())

fun lerpColor(from: Int, to: Int, t: Float): Int {
    val clamped = t.coerceIn(0f, 1f)
    fun channel(shift: Int): Int {
        val a = (from ushr shift) and 0xFF
        val b = (to ushr shift) and 0xFF
        return (a + (b - a) * clamped).toInt().coerceIn(0, 255) shl shift
    }
    return channel(24) or channel(16) or channel(8) or channel(0)
}

fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)
