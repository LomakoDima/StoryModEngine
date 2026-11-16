package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable

@Composable
fun IconButton(
    icon: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    selected: Boolean = false,
    tooltip: String? = null,
    size: Float? = null,
    variant: UiButtonVariant = UiButtonVariant.GHOST,
    id: String? = null,
    modifier: Modifier = Modifier,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val metrics = theme.metrics
    val box = size ?: metrics.controlHeight
    val tint = when {
        !enabled -> colors.textDisabled
        selected -> colors.accent
        else -> colors.textMuted
    }
    val look = Modifier
        .size(UiLength.Px(box), UiLength.Px(box))
        .centerItems()
        .then(if (selected) Modifier.background(colors.accentSubtle) else Modifier)
        .then(theme.interactive(radius = UiRadius.SM, enabled = enabled))
        .onClick { if (enabled) onClick() }
        .onKeyInput { event -> enabled && activatesControl(event.key).also { if (it) onClick() } }
    val content: UiContent = {
        Icon(icon, size = metrics.icon, color = tint)
    }
    if (tooltip != null) {
        Tooltip(tooltip) {
            Box(id = id, modifier = look then modifier, content = content)
        }
    } else {
        Box(id = id, modifier = look then modifier, content = content)
    }
}

@Composable
fun ToolButton(
    title: String,
    icon: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    selected: Boolean = false,
    width: Float? = null,
    id: String? = null,
    modifier: Modifier = Modifier,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val metrics = theme.metrics
    val tint = when {
        !enabled -> colors.textDisabled
        selected -> colors.accent
        else -> colors.textMuted
    }
    Column(
        id = id,
        modifier = Modifier
            .then(if (width != null) Modifier.width(UiLength.Px(width)) else Modifier)
            .padding(UiSpacing.XS, UiSpacing.XS)
            .gap(UiSpacing.XXS)
            .centerItems()
            .then(if (selected) Modifier.background(colors.accentSubtle) else Modifier)
            .then(theme.interactive(radius = UiRadius.SM, enabled = enabled))
            .onClick { if (enabled) onClick() }
            .then(modifier),
    ) {
        Icon(icon, size = metrics.iconLarge, color = tint)
        Text(
            title,
            modifier = Modifier
                .width(UiLength.Percent(100f))
                .textWrap(false)
                .textOverflow(UiTextOverflow.ELLIPSIS)
                .textAlign(UiAlign.CENTER)
                .textStyle(UiTextRole.CAPTION, if (enabled) colors.textMuted else colors.textDisabled),
        )
    }
}

@Composable
fun TileButton(
    title: String,
    icon: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    enabled: Boolean = true,
    subtitle: String? = null,
    width: Float? = null,
    id: String? = null,
    modifier: Modifier = Modifier,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val metrics = theme.metrics
    val tint = when {
        !enabled -> colors.textDisabled
        selected -> colors.accent
        else -> colors.textMuted
    }
    Column(
        id = id,
        modifier = Modifier
            .width(UiLength.Px(width ?: (metrics.iconLarge * 4.2f)))
            .padding(UiSpacing.XS, UiSpacing.SM)
            .gap(UiSpacing.XXS)
            .centerItems()
            .background(if (selected) colors.surfaceSelected else colors.surfaceRaised)
            .border(1f, if (selected) colors.accent else colors.borderSubtle, UiRadius.MD)
            .borderRadius(UiRadius.MD)
            .cursor(UiCursorShape.POINTER)
            .then(theme.transitions("background", "border"))
            .hovered { background(if (selected) colors.surfaceSelectedHover else colors.surfaceHover) }
            .then(theme.disabledLook())
            .disabled(!enabled)
            .onClick { if (enabled) onClick() }
            .then(modifier),
    ) {
        Icon(icon, size = metrics.iconLarge, color = tint)
        Text(
            title,
            modifier = Modifier
                .width(UiLength.Percent(100f))
                .textWrap(false)
                .textOverflow(UiTextOverflow.ELLIPSIS)
                .textAlign(UiAlign.CENTER)
                .textStyle(UiTextRole.CAPTION, if (selected) colors.text else colors.textMuted),
        )
        if (subtitle != null) {
            Text(
                subtitle,
                modifier = Modifier
                    .width(UiLength.Percent(100f))
                    .textWrap(false)
                    .textOverflow(UiTextOverflow.ELLIPSIS)
                    .textAlign(UiAlign.CENTER)
                    .textStyle(UiTextRole.CAPTION, colors.textDisabled),
            )
        }
    }
}

@Composable
fun SectionHeader(title: String, trailing: UiContent? = null, modifier: Modifier = Modifier) {
    val theme = LocalUiTheme.current
    Row(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(0f, UiSpacing.XS)
            .gap(UiSpacing.SM)
            .alignItems(UiAlign.SPACE_BETWEEN, UiAlign.CENTER)
            .then(modifier),
    ) {
        Text(
            title.uppercase(),
            modifier = Modifier
                .grow(1f)
                .textWrap(false)
                .textOverflow(UiTextOverflow.ELLIPSIS)
                .textStyle(UiTextRole.CAPTION, theme.colors.textMuted),
        )
        if (trailing != null) {
            Row(modifier = Modifier.gap(UiSpacing.XXS).alignItems(UiAlign.END, UiAlign.CENTER), content = trailing)
        }
    }
}

const val EXPERIMENTAL_FILL = 0xFFE9A23B.toInt()
const val EXPERIMENTAL_TEXT = 0xFF2A1A04.toInt()

@Composable
fun ExperimentalBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = Modifier
            .padding(5f, 1.5f)
            .centerItems()
            .background(EXPERIMENTAL_FILL)
            .borderRadius(UiRadius.SM)
            .inputTransparent()
            .then(modifier),
    ) {
        Text(
            "EXPERIMENTAL",
            modifier = Modifier
                .textWrap(false)
                .textStyle(UiTextRole.CAPTION, EXPERIMENTAL_TEXT)
                .fontStyle(bold = true),
        )
    }
}

@Composable
fun Badge(text: String, color: Int? = null, background: Int? = null, modifier: Modifier = Modifier) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    Box(
        modifier = Modifier
            .padding(UiSpacing.XS, 1f)
            .background(background ?: colors.accentSubtle)
            .borderRadius(UiRadius.PILL)
            .inputTransparent()
            .then(modifier),
    ) {
        Text(text, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, color ?: colors.info))
    }
}

@Composable
fun EmptyState(title: String, hint: String? = null, icon: String? = null, modifier: Modifier = Modifier) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    Column(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(UiSpacing.LG)
            .gap(UiSpacing.SM)
            .centerItems()
            .inputTransparent()
            .then(modifier),
    ) {
        if (icon != null) {
            Icon(icon, size = theme.metrics.iconLarge * 1.6f, color = colors.textDisabled)
        }
        Text(
            title,
            modifier = Modifier
                .width(UiLength.Percent(100f))
                .textAlign(UiAlign.CENTER)
                .textStyle(UiTextRole.BODY, colors.textMuted),
        )
        if (hint != null) {
            Text(
                hint,
                modifier = Modifier
                    .width(UiLength.Percent(100f))
                    .textAlign(UiAlign.CENTER)
                    .textStyle(UiTextRole.CAPTION, colors.textDisabled),
            )
        }
    }
}
