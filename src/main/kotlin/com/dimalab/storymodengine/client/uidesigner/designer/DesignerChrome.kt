package com.dimalab.storymodengine.client.uidesigner.designer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.BigToolButton
import com.dimalab.storymodengine.client.editor.assetedit.HeaderToggle
import com.dimalab.storymodengine.client.editor.assetedit.ToolbarDivider
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.ToolButton
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Button
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Dropdown
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Popup
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiButtonVariant
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiPopupAlignment
import com.dimalab.storymodengine.client.ui.UiRect
import com.dimalab.storymodengine.client.ui.UiScale
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.autoFocus
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.elevation
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.height
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.shrink
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.client.uidesigner.model.ElementLayer
import com.dimalab.storymodengine.client.uidesigner.model.ElementType
import com.dimalab.storymodengine.client.uidesigner.model.ScreenIds
import com.dimalab.storymodengine.client.uidesigner.runtime.HudElements
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.OptionsScreen
import net.minecraft.client.gui.screens.PauseScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.TitleScreen
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen

private val ChromeBackground = com.dimalab.storymodengine.client.ui.withAlpha(com.dimalab.storymodengine.client.ui.UiTheme.Dark.colors.surface, 0xF0)
private val ChromeHeader = com.dimalab.storymodengine.client.ui.withAlpha(com.dimalab.storymodengine.client.ui.UiTheme.Dark.colors.surfaceRaised, 0xF8)

private class TargetOption(val title: String, val id: String, val factory: () -> Screen?)

private fun targetOptions(screen: UiDesignerScreen): List<TargetOption> {
    val minecraft = Minecraft.getInstance()
    val list = ArrayList<TargetOption>()
    val current = screen.returnTo
    if (current != null) list += TargetOption("Текущий: ${ScreenIds.titleOf(ScreenIds.idOf(current))}", ScreenIds.idOf(current)) { current }
    list += TargetOption("Главное меню", "minecraft:title") { TitleScreen() }
    if (minecraft.level != null) {
        list += TargetOption("Меню паузы", "minecraft:pause") { PauseScreen(true) }
        list += TargetOption("HUD", ScreenIds.HUD) { null }
    }
    list += TargetOption("Настройки", "minecraft:options") { OptionsScreen(current, minecraft.options) }
    list += TargetOption("Одиночная игра", "minecraft:select_world") { SelectWorldScreen(current) }
    list += TargetOption("Сетевая игра", "minecraft:multiplayer") { JoinMultiplayerScreen(current ?: TitleScreen()) }
    return list.distinctBy { it.id }
}

@Composable
fun DesignerChrome(screen: UiDesignerScreen) {
    val state = screen.state
    val revision = state.revision
    if (state.preview) {
        PreviewChip(state)
        return
    }
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
        TopBar(screen)
        Row(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f)) {
            LayersPanel(state, revision)
            Box(id = UiDesignerScreen.CANVAS_ID, modifier = Modifier.grow(1f).height(UiLength.Percent(100f)))
            PropertiesPanel(state, revision)
        }
    }
    if (screen.closeRequested) CloseDialog(screen)
}

@Composable
private fun PreviewChip(state: DesignerState) {
    val colors = LocalUiTheme.current.colors
    Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
        Row(
            modifier = Modifier
                .align(UiAlign.CENTER, UiAlign.START)
                .padding(8f, 3f)
                .gap(5f)
                .alignItems(UiAlign.START, UiAlign.CENTER)
                .borderRadius(10f)
                .background(0xE0101216.toInt())
                .border(1f, withAlpha(colors.accent, 0xA0), 10f)
                .cursor(UiCursorShape.POINTER)
                .onClick { state.preview = false },
        ) {
            Icon("eye", 9f, colors.accentHover)
            Text("Предпросмотр — Tab, чтобы вернуться к редактированию", modifier = Modifier.textWrap(false).textStyle(UiTextRole.BODY))
        }
    }
}

@Composable
private fun TopBar(screen: UiDesignerScreen) {
    val colors = LocalUiTheme.current.colors
    val state = screen.state
    val options = remember(screen) { targetOptions(screen) }
    Row(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(6f, 2f)
            .gap(3f)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .background(ChromeHeader)
            .border(1f, withAlpha(colors.border, 0x60), 0f),
    ) {
        Row(modifier = Modifier.shrink(false).gap(4f).padding(0f, 0f, 6f, 0f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Box(modifier = Modifier.padding(4f, 1f).borderRadius(3f).background(0xFFB45AF0.toInt())) {
                Text("UI", modifier = Modifier.textWrap(false).fontStyle(bold = true).foreground(0xFFFFFFFF.toInt()))
            }
            Column(modifier = Modifier.gap(1f)) {
                Row(modifier = Modifier.gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                    Text("UI Designer", modifier = Modifier.textWrap(false).fontStyle(bold = true))
                    com.dimalab.storymodengine.client.ui.ExperimentalBadge(Modifier.shrink(false))
                }
                Text(ScreenIds.titleOf(state.targetId) + if (state.dirty) " ●" else "", modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(if (state.dirty) 0xFFF0B84A.toInt() else colors.textMuted))
            }
        }
        Dropdown(
            options = options,
            selected = options.firstOrNull { it.id == state.targetId },
            onSelect = { option -> if (option.id != state.targetId) UiDesigner.switchTo(screen, option.factory()) },
            label = { it.title },
            modifier = Modifier.width(UiLength.Px(150f)),
        )
        ToolbarDivider()
        BigToolButton("save", "Сохранить", "Сохранить макет в «SME Project» (Ctrl+S)", enabled = state.dirty, highlight = state.dirty) { state.save() }
        BigToolButton("undo", "Отменить", "Ctrl+Z", enabled = state.canUndo) { state.undo() }
        BigToolButton("redo", "Повторить", "Ctrl+Y", enabled = state.canRedo) { state.redo() }
        BigToolButton("refresh", "Откатить", "Вернуть сохранённую версию", enabled = state.dirty) { state.revert() }
        BigToolButton("delete", "Сбросить", "Убрать все изменения экрана") { state.resetAll() }
        ToolbarDivider()
        BigToolButton("eye", "Просмотр", "Попробовать экран как игрок (Tab)") { state.preview = true }
        BigToolButton("grid_snap", if (state.grid > 0) "Сетка ${state.grid}" else "Сетка", "Шаг сетки: выкл / 2 / 4 / 8", active = state.grid > 0) {
            state.grid = when (state.grid) { 0 -> 2; 2 -> 4; 4 -> 8; else -> 0 }
        }
        BigToolButton("link", "Прилипание", "Прилипание к краям и центрам", active = state.guides) { state.guides = !state.guides }
        Box(modifier = Modifier.grow(1f))
        Text("${UiScale.percent()}%", modifier = Modifier.shrink(false).textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
        if (screen.fromEditor) {
            BigToolButton("step_back", "В редактор", "Вернуться в редактор SME (F8)") { screen.requestClose() }
        } else {
            BigToolButton("close", "Выйти", "Закрыть дизайнер (F8)") { screen.requestClose() }
        }
    }
}

@Composable
private fun LayersPanel(state: DesignerState, revision: Int) {
    val colors = LocalUiTheme.current.colors
    Column(
        modifier = Modifier
            .size(UiLength.Px(170f), UiLength.Percent(100f))
            .background(ChromeBackground)
            .border(1f, withAlpha(colors.border, 0x40), 0f),
    ) {
        PanelTitle("ДОБАВИТЬ")
        Row(modifier = Modifier.width(UiLength.Percent(100f)).padding(UiSpacing.XS).gap(UiSpacing.XS)) {
            for (type in ElementType.values()) {
                ToolButton(
                    title = type.title,
                    icon = type.icon,
                    onClick = { state.addElement(type) },
                    width = null,
                    modifier = Modifier.grow(1f),
                )
            }
        }
        PanelTitle("СЛОИ")
        Column(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).padding(3f).gap(1f).scrollable()) {
            if (!state.isHud) {
                LayerRow("Оформление экрана", "settings", state.selection == Selection.Decor, null, null) { state.selection = Selection.Decor }
            }
            GroupLabel("Свои элементы (${state.layout.elements.size})")
            if (state.layout.elements.isEmpty()) {
                Text("Нажмите «Добавить» выше", modifier = Modifier.padding(4f, 2f).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
            }
            for (element in state.layout.elements.asReversed()) {
                LayerRow(
                    element.name.ifBlank { element.type.title },
                    element.type.icon,
                    state.selection == Selection.Element(element.id),
                    !element.hidden,
                    if (element.layer == ElementLayer.BACKGROUND) "фон" else null,
                    onToggle = { state.edit { element.hidden = !element.hidden } },
                ) { state.selection = Selection.Element(element.id) }
            }
            if (state.isHud) {
                GroupLabel("HUD Minecraft")
                for (element in HudElements.all) {
                    val id = element.overlay.id().toString()
                    val hidden = state.layout.hud[id]?.hidden == true
                    LayerRow(element.title, element.icon, state.selection == Selection.Hud(id), !hidden, null, onToggle = {
                        state.edit { hudOverride(id).hidden = !hidden }
                    }) { state.selection = Selection.Hud(id) }
                }
            } else {
                val widgets = state.widgets()
                GroupLabel("Виджеты экрана (${widgets.size})")
                for ((widget, key) in widgets) {
                    val hidden = state.layout.widgets[key]?.hidden == true
                    LayerRow(state.widgetLabel(widget), "select", state.selection == Selection.Widget(key), !hidden, if (state.layout.widgets[key]?.isEmpty() == false) "изм." else null, onToggle = {
                        state.edit { widget(key).hidden = !hidden }
                    }) { state.selection = Selection.Widget(key) }
                }
            }
        }
    }
}

@Composable
fun PanelTitle(text: String) {
    val colors = LocalUiTheme.current.colors
    Row(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(6f, 3f)
            .background(ChromeHeader)
            .border(1f, withAlpha(colors.border, 0x30), 0f),
    ) {
        Text(text, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).fontStyle(bold = true).foreground(colors.textMuted))
    }
}

@Composable
private fun GroupLabel(text: String) {
    val colors = LocalUiTheme.current.colors
    Text(text, modifier = Modifier.padding(3f, 5f, 3f, 1f).textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
}

@Composable
private fun LayerRow(title: String, icon: String, selected: Boolean, visible: Boolean?, badge: String?, onToggle: (() -> Unit)? = null, onSelect: () -> Unit) {
    val colors = LocalUiTheme.current.colors
    Row(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(4f, 2f)
            .gap(4f)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .borderRadius(3f)
            .background(if (selected) withAlpha(colors.accent, 0x60) else 0)
            .cursor(UiCursorShape.POINTER)
            .hovered { background(if (selected) withAlpha(colors.accent, 0x80) else colors.surfaceHover) }
            .onClick { onSelect() },
    ) {
        Icon(icon, 8f, if (visible == false) colors.textMuted else colors.text)
        Text(title, modifier = Modifier.grow(1f).textStyle(UiTextRole.BODY).textOverflow(UiTextOverflow.ELLIPSIS).foreground(if (visible == false) colors.textMuted else colors.text))
        if (badge != null) {
            Box(modifier = Modifier.shrink(false).padding(2f, 0f).borderRadius(2f).background(withAlpha(0xFFB45AF0.toInt(), 0x50))) {
                Text(badge, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION))
            }
        }
        if (visible != null && onToggle != null) {
            Box(
                modifier = Modifier
                    .shrink(false)
                    .padding(2f)
                    .borderRadius(2f)
                    .hovered { background(colors.surfaceRaised) }
                    .onClick { onToggle() },
            ) {
                Icon(if (visible) "eye" else "eye_off", 8f, if (visible) colors.textMuted else 0xFFE5534B.toInt())
            }
        }
    }
}

@Composable
private fun PropertiesPanel(state: DesignerState, revision: Int) {
    val colors = LocalUiTheme.current.colors
    Column(
        modifier = Modifier
            .size(UiLength.Px(230f), UiLength.Percent(100f))
            .background(ChromeBackground)
            .border(1f, withAlpha(colors.border, 0x40), 0f),
    ) {
        PanelTitle("СВОЙСТВА")
        Column(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).padding(5f).gap(4f).scrollable()) {
            when (val selection = state.selection) {
                null -> {
                    Text("Выберите элемент на экране или в списке слоёв.", modifier = Modifier.width(UiLength.Percent(100f)).foreground(colors.textMuted))
                    Text("Перетаскивайте, тяните за маркеры, стрелки — сдвиг на 1 (Shift — 10), Del — удалить или скрыть, Ctrl+D — копия, Tab — предпросмотр.", modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
                }
                is Selection.Element -> state.element(selection.id)?.let { ElementProperties(state, it) }
                is Selection.Widget -> WidgetProperties(state, selection.key)
                is Selection.Hud -> HudProperties(state, selection.id)
                Selection.Decor -> DecorProperties(state)
            }
        }
    }
}

@Composable
private fun CloseDialog(screen: UiDesignerScreen) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    Popup(
        anchorBounds = UiRect(0f, 0f, 1f, 1f),
        alignment = UiPopupAlignment.CENTER,
        modal = true,
        onDismiss = { screen.closeRequested = false },
    ) {
        Column(
            modifier = Modifier
                .width(UiLength.Px(260f))
                .padding(10f)
                .gap(6f)
                .background(colors.surface)
                .border(1f, colors.border, theme.radius * 2f)
                .then(theme.elevation(3)),
        ) {
            Row(modifier = Modifier.gap(5f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                Icon("warning", 12f, 0xFFF0B84A.toInt())
                Text("Сохранить макет?", modifier = Modifier.fontStyle(bold = true).textWrap(false))
            }
            Text("Изменения экрана «${ScreenIds.titleOf(screen.state.targetId)}» не сохранены.", modifier = Modifier.width(UiLength.Percent(100f)).foreground(colors.textMuted))
            Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.END, UiAlign.CENTER)) {
                Button("Отмена", { screen.closeRequested = false }, variant = UiButtonVariant.GHOST)
                Button("Не сохранять", { screen.finish(false) }, variant = UiButtonVariant.DANGER)
                Button("Сохранить", { screen.finish(true) }, variant = UiButtonVariant.PRIMARY, modifier = Modifier.autoFocus())
            }
        }
    }
}
