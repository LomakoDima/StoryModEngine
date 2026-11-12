package com.dimalab.storymodengine.client.editor.assetedit.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.CommitTextField
import com.dimalab.storymodengine.client.editor.assetedit.NumberInput
import com.dimalab.storymodengine.client.editor.assetedit.docs.VfxDocument
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxField
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxFieldType
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxTree
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Canvas
import com.dimalab.storymodengine.client.ui.UiCanvas
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.client.ui.Checkbox
import com.dimalab.storymodengine.client.ui.ColorField
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.ContextMenu
import com.dimalab.storymodengine.client.ui.Dropdown
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiPoint
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.menu
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.shrink
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.width
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import java.util.Locale

enum class ScalarMode(val title: String) {
    CONSTANT("Число"),
    RANGE("Случайно"),
    CURVE("Кривая"),
    EXPRESSION("Формула"),
    PARAMETER("Параметр"),
}

object VfxFields {

    fun scalarMode(value: JsonElement?): ScalarMode = when {
        value == null -> ScalarMode.CONSTANT
        value.isJsonArray -> ScalarMode.RANGE
        value.isJsonObject && value.asJsonObject.has("curve") -> ScalarMode.CURVE
        value.isJsonObject -> ScalarMode.EXPRESSION
        value.isJsonPrimitive && value.asJsonPrimitive.isString -> {
            val raw = value.asString
            if (raw.startsWith("$")) ScalarMode.PARAMETER else ScalarMode.EXPRESSION
        }
        else -> ScalarMode.CONSTANT
    }

    fun scalarConstant(value: JsonElement?, fallback: Double): Double =
        if (value != null && value.isJsonPrimitive && value.asJsonPrimitive.isNumber) value.asDouble else fallback

    fun rangeValues(value: JsonElement?, fallback: Double): Pair<Double, Double> {
        if (value != null && value.isJsonArray && value.asJsonArray.size() == 2) {
            val array = value.asJsonArray
            return array.get(0).asDouble to array.get(1).asDouble
        }
        val constant = scalarConstant(value, fallback)
        return constant to constant
    }

    fun curveKeys(value: JsonElement?): JsonArray? {
        if (value != null && value.isJsonObject && value.asJsonObject.has("curve")) {
            val curve = value.asJsonObject.get("curve")
            if (curve.isJsonArray) return curve.asJsonArray
        }
        if (value != null && value.isJsonArray && value.asJsonArray.size() > 0 && value.asJsonArray.get(0).isJsonArray) return value.asJsonArray
        return null
    }

    fun expressionText(value: JsonElement?): String = when {
        value == null -> ""
        value.isJsonPrimitive && value.asJsonPrimitive.isString -> value.asString.removePrefix("=")
        value.isJsonObject && value.asJsonObject.has("expr") -> value.asJsonObject.get("expr").asString
        value.isJsonPrimitive && value.asJsonPrimitive.isNumber -> value.asString
        else -> ""
    }

    fun parameterName(value: JsonElement?): String =
        if (value != null && value.isJsonPrimitive && value.asJsonPrimitive.isString) value.asString.removePrefix("$") else ""

    fun colorValue(value: JsonElement?, fallback: Int): Int {
        if (value != null && value.isJsonPrimitive && value.asJsonPrimitive.isString) {
            val raw = value.asString
            if (!raw.startsWith("$")) return parseHex(raw) ?: fallback
        }
        return fallback
    }

    fun colorIsPlain(value: JsonElement?): Boolean =
        value == null || (value.isJsonPrimitive && value.asJsonPrimitive.isString && !value.asString.startsWith("$"))

    fun parseHex(raw: String): Int? {
        val hex = raw.removePrefix("#")
        val parsed = hex.toLongOrNull(16) ?: return null
        return when (hex.length) {
            6 -> (0xFF000000L or parsed).toInt()
            8 -> parsed.toInt()
            3 -> {
                val r = (parsed shr 8 and 0xF).toInt() * 17
                val g = (parsed shr 4 and 0xF).toInt() * 17
                val b = (parsed and 0xF).toInt() * 17
                (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
            else -> null
        }
    }

    fun hexOf(color: Int): String = String.format(Locale.ROOT, "#%06X", color and 0xFFFFFF)

    fun freeParameterName(parameters: JsonObject, base: String): String {
        if (!parameters.has(base)) return base
        var index = 2
        while (parameters.has("$base$index")) index++
        return "$base$index"
    }
}

@Composable
private fun BlendChoice(selected: String, field: VfxField, onSelect: (String) -> Unit) {
    val colors = LocalUiTheme.current.colors
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f)) {
        for (option in field.choices) {
            val active = option == selected
            Column(modifier = Modifier.grow(1f).gap(1f)) {
                Canvas(
                    modifier = Modifier
                        .size(UiLength.Percent(100f), UiLength.Px(24f))
                        .border(if (active) 1.5f else 1f, if (active) colors.accent else withAlpha(colors.text, 0x28), 3f)
                        .cursor(UiCursorShape.POINTER)
                        .onClick { onSelect(option) },
                ) {
                    drawBlendSample(this, option)
                }
                Text(
                    field.choiceTitle(option),
                    modifier = Modifier
                        .width(UiLength.Percent(100f))
                        .textStyle(UiTextRole.CAPTION)
                        .foreground(if (active) colors.text else colors.textMuted)
                        .textOverflow(UiTextOverflow.ELLIPSIS),
                )
            }
        }
    }
}

private fun drawBlendSample(canvas: UiCanvas, mode: String) {
    val width = canvas.width
    val height = canvas.height
    canvas.rect(0f, 0f, width, height, 0xFF0E1116.toInt(), radius = 2.5f)
    val cell = 4f
    var row = 0
    var y = 0f
    while (y < height) {
        var column = 0
        var x = 0f
        while (x < width) {
            if ((row + column) % 2 == 0) {
                canvas.rect(x, y, minOf(cell, width - x), minOf(cell, height - y), 0x10FFFFFF)
            }
            column++
            x += cell
        }
        row++
        y += cell
    }
    val base = 0xFFEDE6DC.toInt()
    val tint = 0xFFE07A2B.toInt()
    val left = width * 0.08f
    val top = height * 0.2f
    val size = minOf(width * 0.52f, height * 0.62f)
    canvas.rect(left, top, size, size, base, radius = 1.5f)
    val overlapX = left + size * 0.55f
    when (mode) {
        "alpha" -> {
            canvas.rect(overlapX, top + size * 0.25f, size, size, withAlpha(tint, 0xB0), radius = 1.5f)
        }
        "additive" -> {
            canvas.rect(overlapX, top + size * 0.25f, size, size, withAlpha(tint, 0xC0), radius = 1.5f)
            canvas.rect(overlapX, top + size * 0.25f, size * 0.45f, size * 0.75f, withAlpha(0xFFFFF4D8.toInt(), 0xE0), radius = 1.5f)
        }
        else -> {
            canvas.rect(overlapX, top + size * 0.25f, size, size, tint, radius = 1.5f)
            canvas.rect(overlapX + size * 0.5f, top + size * 0.25f, size * 0.5f, size, 0xFF0E1116.toInt())
        }
    }
}

@Composable
fun FieldRow(
    label: String,
    hint: String? = null,
    onReset: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val colors = LocalUiTheme.current.colors
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
        Column(modifier = Modifier.width(UiLength.Px(92f)).shrink(false)) {
            Text(
                label,
                modifier = Modifier.textStyle(UiTextRole.BODY)
                    .foreground(if (onReset != null) colors.text else colors.textMuted)
                    .textOverflow(UiTextOverflow.ELLIPSIS),
            )
            if (hint != null) Text(hint, modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
        }
        Box(modifier = Modifier.grow(1f)) { content() }
        if (trailing != null) trailing()
        Box(modifier = Modifier.size(UiLength.Px(14f), UiLength.Px(14f)).shrink(false).alignItems(UiAlign.CENTER, UiAlign.CENTER)) {
            if (onReset != null) {
                com.dimalab.storymodengine.client.ui.IconButton("restore", onReset, size = 8f, tooltip = "Сбросить к значению по умолчанию")
            }
        }
    }
}

internal fun fieldMerge(owner: JsonObject, key: String): String = "vfx:${System.identityHashCode(owner)}:$key"

internal fun defaultFieldValue(field: VfxField): JsonElement? = when (field.type) {
    VfxFieldType.CURVE -> com.google.gson.JsonParser.parseString("[[0,1],[1,0]]")
    VfxFieldType.GRADIENT -> com.google.gson.JsonParser.parseString("[[0,\"#FFFFFF\"],[1,\"#202020\"]]")
    else -> null
}

internal fun applyFieldDefault(owner: JsonObject, field: VfxField) {
    val value = defaultFieldValue(field) ?: field.initial ?: return
    owner.add(field.key, value.deepCopy())
}

private fun resetOf(document: VfxDocument, owner: JsonObject, field: VfxField): (() -> Unit)? {
    val current = owner.get(field.key) ?: return null
    val fallback = defaultFieldValue(field)
    if (fallback != null) {
        if (current == fallback) return null
        return {
            owner.add(field.key, fallback.deepCopy())
            document.edited()
        }
    }
    return {
        owner.remove(field.key)
        document.edited()
    }
}

@Composable
fun VfxFieldEditor(document: VfxDocument, owner: JsonObject, field: VfxField) {
    val reset = resetOf(document, owner, field)
    val merge = fieldMerge(owner, field.key)
    when (field.type) {
        VfxFieldType.BOOL -> FieldRow(field.label, onReset = reset) {
            Checkbox(VfxTree.bool(owner, field.key, field.flag), { value ->
                owner.addProperty(field.key, value)
                document.edited()
            })
        }
        VfxFieldType.INT -> FieldRow(field.label, onReset = reset) {
            NumberInput(VfxTree.number(owner, field.key, field.number), 0, true) { value ->
                owner.addProperty(field.key, value.coerceIn(field.min, field.max).toInt())
                document.edited(merge)
            }
        }
        VfxFieldType.FLOAT -> FieldRow(field.label, onReset = reset) {
            NumberInput(VfxTree.number(owner, field.key, field.number), 3, true) { value ->
                VfxTree.putNumber(owner, field.key, value.coerceIn(field.min, field.max))
                document.edited(merge)
            }
        }
        VfxFieldType.TEXT -> FieldRow(field.label, onReset = reset) {
            CommitTextField(VfxTree.string(owner, field.key, field.text), true) { value ->
                if (value.isEmpty()) owner.remove(field.key) else owner.addProperty(field.key, value)
                document.edited()
            }
        }
        VfxFieldType.MODEL -> FieldRow(field.label, "имя модели glTF", onReset = reset) {
            com.dimalab.storymodengine.client.editor.assetedit.AssetPathField(
                VfxTree.string(owner, field.key, field.text), true, com.dimalab.storymodengine.client.editor.assetedit.AssetPathKind.MODEL,
            ) { value ->
                if (value.isEmpty()) owner.remove(field.key) else owner.addProperty(field.key, value)
                document.edited()
            }
        }
        VfxFieldType.STRINGS -> FieldRow(field.label, onReset = reset) {
            val current = owner.get(field.key)?.takeIf { it.isJsonArray }?.asJsonArray?.joinToString(", ") { it.asString } ?: ""
            CommitTextField(current, true) { value ->
                val parts = value.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                if (parts.isEmpty()) {
                    owner.remove(field.key)
                } else {
                    val array = JsonArray()
                    parts.forEach { array.add(it) }
                    owner.add(field.key, array)
                }
                document.edited()
            }
        }
        VfxFieldType.CHOICE -> FieldRow(field.label, onReset = reset) {
            if (field.illustrated) {
                BlendChoice(VfxTree.string(owner, field.key, field.text), field) { value ->
                    owner.addProperty(field.key, value)
                    document.edited()
                }
                return@FieldRow
            }
            Dropdown(
                options = field.choices,
                selected = VfxTree.string(owner, field.key, field.text),
                onSelect = { value ->
                    owner.addProperty(field.key, value)
                    document.edited()
                },
                label = { field.choiceTitle(it) },
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
        }
        VfxFieldType.VEC3 -> FieldRow(field.label, onReset = reset) {
            val value = VfxTree.vector(owner, field.key, field.vector)
            Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(2f)) {
                for (axis in 0..2) {
                    Box(modifier = Modifier.grow(1f)) {
                        NumberInput(value[axis].toDouble(), 3, true) { next ->
                            value[axis] = next.toFloat()
                            VfxTree.putVector(owner, field.key, value)
                            document.edited(merge)
                        }
                    }
                }
            }
        }
        VfxFieldType.COLOR -> FieldRow(field.label, onReset = reset) {
            val raw = owner.get(field.key)
            if (VfxFields.colorIsPlain(raw)) {
                Row(modifier = Modifier.gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                    ColorField(VfxFields.colorValue(raw, VfxFields.parseHex(field.text) ?: -1), { color ->
                        owner.addProperty(field.key, VfxFields.hexOf(color))
                        document.edited(merge)
                    }, alpha = false)
                    TextLink("→ параметр") {
                        val parameters = VfxTree.parameters(document.root)
                        val existing = parameters.entrySet().firstOrNull { it.value.isJsonPrimitive && it.value.asJsonPrimitive.isString }?.key
                        val name = existing ?: VfxFields.freeParameterName(parameters, "color")
                        if (existing == null) parameters.addProperty(name, VfxFields.hexOf(VfxFields.colorValue(raw, VfxFields.parseHex(field.text) ?: -1)))
                        owner.addProperty(field.key, "$" + name)
                        document.edited()
                    }
                }
            } else {
                CommitTextField(raw?.toString()?.trim('"') ?: "", true) { value ->
                    val hex = VfxFields.parseHex(value)
                    if (hex != null) owner.addProperty(field.key, VfxFields.hexOf(hex)) else owner.addProperty(field.key, value.trim('"'))
                    document.edited()
                }
            }
        }
        VfxFieldType.CURVE -> {
            FieldRow(field.label, "по жизни частицы", onReset = reset) {
                Text("0 — рождение, 1 — гибель", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(LocalUiTheme.current.colors.textMuted))
            }
            InlineCurve(document, owner, field.key)
        }
        VfxFieldType.GRADIENT -> {
            FieldRow(field.label, onReset = reset) {
                Text("двойной клик — добавить цвет", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(LocalUiTheme.current.colors.textMuted))
            }
            InlineGradient(document, owner, field.key)
        }
        VfxFieldType.TEXTURE -> FieldRow(field.label, onReset = reset) {
            com.dimalab.storymodengine.client.editor.assetedit.AssetPathField(
                VfxTree.string(owner, field.key, field.text), true, com.dimalab.storymodengine.client.editor.assetedit.AssetPathKind.TEXTURE_ID,
            ) { value ->
                if (value.isEmpty()) owner.remove(field.key) else owner.addProperty(field.key, value)
                document.edited()
            }
        }
        VfxFieldType.DIRECTION -> DirectionField(document, owner, field, reset)
        VfxFieldType.SCALAR -> ScalarFieldEditor(document, owner, field, reset)
    }
}

@Composable
private fun InlineCurve(document: VfxDocument, owner: JsonObject, key: String) {
    Box(modifier = Modifier.width(UiLength.Percent(100f)).padding(0f, 0f, 0f, 2f)) {
        com.dimalab.storymodengine.client.ui.CurveEditor(
            readCurve(owner, key),
            { keys ->
                writeCurve(owner, key, keys)
                document.edited(fieldMerge(owner, key))
            },
            height = 72f,
        )
    }
}

@Composable
private fun InlineGradient(document: VfxDocument, owner: JsonObject, key: String) {
    Box(modifier = Modifier.width(UiLength.Percent(100f)).padding(0f, 0f, 0f, 2f)) {
        com.dimalab.storymodengine.client.ui.GradientEditor(
            readGradient(owner, key),
            { stops ->
                writeGradient(owner, key, stops)
                document.edited(fieldMerge(owner, key))
            },
        )
    }
}

@Composable
private fun DirectionField(document: VfxDocument, owner: JsonObject, field: VfxField, reset: (() -> Unit)?) {
    val raw = owner.get(field.key)
    val modes = listOf("shape", "up", "random", "vector")
    val titles = mapOf("shape" to "По форме", "up" to "Вверх", "random" to "Случайно", "vector" to "Вектор")
    val current = when {
        raw == null -> "shape"
        raw.isJsonArray -> "vector"
        raw.isJsonPrimitive && raw.asJsonPrimitive.isString -> raw.asString
        else -> "shape"
    }
    FieldRow(field.label, onReset = reset) {
        Dropdown(
            options = modes,
            selected = current,
            onSelect = { mode ->
                if (mode == "vector") {
                    VfxTree.putVector(owner, field.key, floatArrayOf(0f, 1f, 0f))
                } else {
                    owner.addProperty(field.key, mode)
                }
                document.edited()
            },
            label = { titles[it] ?: it },
            modifier = Modifier.width(UiLength.Percent(100f)),
        )
    }
    if (current == "vector") {
        FieldRow("Вектор") {
            val value = VfxTree.vector(owner, field.key, floatArrayOf(0f, 1f, 0f))
            Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(2f)) {
                for (axis in 0..2) {
                    Box(modifier = Modifier.grow(1f)) {
                        NumberInput(value[axis].toDouble(), 3, true) { next ->
                            value[axis] = next.toFloat()
                            VfxTree.putVector(owner, field.key, value)
                            document.edited(fieldMerge(owner, field.key))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScalarFieldEditor(document: VfxDocument, owner: JsonObject, field: VfxField, reset: (() -> Unit)?) {
    val colors = LocalUiTheme.current.colors
    val raw = owner.get(field.key)
    val mode = VfxFields.scalarMode(raw)
    val merge = fieldMerge(owner, field.key)
    FieldRow(field.label, onReset = reset, trailing = {
        Dropdown(
            options = if (field.simple) listOf(ScalarMode.CONSTANT, ScalarMode.RANGE) else ScalarMode.values().toList(),
            selected = mode,
            onSelect = { next -> if (next != mode) switchMode(document, owner, field, raw, next) },
            label = { it.title },
            modifier = Modifier.width(UiLength.Px(66f)),
        )
    }) {
        when (mode) {
            ScalarMode.CONSTANT -> NumberInput(VfxFields.scalarConstant(raw, field.number), 3, true) { value ->
                VfxTree.putNumber(owner, field.key, value.coerceIn(field.min, field.max))
                document.edited(merge)
            }
            ScalarMode.RANGE -> {
                val (low, high) = VfxFields.rangeValues(raw, field.number)
                Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(2f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                    Box(modifier = Modifier.grow(1f)) {
                        NumberInput(low, 3, true) { value ->
                            val array = JsonArray()
                            array.add(VfxTree.trim(value))
                            array.add(VfxTree.trim(high))
                            owner.add(field.key, array)
                            document.edited(merge)
                        }
                    }
                    Text("…", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
                    Box(modifier = Modifier.grow(1f)) {
                        NumberInput(high, 3, true) { value ->
                            val array = JsonArray()
                            array.add(VfxTree.trim(low))
                            array.add(VfxTree.trim(value))
                            owner.add(field.key, array)
                            document.edited(merge)
                        }
                    }
                }
            }
            ScalarMode.CURVE -> {
                val curve = raw?.takeIf { it.isJsonObject }?.asJsonObject
                val source = curve?.get("source")?.takeIf { it.isJsonPrimitive }?.asString ?: "cycle"
                Dropdown(
                    options = (field.curveSources + source).distinct(),
                    selected = source,
                    onSelect = { next ->
                        if (curve != null) {
                            if (next == "cycle") curve.remove("source") else curve.addProperty("source", next)
                            if (next in SECONDS_SOURCES && !curve.has("span")) curve.addProperty("span", 2.0)
                            if (next !in SECONDS_SOURCES) curve.remove("span")
                            document.edited()
                        }
                    },
                    label = { SOURCE_TITLES[it] ?: it },
                    modifier = Modifier.width(UiLength.Percent(100f)),
                )
            }
            ScalarMode.EXPRESSION -> CommitTextField(VfxFields.expressionText(raw), true) { value ->
                owner.add(field.key, JsonPrimitive("=" + value.removePrefix("=")))
                document.edited()
            }
            ScalarMode.PARAMETER -> {
                val names = VfxTree.parameters(document.root).entrySet()
                    .filter { it.value.isJsonPrimitive && it.value.asJsonPrimitive.isNumber }
                    .map { it.key }
                Dropdown(
                    options = names.ifEmpty { listOf(VfxFields.parameterName(raw)) },
                    selected = VfxFields.parameterName(raw),
                    onSelect = { name ->
                        owner.add(field.key, JsonPrimitive("$$name"))
                        document.edited()
                    },
                    modifier = Modifier.width(UiLength.Percent(100f)),
                )
            }
        }
    }
    if (mode == ScalarMode.CURVE) {
        val curve = raw?.takeIf { it.isJsonObject }?.asJsonObject
        val source = curve?.get("source")?.takeIf { it.isJsonPrimitive }?.asString ?: "cycle"
        if (source in SECONDS_SOURCES && curve != null) {
            FieldRow("Длина кривой, с") {
                NumberInput(VfxTree.number(curve, "span", 1.0), 2, true) { value ->
                    VfxTree.putNumber(curve, "span", value.coerceIn(0.01, 600.0))
                    document.edited(fieldMerge(curve, "span"))
                }
            }
        }
        Text(
            SOURCE_HINTS[source] ?: "",
            modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
        )
        InlineCurve(document, owner, field.key)
    }
    if (field.hint != null) {
        Text(field.hint, modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
    }
}

private fun switchMode(document: VfxDocument, owner: JsonObject, field: VfxField, raw: JsonElement?, next: ScalarMode) {
    val base = when {
        raw != null && raw.isJsonArray && raw.asJsonArray.size() == 2 -> raw.asJsonArray.get(0).asDouble
        else -> VfxFields.scalarConstant(raw, field.number)
    }
    when (next) {
        ScalarMode.CONSTANT -> VfxTree.putNumber(owner, field.key, base)
        ScalarMode.RANGE -> {
            val array = JsonArray()
            array.add(VfxTree.trim(base))
            array.add(VfxTree.trim(if (base == 0.0) 1.0 else base * 1.5))
            owner.add(field.key, array)
        }
        ScalarMode.CURVE -> {
            val curve = JsonObject()
            val source = field.curveSources.firstOrNull() ?: "cycle"
            if (source != "cycle") curve.addProperty("source", source)
            if (source in SECONDS_SOURCES) curve.addProperty("span", 2.0)
            val keys = JsonArray()
            val first = JsonArray()
            first.add(0)
            first.add(VfxTree.trim(base))
            val last = JsonArray()
            last.add(1)
            last.add(VfxTree.trim(base))
            keys.add(first)
            keys.add(last)
            curve.add("curve", keys)
            owner.add(field.key, curve)
        }
        ScalarMode.EXPRESSION -> owner.add(field.key, JsonPrimitive("=" + VfxTree.trim(base)))
        ScalarMode.PARAMETER -> {
            val parameters = VfxTree.parameters(document.root)
            val existing = parameters.entrySet().firstOrNull { it.value.isJsonPrimitive && it.value.asJsonPrimitive.isNumber }?.key
            val name = existing ?: VfxFields.freeParameterName(parameters, "intensity")
            if (existing == null) parameters.addProperty(name, VfxTree.trim(base))
            owner.add(field.key, JsonPrimitive("$$name"))
        }
    }
    document.edited()
}

private val SECONDS_SOURCES = setOf("emitter_age", "effect_time")

private val SOURCE_TITLES = mapOf(
    "life" to "Жизнь частицы",
    "cycle" to "Цикл эмиттера",
    "emitter_age" to "Возраст эмиттера",
    "effect_time" to "Время эффекта",
)

private val SOURCE_HINTS = mapOf(
    "life" to "По горизонтали — жизнь каждой частицы: 0 — рождение, 1 — гибель.",
    "cycle" to "По горизонтали — цикл эмиттера: 0 — начало, 1 — конец «Длительности»; в цикле повторяется.",
    "emitter_age" to "По горизонтали — секунды от старта эмиттера, на всю «Длину кривой»; дальше держится последнее значение.",
    "effect_time" to "По горизонтали — секунды от старта эффекта, на всю «Длину кривой»; дальше держится последнее значение.",
)

internal fun readCurve(owner: JsonObject, key: String): List<com.dimalab.storymodengine.client.ui.UiCurveKey> {
    val fallback = listOf(com.dimalab.storymodengine.client.ui.UiCurveKey(0f, 1f), com.dimalab.storymodengine.client.ui.UiCurveKey(1f, 0f))
    val array = VfxFields.curveKeys(owner.get(key)) ?: return fallback
    val result = ArrayList<com.dimalab.storymodengine.client.ui.UiCurveKey>(array.size())
    for (element in array) {
        if (!element.isJsonArray) continue
        val item = element.asJsonArray
        if (item.size() < 2) continue
        result += com.dimalab.storymodengine.client.ui.UiCurveKey(item.get(0).asFloat, item.get(1).asFloat, if (item.size() > 2) item.get(2).asString else null)
    }
    return result.ifEmpty { fallback }
}

internal fun writeCurve(owner: JsonObject, key: String, keys: List<com.dimalab.storymodengine.client.ui.UiCurveKey>) {
    val array = JsonArray()
    for (item in keys) {
        val entry = JsonArray()
        entry.add(VfxTree.trim(item.t.toDouble()))
        entry.add(VfxTree.trim(item.v.toDouble()))
        if (item.ease != null && item.ease != "linear") entry.add(item.ease)
        array.add(entry)
    }
    val existing = owner.get(key)
    if (existing != null && existing.isJsonObject && existing.asJsonObject.has("curve")) {
        existing.asJsonObject.add("curve", array)
    } else {
        owner.add(key, array)
    }
}

internal fun readGradient(owner: JsonObject, key: String): List<com.dimalab.storymodengine.client.ui.UiGradientStop> {
    val fallback = listOf(
        com.dimalab.storymodengine.client.ui.UiGradientStop(0f, 0xFFFFFFFF.toInt()),
        com.dimalab.storymodengine.client.ui.UiGradientStop(1f, 0xFF202020.toInt()),
    )
    val array = owner.get(key)?.takeIf { it.isJsonArray }?.asJsonArray ?: return fallback
    val result = ArrayList<com.dimalab.storymodengine.client.ui.UiGradientStop>(array.size())
    for (element in array) {
        if (!element.isJsonArray) continue
        val item = element.asJsonArray
        if (item.size() < 2) continue
        val color = VfxFields.parseHex(item.get(1).asString) ?: 0xFFFFFFFF.toInt()
        result += com.dimalab.storymodengine.client.ui.UiGradientStop(item.get(0).asFloat, color)
    }
    return result.ifEmpty { fallback }
}

internal fun writeGradient(owner: JsonObject, key: String, stops: List<com.dimalab.storymodengine.client.ui.UiGradientStop>) {
    val array = JsonArray()
    for (stop in stops) {
        val entry = JsonArray()
        entry.add(VfxTree.trim(stop.t.toDouble()))
        entry.add(VfxFields.hexOf(stop.color))
        array.add(entry)
    }
    owner.add(key, array)
}

@Composable
fun TextLink(label: String, onClick: () -> Unit) {
    val colors = LocalUiTheme.current.colors
    Text(
        label,
        modifier = Modifier
            .textStyle(UiTextRole.CAPTION)
            .foreground(colors.textMuted)
            .cursor(UiCursorShape.POINTER)
            .hovered { foreground(colors.accent) }
            .onClick { onClick() },
    )
}
