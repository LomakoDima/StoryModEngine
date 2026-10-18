package com.dimalab.storymodengine.client.editor.viewport

import com.dimalab.storymodengine.client.ui.clip
import com.dimalab.storymodengine.client.ui.transitions
import com.dimalab.storymodengine.client.ui.height
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.centerItems
import com.dimalab.storymodengine.client.ui.UiRadius
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.margin
import com.dimalab.storymodengine.client.ui.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.dimalab.storymodengine.client.ui.UiScale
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
    DisposableEffect(Unit) {
        onDispose { EditorViewport.rect = UiRect(0f, 0f, 0f, 0f) }
    }
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
        ViewportToolbar()
        Box(
            id = EditorViewport.NODE_ID,
            modifier = Modifier
                .width(UiLength.Percent(100f))
                .grow(1f)
                .onPlaced { EditorViewport.rect = it }
                .dropTarget(
                    accepts = { it is AssetDrag || it is PlaceDrag },
                    onDragOver = { payload, event ->
                        when (payload) {
                            is AssetDrag -> PropPlacement.dragOver(payload.modelName, UiScale.toGui(event.x), UiScale.toGui(event.y))
                            is PlaceDrag -> PropPlacement.dragOver(payload.item, UiScale.toGui(event.x), UiScale.toGui(event.y))
                        }
                    },
                    onDrop = { payload, event ->
                        when (payload) {
                            is AssetDrag -> PropPlacement.drop(payload.modelName, UiScale.toGui(event.x), UiScale.toGui(event.y))
                            is PlaceDrag -> PropPlacement.drop(payload.item, UiScale.toGui(event.x), UiScale.toGui(event.y))
                            else -> false
                        }
                    },
                )
                .cursor(if (PropPlacement.active) UiCursorShape.CROSSHAIR else UiCursorShape.DEFAULT)
                .dragOver { border(1f, withAlpha(0xFF6BD68A.toInt(), 0xA0), 0f) },
        ) {
            CameraPreviewOverlay()
            if (PropPlacement.active) {
                PlacementHint()
            }
        }
    }
}

@Composable
private fun ToolButton(label: String, tooltip: String, active: Boolean, enabled: Boolean = true, icon: String? = null, onClick: () -> Unit) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val metrics = theme.metrics
    val height = metrics.controlHeightSmall
    val square = label.isEmpty()
    val tint = when {
        !enabled -> colors.textDisabled
        active -> colors.onAccent
        else -> colors.text
    }
    Tooltip(tooltip, delayMillis = 350L, alignment = UiPopupAlignment.BELOW_START) {
        Row(
            modifier = Modifier
                .then(
                    if (square) Modifier.size(UiLength.Px(height), UiLength.Px(height))
                    else Modifier.height(UiLength.Px(height)).padding(UiSpacing.SM, 0f),
                )
                .gap(UiSpacing.XS)
                .centerItems()
                .borderRadius(UiRadius.SM)
                .background(if (active) withAlpha(colors.accent, 0xB0) else 0)
                .cursor(if (enabled) UiCursorShape.POINTER else UiCursorShape.NOT_ALLOWED)
                .then(theme.transitions("background", "color"))
                .hovered { background(if (active) colors.accent else colors.surfaceHover) }
                .onClick { if (enabled) onClick() },
        ) {
            if (icon != null) Icon(icon, metrics.icon, tint)
            if (label.isNotEmpty()) Text(label, modifier = Modifier.textWrap(false).textStyle(UiTextRole.BODY, tint))
        }
    }
}

@Composable
private fun ToolbarDivider() {
    val theme = LocalUiTheme.current
    Box(
        modifier = Modifier
            .size(UiLength.Px(1f), UiLength.Px(theme.metrics.controlHeightSmall - 4f))
            .margin(UiSpacing.XXS, 0f)
            .background(theme.colors.borderSubtle),
    )
}

@Composable
private fun ViewportToolbar() {
    val colors = LocalUiTheme.current.colors
    val selectedId = EditorSelection.entityId
    val canEdit = EditorWorldOps.canEdit()
    var stepMenu by remember { mutableStateOf(false) }
    var stepAnchor by remember { mutableStateOf(UiRect(0f, 0f, 0f, 0f)) }
    var alignAnchor by remember { mutableStateOf(UiRect(0f, 0f, 0f, 0f)) }
    var alignMenu by remember { mutableStateOf<com.dimalab.storymodengine.client.ui.UiPoint?>(null) }
    val theme = LocalUiTheme.current
    Row(
        modifier = Modifier
            .size(UiLength.Percent(100f), UiLength.Px(theme.metrics.controlHeightSmall + UiSpacing.SM))
            .padding(UiSpacing.XS, 0f)
            .gap(UiSpacing.XXS)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .clip()
            .background(withAlpha(colors.surfaceSunken, 0xF4)),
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
        ToolButton(if (EditorViewport.localSpace) "Локально" else "Мир", "Оси гизмо: мировые или локальные (T)", EditorViewport.localSpace, icon = "rotate") { EditorViewport.toggleSpace() }
        ToolButton(if (EditorViewport.pivotCenter) "Центр" else "Активный", "Центр вращения группы: центр выделения или активный объект", false, icon = "focus") {
            EditorViewport.pivotCenter = !EditorViewport.pivotCenter
        }
        ToolButton("", "Прилипание к поверхности при перетаскивании", EditorViewport.surfaceSnap, icon = "move") { EditorViewport.surfaceSnap = !EditorViewport.surfaceSnap }
        Box(modifier = Modifier.onPlaced { alignAnchor = it }) {
            ToolButton("Выровнять", "Выравнивание и распределение выделенного", alignMenu != null, EditorSelection.count > 0, icon = "grid_view") {
                alignMenu = if (alignMenu == null) com.dimalab.storymodengine.client.ui.UiPoint(alignAnchor.x, alignAnchor.y + alignAnchor.height) else null
            }
        }
        ToolButton("", "Предпросмотр выделенной камеры (картинка в картинке)", CameraPreview.enabled, icon = "camera") { CameraPreview.toggle() }
        ToolButton("", "Игровой вид без помощников (G)", EditorViewport.gameView, icon = if (EditorViewport.gameView) "eye_off" else "eye") { EditorViewport.toggleGameView() }
        ToolbarDivider()
        Box(modifier = Modifier.onPlaced { PlaceActorsPopup.anchor = it }) {
            ToolButton(
                "Разместить",
                "Каталог объектов: NPC, модели, свет, звук, зоны… (Ctrl+Shift+A)",
                PlaceActorsPopup.open || PropPlacement.active,
                canEdit,
                icon = "add_prop",
            ) { PlaceActorsPopup.toggle() }
        }
        ToolButton("", "Дублировать (Ctrl+D)", false, canEdit && selectedId != null, icon = "duplicate") { EditorWorldOps.duplicate() }
        ToolButton("", "Удалить (Del)", false, canEdit && selectedId != null, icon = "delete") { EditorWorldOps.delete() }
        Box(modifier = Modifier.grow(1f))
        CameraGroup()
    }
    if (PlaceActorsPopup.open) {
        com.dimalab.storymodengine.client.ui.Popup(
            anchorBounds = PlaceActorsPopup.anchor,
            alignment = com.dimalab.storymodengine.client.ui.UiPopupAlignment.BELOW_START,
            dismissOnOutside = true,
            onDismiss = { PlaceActorsPopup.close() },
        ) {
            PlaceActorsPanel()
        }
    }
    alignMenu?.let { point ->
        com.dimalab.storymodengine.client.ui.ContextMenu(
            position = point,
            onDismiss = { alignMenu = null },
            menu = com.dimalab.storymodengine.client.ui.menu {
                item("Опустить на землю", shortcut = "End") { com.dimalab.storymodengine.client.editor.history.EditorAlign.dropToGround() }
                separator()
                for (axis in listOf(net.minecraft.core.Direction.Axis.X, net.minecraft.core.Direction.Axis.Y, net.minecraft.core.Direction.Axis.Z)) {
                    submenu("Ось ${axis.name}") {
                        for (edge in com.dimalab.storymodengine.client.editor.history.AlignEdge.values()) {
                            item("Выровнять ${edge.title}", enabled = EditorSelection.count >= 2) { com.dimalab.storymodengine.client.editor.history.EditorAlign.align(axis, edge) }
                        }
                        if (axis != net.minecraft.core.Direction.Axis.Y) {
                            item("Распределить равномерно", enabled = EditorSelection.count >= 3) { com.dimalab.storymodengine.client.editor.history.EditorAlign.distribute(axis) }
                        }
                    }
                }
                separator()
                item("Сбросить поворот") { com.dimalab.storymodengine.client.editor.history.EditorClipboard.resetRotation() }
                item("Сбросить масштаб") { com.dimalab.storymodengine.client.editor.history.EditorClipboard.resetScale() }
            },
        )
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
                Text("Перемещение", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
                Row(modifier = Modifier.gap(2f)) {
                    for (step in listOf(0.125, 0.25, 0.5, 1.0)) {
                        ToolButton(trimStep(step), "$step блока", EditorViewport.snapTranslation == step) { EditorViewport.setTranslationSnap(step) }
                    }
                }
                Text("Поворот", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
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
private fun CameraGroup() {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val metrics = theme.metrics
    Row(
        modifier = Modifier
            .gap(UiSpacing.XXS)
            .alignItems(UiAlign.END, UiAlign.CENTER),
    ) {
        ToolbarDivider()
        Text(
            if (EditorCamera.active) "Свободная камера" else "Камера игрока",
            modifier = Modifier.padding(UiSpacing.XS, 0f).textWrap(false).textStyle(UiTextRole.BODY, if (EditorCamera.active) colors.info else colors.textMuted),
        )
        CameraSpeedChip()
        ToolButton("F", "Сфокусироваться на выделенном", false, EditorSelection.entityId != null, icon = "focus") {
            EditorWorldOps.selectedEntity()?.let { EditorCamera.focus(it) }
        }
        ToolButton("", "Вернуть камеру к игроку (Home)", false, EditorCamera.active, icon = "home") { EditorCamera.resetToPlayer() }
        Tooltip("Зажмите ПКМ во вьюпорте: мышь — обзор, WASD — полёт, Space/C — вверх/вниз, Shift — быстрее, колесо — скорость", delayMillis = 200L, alignment = UiPopupAlignment.BELOW_END) {
            Box(
                modifier = Modifier
                    .size(UiLength.Px(metrics.controlHeightSmall), UiLength.Px(metrics.controlHeightSmall))
                    .centerItems()
                    .borderRadius(UiRadius.SM)
                    .hovered { background(colors.surfaceHover) },
            ) {
                Icon("info", metrics.icon, colors.textMuted)
            }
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
            if (PropPlacement.placingStructure) {
                val turn = PropPlacement.quarterTurns * 90
                val mirror = if (PropPlacement.mirrored) " · зеркало" else ""
                "$turn°$mirror · ЛКМ — поставить · Колесо/R — поворот 90° · M — зеркало · Shift — серия · ПКМ/Esc — отмена"
            } else {
                "ЛКМ — поставить · Колесо — поворот · [ ] — размер · Shift — серия · ПКМ/Esc — отмена"
            },
            modifier = Modifier.textWrap(false).textStyle(UiTextRole.BODY).foreground(colors.textMuted),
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
                Text("Shift во время полёта — ×3", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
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
