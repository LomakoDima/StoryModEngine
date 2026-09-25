package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable

object UiSpacing {
    const val XXS = 2f
    const val XS = 4f
    const val SM = 6f
    const val MD = 8f
    const val LG = 12f
    const val XL = 16f
    const val XXL = 24f
}

object UiRadius {
    const val SM = 3f
    const val MD = 5f
    const val LG = 8f
    const val PILL = 999f
}

enum class UiDensity { COMPACT, COMFORTABLE }

enum class UiTextRole { CAPTION, BODY, BODY_STRONG, SUBTITLE, TITLE, DISPLAY }

data class UiMetrics(
    val caption: Float,
    val body: Float,
    val subtitle: Float,
    val title: Float,
    val display: Float,
    val rowHeight: Float,
    val controlHeight: Float,
    val controlHeightSmall: Float,
    val icon: Float,
    val iconSmall: Float,
    val iconLarge: Float,
    val paddingX: Float,
    val paddingY: Float,
    val gap: Float,
    val indent: Float,
) {
    fun font(role: UiTextRole): Float = when (role) {
        UiTextRole.CAPTION -> caption
        UiTextRole.BODY, UiTextRole.BODY_STRONG -> body
        UiTextRole.SUBTITLE -> subtitle
        UiTextRole.TITLE -> title
        UiTextRole.DISPLAY -> display
    }

    companion object {
        val Compact = UiMetrics(
            caption = 7f,
            body = 8f,
            subtitle = 9f,
            title = 11f,
            display = 14f,
            rowHeight = 14f,
            controlHeight = 16f,
            controlHeightSmall = 13f,
            icon = 10f,
            iconSmall = 8f,
            iconLarge = 14f,
            paddingX = 6f,
            paddingY = 3f,
            gap = 4f,
            indent = 10f,
        )

        val Comfortable = UiMetrics(
            caption = 8f,
            body = 9.5f,
            subtitle = 11f,
            title = 13f,
            display = 16.5f,
            rowHeight = 18f,
            controlHeight = 20f,
            controlHeightSmall = 16f,
            icon = 12f,
            iconSmall = 10f,
            iconLarge = 17f,
            paddingX = 9f,
            paddingY = 4.5f,
            gap = 6f,
            indent = 13f,
        )

        fun of(density: UiDensity): UiMetrics = when (density) {
            UiDensity.COMPACT -> Compact
            UiDensity.COMFORTABLE -> Comfortable
        }
    }
}

@Composable
fun Modifier.textStyle(role: UiTextRole, color: Int? = null): Modifier {
    val theme = LocalUiTheme.current
    val bold = role == UiTextRole.BODY_STRONG || role == UiTextRole.TITLE || role == UiTextRole.DISPLAY
    val weight = if (bold) Modifier.fontStyle(bold = true) else Modifier
    val tinted = if (color != null) Modifier.foreground(color) else Modifier
    return this.fontSize(theme.metrics.font(role)).then(weight).then(tinted)
}

fun UiTheme.interactive(
    background: Int? = null,
    hover: Int = colors.surfaceHover,
    pressed: Int = colors.surfacePressed,
    radius: Float = UiRadius.MD,
    ring: Boolean = true,
    cursor: UiCursorShape = UiCursorShape.POINTER,
    enabled: Boolean = true,
): Modifier {
    var modifier = Modifier
        .then(if (background != null) Modifier.background(background) else Modifier)
        .borderRadius(radius)
        .cursor(cursor)
        .then(transitions("background", "border", "color"))
        .hovered { background(hover) }
        .pressed { background(pressed) }
    if (ring) {
        modifier = modifier.focusable().then(focusRing(radius))
    }
    return modifier.then(disabledLook()).disabled(!enabled)
}

fun UiTheme.selectable(selected: Boolean, radius: Float = UiRadius.SM): Modifier =
    if (selected) {
        Modifier
            .background(colors.surfaceSelected)
            .borderRadius(radius)
            .foreground(colors.text)
            .then(transitions("background", "color"))
            .hovered { background(colors.surfaceSelectedHover) }
    } else {
        Modifier
            .borderRadius(radius)
            .then(transitions("background", "color"))
            .hovered { background(colors.surfaceHover) }
            .pressed { background(colors.surfacePressed) }
    }

fun UiTheme.panel(level: Int = 1, radius: Float = UiRadius.MD, floating: Boolean = false): Modifier = Modifier
    .background(if (level <= 0) colors.surface else if (level == 1) colors.surfaceRaised else colors.surfaceOverlay)
    .borderRadius(radius)
    .border(1f, if (floating) colors.border else colors.borderSubtle, radius)
    .then(if (floating) elevation(3) else Modifier)
