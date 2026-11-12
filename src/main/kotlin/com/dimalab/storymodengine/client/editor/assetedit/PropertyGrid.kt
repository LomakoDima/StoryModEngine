package com.dimalab.storymodengine.client.editor.assetedit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Button
import com.dimalab.storymodengine.client.ui.Checkbox
import com.dimalab.storymodengine.client.ui.CollapsibleSection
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
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiScrub
import com.dimalab.storymodengine.client.ui.UiTextFilter
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import java.util.Locale

private object PropertyGridState {
    val collapsed = mutableStateMapOf<String, Boolean>()
}

@Composable
fun PropertyGrid(document: AssetDocument, compact: Boolean, labelWidth: Float = 64f, filter: String = "") {
    val revision = document.revision
    val needle = filter.trim().lowercase(Locale.ROOT)
    val all = remember(document, revision, needle.isEmpty()) { if (needle.isEmpty()) document.properties() else document.searchProperties() }
    val properties = (if (compact) all.filter { it.compact } else all)
        .filter { needle.isEmpty() || it.label.lowercase(Locale.ROOT).contains(needle) || it.group.lowercase(Locale.ROOT).contains(needle) }
    val enabled = document.editable && !document.saving
    if (compact) {
        Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(2f)) {
            for (property in properties) PropertyRow(property, enabled, labelWidth)
        }
        return
    }
    val groups = properties.groupBy { it.group }
    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f)) {
        for ((group, items) in groups) {
            val key = "${document.entry.kind}|$group"
            val expanded = PropertyGridState.collapsed[key] != true
            CollapsibleSection(group, expanded, { PropertyGridState.collapsed[key] = expanded }) {
                Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(2f).padding(2f, 2f, 0f, 2f)) {
                    for (property in items) PropertyRow(property, enabled, labelWidth)
                }
            }
        }
    }
}

@Composable
fun InfoGrid(lines: List<Pair<String, String>>, labelWidth: Float = 64f) {
    val colors = LocalUiTheme.current.colors
    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(1f)) {
        for ((label, value) in lines) {
            Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                Text(label, modifier = Modifier.width(UiLength.Px(labelWidth)).textStyle(UiTextRole.CAPTION).textOverflow(UiTextOverflow.ELLIPSIS).foreground(colors.textMuted))
                Text(value, modifier = Modifier.grow(1f).textStyle(UiTextRole.CAPTION).textOverflow(UiTextOverflow.ELLIPSIS))
            }
        }
    }
}

@Composable
fun DirtyDot(size: Float = 5f) {
    Box(modifier = Modifier.size(UiLength.Px(size), UiLength.Px(size)).borderRadius(size / 2f).background(0xFFF0B84A.toInt()))
}

@Composable
private fun PropertyRow(property: AssetProperty, enabled: Boolean, labelWidth: Float) {
    val colors = LocalUiTheme.current.colors
    val editable = enabled && !property.readOnly
    if (property.type == AssetPropertyType.BOOL) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            OverrideMark(property)
            Box(modifier = Modifier.grow(1f)) {
                Checkbox(property.get() as? Boolean ?: false, { value -> if (editable) property.set?.invoke(value) }, label = property.label, enabled = editable)
            }
            ResetButton(property, editable)
        }
        return
    }
    if (property.type == AssetPropertyType.TEXT) {
        Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(2f)) {
            Text(property.label, modifier = Modifier.textStyle(UiTextRole.BODY).foreground(colors.textMuted))
            MultilineField(property.get()?.toString() ?: "", editable) { property.set?.invoke(it) }
        }
        return
    }
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
        OverrideMark(property)
        val label = @Composable {
            Text(property.label, modifier = Modifier.width(UiLength.Px(labelWidth)).textStyle(UiTextRole.BODY).textOverflow(UiTextOverflow.ELLIPSIS).foreground(colors.textMuted))
        }
        val hint = property.hint
        if (hint != null) {
            Tooltip(hint, delayMillis = 300L) { label() }
        } else {
            label()
        }
        Box(modifier = Modifier.grow(1f)) {
            val pathKind = property.path
            if (pathKind != null) {
                AssetPathField(property.get()?.toString() ?: "", editable, pathKind) { property.set?.invoke(it) }
                return@Box
            }
            when (property.type) {
                AssetPropertyType.INT -> NumberInput((property.get() as? Number)?.toDouble() ?: 0.0, 0, editable, min = property.min, max = property.max) { value ->
                    property.set?.invoke(value.coerceIn(property.min, property.max).toInt())
                }
                AssetPropertyType.FLOAT -> NumberInput((property.get() as? Number)?.toDouble() ?: 0.0, 3, editable, min = property.min, max = property.max) { value ->
                    property.set?.invoke(value.coerceIn(property.min, property.max).toFloat())
                }
                AssetPropertyType.CHOICE -> Dropdown(
                    options = property.choices,
                    selected = property.get()?.toString(),
                    onSelect = { value -> property.set?.invoke(value) },
                    label = property.choiceLabel,
                    enabled = editable,
                    modifier = Modifier.width(UiLength.Percent(100f)),
                )
                else -> CommitTextField(property.get()?.toString() ?: "", editable) { property.set?.invoke(it) }
            }
        }
        ResetButton(property, editable)
    }
}

@Composable
private fun OverrideMark(property: AssetProperty) {
    if (property.onReset == null) return
    val colors = LocalUiTheme.current.colors
    Box(
        modifier = Modifier
            .size(UiLength.Px(3f), UiLength.Px(12f))
            .borderRadius(1f)
            .background(if (property.modified) colors.accent else withAlpha(colors.border, 0x30)),
    )
}

@Composable
private fun ResetButton(property: AssetProperty, editable: Boolean) {
    val reset = property.onReset ?: return
    if (!property.modified) return
    ToolbarButton("undo", null, "Вернуть значение шаблона", enabled = editable) { reset() }
}

fun formatNumber(value: Double, decimals: Int): String =
    if (decimals == 0) value.toLong().toString()
    else String.format(Locale.ROOT, "%.${decimals}f", value).trimEnd('0').trimEnd('.').ifEmpty { "0" }

@Composable
fun NumberInput(
    value: Double,
    decimals: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier.width(UiLength.Percent(100f)),
    min: Double = Double.NEGATIVE_INFINITY,
    max: Double = Double.POSITIVE_INFINITY,
    onCommit: (Double) -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    var buffer by remember { mutableStateOf("") }
    fun commit() {
        com.dimalab.storymodengine.client.ui.UiNumbers.parse(buffer)?.let(onCommit)
    }
    TextField(
        value = if (editing) buffer else formatNumber(value, decimals),
        onValueChange = { buffer = it },
        enabled = enabled,
        filter = if (decimals == 0) UiTextFilter.INTEGER else UiTextFilter.DECIMAL,
        onSubmit = { commit() },
        onFocusChange = { focused ->
            if (focused) buffer = formatNumber(value, decimals) else if (editing) commit()
            editing = focused
        },
        scrub = UiScrub(
            value = { value },
            perPixel = UiScrub.perPixelFor(decimals, min, max),
            min = min,
            max = max,
            decimals = decimals,
            onScrub = onCommit,
        ),
        modifier = modifier,
    )
}

@Composable
fun CommitTextField(value: String, enabled: Boolean, modifier: Modifier = Modifier.width(UiLength.Percent(100f)), onCommit: (String) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    var buffer by remember { mutableStateOf("") }
    fun commit() {
        if (buffer != value) onCommit(buffer)
    }
    TextField(
        value = if (editing) buffer else value,
        onValueChange = { buffer = it },
        enabled = enabled,
        onSubmit = { commit() },
        onFocusChange = { focused ->
            if (focused) buffer = value else if (editing) commit()
            editing = focused
        },
        modifier = modifier,
    )
}

@Composable
private fun MultilineField(value: String, enabled: Boolean, onCommit: (String) -> Unit) {
    var buffer by remember(value) { mutableStateOf(value) }
    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(2f)) {
        TextField(buffer, { buffer = it }, enabled = enabled, singleLine = false, maxLines = 6, modifier = Modifier.width(UiLength.Percent(100f)))
        if (buffer != value) {
            Row(modifier = Modifier.gap(3f)) {
                Button("Применить", { onCommit(buffer) }, enabled = enabled, variant = UiButtonVariant.PRIMARY)
                Button("Отмена", { buffer = value }, variant = UiButtonVariant.GHOST)
            }
        }
    }
}

@Composable
fun SaveBar(document: AssetDocument) {
    val colors = LocalUiTheme.current.colors
    if (!document.dirty && !document.saving) return
    Column(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(5f, 4f)
            .gap(4f)
            .borderRadius(3f)
            .background(withAlpha(0xFFF0B84A.toInt(), 0x28))
            .border(1f, withAlpha(0xFFF0B84A.toInt(), 0x50), 3f),
    ) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Icon(if (document.saving) "refresh" else "warning", 9f, 0xFFF0B84A.toInt())
            Text(
                if (document.saving) "Перезагрузка ресурсов…" else "Есть несохранённые изменения",
                modifier = Modifier.grow(1f).textStyle(UiTextRole.CAPTION),
            )
        }
        if (document.dirty) {
            Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                Button("Сохранить", { document.save() }, enabled = document.editable, variant = UiButtonVariant.PRIMARY, modifier = Modifier.grow(1f))
                Button("Откатить", { document.revert() }, variant = UiButtonVariant.GHOST)
            }
        }
    }
    document.saveHint?.takeIf { document.dirty }?.let {
        Text(it, modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
    }
}
