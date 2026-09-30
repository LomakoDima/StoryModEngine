package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.ui.render.UiPoint as PainterPoint
import com.dimalab.storymodengine.client.ui.timeline.AnimProperty
import com.dimalab.storymodengine.client.ui.timeline.ChannelCurve
import com.dimalab.storymodengine.client.ui.timeline.ClipLane
import com.dimalab.storymodengine.client.ui.timeline.EasePreset
import com.dimalab.storymodengine.client.ui.timeline.GraphCurve
import com.dimalab.storymodengine.client.ui.timeline.HandleMode
import com.dimalab.storymodengine.client.ui.timeline.KeyInterpolation
import com.dimalab.storymodengine.client.ui.timeline.KeySelection
import com.dimalab.storymodengine.client.ui.timeline.Keyframe
import com.dimalab.storymodengine.client.ui.timeline.SequencerView
import com.dimalab.storymodengine.client.ui.timeline.TimelineController
import com.dimalab.storymodengine.client.ui.timeline.TrackClip
import com.dimalab.storymodengine.client.ui.timeline.TrackGroup
import org.lwjgl.glfw.GLFW
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

class SequencerPlayback(
    val playing: Boolean = false,
    val onPlayPause: (() -> Unit)? = null,
    val onStep: ((Int) -> Unit)? = null,
    val onRestart: (() -> Unit)? = null,
)

private const val RULER_HEIGHT = 20f
private const val GROUP_ROW = 26f
private const val PROP_ROW = 20f
private const val LANE_ROW = 22f
private const val CURVE_ROW = 62f
private const val AXIS = 34f
private const val HANDLE_R = 3.5f
private const val SPAN_HEIGHT = 8f
private const val HANDLE_HIT = 6f
private const val SEED_STEPS = 3
private const val REFINE_DEPTH = 7
private const val CURVE_TOLERANCE = 0.12f
private const val SCROLLBAR = 9f
private const val MIN_PPS = 6f
private const val MAX_PPS = 4000f
private const val KEY_R = 5f
private const val PAD = 9f
private const val EDGE_HIT = 4f
private const val BAND_FILL = 0x305B9BF0
private const val BAND_STROKE = 0xE08FB8FF.toInt()

private val SNAPS = listOf(
    0f to "Без привязки",
    0.05f to "0,05 с",
    0.1f to "0,1 с",
    0.25f to "0,25 с",
    0.5f to "0,5 с",
    1f to "1 с",
)

private fun fmt(value: Float, decimals: Int = 2): String = String.format(Locale.ROOT, "%.${decimals}f", value)

object SequencerInput {

    private var hovered: TimelineController? = null
    private var playback: SequencerPlayback? = null

    internal fun hover(controller: TimelineController, current: SequencerPlayback, inside: Boolean) {
        if (inside) {
            hovered = controller
            playback = current
        } else if (hovered === controller) {
            hovered = null
            playback = null
        }
    }

    internal fun refresh(controller: TimelineController, current: SequencerPlayback) {
        if (hovered === controller) playback = current
    }

    fun handle(key: Int, modifiers: Int): Boolean {
        val controller = hovered ?: return false
        val ctrl = (modifiers and GLFW.GLFW_MOD_CONTROL) != 0
        val shift = (modifiers and GLFW.GLFW_MOD_SHIFT) != 0
        if (ctrl) {
            when (key) {
                GLFW.GLFW_KEY_C -> controller.copySelection()
                GLFW.GLFW_KEY_X -> controller.cutSelection()
                GLFW.GLFW_KEY_V -> controller.paste(controller.currentTime)
                GLFW.GLFW_KEY_D -> controller.duplicateSelection()
                GLFW.GLFW_KEY_TAB -> controller.toggleView()
                GLFW.GLFW_KEY_A -> selectEverything(controller)
                else -> return false
            }
            return true
        }
        when (key) {
            GLFW.GLFW_KEY_DELETE, GLFW.GLFW_KEY_BACKSPACE -> {
                if (controller.selection.isNotEmpty()) controller.removeKeys(controller.selection.toList())
                else if (!controller.removeSelectedClip()) return false
            }
            GLFW.GLFW_KEY_F -> controller.frameAll()
            GLFW.GLFW_KEY_S -> {
                if (controller.selection.isEmpty()) return false
                controller.smoothSelection()
            }
            GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT -> {
                val direction = if (key == GLFW.GLFW_KEY_RIGHT) 1 else -1
                if (controller.selection.isNotEmpty()) controller.nudge(direction * if (shift) 10 else 1)
                else playback?.onStep?.invoke(direction) ?: controller.seek(controller.currentTime + direction / 20f)
            }
            GLFW.GLFW_KEY_LEFT_BRACKET, GLFW.GLFW_KEY_COMMA -> controller.neighbourKeyTime(-1)?.let { controller.seek(it) }
            GLFW.GLFW_KEY_RIGHT_BRACKET, GLFW.GLFW_KEY_PERIOD -> controller.neighbourKeyTime(1)?.let { controller.seek(it) }
            GLFW.GLFW_KEY_HOME -> controller.seek(0f)
            GLFW.GLFW_KEY_END -> controller.seek(controller.workAreaEnd)
            GLFW.GLFW_KEY_SPACE -> playback?.onPlayPause?.invoke() ?: return false
            else -> return false
        }
        return true
    }

    private fun selectEverything(controller: TimelineController) {
        val all = ArrayList<KeySelection>()
        for (group in controller.listedGroups()) {
            for (property in controller.listedProperties(group)) {
                for ((index, curve) in property.curves.withIndex()) {
                    for (key in curve.keyframes) all += KeySelection(property, index, key)
                }
            }
        }
        controller.selectAll(all, false)
    }
}

private class Row(
    val group: TrackGroup?,
    val property: AnimProperty?,
    val channel: Int,
    val depth: Int,
    val height: Float,
    val lane: ClipLane? = null,
)

private fun rows(controller: TimelineController): List<Row> {
    val list = ArrayList<Row>()
    for (group in controller.listedGroups()) {
        list += Row(group, null, -1, 0, GROUP_ROW)
        if (group.collapsed) continue
        for (lane in group.lanes) list += Row(null, null, -1, 1, LANE_ROW, lane)
        for (property in controller.listedProperties(group)) {
            list += Row(null, property, -1, 1, PROP_ROW)
            if (!property.expanded || controller.view == SequencerView.CURVES) continue
            for ((index, curve) in property.curves.withIndex()) {
                if (!curve.visible || !curve.spec.supportsCurve) continue
                list += Row(null, property, index, 2, CURVE_ROW)
            }
        }
    }
    return list
}

private class MenuTarget(
    val point: UiPoint,
    val time: Float,
    val property: AnimProperty? = null,
    val channel: Int = 0,
    val lane: ClipLane? = null,
    val clip: TrackClip? = null,
)

@Composable
fun Sequencer(
    controller: TimelineController,
    playback: SequencerPlayback = SequencerPlayback(),
    headerWidth: Float = 168f,
    inspectorWidth: Float = 156f,
    actions: (@Composable () -> Unit)? = null,
    clipInspector: (@Composable (ClipLane, TrackClip) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalUiTheme.current.colors
    val span = controller.workAreaEnd.coerceAtLeast(0.05f)
    var laneWidth by remember { mutableStateOf(320f) }
    var menu by remember { mutableStateOf<MenuTarget?>(null) }
    val visible = ((laneWidth - AXIS) / controller.pixelsPerSecond).coerceAtLeast(0.05f)
    val scroll = controller.scroll.coerceIn(0f, max(0f, span - visible))
    val list = rows(controller)
    SequencerInput.refresh(controller, playback)

    fun xOf(value: Float): Float = AXIS + (value - scroll) * controller.pixelsPerSecond
    fun rawTimeOf(x: Float): Float = scroll + (x - AXIS) / controller.pixelsPerSecond
    fun timeOf(x: Float): Float = controller.snapped(rawTimeOf(x)).coerceIn(0f, span)

    Column(
        modifier = Modifier
            .size(UiLength.Percent(100f), UiLength.Percent(100f))
            .gap(0f)
            .onHoverChange { inside -> SequencerInput.hover(controller, playback, inside) }
            .then(modifier),
    ) {
        Toolbar(controller, span, playback, actions)
        Divider()
        Row(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).gap(0f)) {
            Column(modifier = Modifier.size(UiLength.Px(headerWidth), UiLength.Percent(100f)).background(colors.surfaceSunken).gap(0f)) {
                Row(
                    modifier = Modifier
                        .size(UiLength.Percent(100f), UiLength.Px(RULER_HEIGHT))
                        .padding(UiSpacing.SM, 0f)
                        .alignItems(UiAlign.START, UiAlign.CENTER)
                        .background(withAlpha(0xFF000000.toInt(), 0x30)),
                ) {
                    Text(
                        if (controller.view == SequencerView.CURVES) "Кривые" else "Дорожки",
                        modifier = Modifier.textWrap(false).textStyle(UiTextRole.BODY_STRONG, colors.textMuted),
                    )
                }
                Column(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).gap(0f).scrollable(vertical = true)) {
                    if (list.isEmpty()) {
                        Text(
                            "Нет анимируемых свойств.\nЗакрепите свойство кнопкой ⏺ в «Деталях».",
                            modifier = Modifier.padding(UiSpacing.SM, UiSpacing.SM).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
                        )
                    }
                    for (row in list) HeaderRow(row, controller)
                }
                Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Px(SCROLLBAR)))
            }
            Divider(vertical = true)
            Column(modifier = Modifier.grow(1f).height(UiLength.Percent(100f)).gap(0f)) {
                Canvas(
                    modifier = Modifier
                        .size(UiLength.Percent(100f), UiLength.Px(RULER_HEIGHT))
                        .background(0xFF15181D.toInt())
                        .cursor(UiCursorShape.RESIZE_EW)
                        .onPlaced {
                            laneWidth = it.width
                            controller.laneWidth = it.width
                        }
                        .onPress { event -> if (event.button == 0) controller.seek(timeOf(event.localX)) }
                        .onDrag { event -> if (event.button == 0) controller.seek(timeOf(event.localX)) },
                ) {
                    drawRuler(this, scroll, controller.pixelsPerSecond, colors.textMuted)
                    val end = xOf(span)
                    if (end < this.width) rect(end, 0f, this.width - end, this.height, 0x50000000)
                    val head = xOf(controller.currentTime)
                    if (head >= AXIS - 6f) {
                        line(head, 7f, head, this.height, 1.5f, colors.accent)
                        polygon(
                            listOf(
                                PainterPoint(head - 5f, 0f),
                                PainterPoint(head + 5f, 0f),
                                PainterPoint(head + 5f, 6f),
                                PainterPoint(head, 11f),
                                PainterPoint(head - 5f, 6f),
                            ),
                            colors.accent,
                        )
                    }
                }
                Box(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).clip()) {
                    if (controller.view == SequencerView.CURVES) {
                        Graph(controller, colors, ::xOf, ::timeOf, ::rawTimeOf) { menu = it }
                    } else {
                        Lanes(list, controller, colors, ::xOf, ::timeOf) { menu = it }
                    }
                }
                ScrollBar(controller, span, visible, laneWidth)
            }
            Divider(vertical = true)
            val clip = controller.selectedClip()
            if (clip != null && clipInspector != null) {
                Column(
                    modifier = Modifier
                        .size(UiLength.Px(inspectorWidth + 40f), UiLength.Percent(100f))
                        .padding(UiSpacing.SM, UiSpacing.XS)
                        .gap(UiSpacing.XS)
                        .background(colors.surfaceSunken)
                        .scrollable(vertical = true),
                ) {
                    clipInspector(clip.first, clip.second)
                }
            } else {
                Inspector(controller, inspectorWidth)
            }
        }
    }

    val target = menu
    if (target != null) {
        ContextMenu(
            position = target.point,
            onDismiss = { menu = null },
            menu = menu {
                val lane = target.lane
                val clip = target.clip
                if (lane != null) {
                    if (clip != null) {
                        item("Дублировать клип", image = "copy") { controller.onClipDuplicate?.invoke(lane, clip) }
                        item("Удалить клип", image = "delete") { controller.onClipRemove?.invoke(lane, clip) }
                        separator()
                    }
                    if (controller.onClipAdd != null) {
                        item("Добавить «${lane.label}» здесь", image = "add") { controller.onClipAdd?.invoke(lane, target.time) }
                    }
                }
                val property = target.property
                if (property != null) {
                    item("Добавить ключ здесь", image = "keyframe_add") { controller.addKey(property, max(0, target.channel), target.time) }
                }
                if (controller.selection.isNotEmpty()) {
                    item("Удалить ключи (${controller.selection.size})", image = "keyframe_delete") {
                        controller.removeKeys(controller.selection.toList())
                    }
                    item("Копировать", shortcut = "Ctrl+C") { controller.copySelection() }
                    item("Вырезать", shortcut = "Ctrl+X") { controller.cutSelection() }
                    item("Дублировать", shortcut = "Ctrl+D") { controller.duplicateSelection() }
                    submenu("Интерполяция", image = "curve") {
                        for (interp in KeyInterpolation.values()) {
                            item(interp.title) { controller.setInterpolation(controller.selection.toList(), interp) }
                        }
                    }
                    submenu("Направляющие", image = "transform") {
                        for (mode in HandleMode.values()) {
                            item(mode.title) { controller.setHandleMode(controller.selection.toList(), mode) }
                        }
                    }
                    submenu("Пресет изинга", image = "curve") {
                        for ((group, presets) in EasePreset.groups()) {
                            submenu(group) {
                                for (preset in presets) item(preset.title) { controller.applyPreset(preset) }
                            }
                        }
                    }
                    item("Сгладить", shortcut = "S") { controller.smoothSelection() }
                    item("Снять выделение") { controller.clearSelection() }
                    separator()
                }
                if (controller.hasClipboard()) {
                    item("Вставить сюда", shortcut = "Ctrl+V") { controller.paste(target.time) }
                }
                if (property != null && controller.view == SequencerView.KEYS) {
                    property.curves.getOrNull(target.channel)?.let { curve ->
                        item("Вписать по значениям", image = "frame_all") { curve.frame() }
                    }
                    item("Убрать свойство из списка", image = "eye_off") { controller.hide(property) }
                }
                item("Установить время сюда", image = "snap_time") { controller.seek(target.time) }
                submenu("Привязка", image = "grid_snap") {
                    for ((value, label) in SNAPS) {
                        radio(label, abs(controller.snap - value) < 0.0001f) { controller.snap = value }
                    }
                }
                separator()
                item(if (controller.view == SequencerView.CURVES) "Режим ключей" else "Режим кривых", shortcut = "Ctrl+Tab") { controller.toggleView() }
                item("Вписать всё", image = "frame_all", shortcut = "F") { controller.frameAll() }
            },
        )
    }
}

@Composable
private fun Toolbar(
    controller: TimelineController,
    span: Float,
    playback: SequencerPlayback,
    actions: (@Composable () -> Unit)?,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    Row(
        modifier = Modifier
            .size(UiLength.Percent(100f), UiLength.Px(theme.metrics.controlHeight + UiSpacing.XS))
            .padding(UiSpacing.XS, 0f)
            .gap(UiSpacing.XXS)
            .background(colors.surfaceRaised)
            .alignItems(UiAlign.START, UiAlign.CENTER),
    ) {
        IconButton("jump_start", { controller.seek(0f) }, tooltip = "В начало (Home)")
        IconButton("step_back", { playback.onStep?.invoke(-1) }, enabled = playback.onStep != null, tooltip = "Кадр назад (←)")
        IconButton(
            if (playback.playing) "pause" else "play",
            { playback.onPlayPause?.invoke() },
            enabled = playback.onPlayPause != null,
            selected = playback.playing,
            variant = UiButtonVariant.SECONDARY,
            tooltip = if (playback.playing) "Пауза (пробел)" else "Играть (пробел)",
        )
        IconButton("step_forward", { playback.onStep?.invoke(1) }, enabled = playback.onStep != null, tooltip = "Кадр вперёд (→)")
        IconButton("jump_end", { controller.seek(span) }, tooltip = "В конец (End)")
        IconButton("restore", { playback.onRestart?.invoke() }, enabled = playback.onRestart != null, tooltip = "Заново")
        IconButton("loop", { controller.loop = !controller.loop }, selected = controller.loop, tooltip = "Зациклить")
        Divider(vertical = true, modifier = Modifier.size(UiLength.Px(1f), UiLength.Px(14f)))
        Text(
            "${fmt(controller.currentTime)} / ${fmt(span)}",
            modifier = Modifier.textWrap(false).width(UiLength.Px(74f)).textStyle(UiTextRole.BODY_STRONG),
        )
        Text("с", modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
        Divider(vertical = true, modifier = Modifier.size(UiLength.Px(1f), UiLength.Px(14f)))
        Text("Длина", modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
        NumberField(
            controller.workAreaEnd.toDouble(),
            { value -> controller.workAreaEnd = value.toFloat().coerceAtLeast(0.1f) },
            min = 0.1,
            step = 0.1,
            decimals = 2,
            modifier = Modifier.width(UiLength.Px(58f)),
        )
        Divider(vertical = true, modifier = Modifier.size(UiLength.Px(1f), UiLength.Px(14f)))
        IconButton(
            "graph_editor",
            { controller.toggleView() },
            selected = controller.view == SequencerView.CURVES,
            tooltip = "Редактор кривых (Ctrl+Tab)",
        )
        Dropdown(
            options = EasePreset.entries.toList(),
            selected = null,
            onSelect = { controller.applyPreset(it) },
            label = { it.title },
            placeholder = "Изинг",
            enabled = controller.selection.isNotEmpty(),
            modifier = Modifier.width(UiLength.Px(92f)),
        )
        IconButton("flow", { controller.smoothSelection() }, enabled = controller.selection.isNotEmpty(), tooltip = "Сгладить (S)")
        if (actions != null) {
            Divider(vertical = true, modifier = Modifier.size(UiLength.Px(1f), UiLength.Px(14f)))
            actions()
        }
        Box(modifier = Modifier.grow(1f))
        Dropdown(
            options = SNAPS,
            selected = SNAPS.firstOrNull { abs(it.first - controller.snap) < 0.0001f },
            onSelect = { controller.snap = it.first },
            label = { it.second },
            placeholder = "Привязка",
            modifier = Modifier.width(UiLength.Px(92f)),
        )
        IconButton("remove", { controller.pixelsPerSecond = (controller.pixelsPerSecond / 1.6f).coerceAtLeast(MIN_PPS) }, tooltip = "Отдалить")
        IconButton("add", { controller.pixelsPerSecond = (controller.pixelsPerSecond * 1.6f).coerceAtMost(MAX_PPS) }, tooltip = "Приблизить")
        IconButton("frame_all", { controller.frameAll() }, tooltip = "Вписать (F)")
    }
}

@Composable
private fun HeaderRow(row: Row, controller: TimelineController) {
    val colors = LocalUiTheme.current.colors
    val group = row.group
    val property = row.property
    val lane = row.lane
    val curve = if (row.channel >= 0) property?.curves?.getOrNull(row.channel) else null
    val active = property != null && controller.selectedProperty == property.id
    Row(
        modifier = Modifier
            .size(UiLength.Percent(100f), UiLength.Px(row.height))
            .padding(UiSpacing.XXS + row.depth * 9f, 0f, UiSpacing.XXS, 0f)
            .gap(UiSpacing.XXS)
            .background(
                when {
                    group != null -> withAlpha(0xFF000000.toInt(), 0x30)
                    active && curve == null -> withAlpha(colors.accent, 0x40)
                    else -> 0
                },
            )
            .cursor(UiCursorShape.POINTER)
            .hovered { background(colors.surfaceHover) }
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .onClick {
                when {
                    group != null -> group.collapsed = !group.collapsed
                    property != null && curve == null -> {
                        if (controller.view == SequencerView.CURVES) {
                            controller.selectedProperty = if (active) null else property.id
                            controller.frameGraph(false)
                        } else {
                            controller.selectedProperty = property.id
                            property.expanded = !property.expanded
                        }
                    }
                }
            },
    ) {
        when {
            group != null -> {
                Icon(if (group.collapsed) "chevron_right" else "chevron_down", 9f, colors.textMuted)
                Box(modifier = Modifier.size(UiLength.Px(3f), UiLength.Px(row.height - 7f)).borderRadius(2f).background(group.color))
                Column(modifier = Modifier.grow(1f).gap(0f)) {
                    Text(group.label, modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.BODY_STRONG).textOverflow(UiTextOverflow.ELLIPSIS))
                    if (group.caption.isNotEmpty()) {
                        Text(
                            group.caption,
                            modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted).textOverflow(UiTextOverflow.ELLIPSIS),
                        )
                    }
                }
                if (!group.structural) IconButton("eye_off", { controller.hide(group) }, size = 9f, tooltip = "Убрать группу")
            }
            lane != null -> {
                Icon(lane.icon, 9f, lane.color)
                Text(lane.label, modifier = Modifier.grow(1f).textOverflow(UiTextOverflow.ELLIPSIS))
                Text("${lane.clips.size}", modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textDisabled))
                if (controller.onClipAdd != null) {
                    IconButton("add", { controller.onClipAdd?.invoke(lane, controller.currentTime) }, size = 9f, tooltip = "Добавить в текущее время")
                }
            }
            curve != null -> {
                Box(modifier = Modifier.size(UiLength.Px(3f), UiLength.Px(row.height - 10f)).borderRadius(2f).background(curve.color))
                Column(modifier = Modifier.grow(1f).gap(0f)) {
                    Text(curve.name, modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).textOverflow(UiTextOverflow.ELLIPSIS))
                    val view = curve.view()
                    Text(
                        "${curve.spec.format(view.first)} … ${curve.spec.format(view.second)}",
                        modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
                    )
                }
                IconButton(if (curve.visible) "eye" else "eye_off", { curve.visible = !curve.visible }, size = 9f, tooltip = "Показать кривую")
            }
            property != null -> {
                if (controller.view == SequencerView.CURVES) {
                    for (channel in property.curves) {
                        if (!channel.spec.supportsCurve) continue
                        Box(
                            modifier = Modifier
                                .size(UiLength.Px(6f), UiLength.Px(6f))
                                .borderRadius(1f)
                                .background(if (channel.visible) channel.color else withAlpha(channel.color, 0x40))
                                .onClick { channel.visible = !channel.visible },
                        )
                    }
                } else {
                    Icon(if (property.expanded) "chevron_down" else "chevron_right", 9f, colors.textMuted)
                }
                Text(property.name, modifier = Modifier.grow(1f).textOverflow(UiTextOverflow.ELLIPSIS))
                IconButton("keyframe_add", {
                    for (channel in property.curves.indices) controller.addKey(property, channel, controller.currentTime)
                }, size = 9f, tooltip = "Ключ во всех каналах в текущем времени")
                IconButton("eye_off", { controller.hide(property) }, size = 9f, tooltip = "Убрать свойство")
            }
        }
    }
}

private class Band(val time0: Float, val y0: Float, var time1: Float, var y1: Float, val additive: Boolean, val x0: Float, var x1: Float)

private class ClipDrag(val lane: ClipLane, val clip: TrackClip, val mode: Int, val pressTime: Float, val start: Float, val duration: Float)

@Composable
private fun Lanes(
    list: List<Row>,
    controller: TimelineController,
    colors: UiThemeColors,
    xOf: (Float) -> Float,
    timeOf: (Float) -> Float,
    onMenu: (MenuTarget) -> Unit,
) {
    var dragTime by remember { mutableStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var valueDrag by remember { mutableStateOf<KeySelection?>(null) }
    var tangentDrag by remember { mutableStateOf<TangentDrag?>(null) }
    var band by remember { mutableStateOf<Band?>(null) }
    var clipDrag by remember { mutableStateOf<ClipDrag?>(null) }
    val tops = FloatArray(list.size)
    var accumulated = 0f
    for ((index, row) in list.withIndex()) {
        tops[index] = accumulated
        accumulated += row.height
    }

    fun finishBand(current: Band) {
        if (abs(current.x1 - current.x0) < 3f && abs(current.y1 - current.y0) < 3f) {
            controller.seek(current.time0)
            return
        }
        val fromTime = min(current.time0, current.time1)
        val toTime = max(current.time0, current.time1)
        val fromY = min(current.y0, current.y1)
        val toY = max(current.y0, current.y1)
        val found = ArrayList<KeySelection>()
        for ((index, row) in list.withIndex()) {
            val property = row.property ?: continue
            val top = tops[index]
            if (top + row.height < fromY || top > toY) continue
            val channels = if (row.channel >= 0) listOf(row.channel) else property.curves.indices.toList()
            for (channel in channels) {
                val curve = property.curves.getOrNull(channel) ?: continue
                for (key in curve.keyframes) {
                    if (key.time < fromTime || key.time > toTime) continue
                    if (row.channel >= 0) {
                        val y = top + yOf(curve, key.value, row.height)
                        if (y < fromY || y > toY) continue
                    }
                    found += KeySelection(property, channel, key)
                }
            }
        }
        controller.selectAll(found, current.additive)
    }

    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).gap(0f).scrollable(vertical = true)) {
        for ((rowIndex, row) in list.withIndex()) {
            val property = row.property
            val lane = row.lane
            val top = tops[rowIndex]
            val curve = if (row.channel >= 0) property?.curves?.getOrNull(row.channel) else null
            Canvas(
                modifier = Modifier
                    .size(UiLength.Percent(100f), UiLength.Px(row.height))
                    .background(if (row.group != null) 0xFF181C22.toInt() else if (lane != null) 0xFF15191E.toInt() else 0xFF13161B.toInt())
                    .cursor(UiCursorShape.POINTER)
                    .onContextMenu { event ->
                        val time = timeOf(event.localX)
                        val clip = lane?.let { hitClip(it, event.localX, xOf) }
                        onMenu(MenuTarget(UiPoint(event.x, event.y), time, property, max(0, row.channel), lane, clip))
                        true
                    }
                    .onWheel { event ->
                        if (curve == null) return@onWheel false
                        if (event.isShift) {
                            val view = curve.view()
                            curve.panView((if (event.scrollAmount > 0f) 1f else -1f) * (view.second - view.first) * 0.12f)
                        } else {
                            curve.zoomView(if (event.scrollAmount > 0f) 0.85f else 1.18f, valueAt(curve, event.localY, row.height))
                        }
                        true
                    }
                    .onPress { event ->
                        if (event.button != 0) return@onPress
                        if (lane != null) {
                            val clip = hitClip(lane, event.localX, xOf)
                            if (clip != null) {
                                controller.selectClip(clip)
                                val x0 = xOf(clip.start)
                                val x1 = xOf(clip.end)
                                val mode = when {
                                    lane.instant -> 0
                                    abs(event.localX - x1) <= EDGE_HIT -> 2
                                    abs(event.localX - x0) <= EDGE_HIT -> 1
                                    else -> 0
                                }
                                clipDrag = ClipDrag(lane, clip, mode, timeOf(event.localX), clip.start, clip.duration)
                                return@onPress
                            }
                            if (event.clickCount >= 2) {
                                controller.onClipAdd?.invoke(lane, timeOf(event.localX))
                                return@onPress
                            }
                            controller.selectClip(null)
                            controller.seek(timeOf(event.localX))
                            return@onPress
                        }
                        if (property == null) {
                            band = Band(timeOf(event.localX), top + event.localY, timeOf(event.localX), top + event.localY,
                                event.isShift || event.isControl, event.localX, event.localX)
                            if (!event.isShift && !event.isControl) controller.clearSelection()
                            return@onPress
                        }
                        controller.selectedProperty = property.id
                        if (curve != null) {
                            val handle = hitTangent(controller, property, row.channel, curve, event.localX, event.localY, row.height, xOf)
                            if (handle != null) {
                                if (event.isAlt) controller.setHandleMode(listOf(handle.entry), HandleMode.FREE)
                                tangentDrag = handle
                                dragging = true
                                return@onPress
                            }
                        }
                        val hit = hitKey(property, row.channel, event.localX, xOf)
                        if (hit != null) {
                            val additive = event.isShift || event.isControl
                            if (additive || !controller.isSelected(hit.property, hit.channel, hit.key)) {
                                controller.select(hit.property, hit.channel, hit.key, additive)
                            }
                            dragTime = timeOf(event.localX)
                            dragging = true
                            valueDrag = if (curve != null) hit else null
                            return@onPress
                        }
                        if (event.clickCount >= 2) {
                            controller.addKey(property, max(0, row.channel), timeOf(event.localX))
                            return@onPress
                        }
                        dragging = false
                        valueDrag = null
                        band = Band(timeOf(event.localX), top + event.localY, timeOf(event.localX), top + event.localY,
                            event.isShift || event.isControl, event.localX, event.localX)
                        if (!event.isShift && !event.isControl) controller.clearSelection()
                    }
                    .onDrag { event ->
                        val clipState = clipDrag
                        if (clipState != null) {
                            val delta = timeOf(event.localX) - clipState.pressTime
                            when (clipState.mode) {
                                0 -> controller.moveClip(clipState.lane, clipState.clip, clipState.start + delta)
                                1 -> {
                                    val end = clipState.start + clipState.duration
                                    val start = (clipState.start + delta).coerceAtMost(end - 0.05f)
                                    controller.resizeClip(clipState.lane, clipState.clip, start, end - start)
                                }
                                else -> controller.resizeClip(clipState.lane, clipState.clip, clipState.start, clipState.duration + delta)
                            }
                            return@onDrag
                        }
                        val bandState = band
                        if (bandState != null) {
                            band = Band(bandState.time0, bandState.y0, timeOf(event.localX), top + event.localY,
                                bandState.additive, bandState.x0, event.localX)
                            return@onDrag
                        }
                        val tangent = tangentDrag
                        if (tangent != null && curve != null) {
                            controller.setTangent(
                                tangent.entry,
                                tangent.incoming,
                                timeOf(event.localX) - tangent.entry.key.time,
                                valueAt(curve, event.localY, row.height) - tangent.entry.key.value,
                                keepLength = event.isShift,
                                single = event.isControl,
                            )
                            return@onDrag
                        }
                        if (!dragging) return@onDrag
                        val target = valueDrag
                        if (target != null && curve != null && controller.selection.size <= 1) {
                            controller.setKeyTime(target, timeOf(event.localX))
                            controller.setKeyValue(target, valueAt(curve, event.localY, row.height))
                        } else {
                            val now = timeOf(event.localX)
                            controller.moveSelection(now - dragTime)
                            dragTime = now
                        }
                    }
                    .onRelease {
                        band?.let { finishBand(it) }
                        band = null
                        clipDrag = null
                        dragging = false
                        valueDrag = null
                        tangentDrag = null
                    },
            ) {
                drawAxis(this, curve, row.height, colors)
                when {
                    row.group != null -> drawGroupRow(this, row.group, row.height, xOf, controller)
                    lane != null -> drawLaneRow(this, controller, lane, row.height, xOf, colors)
                    curve != null -> drawCurveRow(this, controller, property!!, row.channel, curve, row.height, xOf, colors)
                    property != null -> drawDopeRow(this, controller, property, row.height, xOf, colors)
                }
                val head = xOf(controller.currentTime)
                if (head >= AXIS) line(head, 0f, head, this.height, 1f, withAlpha(colors.accent, 0xC0))
                line(AXIS, this.height - 1f, this.width, this.height - 1f, 1f, 0x18FFFFFF)
                band?.let { current ->
                    val bandTop = min(current.y0, current.y1) - top
                    val bandBottom = max(current.y0, current.y1) - top
                    if (bandBottom >= 0f && bandTop <= row.height) {
                        val x0 = min(current.x0, current.x1)
                        val x1 = max(current.x0, current.x1)
                        val y0 = bandTop.coerceAtLeast(0f)
                        val y1 = bandBottom.coerceAtMost(row.height)
                        rect(x0, y0, x1 - x0, y1 - y0, BAND_FILL)
                        if (bandTop >= 0f) line(x0, y0, x1, y0, 1f, BAND_STROKE)
                        if (bandBottom <= row.height) line(x0, y1, x1, y1, 1f, BAND_STROKE)
                        line(x0, y0, x0, y1, 1f, BAND_STROKE)
                        line(x1, y0, x1, y1, 1f, BAND_STROKE)
                    }
                }
            }
        }
    }
}

private fun hitClip(lane: ClipLane, x: Float, xOf: (Float) -> Float): TrackClip? {
    for (clip in lane.clips.asReversed()) {
        val x0 = xOf(clip.start)
        val x1 = if (lane.instant) x0 else xOf(clip.end)
        if (lane.instant) {
            if (abs(x - x0) <= KEY_R + 3f) return clip
        } else if (x >= x0 - EDGE_HIT && x <= x1 + EDGE_HIT) {
            return clip
        }
    }
    return null
}

private fun drawLaneRow(
    canvas: UiCanvas,
    controller: TimelineController,
    lane: ClipLane,
    height: Float,
    xOf: (Float) -> Float,
    colors: UiThemeColors,
) {
    val top = 3f
    val bottom = height - 3f
    for (clip in lane.clips) {
        val selected = controller.selectedClipId == clip.id
        val x0 = xOf(clip.start)
        if (lane.instant) {
            if (x0 < AXIS - 8f || x0 > canvas.width + 8f) continue
            val y = height / 2f
            diamond(canvas, x0, y, KEY_R + 1f, 0xFF0B0D11.toInt())
            diamond(canvas, x0, y, KEY_R, if (selected) 0xFFFFFFFF.toInt() else clip.color)
            if (selected) ring(canvas, x0, y, KEY_R + 2.5f, colors.accent)
            canvas.text(shorten(clip.label, 90f), x0 + 8f, y - 4f, withAlpha(colors.text, 0xC0), 6f)
            continue
        }
        val x1 = xOf(clip.end)
        if (x1 < AXIS || x0 > canvas.width) continue
        val left = x0.coerceAtLeast(AXIS)
        val right = x1.coerceAtMost(canvas.width)
        if (right <= left) continue
        canvas.rect(left, top, right - left, bottom - top, withAlpha(clip.color, if (selected) 0xC0 else 0x80), radius = 3f)
        canvas.rect(left, top, min(3f, right - left), bottom - top, clip.color, radius = 1.5f)
        if (selected) {
            canvas.polyline(
                listOf(PainterPoint(left, top), PainterPoint(right, top), PainterPoint(right, bottom), PainterPoint(left, bottom)),
                1.2f,
                colors.accent,
                closed = true,
            )
        }
        canvas.text(shorten(clip.label, right - left - 8f), left + 6f, height / 2f - 4f, 0xF0FFFFFF.toInt(), 6f)
    }
}

private fun shorten(text: String, width: Float): String {
    val limit = (width / 3.6f).toInt()
    if (limit <= 1) return ""
    return if (text.length <= limit) text else text.take(limit - 1) + "…"
}

private sealed class GraphDrag {
    class Keys(val origins: Map<KeySelection, Pair<Float, Float>>, val time: Float, val value: Float) : GraphDrag()
    class Tangent(val entry: KeySelection, val incoming: Boolean) : GraphDrag()
    class Area(val x0: Float, val y0: Float, var x1: Float, var y1: Float, val additive: Boolean) : GraphDrag()
    class Pan(val x0: Float, val y0: Float, val scroll: Float, val lower: Float, val upper: Float) : GraphDrag()
}

@Composable
private fun Graph(
    controller: TimelineController,
    colors: UiThemeColors,
    xOf: (Float) -> Float,
    timeOf: (Float) -> Float,
    rawTimeOf: (Float) -> Float,
    onMenu: (MenuTarget) -> Unit,
) {
    var drag by remember { mutableStateOf<GraphDrag?>(null) }
    var height by remember { mutableStateOf(controller.graphHeight) }
    controller.ensureGraphFramed()
    val curves = controller.graphCurves()

    fun yOfValue(value: Float): Float {
        val range = (controller.graphUpper - controller.graphLower).coerceAtLeast(1e-6f)
        return PAD + (controller.graphUpper - value) / range * (height - PAD * 2f)
    }

    fun valueOfY(y: Float): Float {
        val range = controller.graphUpper - controller.graphLower
        return controller.graphUpper - (y - PAD) / (height - PAD * 2f).coerceAtLeast(1f) * range
    }

    fun hitGraphKey(x: Float, y: Float): KeySelection? {
        for (graph in curves.asReversed()) {
            for (key in graph.curve.keyframes) {
                if (abs(xOf(key.time) - x) <= KEY_R + 2f && abs(yOfValue(key.value) - y) <= KEY_R + 2f) {
                    return KeySelection(graph.property, graph.channel, key)
                }
            }
        }
        return null
    }

    fun hitGraphTangent(x: Float, y: Float): GraphDrag.Tangent? {
        for (graph in curves) {
            for ((index, key) in graph.curve.keyframes.withIndex()) {
                if (!controller.isSelected(graph.property, graph.channel, key)) continue
                val entry = KeySelection(graph.property, graph.channel, key)
                val incoming = graph.curve.incomingOf(index)
                val outgoing = graph.curve.outgoingOf(index)
                if (index > 0 && abs(xOf(key.time + incoming.time) - x) <= HANDLE_HIT && abs(yOfValue(key.value + incoming.value) - y) <= HANDLE_HIT) {
                    return GraphDrag.Tangent(entry, true)
                }
                if (index < graph.curve.keyframes.size - 1 && abs(xOf(key.time + outgoing.time) - x) <= HANDLE_HIT &&
                    abs(yOfValue(key.value + outgoing.value) - y) <= HANDLE_HIT
                ) {
                    return GraphDrag.Tangent(entry, false)
                }
            }
        }
        return null
    }

    fun nearest(time: Float, y: Float): GraphCurve? =
        curves.minByOrNull { abs(yOfValue(it.curve.valueAt(time, it.property.defaultOf(it.channel))) - y) }

    Canvas(
        modifier = Modifier
            .size(UiLength.Percent(100f), UiLength.Percent(100f))
            .background(0xFF13161B.toInt())
            .cursor(UiCursorShape.POINTER)
            .onPlaced {
                height = it.height
                controller.graphHeight = it.height
            }
            .onContextMenu { event ->
                val time = timeOf(event.localX)
                val near = nearest(time, event.localY)
                onMenu(MenuTarget(UiPoint(event.x, event.y), time, near?.property, near?.channel ?: 0))
                true
            }
            .onWheel { event ->
                val factor = if (event.scrollAmount > 0f) 0.85f else 1.18f
                when {
                    event.isControl -> {
                        val pivot = rawTimeOf(event.localX)
                        controller.pixelsPerSecond = (controller.pixelsPerSecond / factor).coerceIn(MIN_PPS, MAX_PPS)
                        controller.scroll = (pivot - (event.localX - AXIS) / controller.pixelsPerSecond).coerceAtLeast(0f)
                    }
                    event.isShift -> {
                        val range = controller.graphUpper - controller.graphLower
                        controller.panGraph((if (event.scrollAmount > 0f) 1f else -1f) * range * 0.1f)
                    }
                    else -> controller.zoomGraph(factor, valueOfY(event.localY))
                }
                true
            }
            .onPress { event ->
                if (event.button == 2) {
                    drag = GraphDrag.Pan(event.localX, event.localY, controller.scroll, controller.graphLower, controller.graphUpper)
                    return@onPress
                }
                if (event.button != 0) return@onPress
                hitGraphTangent(event.localX, event.localY)?.let {
                    drag = it
                    return@onPress
                }
                val hit = hitGraphKey(event.localX, event.localY)
                if (hit != null) {
                    val additive = event.isShift || event.isControl
                    if (additive || !controller.isSelected(hit.property, hit.channel, hit.key)) {
                        controller.select(hit.property, hit.channel, hit.key, additive)
                    }
                    val origins = controller.selection.associateWith { it.key.time to it.key.value }
                    drag = GraphDrag.Keys(origins, rawTimeOf(event.localX), valueOfY(event.localY))
                    return@onPress
                }
                if (event.clickCount >= 2) {
                    val time = timeOf(event.localX)
                    val near = nearest(time, event.localY)
                    if (near != null) {
                        controller.addKey(near.property, near.channel, time)?.let { key ->
                            controller.select(near.property, near.channel, key, false)
                        }
                    }
                    return@onPress
                }
                val additive = event.isShift || event.isControl
                if (!additive) controller.clearSelection()
                drag = GraphDrag.Area(event.localX, event.localY, event.localX, event.localY, additive)
            }
            .onDrag { event ->
                when (val state = drag) {
                    is GraphDrag.Keys -> controller.placeSelection(
                        state.origins,
                        rawTimeOf(event.localX) - state.time,
                        if (event.isAlt) 0f else valueOfY(event.localY) - state.value,
                    )
                    is GraphDrag.Tangent -> controller.setTangent(
                        state.entry,
                        state.incoming,
                        rawTimeOf(event.localX) - state.entry.key.time,
                        valueOfY(event.localY) - state.entry.key.value,
                        keepLength = event.isShift,
                        single = event.isControl,
                    )
                    is GraphDrag.Area -> {
                        drag = GraphDrag.Area(state.x0, state.y0, event.localX, event.localY, state.additive)
                    }
                    is GraphDrag.Pan -> {
                        controller.scroll = (state.scroll - (event.localX - state.x0) / controller.pixelsPerSecond).coerceAtLeast(0f)
                        val perPixel = (state.upper - state.lower) / (height - PAD * 2f).coerceAtLeast(1f)
                        val shift = (event.localY - state.y0) * perPixel
                        controller.graphLower = state.lower + shift
                        controller.graphUpper = state.upper + shift
                    }
                    null -> Unit
                }
            }
            .onRelease {
                val state = drag
                if (state is GraphDrag.Area) {
                    if (abs(state.x1 - state.x0) < 3f && abs(state.y1 - state.y0) < 3f) {
                        controller.seek(timeOf(state.x0))
                    } else {
                        val x0 = min(state.x0, state.x1)
                        val x1 = max(state.x0, state.x1)
                        val y0 = min(state.y0, state.y1)
                        val y1 = max(state.y0, state.y1)
                        val found = ArrayList<KeySelection>()
                        for (graph in curves) {
                            for (key in graph.curve.keyframes) {
                                val x = xOf(key.time)
                                val y = yOfValue(key.value)
                                if (x in x0..x1 && y in y0..y1) found += KeySelection(graph.property, graph.channel, key)
                            }
                        }
                        controller.selectAll(found, state.additive)
                    }
                }
                drag = null
            },
    ) {
        rect(0f, 0f, AXIS, this.height, 0xFF101317.toInt())
        line(AXIS - 1f, 0f, AXIS - 1f, this.height, 1f, 0x20FFFFFF)
        val range = controller.graphUpper - controller.graphLower
        val step = niceStep(range / ((this.height - PAD * 2f) / 28f).coerceAtLeast(1f))
        var value = floor(controller.graphLower / step) * step
        val formatter = curves.firstOrNull()?.curve?.spec
        while (value <= controller.graphUpper + step) {
            val y = yOfValue(value)
            if (y in 0f..this.height) {
                line(AXIS, y, this.width, y, 1f, if (abs(value) < step * 0.01f) 0x30FFFFFF else 0x12FFFFFF)
                val label = formatter?.format(value) ?: fmt(value)
                text(label, 2f, y - 4f, withAlpha(colors.textMuted, 0x90), 6f)
            }
            value += step
        }
        val gridStep = rulerStep(controller.pixelsPerSecond)
        var time = floor(controller.scroll / gridStep) * gridStep
        while (xOf(time) < this.width) {
            val x = xOf(time)
            if (x >= AXIS) line(x, 0f, x, this.height, 1f, 0x0CFFFFFF)
            time += gridStep
        }
        val end = xOf(controller.workAreaEnd)
        if (end < this.width) rect(end.coerceAtLeast(AXIS), 0f, this.width - end.coerceAtLeast(AXIS), this.height, 0x50000000)
        if (curves.isEmpty()) {
            text("Нет кривых: выберите свойство слева или добавьте ключи", AXIS + 10f, 10f, withAlpha(colors.textMuted, 0xC0), 7f)
        }
        for (graph in curves) {
            val keys = graph.curve.keyframes
            if (keys.isEmpty()) continue
            val yAt = { t: Float -> yOfValue(graph.curve.valueAt(t, graph.property.defaultOf(graph.channel))) }
            if (keys.size == 1) {
                val y = yAt(keys.first().time)
                line(AXIS, y, this.width, y, 1.5f, graph.curve.color)
            } else {
                strokeCurve(this, graph.curve, yAt, xOf, graph.curve.color)
                val first = yAt(keys.first().time)
                val last = yAt(keys.last().time)
                val firstX = xOf(keys.first().time)
                val lastX = xOf(keys.last().time)
                if (firstX > AXIS) line(AXIS, first, firstX, first, 1f, withAlpha(graph.curve.color, 0x50))
                if (lastX < this.width) line(lastX, last, this.width, last, 1f, withAlpha(graph.curve.color, 0x50))
            }
            for ((index, key) in keys.withIndex()) {
                val x = xOf(key.time)
                if (x < AXIS - 8f || x > this.width + 8f) continue
                val y = yOfValue(key.value)
                val chosen = controller.isSelected(graph.property, graph.channel, key)
                if (chosen) {
                    drawHandles(this, graph.curve, index, key, x, y, xOf, ::yOfValue)
                }
                drawKeyShape(this, key, x, y, chosen, graph.curve.color)
                if (chosen) ring(this, x, y, 6.5f, colors.accent)
            }
        }
        val head = xOf(controller.currentTime)
        if (head >= AXIS) line(head, 0f, head, this.height, 1f, withAlpha(colors.accent, 0xC0))
        val area = drag as? GraphDrag.Area
        if (area != null) {
            val x0 = min(area.x0, area.x1)
            val y0 = min(area.y0, area.y1)
            val w = abs(area.x1 - area.x0)
            val h = abs(area.y1 - area.y0)
            rect(x0, y0, w, h, BAND_FILL)
            polyline(
                listOf(PainterPoint(x0, y0), PainterPoint(x0 + w, y0), PainterPoint(x0 + w, y0 + h), PainterPoint(x0, y0 + h)),
                1f,
                BAND_STROKE,
                closed = true,
            )
        }
    }
}

private fun niceStep(raw: Float): Float {
    if (raw <= 0f || !raw.isFinite()) return 1f
    val exponent = floor(log10(raw.toDouble()))
    val base = 10.0.pow(exponent).toFloat()
    val fraction = raw / base
    val nice = when {
        fraction <= 1f -> 1f
        fraction <= 2f -> 2f
        fraction <= 5f -> 5f
        else -> 10f
    }
    return nice * base
}

private fun drawKeyShape(canvas: UiCanvas, key: Keyframe, x: Float, y: Float, chosen: Boolean, color: Int) {
    val fill = if (chosen) 0xFFFFFFFF.toInt() else color
    when (key.interpolation) {
        KeyInterpolation.CONSTANT -> {
            canvas.rect(x - 4f, y - 4f, 8f, 8f, 0xFF0B0D11.toInt(), radius = 1f)
            canvas.rect(x - 3f, y - 3f, 6f, 6f, fill, radius = 1f)
        }
        KeyInterpolation.LINEAR -> {
            canvas.polygon(
                listOf(PainterPoint(x, y - 4.5f), PainterPoint(x + 4.5f, y + 3.5f), PainterPoint(x - 4.5f, y + 3.5f)),
                0xFF0B0D11.toInt(),
            )
            canvas.polygon(
                listOf(PainterPoint(x, y - 3.5f), PainterPoint(x + 3.5f, y + 2.5f), PainterPoint(x - 3.5f, y + 2.5f)),
                fill,
            )
        }
        KeyInterpolation.BEZIER -> {
            diamond(canvas, x, y, 5f, 0xFF0B0D11.toInt())
            diamond(canvas, x, y, 4f, fill)
        }
    }
}

private fun drawHandles(
    canvas: UiCanvas,
    curve: ChannelCurve,
    index: Int,
    key: Keyframe,
    x: Float,
    y: Float,
    xOf: (Float) -> Float,
    yOfValue: (Float) -> Float,
) {
    val keys = curve.keyframes
    val previous = keys.getOrNull(index - 1)
    if (previous != null) {
        val incoming = curve.incomingOf(index)
        val active = previous.interpolation == KeyInterpolation.BEZIER
        val color = withAlpha(curve.color, if (active) 0xA0 else 0x38)
        val hx = xOf(key.time + incoming.time)
        val hy = yOfValue(key.value + incoming.value)
        canvas.line(hx, hy, x, y, 1.2f, color)
        tangentHandle(canvas, hx, hy, if (active) curve.color else withAlpha(curve.color, 0x50))
    }
    if (index < keys.size - 1) {
        val outgoing = curve.outgoingOf(index)
        val active = key.interpolation == KeyInterpolation.BEZIER
        val color = withAlpha(curve.color, if (active) 0xA0 else 0x38)
        val hx = xOf(key.time + outgoing.time)
        val hy = yOfValue(key.value + outgoing.value)
        canvas.line(x, y, hx, hy, 1.2f, color)
        tangentHandle(canvas, hx, hy, if (active) curve.color else withAlpha(curve.color, 0x50))
    }
}

private fun valueAt(curve: ChannelCurve, y: Float, height: Float): Float {
    val view = curve.view()
    val inner = (height - PAD * 2f).coerceAtLeast(1f)
    val fraction = (height - PAD - y) / inner
    return view.first + fraction * (view.second - view.first)
}

private fun yOf(curve: ChannelCurve, value: Float, height: Float): Float {
    val view = curve.view()
    val range = (view.second - view.first).coerceAtLeast(1e-4f)
    val fraction = (value - view.first) / range
    return height - PAD - fraction.coerceIn(-1.5f, 2.5f) * (height - PAD * 2f)
}

private fun hitKey(property: AnimProperty, channel: Int, x: Float, xOf: (Float) -> Float): KeySelection? {
    val channels = if (channel >= 0) listOf(channel) else property.curves.indices.toList()
    for (index in channels) {
        val curve = property.curves.getOrNull(index) ?: continue
        for (key in curve.keyframes) {
            if (abs(xOf(key.time) - x) <= KEY_R + 3f) return KeySelection(property, index, key)
        }
    }
    return null
}

private fun drawAxis(canvas: UiCanvas, curve: ChannelCurve?, height: Float, colors: UiThemeColors) {
    canvas.rect(0f, 0f, AXIS, height, 0xFF101317.toInt())
    canvas.line(AXIS - 1f, 0f, AXIS - 1f, height, 1f, 0x20FFFFFF)
    if (curve == null) return
    val view = curve.view()
    for (i in 0..2) {
        val value = view.second - (view.second - view.first) * i / 2f
        val y = PAD + (height - PAD * 2f) * i / 2f
        canvas.text(curve.spec.format(value), 2f, y - 4f, withAlpha(colors.textMuted, 0x90), 6f)
    }
}

private fun drawGroupRow(
    canvas: UiCanvas,
    group: TrackGroup,
    height: Float,
    xOf: (Float) -> Float,
    controller: TimelineController,
) {
    canvas.rect(AXIS, 0f, canvas.width - AXIS, height, withAlpha(group.color, 0x10))
    val span = group.span ?: return
    val top = (height - SPAN_HEIGHT) / 2f
    val end = if (span.loop) maxOf(span.end, controller.workAreaEnd) else span.end
    val x0 = xOf(span.start).coerceAtLeast(AXIS)
    val x1 = xOf(end).coerceAtMost(canvas.width)
    if (x1 > x0) {
        canvas.rect(x0, top, x1 - x0, SPAN_HEIGHT, withAlpha(group.color, 0x50), radius = SPAN_HEIGHT / 2f)
        canvas.rect(x0, top, minOf(2f, x1 - x0), SPAN_HEIGHT, withAlpha(group.color, 0xD0), radius = 1f)
        if (span.loop) {
            var repeat = span.start + (span.end - span.start)
            val step = (span.end - span.start).coerceAtLeast(0.01f)
            while (repeat < end) {
                val x = xOf(repeat)
                if (x > AXIS && x < canvas.width) {
                    canvas.line(x, top, x, top + SPAN_HEIGHT, 1f, withAlpha(group.color, 0x80))
                }
                repeat += step
            }
        }
    }
    for (marker in group.markers) {
        val x = xOf(marker)
        if (x < AXIS || x > canvas.width) continue
        canvas.polygon(
            listOf(
                PainterPoint(x, top - 2f),
                PainterPoint(x + 3.5f, top + SPAN_HEIGHT / 2f),
                PainterPoint(x, top + SPAN_HEIGHT + 2f),
                PainterPoint(x - 3.5f, top + SPAN_HEIGHT / 2f),
            ),
            withAlpha(0xFFFFFFFF.toInt(), 0xC0),
        )
    }
}

private fun drawDopeRow(
    canvas: UiCanvas,
    controller: TimelineController,
    property: AnimProperty,
    height: Float,
    xOf: (Float) -> Float,
    colors: UiThemeColors,
) {
    val y = height / 2f
    val times = LinkedHashMap<Int, MutableList<Int>>()
    for ((index, curve) in property.curves.withIndex()) {
        for (key in curve.keyframes) {
            val bucket = (xOf(key.time) * 2f).toInt()
            times.getOrPut(bucket) { ArrayList() }.add(index)
        }
    }
    if (times.size > 1) {
        val first = times.keys.min() / 2f
        val last = times.keys.max() / 2f
        canvas.line(
            first.coerceAtLeast(AXIS),
            y,
            last.coerceAtMost(canvas.width),
            y,
            1f,
            withAlpha(colors.textMuted, 0x60),
        )
    }
    for ((bucket, channels) in times) {
        val x = bucket / 2f
        if (x < AXIS - 8f || x > canvas.width + 8f) continue
        val selected = channels.any { channel ->
            property.curves.getOrNull(channel)?.keyframes?.any { key ->
                (xOf(key.time) * 2f).toInt() == bucket && controller.isSelected(property, channel, key)
            } == true
        }
        val color = when {
            selected -> 0xFFFFFFFF.toInt()
            channels.size > 1 -> colors.text
            else -> property.curves.getOrNull(channels.first())?.color ?: colors.accent
        }
        diamond(canvas, x, y, KEY_R + 1f, 0xFF0B0D11.toInt())
        diamond(canvas, x, y, KEY_R, color)
        if (selected) ring(canvas, x, y, KEY_R + 2.5f, colors.accent)
    }
}

private fun diamond(canvas: UiCanvas, x: Float, y: Float, radius: Float, color: Int) {
    canvas.polygon(
        listOf(
            PainterPoint(x, y - radius),
            PainterPoint(x + radius, y),
            PainterPoint(x, y + radius),
            PainterPoint(x - radius, y),
        ),
        color,
    )
}

private fun ring(canvas: UiCanvas, x: Float, y: Float, radius: Float, color: Int) {
    canvas.polyline(
        listOf(
            PainterPoint(x, y - radius),
            PainterPoint(x + radius, y),
            PainterPoint(x, y + radius),
            PainterPoint(x - radius, y),
        ),
        1f,
        color,
        closed = true,
    )
}

private fun drawCurveRow(
    canvas: UiCanvas,
    controller: TimelineController,
    property: AnimProperty,
    channel: Int,
    curve: ChannelCurve,
    height: Float,
    xOf: (Float) -> Float,
    colors: UiThemeColors,
) {
    for (i in 0..2) {
        val y = PAD + (height - PAD * 2f) * i / 2f
        canvas.line(AXIS, y, canvas.width, y, 1f, if (i == 1) 0x0CFFFFFF else 0x16FFFFFF)
    }
    val keys = curve.keyframes
    if (keys.isEmpty()) return
    if (keys.size == 1) {
        val y = yOf(curve, keys.first().value, height)
        canvas.line(AXIS, y, canvas.width, y, 1.5f, curve.color)
    } else {
        val fallback = property.defaultOf(channel)
        strokeCurve(canvas, curve, { t -> yOf(curve, curve.valueAt(t, fallback), height) }, xOf, curve.color)
    }
    for ((keyIndex, key) in keys.withIndex()) {
        val x = xOf(key.time)
        if (x < AXIS - 8f || x > canvas.width + 8f) continue
        val y = yOf(curve, key.value, height)
        val chosen = controller.isSelected(property, channel, key)
        if (chosen) drawHandles(canvas, curve, keyIndex, key, x, y, xOf) { value -> yOf(curve, value, height) }
        drawKeyShape(canvas, key, x, y, chosen, curve.color)
        if (chosen) {
            ring(canvas, x, y, 6.5f, colors.accent)
            canvas.text(curve.spec.format(key.value), x + 8f, y - 10f, withAlpha(colors.text, 0xD0), 6f)
        }
    }
}

private fun tangentHandle(canvas: UiCanvas, x: Float, y: Float, color: Int) {
    canvas.rect(x - HANDLE_R - 1f, y - HANDLE_R - 1f, HANDLE_R * 2f + 2f, HANDLE_R * 2f + 2f, 0xFF0B0D11.toInt(), radius = 2f)
    canvas.rect(x - HANDLE_R, y - HANDLE_R, HANDLE_R * 2f, HANDLE_R * 2f, color, radius = 1.5f)
}

private class TangentDrag(val entry: KeySelection, val incoming: Boolean)

private fun hitTangent(
    controller: TimelineController,
    property: AnimProperty,
    channel: Int,
    curve: ChannelCurve,
    x: Float,
    y: Float,
    height: Float,
    xOf: (Float) -> Float,
): TangentDrag? {
    if (channel < 0) return null
    for ((index, key) in curve.keyframes.withIndex()) {
        if (!controller.isSelected(property, channel, key)) continue
        val incoming = curve.incomingOf(index)
        val outgoing = curve.outgoingOf(index)
        val inX = xOf(key.time + incoming.time)
        val inY = yOf(curve, key.value + incoming.value, height)
        val outX = xOf(key.time + outgoing.time)
        val outY = yOf(curve, key.value + outgoing.value, height)
        if (index > 0 && abs(inX - x) <= HANDLE_HIT && abs(inY - y) <= HANDLE_HIT) {
            return TangentDrag(KeySelection(property, channel, key), true)
        }
        if (index < curve.keyframes.size - 1 && abs(outX - x) <= HANDLE_HIT && abs(outY - y) <= HANDLE_HIT) {
            return TangentDrag(KeySelection(property, channel, key), false)
        }
    }
    return null
}

@Composable
private fun ScrollBar(controller: TimelineController, span: Float, visible: Float, laneWidth: Float) {
    val colors = LocalUiTheme.current.colors
    val range = max(0f, span - visible)
    Canvas(
        modifier = Modifier
            .size(UiLength.Percent(100f), UiLength.Px(SCROLLBAR))
            .background(0xFF0F1216.toInt())
            .cursor(if (range > 0f) UiCursorShape.POINTER else UiCursorShape.DEFAULT)
            .onPress { event -> scrub(controller, range, span, visible, laneWidth, event.localX) }
            .onDrag { event -> scrub(controller, range, span, visible, laneWidth, event.localX) },
    ) {
        if (range <= 0f) return@Canvas
        val track = this.width - AXIS
        val thumb = (visible / span * track).coerceAtLeast(20f)
        val offset = (controller.scroll / range).coerceIn(0f, 1f) * (track - thumb)
        rect(AXIS + offset, 2f, thumb, this.height - 4f, withAlpha(colors.textMuted, 0x80), radius = 3f)
    }
}

private fun scrub(controller: TimelineController, range: Float, span: Float, visible: Float, laneWidth: Float, x: Float) {
    if (range <= 0f) return
    val track = (laneWidth - AXIS).coerceAtLeast(1f)
    val thumb = (visible / span * track).coerceAtLeast(20f)
    val fraction = ((x - AXIS - thumb / 2f) / (track - thumb)).coerceIn(0f, 1f)
    controller.scroll = fraction * range
}

@Composable
private fun Inspector(controller: TimelineController, width: Float) {
    val colors = LocalUiTheme.current.colors
    val entry = controller.selection.firstOrNull()
    Column(
        modifier = Modifier
            .size(UiLength.Px(width), UiLength.Percent(100f))
            .padding(UiSpacing.SM, UiSpacing.XS)
            .gap(UiSpacing.XS)
            .background(colors.surfaceSunken)
            .scrollable(vertical = true),
    ) {
        Text("Ключевой кадр", modifier = Modifier.textWrap(false).textStyle(UiTextRole.BODY_STRONG, colors.accent))
        if (entry == null) {
            Text(
                "Выберите ключ на дорожке.\n\nCtrl+Tab — кривые, F — вписать, S — сгладить, Ctrl+C/X/V/D — копировать, [ ] — к соседнему ключу.",
                modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
            )
            return@Column
        }
        val curve = entry.property.curves.getOrNull(entry.channel)
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XS).alignItems(UiAlign.SPACE_BETWEEN, UiAlign.CENTER)) {
            Text("Канал", modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
            Text(
                "${entry.property.name} · ${curve?.name.orEmpty()}",
                modifier = Modifier.grow(1f).textOverflow(UiTextOverflow.ELLIPSIS),
            )
        }
        if (controller.selection.size > 1) {
            Text("Выбрано ключей: ${controller.selection.size}", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
        }
        Text("Время", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
        NumberField(
            entry.key.time.toDouble(),
            { value -> controller.setKeyTime(entry, value.toFloat()) },
            min = 0.0,
            max = controller.workAreaEnd.toDouble(),
            step = 0.05,
            decimals = 3,
            modifier = Modifier.width(UiLength.Percent(100f)),
        )
        Text("Значение", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
        if (curve != null && curve.spec.valueOptions.isNotEmpty()) {
            Dropdown(
                options = curve.spec.valueOptions,
                selected = curve.spec.valueOptions.minByOrNull { abs(it.value - entry.key.value) },
                onSelect = { option -> controller.setKeyValue(entry, option.value) },
                label = { it.label },
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
        } else {
            NumberField(
                entry.key.value.toDouble(),
                { value -> controller.setKeyValue(entry, value.toFloat()) },
                step = 0.05,
                decimals = 3,
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
            if (curve?.spec?.formatter != null) {
                Text(curve.spec.format(entry.key.value), modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
            }
        }
        if (curve?.spec?.supportsCurve != false) {
            Text("Интерполяция", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
            FlowRow(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XXS)) {
                for (interp in KeyInterpolation.values()) {
                    Pill(interp.title, entry.key.interpolation == interp) {
                        controller.setInterpolation(controller.selection.toList(), interp)
                    }
                }
            }
            if (entry.key.interpolation == KeyInterpolation.BEZIER) {
                Text("Направляющие", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
                FlowRow(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XXS)) {
                    for (mode in HandleMode.values()) {
                        Pill(mode.title, entry.key.handleMode == mode) {
                            controller.setHandleMode(controller.selection.toList(), mode)
                        }
                    }
                }
            }
            Text("Пресет изинга", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
            Dropdown(
                options = EasePreset.entries.toList(),
                selected = null,
                onSelect = { controller.applyPreset(it) },
                label = { it.title },
                placeholder = "Выбрать…",
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
        }
        Button(
            "Удалить ключ",
            { controller.removeKeys(controller.selection.toList()) },
            variant = UiButtonVariant.DANGER,
            modifier = Modifier.width(UiLength.Percent(100f)),
        )
    }
}

@Composable
private fun Pill(label: String, active: Boolean, onClick: () -> Unit) {
    val colors = LocalUiTheme.current.colors
    Box(
        modifier = Modifier
            .padding(UiSpacing.XS, UiSpacing.XXS)
            .borderRadius(UiRadius.PILL)
            .background(if (active) withAlpha(colors.accent, 0x90) else colors.surfaceRaised)
            .cursor(UiCursorShape.POINTER)
            .hovered { background(if (active) colors.accent else colors.surfaceHover) }
            .onClick { onClick() },
    ) {
        Text(label, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, if (active) colors.onAccent else colors.text))
    }
}

private fun drawRuler(canvas: UiCanvas, scroll: Float, pps: Float, color: Int) {
    val step = rulerStep(pps)
    val minor = step / 5f
    var value = floor(scroll / minor) * minor
    val end = scroll + (canvas.width - AXIS) / pps
    while (value <= end) {
        val x = AXIS + (value - scroll) * pps
        if (x >= AXIS && x <= canvas.width) {
            val ratio = value / step
            val major = abs(ratio - ratio.roundToInt()) < 0.001f
            canvas.line(x, if (major) 6f else canvas.height - 5f, x, canvas.height, 1f, if (major) 0x40FFFFFF else 0x22FFFFFF)
            if (major) canvas.text(tickLabel(value, step), x + 2f, 3f, withAlpha(color, 0xD0), 7f)
        }
        value += minor
    }
    canvas.line(AXIS, canvas.height - 1f, canvas.width, canvas.height - 1f, 1f, 0x28FFFFFF)
}

private fun rulerStep(pps: Float): Float = when {
    pps >= 800f -> 0.05f
    pps >= 400f -> 0.1f
    pps >= 200f -> 0.25f
    pps >= 90f -> 0.5f
    pps >= 40f -> 1f
    pps >= 16f -> 5f
    else -> 10f
}

private fun tickLabel(value: Float, step: Float): String =
    if (step >= 1f) "${value.roundToInt()}с" else fmt(value) + "с"

private fun strokeCurve(
    canvas: UiCanvas,
    curve: ChannelCurve,
    yAt: (Float) -> Float,
    xOf: (Float) -> Float,
    color: Int,
) {
    val keys = curve.keyframes
    if (keys.size < 2) return
    val points = ArrayList<PainterPoint>()
    points += PainterPoint(xOf(keys.first().time), yAt(keys.first().time))
    for (index in 0 until keys.size - 1) {
        val from = keys[index].time
        val to = keys[index + 1].time
        if (keys[index].interpolation == KeyInterpolation.CONSTANT) {
            val y = yAt(from)
            points += PainterPoint(xOf(to), y)
            points += PainterPoint(xOf(to), yAt(to))
            continue
        }
        var previousTime = from
        var previous = points.last()
        for (step in 1..SEED_STEPS) {
            val time = from + (to - from) * step / SEED_STEPS
            val point = PainterPoint(xOf(time), yAt(time))
            refineCurve(previousTime, previous, time, point, REFINE_DEPTH, yAt, xOf, points)
            previousTime = time
            previous = point
        }
    }
    strokeRuns(canvas, points, AXIS - 1f, canvas.width, color)
}

private fun refineCurve(
    fromTime: Float,
    from: PainterPoint,
    toTime: Float,
    to: PainterPoint,
    depth: Int,
    yAt: (Float) -> Float,
    xOf: (Float) -> Float,
    out: ArrayList<PainterPoint>,
) {
    if (depth <= 0) {
        out += to
        return
    }
    val middleTime = (fromTime + toTime) / 2f
    val middle = PainterPoint(xOf(middleTime), yAt(middleTime))
    val chordX = (from.x + to.x) / 2f
    val chordY = (from.y + to.y) / 2f
    if (abs(middle.x - chordX) + abs(middle.y - chordY) <= CURVE_TOLERANCE) {
        out += to
        return
    }
    refineCurve(fromTime, from, middleTime, middle, depth - 1, yAt, xOf, out)
    refineCurve(middleTime, middle, toTime, to, depth - 1, yAt, xOf, out)
}

private fun strokeRuns(canvas: UiCanvas, points: List<PainterPoint>, left: Float, right: Float, color: Int) {
    var run = ArrayList<PainterPoint>()
    for (point in points) {
        val inside = point.x >= left && point.x <= right
        if (inside) {
            run += point
            continue
        }
        if (run.isNotEmpty()) {
            run += point
            if (run.size >= 2) canvas.polyline(run, 1.5f, color)
            run = ArrayList()
            run += point
            continue
        }
        run = ArrayList()
        run += point
    }
    if (run.size >= 2) canvas.polyline(run, 1.5f, color)
}
