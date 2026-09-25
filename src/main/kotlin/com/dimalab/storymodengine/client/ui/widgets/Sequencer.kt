package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.ui.render.UiPoint
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class SeqInterp(val title: String, val short: String) {
    CONSTANT("Константа", "□"),
    LINEAR("Линейная", "/"),
    AUTO("Авто", "~"),
    USER("Пользовательская", "◇"),
    BREAK("Излом", "◆"),
}

class SeqKeyframe(
    val time: Float,
    val value: Float = 0f,
    val interp: SeqInterp = SeqInterp.AUTO,
    val inTangent: Float = 0f,
    val outTangent: Float = 0f,
)

class SeqSpan(val from: Float, val to: Float, val label: String = "", val color: Int? = null)

class SeqTrack(
    val id: String,
    val label: String,
    val color: Int,
    val spans: List<SeqSpan> = emptyList(),
    val keys: List<SeqKeyframe> = emptyList(),
    val curve: Boolean = false,
    val editable: Boolean = false,
    val muted: Boolean = false,
    val locked: Boolean = false,
)

class SeqGroup(
    val id: String,
    val label: String,
    val tracks: List<SeqTrack>,
    val color: Int = 0xFF8FB8FF.toInt(),
    val muted: Boolean = false,
)

class SeqKeyRef(val trackId: String, val index: Int)

enum class SequencerMode { TRACKS, GRAPH }

class SequencerState {
    var mode by mutableStateOf(SequencerMode.TRACKS)
    var pixelsPerSecond by mutableStateOf(90f)
    var scroll by mutableStateOf(0f)
    var selectedTrack by mutableStateOf<String?>(null)
    var snap by mutableStateOf(0f)
    var loop by mutableStateOf(true)
    var normalize by mutableStateOf(false)
    val selection = mutableStateListOf<String>()
    val collapsed = mutableStateListOf<String>()
    internal var dragStart = HashMap<String, Float>()
    internal var dragAnchor by mutableStateOf(0f)
    internal var dragging by mutableStateOf(false)

    fun isSelected(trackId: String, index: Int): Boolean = token(trackId, index) in selection

    fun clearSelection() = selection.clear()

    fun select(trackId: String, index: Int, additive: Boolean) {
        val value = token(trackId, index)
        if (!additive) {
            selection.clear()
            selection.add(value)
        } else if (value in selection) {
            selection.remove(value)
        } else {
            selection.add(value)
        }
    }

    fun refs(): List<SeqKeyRef> = selection.mapNotNull { value ->
        val cut = value.lastIndexOf('#')
        if (cut <= 0) return@mapNotNull null
        val index = value.substring(cut + 1).toIntOrNull() ?: return@mapNotNull null
        SeqKeyRef(value.substring(0, cut), index)
    }

    companion object {
        fun token(trackId: String, index: Int): String = "$trackId#$index"
    }
}

class SequencerPlayback(
    val playing: Boolean = false,
    val onPlayPause: (() -> Unit)? = null,
    val onStep: ((Int) -> Unit)? = null,
)

@Composable
fun rememberSequencerState(): SequencerState = remember { SequencerState() }

private const val RULER_HEIGHT = 18f
private const val ROW_HEIGHT = 15f
private const val MIN_PPS = 6f
private const val MAX_PPS = 2400f
private const val KEY_RADIUS = 4f
private const val GRAPH_PADDING = 12f

private fun fmt(value: Float, decimals: Int = 2): String = String.format(Locale.ROOT, "%.${decimals}f", value)

private val SNAPS = listOf(
    0f to "Без привязки",
    0.05f to "0,05 с",
    0.1f to "0,1 с",
    0.25f to "0,25 с",
    0.5f to "0,5 с",
    1f to "1 с",
)

private fun snapped(value: Float, step: Float): Float = if (step <= 0f) value else (value / step).roundToInt() * step

@Composable
fun Sequencer(
    groups: List<SeqGroup>,
    duration: Float,
    time: Float,
    state: SequencerState,
    playback: SequencerPlayback = SequencerPlayback(),
    headerWidth: Float = 118f,
    onSeek: ((Float) -> Unit)? = null,
    onSelectTrack: ((String) -> Unit)? = null,
    onToggleMute: ((String) -> Unit)? = null,
    onMoveKeys: ((List<Triple<String, Int, Float>>) -> Unit)? = null,
    onEditKey: ((String, Int, Float, Float) -> Unit)? = null,
    onAddKey: ((String, Float) -> Unit)? = null,
    onDeleteKeys: ((List<SeqKeyRef>) -> Unit)? = null,
    onInterp: ((List<SeqKeyRef>, SeqInterp) -> Unit)? = null,
    actions: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalUiTheme.current.colors
    val span = duration.coerceAtLeast(0.05f)
    var laneWidth by remember { mutableStateOf(320f) }
    val visible = (laneWidth / state.pixelsPerSecond).coerceAtLeast(0.05f)
    val scroll = state.scroll.coerceIn(0f, max(0f, span - visible))
    val rows = flatten(groups, state)
    val curveTracks = groups.flatMap { it.tracks }.filter { it.curve }

    fun xOf(value: Float): Float = (value - scroll) * state.pixelsPerSecond
    fun timeOf(x: Float): Float = snapped(scroll + x / state.pixelsPerSecond, state.snap).coerceIn(0f, span)

    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).gap(UiSpacing.XXS).then(modifier)) {
        Toolbar(state, time, span, laneWidth, playback, actions, onSeek, onDeleteKeys, onInterp)
        if (state.mode == SequencerMode.TRACKS) {
            Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(0f)) {
                Box(modifier = Modifier.size(UiLength.Px(headerWidth), UiLength.Px(RULER_HEIGHT)).background(colors.surfaceSunken))
                Canvas(
                    modifier = Modifier
                        .size(UiLength.Percent(100f), UiLength.Px(RULER_HEIGHT))
                        .background(0xFF15181D.toInt())
                        .cursor(UiCursorShape.RESIZE_EW)
                        .onPlaced { laneWidth = it.width }
                        .onPress { event -> if (event.button == 0) onSeek?.invoke(timeOf(event.localX)) }
                        .onDrag { event ->
                            if (event.button == 0) {
                                onSeek?.invoke(timeOf(event.localX))
                            } else {
                                state.scroll = (scroll - event.localX / state.pixelsPerSecond * 0.04f).coerceIn(0f, max(0f, span - visible))
                            }
                        },
                ) {
                    drawRuler(this, scroll, state.pixelsPerSecond, colors.textMuted)
                    val end = xOf(span)
                    if (end < this.width) rect(end, 0f, this.width - end, this.height, 0x40000000)
                    val head = xOf(time)
                    if (head >= -6f && head <= this.width + 6f) {
                        line(head, 6f, head, this.height, 1.5f, colors.accent)
                        polygon(
                            listOf(
                                UiPoint(head - 4f, 0f),
                                UiPoint(head + 4f, 0f),
                                UiPoint(head + 4f, 5f),
                                UiPoint(head, 9f),
                                UiPoint(head - 4f, 5f),
                            ),
                            colors.accent,
                        )
                    }
                }
            }
            Row(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).gap(0f)) {
                Column(modifier = Modifier.size(UiLength.Px(headerWidth), UiLength.Percent(100f)).background(colors.surfaceSunken).scrollable(vertical = true)) {
                    if (rows.isEmpty()) {
                        Text("Нет дорожек", modifier = Modifier.padding(UiSpacing.XS, UiSpacing.XS).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
                    }
                    for (row in rows) HeaderRow(row, state, onSelectTrack, onToggleMute)
                }
                Box(modifier = Modifier.grow(1f).height(UiLength.Percent(100f)).clip()) {
                    Lanes(rows, state, span, time, colors, ::xOf, ::timeOf, onSeek, onMoveKeys, onAddKey)
                }
            }
        } else {
            GraphEditor(curveTracks, state, scroll, time, headerWidth, ::xOf, ::timeOf, onSelectTrack, onEditKey, onSeek)
        }
    }
}

private class SeqRow(val group: SeqGroup?, val track: SeqTrack?, val depth: Int) {
    val id: String get() = group?.id ?: track!!.id
}

private fun flatten(groups: List<SeqGroup>, state: SequencerState): List<SeqRow> {
    val rows = ArrayList<SeqRow>()
    for (group in groups) {
        if (group.tracks.size == 1 && group.tracks.first().id == group.id) {
            rows += SeqRow(null, group.tracks.first(), 0)
            continue
        }
        rows += SeqRow(group, null, 0)
        if (group.id in state.collapsed) continue
        for (track in group.tracks) rows += SeqRow(null, track, 1)
    }
    return rows
}

@Composable
private fun Toolbar(
    state: SequencerState,
    time: Float,
    span: Float,
    laneWidth: Float,
    playback: SequencerPlayback,
    actions: (@Composable () -> Unit)?,
    onSeek: ((Float) -> Unit)?,
    onDeleteKeys: ((List<SeqKeyRef>) -> Unit)?,
    onInterp: ((List<SeqKeyRef>, SeqInterp) -> Unit)?,
) {
    val colors = LocalUiTheme.current.colors
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XXS).alignItems(UiAlign.START, UiAlign.CENTER)) {
        IconButton("jump_start", { onSeek?.invoke(0f) }, enabled = onSeek != null, tooltip = "В начало")
        IconButton("step_back", { playback.onStep?.invoke(-1) }, enabled = playback.onStep != null, tooltip = "Кадр назад")
        IconButton(
            if (playback.playing) "pause" else "play",
            { playback.onPlayPause?.invoke() },
            enabled = playback.onPlayPause != null,
            tooltip = if (playback.playing) "Пауза" else "Играть",
        )
        IconButton("step_forward", { playback.onStep?.invoke(1) }, enabled = playback.onStep != null, tooltip = "Кадр вперёд")
        IconButton("jump_end", { onSeek?.invoke(span) }, enabled = onSeek != null, tooltip = "В конец")
        IconButton("loop", { state.loop = !state.loop }, selected = state.loop, tooltip = "Зациклить")
        Text(
            "${fmt(time)} / ${fmt(span)} с",
            modifier = Modifier.textWrap(false).width(UiLength.Px(80f)).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
        )
        Divider(vertical = true, modifier = Modifier.size(UiLength.Px(1f), UiLength.Px(12f)))
        SegmentedControl(
            options = listOf("Дорожки", "График"),
            selected = if (state.mode == SequencerMode.TRACKS) 0 else 1,
            onSelect = { state.mode = if (it == 0) SequencerMode.TRACKS else SequencerMode.GRAPH },
            segmentWidth = 52f,
        )
        if (state.mode == SequencerMode.GRAPH) {
            IconButton("frame_all", { state.normalize = !state.normalize }, selected = state.normalize, tooltip = "Только выбранная кривая по оси значений")
            val refs = state.refs()
            for (interp in SeqInterp.values()) {
                InterpChip(interp, onInterp != null && refs.isNotEmpty()) { onInterp?.invoke(refs, interp) }
            }
        }
        if (actions != null) actions()
        Box(modifier = Modifier.grow(1f))
        if (state.selection.isNotEmpty()) {
            Text("ключей: ${state.selection.size}", modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
            IconButton("delete", {
                onDeleteKeys?.invoke(state.refs())
                state.clearSelection()
            }, enabled = onDeleteKeys != null, tooltip = "Удалить ключи")
        }
        Dropdown(
            options = SNAPS,
            selected = SNAPS.firstOrNull { abs(it.first - state.snap) < 0.0001f },
            onSelect = { state.snap = it.first },
            label = { it.second },
            placeholder = "Привязка",
            modifier = Modifier.width(UiLength.Px(80f)),
        )
        IconButton("remove", { state.pixelsPerSecond = (state.pixelsPerSecond / 1.6f).coerceAtLeast(MIN_PPS) }, tooltip = "Отдалить")
        IconButton("add", { state.pixelsPerSecond = (state.pixelsPerSecond * 1.6f).coerceAtMost(MAX_PPS) }, tooltip = "Приблизить")
        IconButton("focus", {
            state.pixelsPerSecond = (laneWidth / span.coerceAtLeast(0.05f)).coerceIn(MIN_PPS, MAX_PPS)
            state.scroll = 0f
        }, tooltip = "Вписать всё")
    }
}

@Composable
private fun InterpChip(interp: SeqInterp, enabled: Boolean, onClick: () -> Unit) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    Tooltip(interp.title) {
        Box(
            modifier = Modifier
                .size(UiLength.Px(15f), UiLength.Px(theme.metrics.controlHeightSmall))
                .centerItems()
                .borderRadius(UiRadius.SM)
                .background(colors.surfaceRaised)
                .cursor(if (enabled) UiCursorShape.POINTER else UiCursorShape.NOT_ALLOWED)
                .hovered { background(colors.surfaceHover) }
                .onClick { if (enabled) onClick() },
        ) {
            Text(interp.short, modifier = Modifier.textWrap(false).foreground(if (enabled) colors.text else colors.textDisabled))
        }
    }
}

@Composable
private fun HeaderRow(row: SeqRow, state: SequencerState, onSelectTrack: ((String) -> Unit)?, onToggleMute: ((String) -> Unit)?) {
    val colors = LocalUiTheme.current.colors
    val track = row.track
    val group = row.group
    val active = state.selectedTrack == row.id
    val muted = track?.muted ?: group?.muted ?: false
    val collapsed = group != null && group.id in state.collapsed
    Row(
        modifier = Modifier
            .size(UiLength.Percent(100f), UiLength.Px(ROW_HEIGHT))
            .padding(UiSpacing.XXS + row.depth * 7f, 0f, UiSpacing.XXS, 0f)
            .gap(UiSpacing.XXS)
            .background(if (active) withAlpha(colors.accent, 0x40) else if (group != null) withAlpha(0xFF000000.toInt(), 0x28) else 0)
            .cursor(UiCursorShape.POINTER)
            .hovered { background(if (active) withAlpha(colors.accent, 0x60) else colors.surfaceHover) }
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .onClick {
                if (group != null) {
                    if (collapsed) state.collapsed.remove(group.id) else state.collapsed.add(group.id)
                }
                state.selectedTrack = row.id
                onSelectTrack?.invoke(row.id)
            },
    ) {
        if (group != null) {
            Icon(if (collapsed) "chevron_right" else "chevron_down", 8f, colors.textMuted)
        }
        Box(
            modifier = Modifier
                .size(UiLength.Px(5f), UiLength.Px(5f))
                .borderRadius(3f)
                .background(if (muted) colors.textDisabled else (track?.color ?: group?.color ?: colors.accent))
                .cursor(if (onToggleMute != null) UiCursorShape.POINTER else UiCursorShape.DEFAULT)
                .onClick { onToggleMute?.invoke(row.id) },
        )
        Text(
            track?.label ?: group?.label.orEmpty(),
            modifier = Modifier
                .grow(1f)
                .textStyle(UiTextRole.CAPTION, if (muted) colors.textDisabled else if (active) colors.text else colors.textMuted)
                .textOverflow(UiTextOverflow.ELLIPSIS),
        )
        if (track?.locked == true) Icon("lock", 7f, colors.textDisabled)
        if (track?.curve == true) Icon("curve", 7f, withAlpha(track.color, 0xC0))
    }
}

@Composable
private fun Lanes(
    rows: List<SeqRow>,
    state: SequencerState,
    span: Float,
    time: Float,
    colors: UiThemeColors,
    xOf: (Float) -> Float,
    timeOf: (Float) -> Float,
    onSeek: ((Float) -> Unit)?,
    onMoveKeys: ((List<Triple<String, Int, Float>>) -> Unit)?,
    onAddKey: ((String, Float) -> Unit)?,
) {
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).gap(0f).scrollable(vertical = true)) {
        for (row in rows) {
            val track = row.track
            Canvas(
                modifier = Modifier
                    .size(UiLength.Percent(100f), UiLength.Px(ROW_HEIGHT))
                    .background(if (row.group != null) 0xFF15181D.toInt() else 0xFF13161B.toInt())
                    .cursor(UiCursorShape.POINTER)
                    .onPress { event ->
                        if (track == null) return@onPress
                        val hit = hitKey(track, event.localX, xOf)
                        if (hit >= 0) {
                            state.select(track.id, hit, (event.modifiers and 0x0002) != 0 || (event.modifiers and 0x0001) != 0)
                            val starts = HashMap<String, Float>()
                            for (value in state.selection) {
                                val cut = value.lastIndexOf('#')
                                if (cut <= 0) continue
                                if (value.substring(0, cut) != track.id) continue
                                val index = value.substring(cut + 1).toIntOrNull() ?: continue
                                starts[value] = track.keys.getOrNull(index)?.time ?: continue
                            }
                            state.dragStart = starts
                            state.dragAnchor = timeOf(event.localX)
                            state.dragging = track.editable
                        } else if (event.clickCount >= 2 && onAddKey != null && track.editable) {
                            onAddKey(track.id, timeOf(event.localX))
                        } else {
                            state.clearSelection()
                            state.selectedTrack = track.id
                            onSeek?.invoke(timeOf(event.localX))
                        }
                    }
                    .onDrag { event ->
                        if (track == null) return@onDrag
                        if (state.dragging && onMoveKeys != null) {
                            val delta = timeOf(event.localX) - state.dragAnchor
                            val moves = state.dragStart.mapNotNull { (value, start) ->
                                val cut = value.lastIndexOf('#')
                                if (cut <= 0) return@mapNotNull null
                                val index = value.substring(cut + 1).toIntOrNull() ?: return@mapNotNull null
                                Triple(value.substring(0, cut), index, snapped((start + delta).coerceIn(0f, span), state.snap))
                            }
                            if (moves.isNotEmpty()) onMoveKeys(moves)
                        } else if (event.button == 0) {
                            onSeek?.invoke(timeOf(event.localX))
                        }
                    }
                    .onRelease {
                        state.dragging = false
                        state.dragStart = HashMap()
                    },
            ) {
                if (track == null) {
                    val label = row.group?.label.orEmpty()
                    text(label, 4f, 3f, withAlpha(colors.textMuted, 0x70), 7f)
                } else {
                    val alpha = if (track.muted) 0.16f else 0.7f
                    for (bar in track.spans) {
                        val x0 = xOf(bar.from)
                        val x1 = xOf(bar.to)
                        if (x1 <= 0f || x0 >= this.width) continue
                        val left = x0.coerceIn(0f, this.width)
                        val right = x1.coerceIn(0f, this.width)
                        rect(left, 2f, (right - left).coerceAtLeast(2f), this.height - 5f, UiCanvas.withAlphaFraction(bar.color ?: track.color, alpha), radius = 2f)
                        if (bar.label.isNotEmpty() && right - left > 26f) {
                            text(bar.label, left + 3f, 3f, withAlpha(0xFF000000.toInt(), 0xC0), 6f)
                        }
                    }
                    if (track.keys.size > 1) {
                        val first = xOf(track.keys.first().time)
                        val last = xOf(track.keys.last().time)
                        line(max(0f, first), this.height / 2f, min(this.width, last), this.height / 2f, 1f, withAlpha(track.color, 0x50))
                    }
                    for ((index, key) in track.keys.withIndex()) {
                        val x = xOf(key.time)
                        if (x < -8f || x > this.width + 8f) continue
                        val half = this.height / 2f
                        val chosen = state.isSelected(track.id, index)
                        polygon(
                            listOf(UiPoint(x, half - KEY_RADIUS), UiPoint(x + KEY_RADIUS, half), UiPoint(x, half + KEY_RADIUS), UiPoint(x - KEY_RADIUS, half)),
                            if (chosen) 0xFFFFFFFF.toInt() else track.color,
                        )
                        if (chosen) {
                            polyline(
                                listOf(
                                    UiPoint(x, half - KEY_RADIUS - 2f),
                                    UiPoint(x + KEY_RADIUS + 2f, half),
                                    UiPoint(x, half + KEY_RADIUS + 2f),
                                    UiPoint(x - KEY_RADIUS - 2f, half),
                                ),
                                1f,
                                colors.accent,
                                closed = true,
                            )
                        }
                    }
                }
                val head = xOf(time)
                if (head >= 0f && head <= this.width) line(head, 0f, head, this.height, 1f, withAlpha(colors.accent, 0xC0))
                line(0f, this.height - 1f, this.width, this.height - 1f, 1f, 0x14FFFFFF)
            }
        }
    }
}

private fun hitKey(track: SeqTrack, x: Float, xOf: (Float) -> Float): Int {
    for ((index, key) in track.keys.withIndex()) {
        if (abs(xOf(key.time) - x) <= KEY_RADIUS + 2f) return index
    }
    return -1
}

@Composable
private fun GraphEditor(
    tracks: List<SeqTrack>,
    state: SequencerState,
    scroll: Float,
    time: Float,
    headerWidth: Float,
    xOf: (Float) -> Float,
    timeOf: (Float) -> Float,
    onSelectTrack: ((String) -> Unit)?,
    onEditKey: ((String, Int, Float, Float) -> Unit)?,
    onSeek: ((Float) -> Unit)?,
) {
    val colors = LocalUiTheme.current.colors
    var plotHeight by remember { mutableStateOf(160f) }
    var dragKey by remember { mutableStateOf(-1) }
    if (tracks.isEmpty()) {
        Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
            Text(
                "Ни у одной дорожки нет кривых",
                modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
            )
        }
        return
    }
    val selected = tracks.firstOrNull { it.id == state.selectedTrack } ?: tracks.first()
    val bounds = valueBounds(if (state.normalize) listOf(selected) else tracks)
    val lower = bounds.first
    val upper = bounds.second

    fun yOf(height: Float, value: Float): Float =
        height - GRAPH_PADDING - ((value - lower) / (upper - lower)) * (height - GRAPH_PADDING * 2f)

    fun valueOf(height: Float, y: Float): Float =
        lower + ((height - GRAPH_PADDING - y) / (height - GRAPH_PADDING * 2f)) * (upper - lower)

    Row(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).gap(0f)) {
        Column(modifier = Modifier.size(UiLength.Px(headerWidth), UiLength.Percent(100f)).background(colors.surfaceSunken).scrollable(vertical = true)) {
            for (track in tracks) {
                val active = track.id == selected.id
                Row(
                    modifier = Modifier
                        .size(UiLength.Percent(100f), UiLength.Px(ROW_HEIGHT))
                        .padding(UiSpacing.XXS, 0f)
                        .gap(UiSpacing.XXS)
                        .background(if (active) withAlpha(colors.accent, 0x40) else 0)
                        .cursor(UiCursorShape.POINTER)
                        .hovered { background(if (active) withAlpha(colors.accent, 0x60) else colors.surfaceHover) }
                        .alignItems(UiAlign.START, UiAlign.CENTER)
                        .onClick {
                            state.selectedTrack = track.id
                            state.clearSelection()
                            onSelectTrack?.invoke(track.id)
                        },
                ) {
                    Box(modifier = Modifier.size(UiLength.Px(5f), UiLength.Px(5f)).borderRadius(3f).background(track.color))
                    Text(
                        track.label,
                        modifier = Modifier.grow(1f).textStyle(UiTextRole.CAPTION, if (active) colors.text else colors.textMuted).textOverflow(UiTextOverflow.ELLIPSIS),
                    )
                }
            }
        }
        Canvas(
            modifier = Modifier
                .size(UiLength.Percent(100f), UiLength.Percent(100f))
                .background(0xFF13161B.toInt())
                .cursor(UiCursorShape.POINTER)
                .onPlaced { plotHeight = it.height }
                .onPress { event ->
                    val hit = hitKey(selected, event.localX, xOf)
                    if (hit >= 0) {
                        state.select(selected.id, hit, (event.modifiers and 0x0002) != 0 || (event.modifiers and 0x0001) != 0)
                        dragKey = if (selected.editable) hit else -1
                    } else {
                        state.clearSelection()
                        onSeek?.invoke(timeOf(event.localX))
                    }
                }
                .onDrag { event ->
                    if (dragKey < 0 || onEditKey == null) return@onDrag
                    onEditKey(selected.id, dragKey, timeOf(event.localX), valueOf(plotHeight, event.localY))
                }
                .onRelease { dragKey = -1 },
        ) {
            drawValueGrid(this, lower, upper, colors.textMuted)
            drawTimeGrid(this, scroll, state.pixelsPerSecond)
            for (track in tracks) {
                val active = track.id == selected.id
                drawCurve(this, track, if (active) 1f else 0.22f, xOf) { value -> yOf(this.height, value) }
            }
            for ((index, key) in selected.keys.withIndex()) {
                val x = xOf(key.time)
                if (x < -8f || x > this.width + 8f) continue
                val y = yOf(this.height, key.value)
                val chosen = state.isSelected(selected.id, index)
                rect(x - 3f, y - 3f, 6f, 6f, if (chosen) 0xFFFFFFFF.toInt() else selected.color, radius = 1f)
                if (chosen && key.interp != SeqInterp.CONSTANT && key.interp != SeqInterp.LINEAR) {
                    drawTangents(this, key, x, y, selected.color)
                }
            }
            val head = xOf(time)
            if (head >= 0f && head <= this.width) line(head, 0f, head, this.height, 1f, colors.accent)
            text(fmt(upper), 3f, 2f, withAlpha(colors.textMuted, 0xA0), 6f)
            text(fmt(lower), 3f, this.height - 9f, withAlpha(colors.textMuted, 0xA0), 6f)
        }
    }
}

private fun valueBounds(tracks: List<SeqTrack>): Pair<Float, Float> {
    var lower = Float.MAX_VALUE
    var upper = -Float.MAX_VALUE
    for (track in tracks) {
        for (key in track.keys) {
            lower = min(lower, key.value)
            upper = max(upper, key.value)
        }
    }
    if (lower > upper) return 0f to 1f
    if (abs(upper - lower) < 0.0001f) return (lower - 0.5f) to (upper + 0.5f)
    val pad = (upper - lower) * 0.12f
    return (lower - pad) to (upper + pad)
}

private fun drawValueGrid(canvas: UiCanvas, lower: Float, upper: Float, color: Int) {
    for (i in 0..4) {
        val y = GRAPH_PADDING + (canvas.height - GRAPH_PADDING * 2f) * i / 4f
        canvas.line(0f, y, canvas.width, y, 1f, if (i == 4) 0x24FFFFFF else 0x14FFFFFF)
        val value = upper - (upper - lower) * i / 4f
        canvas.text(fmt(value, 1), canvas.width - 26f, y - 4f, withAlpha(color, 0x70), 6f)
    }
}

private fun drawTimeGrid(canvas: UiCanvas, scroll: Float, pps: Float) {
    val step = rulerStep(pps)
    var value = floor(scroll / step) * step
    val end = scroll + canvas.width / pps
    while (value <= end) {
        val x = (value - scroll) * pps
        if (x >= 0f) canvas.line(x, 0f, x, canvas.height, 1f, 0x10FFFFFF)
        value += step
    }
}

private fun drawTangents(canvas: UiCanvas, key: SeqKeyframe, x: Float, y: Float, color: Int) {
    val length = 22f
    val inX = x - length
    val inY = y + key.inTangent * length
    val outX = x + length
    val outY = y - key.outTangent * length
    canvas.line(inX, inY, x, y, 1f, withAlpha(color, 0xA0))
    canvas.line(x, y, outX, outY, 1f, withAlpha(color, 0xA0))
    canvas.circle(inX, inY, 2f, withAlpha(color, 0xC0))
    canvas.circle(outX, outY, 2f, withAlpha(color, 0xC0))
}

private fun drawCurve(canvas: UiCanvas, track: SeqTrack, alpha: Float, xOf: (Float) -> Float, yOf: (Float) -> Float) {
    val keys = track.keys
    if (keys.isEmpty()) return
    val color = UiCanvas.withAlphaFraction(track.color, alpha)
    if (keys.size == 1) {
        val y = yOf(keys.first().value)
        canvas.line(0f, y, canvas.width, y, 1.5f, color)
        return
    }
    val points = ArrayList<UiPoint>()
    val steps = max(24, (canvas.width / 3f).toInt())
    val from = keys.first().time
    val to = keys.last().time
    for (i in 0..steps) {
        val t = from + (to - from) * i / steps
        val x = xOf(t)
        if (x < -20f || x > canvas.width + 20f) continue
        points += UiPoint(x, yOf(sample(keys, t)))
    }
    if (points.size >= 2) canvas.polyline(points, 1.5f, color)
}

private fun sample(keys: List<SeqKeyframe>, time: Float): Float {
    if (keys.isEmpty()) return 0f
    if (time <= keys.first().time) return keys.first().value
    if (time >= keys.last().time) return keys.last().value
    for (i in 0 until keys.size - 1) {
        val a = keys[i]
        val b = keys[i + 1]
        if (time < a.time || time > b.time) continue
        val duration = b.time - a.time
        if (duration <= 0.0001f) return b.value
        val f = (time - a.time) / duration
        return when (a.interp) {
            SeqInterp.CONSTANT -> a.value
            SeqInterp.LINEAR -> a.value + (b.value - a.value) * f
            SeqInterp.AUTO -> {
                val before = keys.getOrNull(i - 1) ?: a
                val after = keys.getOrNull(i + 2) ?: b
                val m0 = (b.value - before.value) / 2f
                val m1 = (after.value - a.value) / 2f
                hermite(a.value, b.value, m0, m1, f)
            }
            else -> hermite(a.value, b.value, a.outTangent * duration, b.inTangent * duration, f)
        }
    }
    return keys.last().value
}

private fun hermite(p0: Float, p1: Float, m0: Float, m1: Float, t: Float): Float {
    val t2 = t * t
    val t3 = t2 * t
    return (2f * t3 - 3f * t2 + 1f) * p0 + (t3 - 2f * t2 + t) * m0 + (-2f * t3 + 3f * t2) * p1 + (t3 - t2) * m1
}

private fun drawRuler(canvas: UiCanvas, scroll: Float, pps: Float, color: Int) {
    val step = rulerStep(pps)
    val minor = step / 5f
    var value = floor(scroll / minor) * minor
    val end = scroll + canvas.width / pps
    while (value <= end) {
        val x = (value - scroll) * pps
        if (x >= 0f && x <= canvas.width) {
            val ratio = value / step
            val major = abs(ratio - ratio.roundToInt()) < 0.001f
            canvas.line(x, if (major) 5f else canvas.height - 5f, x, canvas.height, 1f, if (major) 0x38FFFFFF else 0x20FFFFFF)
            if (major) canvas.text(tickLabel(value, step), x + 2f, 3f, withAlpha(color, 0xC0), 6f)
        }
        value += minor
    }
    canvas.line(0f, canvas.height - 1f, canvas.width, canvas.height - 1f, 1f, 0x24FFFFFF)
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
