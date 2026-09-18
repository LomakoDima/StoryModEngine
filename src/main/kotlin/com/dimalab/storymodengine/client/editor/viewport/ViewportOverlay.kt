package com.dimalab.storymodengine.client.editor.viewport

import com.dimalab.storymodengine.client.ui.margin
import com.dimalab.storymodengine.client.ui.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.EditorSelection
import com.dimalab.storymodengine.client.editor.assets.AssetDrag
import com.dimalab.storymodengine.client.editor.assets.SpinningModel
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Grid
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Popup
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TextField
import com.dimalab.storymodengine.client.ui.Tooltip
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiPopupAlignment
import com.dimalab.storymodengine.client.ui.UiRect
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.autoFocus
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.dragOver
import com.dimalab.storymodengine.client.ui.dropTarget
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.inputTransparent
import com.dimalab.storymodengine.client.ui.maxSize
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.onHoverChange
import com.dimalab.storymodengine.client.ui.onPlaced
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.position
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.client.ui.Slider
import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.round

@Composable
fun EditorViewportArea() {
    val colors = LocalUiTheme.current.colors
    Box(
        id = EditorViewport.NODE_ID,
        modifier = Modifier
            .size(UiLength.Percent(100f), UiLength.Percent(100f))
            .onPlaced { EditorViewport.rect = it }
            .dropTarget(
                accepts = { it is AssetDrag || it is PlaceDrag },
                onDragOver = { payload, event ->
                    when (payload) {
                        is AssetDrag -> PropPlacement.dragOver(payload.modelName, event.x, event.y)
                        is PlaceDrag -> PropPlacement.dragOver(payload.item, event.x, event.y)
                    }
                },
                onDrop = { payload, event ->
                    when (payload) {
                        is AssetDrag -> PropPlacement.drop(payload.modelName, event.x, event.y)
                        is PlaceDrag -> PropPlacement.drop(payload.item, event.x, event.y)
                        else -> false
                    }
                },
            )
            .dragOver { border(1f, withAlpha(0xFF6BD68A.toInt(), 0xA0), 0f) },
    ) {
        ViewportToolbar()
        CameraBar()
        if (PropPlacement.active) {
            PlacementHint()
        }
        if (EditorViewport.pickerOpen) {
            PlaceActorsPanel()
        }
    }
}

@Composable
private fun ToolButton(label: String, tooltip: String, active: Boolean, enabled: Boolean = true, icon: String? = null, onClick: () -> Unit) {
    val colors = LocalUiTheme.current.colors
    Tooltip(tooltip, delayMillis = 350L, alignment = UiPopupAlignment.BELOW_START) {
        Box(
            modifier = Modifier
                .padding(5f, 2f)
                .borderRadius(3f)
                .background(if (active) withAlpha(colors.accent, 0xA0) else 0)
                .cursor(if (enabled) UiCursorShape.POINTER else UiCursorShape.NOT_ALLOWED)
                .hovered { background(if (active) colors.accent else colors.surfaceHover) }
                .onClick { if (enabled) onClick() },
        ) {
            Row(modifier = Modifier.gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                val tint = if (enabled) colors.text else colors.textMuted
                if (icon != null) Icon(icon, 10f, tint)
                if (label.isNotEmpty()) Text(label, modifier = Modifier.textWrap(false).foreground(tint))
            }
        }
    }
}

@Composable
private fun ToolbarDivider() {
    val colors = LocalUiTheme.current.colors
    Box(modifier = Modifier.size(UiLength.Px(1f), UiLength.Px(12f)).background(withAlpha(colors.border, 0xA0)))
}

@Composable
private fun ViewportToolbar() {
    val colors = LocalUiTheme.current.colors
    val selectedId = EditorSelection.entityId
    val canEdit = EditorWorldOps.canEdit()
    var stepMenu by remember { mutableStateOf(false) }
    var stepAnchor by remember { mutableStateOf(UiRect(0f, 0f, 0f, 0f)) }
    Row(
        modifier = Modifier
            .position(6f, 6f)
            .padding(3f, 2f)
            .gap(2f)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .borderRadius(4f)
            .background(withAlpha(0xFF14171C.toInt(), 0xE0))
            .border(1f, withAlpha(colors.border, 0x80), 4f),
    ) {
        for (tool in ViewportTool.values()) {
            ToolButton(tool.keyLabel, tool.title, EditorViewport.tool == tool, icon = tool.icon) { EditorViewport.selectTool(tool) }
        }
        ToolbarDivider()
        ToolButton("Сетка", "Привязка к сетке (Ctrl во время перетаскивания — временно)", EditorViewport.snapEnabled, icon = "grid_snap") { EditorViewport.toggleSnap() }
        Box(modifier = Modifier.onPlaced { stepAnchor = it }) {
            ToolButton(
                String.format(Locale.ROOT, "%s · %.0f°", trimStep(EditorViewport.snapTranslation), EditorViewport.snapRotation),
                "Шаг привязки",
                stepMenu,
            ) { stepMenu = !stepMenu }
        }
        ToolbarDivider()
        ToolButton("Разместить", "Панель Place Actors: NPC, модели, свет, звук, зоны… (Ctrl+Shift+A)", EditorViewport.pickerOpen || PropPlacement.active, canEdit, icon = "add_prop") {
            EditorViewport.pickerOpen = !EditorViewport.pickerOpen
        }
        ToolButton("", "Дублировать (Ctrl+D)", false, canEdit && selectedId != null, icon = "duplicate") { EditorWorldOps.duplicate() }
        ToolButton("", "Удалить (Del)", false, canEdit && selectedId != null, icon = "delete") { EditorWorldOps.delete() }
    }
    if (stepMenu) {
        Popup(
            anchorBounds = stepAnchor,
            alignment = UiPopupAlignment.BELOW_START,
            onDismiss = { stepMenu = false },
        ) {
            Column(
                modifier = Modifier
                    .padding(4f)
                    .gap(3f)
                    .borderRadius(4f)
                    .background(withAlpha(colors.surface, 0xF8))
                    .border(1f, colors.border, 4f),
            ) {
                Text("Перемещение", modifier = Modifier.fontSize(7f).foreground(colors.textMuted))
                Row(modifier = Modifier.gap(2f)) {
                    for (step in listOf(0.125, 0.25, 0.5, 1.0)) {
                        ToolButton(trimStep(step), "$step блока", EditorViewport.snapTranslation == step) { EditorViewport.setTranslationSnap(step) }
                    }
                }
                Text("Поворот", modifier = Modifier.fontSize(7f).foreground(colors.textMuted))
                Row(modifier = Modifier.gap(2f)) {
                    for (step in listOf(5.0, 15.0, 45.0, 90.0)) {
                        ToolButton("${step.toInt()}°", "${step.toInt()} градусов", EditorViewport.snapRotation == step) { EditorViewport.setRotationSnap(step) }
                    }
                }
            }
        }
    }
}

private fun trimStep(step: Double): String = String.format(Locale.ROOT, "%.3f", step).trimEnd('0').trimEnd('.')

@Composable
private fun CameraBar() {
    val colors = LocalUiTheme.current.colors
    Row(
        modifier = Modifier
            .align(UiAlign.END, UiAlign.START)
            .padding(3f, 2f)
            .gap(2f)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .borderRadius(4f)
            .background(withAlpha(0xFF14171C.toInt(), 0xE0))
            .border(1f, withAlpha(colors.border, 0x80), 4f)
            .position(-6f, 6f),
    ) {
        Text(
            if (EditorCamera.active) "Свободная камера" else "Камера игрока",
            modifier = Modifier.padding(3f, 0f).textWrap(false).fontSize(8f).foreground(if (EditorCamera.active) 0xFF8FB8FF.toInt() else colors.textMuted),
        )
        CameraSpeedChip()
        ToolButton("F", "Сфокусироваться на выделенном", false, EditorSelection.entityId != null, icon = "focus") {
            EditorWorldOps.selectedEntity()?.let { EditorCamera.focus(it) }
        }
        ToolButton("", "Вернуть камеру к игроку (Home)", false, EditorCamera.active, icon = "home") { EditorCamera.resetToPlayer() }
        Tooltip("Зажмите ПКМ во вьюпорте: мышь — обзор, WASD — полёт, Space/C — вверх/вниз, Shift — быстрее, колесо — скорость", delayMillis = 200L, alignment = UiPopupAlignment.BELOW_END) {
            Icon("info", 10f, colors.textMuted, modifier = Modifier.margin(4f, 1f))
        }
    }
}

@Composable
private fun PlacementHint() {
    val colors = LocalUiTheme.current.colors
    Row(
        modifier = Modifier
            .align(UiAlign.CENTER, UiAlign.END)
            .position(0f, -8f)
            .padding(8f, 4f)
            .gap(8f)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .borderRadius(4f)
            .background(withAlpha(0xFF14171C.toInt(), 0xE8))
            .border(1f, withAlpha(0xFF6BD68A.toInt(), 0xA0), 4f),
    ) {
        val placing = PropPlacement.item
        Icon(placing?.icon ?: "model", 10f, placing?.color ?: 0xFFA6EBB9.toInt())
        Text(placing?.title ?: "", modifier = Modifier.textWrap(false).fontStyle(bold = true).foreground(placing?.color ?: 0xFFA6EBB9.toInt()))
        Text(
            "ЛКМ — поставить · Колесо — поворот · [ ] — размер · Shift — серия · ПКМ/Esc — отмена",
            modifier = Modifier.textWrap(false).fontSize(8f).foreground(colors.textMuted),
        )
    }
}

@Composable
private fun CameraSpeedChip() {
    val colors = LocalUiTheme.current.colors
    var open by remember { mutableStateOf(false) }
    var anchor by remember { mutableStateOf(UiRect(0f, 0f, 0f, 0f)) }
    Box(modifier = Modifier.onPlaced { anchor = it }) {
        ToolButton(
            String.format(Locale.ROOT, "×%s", trimStep(EditorCamera.speed)),
            "Скорость полёта камеры (блоков в секунду). Колесо во время полёта тоже меняет скорость",
            open,
            icon = "camera",
        ) { open = !open }
    }
    if (open) {
        Popup(anchorBounds = anchor, alignment = UiPopupAlignment.BELOW_END, onDismiss = { open = false }) {
            Column(
                modifier = Modifier
                    .width(UiLength.Px(170f))
                    .padding(6f)
                    .gap(4f)
                    .borderRadius(4f)
                    .background(withAlpha(colors.surface, 0xF8))
                    .border(1f, colors.border, 4f),
            ) {
                Row(modifier = Modifier.width(UiLength.Percent(100f)).alignItems(UiAlign.SPACE_BETWEEN, UiAlign.CENTER)) {
                    Text("Скорость полёта", modifier = Modifier.textWrap(false).fontStyle(bold = true))
                    Text(String.format(Locale.ROOT, "%s бл/с", trimStep(EditorCamera.speed)), modifier = Modifier.textWrap(false).foreground(colors.accentHover))
                }
                Slider(
                    value = speedToSlider(EditorCamera.speed),
                    min = 0f,
                    max = 1f,
                    onValueChange = { EditorCamera.setSpeed(sliderToSpeed(it)) },
                    modifier = Modifier.width(UiLength.Percent(100f)),
                )
                Row(modifier = Modifier.gap(2f)) {
                    for (preset in listOf(2.0, 8.0, 16.0, 32.0, 64.0)) {
                        ToolButton(trimStep(preset), "$preset блоков в секунду", EditorCamera.speed == preset) { EditorCamera.setSpeed(preset) }
                    }
                }
                Text("Shift во время полёта — ×3", modifier = Modifier.fontSize(7f).foreground(colors.textMuted))
            }
        }
    }
}

private fun speedToSlider(speed: Double): Float =
    ((ln(speed) - ln(EditorCamera.MIN_SPEED)) / (ln(EditorCamera.MAX_SPEED) - ln(EditorCamera.MIN_SPEED))).toFloat().coerceIn(0f, 1f)

private fun sliderToSpeed(value: Float): Double {
    val raw = exp(ln(EditorCamera.MIN_SPEED) + value * (ln(EditorCamera.MAX_SPEED) - ln(EditorCamera.MIN_SPEED)))
    return if (raw < 10.0) round(raw * 2.0) / 2.0 else round(raw)
}
