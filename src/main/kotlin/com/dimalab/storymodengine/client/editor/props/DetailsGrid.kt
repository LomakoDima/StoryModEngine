package com.dimalab.storymodengine.client.editor.props

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.ui.onPlaced
import com.dimalab.storymodengine.client.ui.shrink
import com.dimalab.storymodengine.client.ui.FlowRow
import com.dimalab.storymodengine.client.ui.UiTextFilter
import com.dimalab.storymodengine.client.ui.transitions
import com.dimalab.storymodengine.client.ui.inputTransparent
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Checkbox
import com.dimalab.storymodengine.client.ui.ColorField
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Dropdown
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TextField
import com.dimalab.storymodengine.client.ui.Tooltip
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiButtonVariant
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiRadius
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.Button
import com.dimalab.storymodengine.client.ui.UiButtonSize
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.centerItems
import com.dimalab.storymodengine.client.ui.clip
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.minSize
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import java.util.Locale

class DetailsGridState {
    var search by mutableStateOf("")
    var category by mutableStateOf(ALL)
    var showAdvanced by mutableStateOf(false)
    val collapsed = mutableStateListOf<String>()

    companion object {
        const val ALL = "Все"
    }
}

private const val MIXED = "Разные значения"

@Composable
fun DetailsGrid(properties: List<SmeProperty>, state: DetailsGridState) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val categories = listOf(DetailsGridState.ALL) + SmeProperties.categories(properties)
    if (state.category !in categories) state.category = DetailsGridState.ALL
    val query = state.search.trim().lowercase()
    val visible = properties.filter { property ->
        (state.category == DetailsGridState.ALL || property.category == state.category) &&
            (!property.advanced || state.showAdvanced) &&
            (query.isEmpty() || property.label.lowercase().contains(query) || property.category.lowercase().contains(query))
    }
    val grouped = visible.groupBy { it.category }

    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
        Column(modifier = Modifier.width(UiLength.Percent(100f)).padding(UiSpacing.SM, UiSpacing.XS).gap(UiSpacing.XS)) {
            TextField(
                state.search,
                { state.search = it },
                placeholder = "Поиск свойств…",
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
            if (categories.size > 2) {
                com.dimalab.storymodengine.client.ui.FlowRow(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XXS)) {
                    for (name in categories) {
                        CategoryChip(name, state.category == name) { state.category = name }
                    }
                }
            }
        }
        Column(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).scrollable().clip()) {
            if (visible.isEmpty()) {
                Text(
                    "Ничего не найдено",
                    modifier = Modifier.width(UiLength.Percent(100f)).padding(UiSpacing.MD).textStyle(UiTextRole.BODY, colors.textDisabled),
                )
            }
            for (category in SmeProperties.categories(visible)) {
                val rows = grouped[category] ?: continue
                val folded = category in state.collapsed
                SectionHeaderRow(category, folded) {
                    if (folded) state.collapsed.remove(category) else state.collapsed.add(category)
                }
                if (folded) continue
                for (row in rows) {
                    PropertyRow(row, properties)
                }
            }
        }
    }
}

@Composable
private fun CategoryChip(title: String, active: Boolean, onClick: () -> Unit) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    Box(
        modifier = Modifier
            .minSize(minHeight = theme.metrics.controlHeightSmall)
            .padding(UiSpacing.SM, 0f)
            .centerItems()
            .borderRadius(UiRadius.SM)
            .background(if (active) colors.accent else colors.surfaceRaised)
            .cursor(UiCursorShape.POINTER)
            .then(theme.transitions("background", "color"))
            .hovered { background(if (active) colors.accentHover else colors.surfaceHover) }
            .onClick { onClick() },
    ) {
        Text(title, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, if (active) colors.onAccent else colors.textMuted))
    }
}

@Composable
private fun SectionHeaderRow(title: String, collapsed: Boolean, onToggle: () -> Unit) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    Row(
        modifier = Modifier
            .size(UiLength.Percent(100f), UiLength.Px(theme.metrics.rowHeight))
            .padding(UiSpacing.XS, 0f)
            .gap(UiSpacing.XS)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .background(colors.surfaceRaised)
            .cursor(UiCursorShape.POINTER)
            .hovered { background(colors.surfaceHover) }
            .onClick { onToggle() },
    ) {
        Icon(if (collapsed) "chevron_right" else "chevron_down", theme.metrics.iconSmall, colors.textMuted)
        Text(title, modifier = Modifier.textWrap(false).textStyle(UiTextRole.BODY_STRONG, colors.text))
    }
}

@Composable
private fun PropertyRow(property: SmeProperty, all: List<SmeProperty>) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val siblings = all.filter { it.id == property.id }
    if (siblings.firstOrNull() !== property) return
    val merged = mergedValue(siblings)
    val changed = siblings.any { !it.isDefault() }
    Row(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .minSize(minHeight = theme.metrics.rowHeight)
            .padding(UiSpacing.XS, UiSpacing.XXS)
            .gap(UiSpacing.XS)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .hovered { background(withAlpha(colors.surfaceHover, 0x60)) },
    ) {
        val labelWidth = Modifier.width(UiLength.Px(theme.metrics.rowHeight * 5f)).shrink(false)
        val label: @Composable () -> Unit = {
            val badge = property.badge
            if (badge == null) {
                Text(
                    property.label,
                    modifier = Modifier
                        .width(UiLength.Percent(100f))
                        .textWrap(false)
                        .textOverflow(UiTextOverflow.ELLIPSIS)
                        .textStyle(UiTextRole.BODY, colors.textMuted),
                )
            } else {
                Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XS).alignItems(UiAlign.START, UiAlign.CENTER)) {
                    Text(
                        property.label,
                        modifier = Modifier
                            .grow(1f)
                            .textWrap(false)
                            .textOverflow(UiTextOverflow.ELLIPSIS)
                            .textStyle(UiTextRole.BODY, colors.textMuted),
                    )
                    if (badge.equals("experimental", ignoreCase = true)) {
                        com.dimalab.storymodengine.client.ui.ExperimentalBadge(Modifier.shrink(false))
                    } else {
                        com.dimalab.storymodengine.client.ui.Badge(badge, modifier = Modifier.shrink(false))
                    }
                }
            }
        }
        if (property.tooltip != null) {
            Tooltip(property.tooltip, delayMillis = 400L, modifier = labelWidth) { label() }
        } else {
            Box(modifier = labelWidth) { label() }
        }
        Box(modifier = Modifier.grow(1f)) {
            PropertyEditor(property, siblings, merged)
        }
        if (changed && property.editable) {
            ResetButton { siblings.forEach { it.reset() } }
        } else {
            Box(modifier = Modifier.size(UiLength.Px(theme.metrics.iconSmall + 4f), UiLength.Px(1f)))
        }
    }
}

@Composable
private fun ResetButton(onClick: () -> Unit) {
    val theme = LocalUiTheme.current
    Tooltip("Вернуть значение по умолчанию", delayMillis = 400L) {
        Box(
            modifier = Modifier
                .size(UiLength.Px(theme.metrics.iconSmall + 4f), UiLength.Px(theme.metrics.iconSmall + 4f))
                .centerItems()
                .borderRadius(UiRadius.SM)
                .cursor(UiCursorShape.POINTER)
                .hovered { background(theme.colors.surfaceHover) }
                .onClick { onClick() },
        ) {
            Icon("revert", theme.metrics.iconSmall, theme.colors.textMuted)
        }
    }
}

@Composable
private fun PropertyEditor(property: SmeProperty, siblings: List<SmeProperty>, merged: SmeMultiValue) {
    val colors = LocalUiTheme.current.colors
    val enabled = property.editable
    fun writeAll(value: Any?) {
        siblings.forEach { it.set?.invoke(value) }
    }
    when (property.kind) {
        SmePropertyKind.LABEL -> Text(
            if (merged.mixed) MIXED else merged.shared?.toString().orEmpty(),
            modifier = Modifier.width(UiLength.Percent(100f)).textOverflow(UiTextOverflow.ELLIPSIS).textStyle(UiTextRole.BODY, colors.textMuted),
        )
        SmePropertyKind.ACTION -> Button(
            property.placeholder.ifEmpty { property.label },
            onClick = { property.action?.invoke() },
            variant = UiButtonVariant.SECONDARY,
            size = UiButtonSize.SMALL,
        )
        SmePropertyKind.BOOL -> Checkbox(
            merged.shared as? Boolean ?: false,
            if (enabled) ({ value -> writeAll(value) }) else null,
            enabled = enabled,
        )
        SmePropertyKind.COLOR -> ColorField(
            merged.shared as? Int ?: 0xFFFFFFFF.toInt(),
            { value -> writeAll(value) },
            alpha = false,
        )
        SmePropertyKind.MODEL -> com.dimalab.storymodengine.client.editor.assetedit.AssetPathField(
            if (merged.mixed) "" else (merged.shared as? String).orEmpty(),
            enabled,
            com.dimalab.storymodengine.client.editor.assetedit.AssetPathKind.MODEL,
            placeholder = if (merged.mixed) MIXED else "",
        ) { value -> if (value.isNotEmpty()) writeAll(value) }
        SmePropertyKind.CHOICE, SmePropertyKind.SOUND, SmePropertyKind.PARTICLE, SmePropertyKind.VFX -> {
            val current = merged.shared as? String
            Dropdown(
                options = property.options,
                selected = property.options.firstOrNull { it.id == current },
                onSelect = { option -> writeAll(option.id) },
                label = { it.label },
                placeholder = if (merged.mixed) MIXED else current.orEmpty(),
                enabled = enabled,
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
        }
        SmePropertyKind.TEXT -> CommitField(
            if (merged.mixed) "" else merged.shared?.toString().orEmpty(),
            if (merged.mixed) MIXED else property.placeholder,
            enabled,
        ) { value -> writeAll(value) }
        SmePropertyKind.NUMBER, SmePropertyKind.ANGLE -> NumberCell(
            merged.shared as? Double ?: 0.0,
            property,
            enabled && !merged.mixed,
            null,
        ) { value -> writeAll(value) }
        SmePropertyKind.VECTOR3 -> VectorCells(property, siblings, merged, enabled)
        SmePropertyKind.CUSTOM -> property.custom?.invoke()
    }
}

@Composable
private fun VectorCells(property: SmeProperty, siblings: List<SmeProperty>, merged: SmeMultiValue, enabled: Boolean) {
    val theme = LocalUiTheme.current
    var locked by remember(property.id) { mutableStateOf(property.uniformLock) }
    val values = merged.shared as? DoubleArray ?: DoubleArray(3)
    val axes = if (property.axes.isEmpty()) SmeProperty.xyz() else property.axes
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XXS).alignItems(UiAlign.START, UiAlign.CENTER)) {
        for (index in axes.indices) {
            val axis = axes[index]
            Box(modifier = Modifier.grow(1f)) {
                NumberCell(
                    values.getOrElse(index) { 0.0 },
                    property,
                    enabled && axis.enabled && !merged.mixed,
                    axis.color,
                ) { value ->
                    for (sibling in siblings) {
                        val current = (sibling.get() as? DoubleArray)?.copyOf() ?: DoubleArray(3)
                        if (locked && property.uniformLock) {
                            val previous = current.getOrElse(index) { 0.0 }
                            val ratio = if (abs(previous) > 1e-6) value / previous else 1.0
                            for (axisIndex in current.indices) {
                                current[axisIndex] = if (axisIndex == index) value else current[axisIndex] * ratio
                            }
                        } else {
                            current[index] = value
                        }
                        sibling.set?.invoke(current)
                    }
                }
            }
        }
        if (property.uniformLock) {
            Box(
                modifier = Modifier
                    .size(UiLength.Px(theme.metrics.iconSmall + 4f), UiLength.Px(theme.metrics.iconSmall + 4f))
                    .centerItems()
                    .borderRadius(UiRadius.SM)
                    .cursor(UiCursorShape.POINTER)
                    .hovered { background(theme.colors.surfaceHover) }
                    .onClick { locked = !locked },
            ) {
                Icon(if (locked) "lock" else "unlock", theme.metrics.iconSmall, if (locked) theme.colors.accent else theme.colors.textMuted)
            }
        }
    }
}

@Composable
private fun NumberCell(value: Double, property: SmeProperty, enabled: Boolean, axisColor: Int?, onCommit: (Double) -> Unit) {
    var height by remember { mutableStateOf(0f) }
    Box(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .onPlaced { rect -> height = rect.height },
    ) {
        val min = property.min ?: Double.NEGATIVE_INFINITY
        val max = property.max ?: Double.POSITIVE_INFINITY
        val scrub = com.dimalab.storymodengine.client.ui.UiScrub(
            value = { value },
            perPixel = if (property.kind == SmePropertyKind.ANGLE || property.id.endsWith("rotation")) {
                1.0
            } else {
                com.dimalab.storymodengine.client.ui.UiScrub.perPixelFor(property.decimals, min, max)
            },
            min = min,
            max = max,
            decimals = property.decimals,
            onScrub = { next -> onCommit(next) },
            onScrubEnd = { com.dimalab.storymodengine.client.editor.history.EditorHistory.breakMerge() },
        )
        CommitField(format(value, property.decimals), property.placeholder, enabled, numeric = true, scrub = scrub) { text ->
            val parsed = com.dimalab.storymodengine.client.ui.UiNumbers.parse(text) ?: return@CommitField
            val clamped = parsed.coerceIn(property.min ?: -Double.MAX_VALUE, property.max ?: Double.MAX_VALUE)
            onCommit(clamped)
        }
        if (axisColor != null && height > 0f) {
            Box(
                modifier = Modifier
                    .size(UiLength.Px(3f), UiLength.Px(height))
                    .align(UiAlign.START, UiAlign.CENTER)
                    .background(if (enabled) axisColor else withAlpha(axisColor, 0x60))
                    .inputTransparent(),
            )
        }
    }
}

@Composable
private fun CommitField(
    value: String,
    placeholder: String,
    enabled: Boolean,
    numeric: Boolean = false,
    scrub: com.dimalab.storymodengine.client.ui.UiScrub? = null,
    onCommit: (String) -> Unit,
) {
    var text by remember { mutableStateOf(value) }
    var editing by remember { mutableStateOf(false) }
    if (!editing && text != value) text = value
    TextField(
        text,
        if (enabled) ({ next -> text = next }) else null,
        enabled = enabled,
        placeholder = placeholder,
        filter = if (numeric) com.dimalab.storymodengine.client.ui.UiTextFilter.DECIMAL else com.dimalab.storymodengine.client.ui.UiTextFilter.ANY,
        onSubmit = {
            onCommit(text)
            editing = false
        },
        onFocusChange = { focused ->
            editing = focused
            if (!focused) onCommit(text)
        },
        scrub = scrub,
        modifier = Modifier.width(UiLength.Percent(100f)),
    )
}

private fun format(value: Double, decimals: Int): String {
    val text = String.format(Locale.ROOT, "%.${decimals}f", value)
    return if (text.contains('.')) text.trimEnd('0').trimEnd('.') else text
}

private fun abs(value: Double): Double = if (value < 0) -value else value
