package com.dimalab.storymodengine.client.uidesigner.designer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.CommitTextField
import com.dimalab.storymodengine.client.editor.assetedit.DetailsSection
import com.dimalab.storymodengine.client.editor.assetedit.NumberInput
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Button
import com.dimalab.storymodengine.client.ui.Checkbox
import com.dimalab.storymodengine.client.ui.ColorField
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Dropdown
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Slider
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TextField
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiButtonVariant
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiScreenRegistry
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.onPress
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.shrink
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.client.uidesigner.model.ActionType
import com.dimalab.storymodengine.client.uidesigner.model.ButtonSkin
import com.dimalab.storymodengine.client.uidesigner.model.ElementLayer
import com.dimalab.storymodengine.client.uidesigner.model.ElementType
import com.dimalab.storymodengine.client.uidesigner.model.EnterAnimation
import com.dimalab.storymodengine.client.uidesigner.model.ImageFit
import com.dimalab.storymodengine.client.uidesigner.model.LayoutAnchor
import com.dimalab.storymodengine.client.uidesigner.model.LayoutElement
import com.dimalab.storymodengine.client.uidesigner.model.LoopAnimation
import com.dimalab.storymodengine.client.uidesigner.model.SkinType
import com.dimalab.storymodengine.client.uidesigner.model.TextAlign
import com.dimalab.storymodengine.client.uidesigner.runtime.HudCustomLayer
import com.dimalab.storymodengine.client.uidesigner.runtime.HudElements
import com.dimalab.storymodengine.client.uidesigner.runtime.LayoutActions
import com.dimalab.storymodengine.client.uidesigner.runtime.ScreenLayoutRuntime
import net.minecraft.client.Minecraft
import java.util.Locale

private const val LABEL_WIDTH = 64f

@Composable
private fun Field(label: String, content: @Composable () -> Unit) {
    val colors = LocalUiTheme.current.colors
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
        Text(label, modifier = Modifier.width(UiLength.Px(LABEL_WIDTH)).shrink(false).textStyle(UiTextRole.BODY).textOverflow(UiTextOverflow.ELLIPSIS).foreground(colors.textMuted))
        Box(modifier = Modifier.grow(1f)) { content() }
    }
}

@Composable
private fun NumberField(label: String, value: Float, decimals: Int = 0, onChange: (Float) -> Unit) {
    Field(label) { NumberInput(value.toDouble(), decimals, true) { onChange(it.toFloat()) } }
}

@Composable
private fun PairFields(first: String, firstValue: Float, second: String, secondValue: Float, onFirst: (Float) -> Unit, onSecond: (Float) -> Unit) {
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
        Text(first, modifier = Modifier.shrink(false).width(UiLength.Px(12f)).textStyle(UiTextRole.BODY).foreground(0xFFE5534B.toInt()))
        Box(modifier = Modifier.grow(1f)) { NumberInput(firstValue.toDouble(), 0, true) { onFirst(it.toFloat()) } }
        Text(second, modifier = Modifier.shrink(false).width(UiLength.Px(12f)).textStyle(UiTextRole.BODY).foreground(0xFF6BD68A.toInt()))
        Box(modifier = Modifier.grow(1f)) { NumberInput(secondValue.toDouble(), 0, true) { onSecond(it.toFloat()) } }
    }
}

@Composable
private fun TextRow(label: String, value: String, onChange: (String) -> Unit) {
    Field(label) { CommitTextField(value, true) { onChange(it) } }
}

@Composable
private fun ColorRow(label: String, value: Int, alpha: Boolean = true, onChange: (Int) -> Unit) {
    Field(label) { ColorField(value, { onChange(it) }, alpha = alpha) }
}

@Composable
private fun SliderRow(label: String, value: Float, min: Float, max: Float, step: Float = 0f, format: (Float) -> String, onChange: (Float) -> Unit) {
    val colors = LocalUiTheme.current.colors
    Field(label) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Slider(value = value, min = min, max = max, step = step, onValueChange = onChange, modifier = Modifier.grow(1f))
            Text(format(value), modifier = Modifier.shrink(false).width(UiLength.Px(28f)).textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
        }
    }
}

@Composable
private fun <T> ChoiceRow(label: String, options: List<T>, value: T?, title: (T) -> String, onChange: (T) -> Unit) {
    Field(label) { Dropdown(options, value, onChange, label = title, modifier = Modifier.width(UiLength.Percent(100f))) }
}

@Composable
private fun CheckRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Checkbox(value, onChange, label = label)
}

private fun percent(value: Float): String = "${(value * 100f).toInt()}%"

@Composable
private fun Header(icon: String, title: String, subtitle: String) {
    val colors = LocalUiTheme.current.colors
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(5f).alignItems(UiAlign.START, UiAlign.CENTER)) {
        Icon(icon, 12f, 0xFFB45AF0.toInt())
        Column(modifier = Modifier.grow(1f).gap(1f)) {
            Text(title, modifier = Modifier.width(UiLength.Percent(100f)).fontStyle(bold = true).textOverflow(UiTextOverflow.ELLIPSIS))
            Text(subtitle, modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).textOverflow(UiTextOverflow.ELLIPSIS).foreground(colors.textMuted))
        }
    }
}

@Composable
private fun AnchorPicker(value: LayoutAnchor, onChange: (LayoutAnchor) -> Unit) {
    val colors = LocalUiTheme.current.colors
    Field("Привязка") {
        Row(modifier = Modifier.gap(6f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Column(modifier = Modifier.shrink(false).gap(2f).padding(2f).borderRadius(3f).background(withAlpha(0xFF000000.toInt(), 0x50))) {
                for (row in 0..2) {
                    Row(modifier = Modifier.gap(2f)) {
                        for (column in 0..2) {
                            val anchor = LayoutAnchor.values()[row * 3 + column]
                            val selected = anchor == value
                            Box(
                                modifier = Modifier
                                    .size(UiLength.Px(9f), UiLength.Px(9f))
                                    .borderRadius(2f)
                                    .background(if (selected) colors.accent else withAlpha(colors.border, 0x80))
                                    .cursor(UiCursorShape.POINTER)
                                    .hovered { background(colors.accentHover) }
                                    .onClick { onChange(anchor) },
                            )
                        }
                    }
                }
            }
            Text(value.title, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
        }
    }
}

private val TEXTURES: List<String> by lazy {
    try {
        Minecraft.getInstance().resourceManager.listResources("textures") { it.path.endsWith(".png") }.keys.map { it.toString() }.sorted()
    } catch (e: Exception) {
        emptyList()
    }
}

@Composable
private fun ImagePicker(label: String, value: String, onChange: (String) -> Unit) {
    val colors = LocalUiTheme.current.colors
    var editing by remember { mutableStateOf(false) }
    var buffer by remember { mutableStateOf("") }
    val query = buffer.trim().lowercase(Locale.ROOT)
    val suggestions = if (editing && query.length >= 2) TEXTURES.asSequence().filter { it.contains(query) }.take(8).toList() else emptyList()
    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(1f)) {
        Field(label) {
            TextField(
                value = if (editing) buffer else value,
                onValueChange = { buffer = it },
                placeholder = "namespace:textures/…png",
                onSubmit = { onChange(suggestions.firstOrNull { it == buffer.trim() } ?: buffer.trim()) },
                onFocusChange = { focused ->
                    if (focused) buffer = value else if (editing && buffer != value) onChange(buffer.trim())
                    editing = focused
                },
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
        }
        for (suggestion in suggestions) {
            Box(
                modifier = Modifier
                    .width(UiLength.Percent(100f))
                    .padding(3f, 1f)
                    .borderRadius(2f)
                    .background(withAlpha(0xFF000000.toInt(), 0x50))
                    .cursor(UiCursorShape.POINTER)
                    .hovered { background(colors.surfaceHover) }
                    .onPress {
                        buffer = suggestion
                        onChange(suggestion)
                    },
            ) {
                Text(suggestion, modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).textOverflow(UiTextOverflow.ELLIPSIS))
            }
        }
    }
}

@Composable
fun ElementProperties(state: DesignerState, element: LayoutElement) {
    fun edit(block: LayoutElement.() -> Unit) = state.edit { element.block() }
    Header(element.type.icon, element.name.ifBlank { element.type.title }, element.type.title + " · " + element.layer.title)
    DetailsSection("Элемент") {
        TextRow("Имя", element.name) { value -> edit { name = value } }
        ChoiceRow("Слой", ElementLayer.values().toList(), element.layer, { it.title }) { value -> edit { layer = value } }
        CheckRow("Скрыт", element.hidden) { value -> edit { hidden = value } }
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f)) {
            Button("Выше", { state.moveElementOrder(element.id, 1) }, variant = UiButtonVariant.GHOST)
            Button("Ниже", { state.moveElementOrder(element.id, -1) }, variant = UiButtonVariant.GHOST)
            Button("Копия", { state.duplicateSelection() }, variant = UiButtonVariant.GHOST)
            Button("Удалить", { state.deleteSelection() }, variant = UiButtonVariant.DANGER)
        }
    }
    DetailsSection("Положение") {
        AnchorPicker(element.anchor) { value ->
            val box = state.elementBox(element)
            edit {
                anchor = value
                state.applyBox(com.dimalab.storymodengine.client.uidesigner.designer.Selection.Element(id), box)
            }
        }
        PairFields("X", element.x, "Y", element.y, { value -> edit { x = value } }, { value -> edit { y = value } })
        PairFields("W", element.width, "H", element.height, { value -> edit { width = value.coerceAtLeast(2f) } }, { value -> edit { height = value.coerceAtLeast(2f) } })
    }
    if (element.type != ElementType.IMAGE) {
        DetailsSection("Оформление") {
            ColorRow("Заливка", element.fill) { value -> edit { fill = value } }
            CheckRow("Градиент", element.gradient != null) { value -> edit { gradient = if (value) 0xE02A1840.toInt() else null } }
            element.gradient?.let { gradientColor ->
                ColorRow("До цвета", gradientColor) { value -> edit { gradient = value } }
                SliderRow("Угол", element.gradientAngle, 0f, 360f, 15f, { "${it.toInt()}°" }) { value -> edit { gradientAngle = value } }
            }
            SliderRow("Скругление", element.radius, 0f, 30f, 1f, { it.toInt().toString() }) { value -> edit { radius = value } }
            SliderRow("Рамка", element.borderWidth, 0f, 6f, 0.5f, { String.format(Locale.ROOT, "%.1f", it) }) { value -> edit { borderWidth = value } }
            if (element.borderWidth > 0f) ColorRow("Цвет рамки", element.border) { value -> edit { border = value } }
            SliderRow("Прозрачн.", element.opacity, 0f, 1f, 0.05f, ::percent) { value -> edit { opacity = value } }
        }
        DetailsSection("Текст") {
            Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(2f)) {
                var buffer by remember(element.id) { mutableStateOf(element.text) }
                TextField(buffer, { buffer = it }, singleLine = false, maxLines = 4, placeholder = "Поддерживается разметка: <b>, <color=gold>, <wave>…", modifier = Modifier.width(UiLength.Percent(100f)))
                if (buffer != element.text) {
                    Row(modifier = Modifier.gap(3f)) {
                        Button("Применить", { edit { text = buffer } }, variant = UiButtonVariant.PRIMARY)
                        Button("Отмена", { buffer = element.text }, variant = UiButtonVariant.GHOST)
                    }
                }
            }
            ColorRow("Цвет", element.textColor) { value -> edit { textColor = value } }
            SliderRow("Размер", element.fontSize, 5f, 48f, 1f, { it.toInt().toString() }) { value -> edit { fontSize = value } }
            ChoiceRow("Шрифт", listOf("", "storymodengine:noto_sans", "minecraft:default"), element.font, { if (it.isEmpty()) "По умолчанию" else it.substringAfter(':') }) { value -> edit { font = value } }
            ChoiceRow("Выравн.", TextAlign.values().toList(), element.align, { it.title }) { value -> edit { align = value } }
        }
    } else {
        DetailsSection("Изображение") {
            ImagePicker("Текстура", element.image) { value -> edit { image = value } }
            ChoiceRow("Вписать", listOf(ImageFit.COVER, ImageFit.STRETCH), element.imageFit, { it.title }) { value -> edit { imageFit = value } }
            ColorRow("Оттенок", element.tint) { value -> edit { tint = value } }
            SliderRow("Скругление", element.radius, 0f, 30f, 1f, { it.toInt().toString() }) { value -> edit { radius = value } }
            SliderRow("Прозрачн.", element.opacity, 0f, 1f, 0.05f, ::percent) { value -> edit { opacity = value } }
        }
    }
    DetailsSection("Действие") {
        ChoiceRow("При клике", ActionType.values().toList(), element.action, { it.title }) { value -> edit { action = value } }
        when (element.action) {
            ActionType.OPEN_SCREEN -> ChoiceRow("Экран", LayoutActions.screens.map { it.first }, element.actionTarget, { id -> LayoutActions.screens.firstOrNull { it.first == id }?.second ?: id }) { value -> edit { actionTarget = value } }
            ActionType.OPEN_SME_SCREEN -> ChoiceRow("Экран SME", UiScreenRegistry.all().map { it.id }, element.actionTarget, { it }) { value -> edit { actionTarget = value } }
            else -> Unit
        }
        if (element.action != ActionType.NONE) {
            SliderRow("При наведении", element.hoverScale, 1f, 1.3f, 0.01f, ::percent) { value -> edit { hoverScale = value } }
            if (element.type != ElementType.IMAGE) ColorRow("Цвет наведения", element.hoverFill) { value -> edit { hoverFill = value } }
        }
    }
    DetailsSection("Анимация") {
        ChoiceRow("Появление", EnterAnimation.values().toList(), element.enter, { it.title }) { value -> edit { enter = value } }
        if (element.enter != EnterAnimation.NONE) {
            PairFields("⏱", element.enterDelay.toFloat(), "↔", element.enterDuration.toFloat(), { value -> edit { enterDelay = value.toInt().coerceIn(0, 10000) } }, { value -> edit { enterDuration = value.toInt().coerceIn(1, 10000) } })
            Text("задержка и длительность, мс", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(LocalUiTheme.current.colors.textMuted))
        }
        ChoiceRow("Постоянно", LoopAnimation.values().toList(), element.loop, { it.title }) { value -> edit { loop = value } }
        if (element.loop != LoopAnimation.NONE) {
            SliderRow("Скорость", element.loopSpeed, 0.2f, 4f, 0.1f, { String.format(Locale.ROOT, "×%.1f", it) }) { value -> edit { loopSpeed = value } }
        }
        Button("▶ Проиграть появление", { replay(state) }, variant = UiButtonVariant.SECONDARY)
    }
}

private fun replay(state: DesignerState) {
    val target = state.target
    if (target != null) {
        ScreenLayoutRuntime.state(target)?.let { it.viewport.replay++ }
    } else {
        HudCustomLayer.replay()
    }
}

@Composable
fun WidgetProperties(state: DesignerState, key: String) {
    val widget = state.widgets().firstOrNull { it.second == key }?.first
    val override = state.layout.widgets[key]
    val default = state.widgetDefault(key)
    Header("select", widget?.let { state.widgetLabel(it) } ?: key, "Виджет Minecraft · " + (widget?.javaClass?.simpleName ?: "?"))
    DetailsSection("Положение") {
        PairFields("dX", (override?.dx ?: 0).toFloat(), "dY", (override?.dy ?: 0).toFloat(), { value -> state.edit { widget(key).dx = value.toInt() } }, { value -> state.edit { widget(key).dy = value.toInt() } })
        PairFields("W", (override?.width ?: default?.w?.toInt() ?: 0).toFloat(), "H", (override?.height ?: default?.h?.toInt() ?: 0).toFloat(), { value -> state.edit { widget(key).width = value.toInt().coerceAtLeast(4) } }, { value -> state.edit { widget(key).height = value.toInt().coerceAtLeast(4) } })
        Text("смещение от стандартного места", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(LocalUiTheme.current.colors.textMuted))
    }
    DetailsSection("Вид") {
        CheckRow("Скрыт", override?.hidden == true) { value -> state.edit { widget(key).hidden = value } }
        TextRow("Надпись", override?.label ?: "") { value -> state.edit { widget(key).label = value.ifEmpty { null } } }
        SliderRow("Прозрачн.", override?.alpha ?: 1f, 0f, 1f, 0.05f, ::percent) { value -> state.edit { widget(key).alpha = value } }
    }
    SkinEditor("Скин кнопки", override?.skin, { value -> state.edit { widget(key).skin = value } })
    Button("Сбросить виджет", { state.edit { widgets.remove(key) } }, variant = UiButtonVariant.GHOST)
}

@Composable
private fun SkinEditor(title: String, skin: ButtonSkin?, onChange: (ButtonSkin?) -> Unit) {
    DetailsSection(title) {
        ChoiceRow("Стиль", listOf<SkinType?>(null) + SkinType.values(), skin?.type, { it?.title ?: "Как в Minecraft" }) { value ->
            onChange(if (value == null) null else (skin?.copy() ?: ButtonSkin()).also { it.type = value })
        }
        if (skin != null) {
            fun change(block: ButtonSkin.() -> Unit) = onChange(skin.copy().apply(block))
            when (skin.type) {
                SkinType.FLAT -> {
                    ColorRow("Фон", skin.fill) { value -> change { fill = value } }
                    ColorRow("Наведение", skin.hoverFill) { value -> change { hoverFill = value } }
                    ColorRow("Рамка", skin.border) { value -> change { border = value } }
                    SliderRow("Толщина", skin.borderWidth, 0f, 4f, 0.5f, { String.format(Locale.ROOT, "%.1f", it) }) { value -> change { borderWidth = value } }
                    SliderRow("Скругление", skin.radius, 0f, 12f, 1f, { it.toInt().toString() }) { value -> change { radius = value } }
                }
                SkinType.TEXTURE -> {
                    ImagePicker("Обычная", skin.texture) { value -> change { texture = value } }
                    ImagePicker("Наведение", skin.hoverTexture) { value -> change { hoverTexture = value } }
                    SliderRow("Края 9-slice", skin.slice.toFloat(), 0f, 16f, 1f, { it.toInt().toString() }) { value -> change { slice = value.toInt() } }
                }
            }
            ColorRow("Текст", skin.textColor) { value -> change { textColor = value } }
            ColorRow("Текст навед.", skin.hoverTextColor) { value -> change { hoverTextColor = value } }
        }
    }
}

@Composable
fun HudProperties(state: DesignerState, id: String) {
    val element = HudElements.byId(id)
    val override = state.layout.hud[id]
    Header(element?.icon ?: "objects", element?.title ?: id, "Элемент HUD · $id")
    DetailsSection("Положение") {
        PairFields("dX", override?.dx ?: 0f, "dY", override?.dy ?: 0f, { value -> state.edit { hudOverride(id).dx = value } }, { value -> state.edit { hudOverride(id).dy = value } })
        SliderRow("Масштаб", override?.scale ?: 1f, 0.25f, 3f, 0.05f, ::percent) { value -> state.edit { hudOverride(id).scale = value } }
    }
    DetailsSection("Вид") {
        CheckRow("Скрыт", override?.hidden == true) { value -> state.edit { hudOverride(id).hidden = value } }
        SliderRow("Прозрачн.", override?.alpha ?: 1f, 0f, 1f, 0.05f, ::percent) { value -> state.edit { hudOverride(id).alpha = value } }
    }
    Button("Сбросить", { state.edit { hud.remove(id) } }, variant = UiButtonVariant.GHOST)
}

@Composable
fun DecorProperties(state: DesignerState) {
    val layout = state.layout
    val background = layout.background
    Header("settings", "Оформление экрана", com.dimalab.storymodengine.client.uidesigner.model.ScreenIds.titleOf(state.targetId))
    DetailsSection("Фон") {
        CheckRow("Свой фон", background.enabled) { value -> state.edit { this.background.enabled = value } }
        if (background.enabled) {
            ColorRow("Цвет", background.color, alpha = false) { value -> state.edit { this.background.color = value } }
            CheckRow("Градиент", background.gradient != null) { value -> state.edit { this.background.gradient = if (value) 0xFF2A1840.toInt() else null } }
            background.gradient?.let { color -> ColorRow("До цвета", color, alpha = false) { value -> state.edit { this.background.gradient = value } } }
            ImagePicker("Картинка", background.image) { value -> state.edit { this.background.image = value } }
            ChoiceRow("Вписать", ImageFit.values().toList(), background.fit, { it.title }) { value -> state.edit { this.background.fit = value } }
            SliderRow("Затемнение", background.dim, 0f, 0.9f, 0.05f, ::percent) { value -> state.edit { this.background.dim = value } }
        }
    }
    if (state.targetId == "minecraft:title") {
        DetailsSection("Главное меню") {
            CheckRow("Скрыть логотип", layout.hideLogo) { value -> state.edit { hideLogo = value } }
            if (!layout.hideLogo) ImagePicker("Свой логотип", layout.logo) { value -> state.edit { logo = value } }
            CheckRow("Скрыть жёлтую фразу", layout.hideSplash) { value -> state.edit { hideSplash = value } }
            CheckRow("Без затемнения панорамы", layout.hidePanoramaOverlay) { value -> state.edit { hidePanoramaOverlay = value } }
        }
    }
    SkinEditor("Скин всех кнопок", layout.buttonSkin, { value -> state.edit { buttonSkin = value } })
}
