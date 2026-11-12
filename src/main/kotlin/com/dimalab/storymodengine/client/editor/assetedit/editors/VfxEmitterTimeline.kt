package com.dimalab.storymodengine.client.editor.assetedit.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.isActive
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.docs.VfxDocument
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxBurstMark
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxObjectTree
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxTimelineOps
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxTree
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Canvas
import com.dimalab.storymodengine.client.ui.Checkbox
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.ContextMenu
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.IconButton
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiPoint
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.menu
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.onDrag
import com.dimalab.storymodengine.client.ui.onPlaced
import com.dimalab.storymodengine.client.ui.onPress
import com.dimalab.storymodengine.client.ui.onRelease
import com.dimalab.storymodengine.client.ui.onWheel
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.shrink
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import com.google.gson.JsonObject
import java.util.Locale

private typealias P = com.dimalab.storymodengine.client.ui.render.UiPoint

private const val RULER = 16f
private const val ROW = 22f
private const val LEFT = 6f
private const val NAMES = 136f

private val SUB_TINT = 0xFFB07CE8.toInt()

private val BAR_COLORS = intArrayOf(
    0xFFE0913A.toInt(), 0xFF6BA8E0.toInt(), 0xFF6BD68A.toInt(), 0xFFD67AC8.toInt(), 0xFFD6C86B.toInt(), 0xFF6BD6D6.toInt(),
)

private sealed interface TimelineDrag {
    object Scrub : TimelineDrag
    class Move(val row: Int, val grab: Double) : TimelineDrag
    class Length(val row: Int) : TimelineDrag
    class Burst(val row: Int, var mark: VfxBurstMark) : TimelineDrag
}

@Composable
fun VfxEmitterTimeline(document: VfxDocument, state: VfxEditorState) {
    val colors = LocalUiTheme.current.colors
    val scene = state.scene
    @Suppress("UNUSED_VARIABLE") val revision = document.revision
    val root = document.root
    val emitters = VfxTree.emitterList(root)
    val slots = com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxSubTimeline.order(root, emitters)
    fun child(index: Int): Boolean {
        val slot = slots.firstOrNull { it.emitter == index } ?: return false
        return slot.link != null && !com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxSubEmitters.spawnsItself(emitters[index])
    }
    var width by remember { mutableStateOf(400f) }
    var drag by remember { mutableStateOf<TimelineDrag?>(null) }
    var menuAt by remember { mutableStateOf<UiPoint?>(null) }
    var menuRow by remember { mutableStateOf(-1) }
    var menuMark by remember { mutableStateOf<VfxBurstMark?>(null) }
    var menuTime by remember { mutableStateOf(0.0) }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(document) {
        while (isActive) {
            withFrameNanos { }
            tick++
        }
    }
    @Suppress("UNUSED_VARIABLE") val frame = tick
    val contentEnd = emitters.maxOfOrNull { VfxTimelineOps.end(it) } ?: 1f
    val span = maxOf(scene.duration, contentEnd + 0.5f, 1f)
    val pps = if (state.timelineZoom > 0f) state.timelineZoom else ((width - LEFT * 2f) / span).coerceAtLeast(10f)
    fun xOf(time: Float): Float = LEFT + time * pps
    fun timeOf(x: Float): Double = ((x - LEFT) / pps).toDouble().coerceAtLeast(0.0)
    fun rowAt(y: Float): Int {
        if (y < RULER) return -1
        val index = ((y - RULER) / ROW).toInt()
        return slots.getOrNull(index)?.emitter ?: -1
    }
    fun markAt(row: Int, x: Float): VfxBurstMark? =
        VfxTimelineOps.marks(emitters[row]).minByOrNull { kotlin.math.abs(xOf(it.time) - x) }
            ?.takeIf { kotlin.math.abs(xOf(it.time) - x) <= 6f }
    fun merge(kind: String, row: Int) = "timeline:$kind:$row"

    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).gap(2f)) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).padding(4f, 2f).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            IconButton(if (scene.playing) "pause" else "play", { scene.playing = !scene.playing }, tooltip = if (scene.playing) "Пауза (пробел)" else "Играть (пробел)")
            IconButton("restore", { scene.restart(false) }, tooltip = "Сначала")
            IconButton("loop", { scene.loop = !scene.loop }, selected = scene.loop, tooltip = "Повторять превью")
            Text(
                "${fmt(scene.time)} / ${fmt(scene.duration)} с",
                modifier = Modifier.width(UiLength.Px(78f)).textWrap(false).textStyle(UiTextRole.BODY_STRONG),
            )
            IconButton("frame_all", { state.timelineZoom = 0f }, tooltip = "Вписать всё")
            IconButton("remove", { state.timelineZoom = (pps / 1.4f).coerceAtLeast(10f) }, tooltip = "Отдалить")
            IconButton("add", { state.timelineZoom = (pps * 1.4f).coerceAtMost(2000f) }, tooltip = "Приблизить")
            Text(
                "Тяните полосу — задержка, её правый край — длительность, ромб — вспышка. Двойной клик по строке — новая вспышка, ПКМ — меню.",
                modifier = Modifier.grow(1f).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
            )
        }
        val legacy = VfxTimelineOps.legacyTrackCount(root)
        if (legacy > 0) {
            Row(
                modifier = Modifier.width(UiLength.Percent(100f)).padding(4f, 2f).gap(6f).alignItems(UiAlign.START, UiAlign.CENTER)
                    .background(withAlpha(colors.warning, 0x22)),
            ) {
                Text(
                    "В эффекте $legacy дорожек ключей из старой версии редактора — они продолжают проигрываться.",
                    modifier = Modifier.grow(1f).textStyle(UiTextRole.CAPTION),
                )
                SmallButton("Удалить дорожки") {
                    VfxTimelineOps.removeLegacyTracks(root)
                    document.edited()
                }
            }
        }
        if (emitters.isEmpty()) {
            Box(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).alignItems(UiAlign.CENTER, UiAlign.CENTER)) {
                Text("В эффекте нет эмиттеров — добавьте его кнопкой «+ Добавить» в панели «Сцена»", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
            }
            return@Column
        }
        Box(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).scrollable(vertical = true)) {
            Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(0f)) {
                Column(modifier = Modifier.width(UiLength.Px(NAMES)).shrink(false).gap(0f)) {
                    Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Px(RULER)))
                    for (slot in slots) {
                        val index = slot.emitter
                        val emitter = emitters[index]
                        val name = VfxTree.name(emitter)
                        val selected = index == state.selectedEmitter
                        val enabled = VfxTimelineOps.enabled(emitter)
                        Row(
                            modifier = Modifier
                                .size(UiLength.Percent(100f), UiLength.Px(ROW))
                                .padding(if (slot.nested) 14f else 4f, 0f, 4f, 0f)
                                .gap(3f)
                                .alignItems(UiAlign.START, UiAlign.CENTER)
                                .background(if (selected) withAlpha(colors.accent, 0x40) else 0)
                                .cursor(UiCursorShape.POINTER)
                                .hovered { background(if (selected) withAlpha(colors.accent, 0x55) else colors.surfaceHover) }
                                .onClick { selectEmitter(document, state, index) },
                        ) {
                            Checkbox(enabled, { value ->
                                emitter.addProperty("enabled", value)
                                document.edited()
                            })
                            if (slot.link != null) Icon("chevron_right", 7f, SUB_TINT)
                            Text(
                                name,
                                modifier = Modifier.grow(1f).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS)
                                    .foreground(if (enabled) colors.text else colors.textMuted),
                            )
                            IconButton(
                                "star",
                                { document.toggleSolo(name) },
                                size = 9f,
                                selected = document.solo == name,
                                tooltip = "Соло: показывать в превью только этот эмиттер",
                            )
                        }
                    }
                }
                Canvas(
                    modifier = Modifier
                        .width(UiLength.Percent(100f))
                        .grow(1f)
                        .size(UiLength.Percent(100f), UiLength.Px(RULER + ROW * slots.size + 4f))
                        .cursor(UiCursorShape.POINTER)
                        .onPlaced { rect -> width = rect.width }
                        .onPress { event ->
                            val x = event.localX
                            val y = event.localY
                            val row = rowAt(y)
                            if (event.button == 1) {
                                menuRow = row
                                menuMark = if (row >= 0) markAt(row, x) else null
                                menuTime = VfxTimelineOps.snap(timeOf(x), event.isShift)
                                menuAt = if (row >= 0) UiPoint(event.x, event.y) else null
                                return@onPress
                            }
                            if (row < 0) {
                                drag = TimelineDrag.Scrub
                                scene.playing = false
                                scene.seek(timeOf(x).toFloat())
                                return@onPress
                            }
                            selectEmitter(document, state, row)
                            if (child(row)) {
                                drag = null
                                return@onPress
                            }
                            val emitter = emitters[row]
                            val mark = markAt(row, x)
                            val delay = VfxTimelineOps.delay(emitter)
                            val end = delay + VfxTimelineOps.duration(emitter)
                            drag = when {
                                mark != null -> TimelineDrag.Burst(row, mark)
                                event.clickCount >= 2 -> {
                                    VfxTimelineOps.addBurst(emitter, VfxTimelineOps.snap(timeOf(x), event.isShift))
                                    document.edited()
                                    null
                                }
                                kotlin.math.abs(x - xOf(end)) <= 5f -> TimelineDrag.Length(row)
                                x >= xOf(delay) && x <= xOf(end) -> TimelineDrag.Move(row, timeOf(x) - delay)
                                else -> {
                                    scene.playing = false
                                    scene.seek(timeOf(x).toFloat())
                                    TimelineDrag.Scrub
                                }
                            }
                        }
                        .onDrag { event ->
                            val free = event.isShift
                            when (val current = drag) {
                                null -> Unit
                                TimelineDrag.Scrub -> scene.seek(timeOf(event.localX).toFloat())
                                is TimelineDrag.Move -> {
                                    val emitter = emitters.getOrNull(current.row) ?: return@onDrag
                                    VfxTimelineOps.setDelay(emitter, VfxTimelineOps.snap(timeOf(event.localX) - current.grab, free))
                                    document.edited(merge("move", current.row))
                                }
                                is TimelineDrag.Length -> {
                                    val emitter = emitters.getOrNull(current.row) ?: return@onDrag
                                    val delay = VfxTimelineOps.delay(emitter)
                                    VfxTimelineOps.setDuration(emitter, VfxTimelineOps.snap(timeOf(event.localX) - delay, free))
                                    document.edited(merge("length", current.row))
                                }
                                is TimelineDrag.Burst -> {
                                    val emitter = emitters.getOrNull(current.row) ?: return@onDrag
                                    VfxTimelineOps.moveBurst(emitter, current.mark, VfxTimelineOps.snap(timeOf(event.localX), free))
                                    if (current.mark.index < 0) {
                                        val size = VfxTimelineOps.bursts(emitter)?.size() ?: 0
                                        current.mark = VfxBurstMark(size - 1, 0, current.mark.time)
                                    }
                                    document.edited(merge("burst", current.row))
                                }
                            }
                        }
                        .onRelease { drag = null }
                        .onWheel { event ->
                            val factor = if (event.scrollAmount > 0f) 1.2f else 1f / 1.2f
                            state.timelineZoom = (pps * factor).coerceIn(10f, 2000f)
                            true
                        },
                ) {
                    rect(0f, 0f, width, height, 0xFF111418.toInt())
                    rect(0f, 0f, width, RULER, 0xFF181C22.toInt())
                    val step = listOf(0.05f, 0.1f, 0.25f, 0.5f, 1f, 2f, 5f, 10f).firstOrNull { it * pps >= 44f } ?: 10f
                    var tick = 0f
                    while (xOf(tick) < width) {
                        val x = xOf(tick)
                        line(x, RULER - 5f, x, RULER, 1f, 0x60FFFFFF)
                        line(x, RULER, x, height, 1f, 0x10FFFFFF)
                        text(fmt(tick), x + 2f, 3f, 0x90FFFFFF.toInt(), 6.5f)
                        tick += step
                    }
                    val previewEnd = xOf(scene.duration)
                    line(previewEnd, 0f, previewEnd, height, 1f, 0x50FFFFFF)
                    for ((position, slot) in slots.withIndex()) {
                        val index = slot.emitter
                        val emitter = emitters[index]
                        val top = RULER + position * ROW
                        if (index == state.selectedEmitter) rect(0f, top, width, ROW, withAlpha(colors.accent, 0x22))
                        else if (position % 2 == 1) rect(0f, top, width, ROW, 0x08FFFFFF)
                        val enabled = VfxTimelineOps.enabled(emitter)
                        val link = slot.link
                        if (link != null && child(index)) {
                            val cy = top + ROW / 2f
                            var dash = LEFT
                            while (dash < width) {
                                line(dash, cy, (dash + 5f).coerceAtMost(width), cy, 1.5f, withAlpha(SUB_TINT, if (enabled) 0xA0 else 0x40))
                                dash += 9f
                            }
                            val label = com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxSubEmitters.summary(link)
                            rect(LEFT + 2f, top + 5f, label.length * 3.6f + 8f, ROW - 10f, 0xE0111418.toInt(), radius = 2f)
                            text(label, LEFT + 6f, top + 7.5f, withAlpha(SUB_TINT, 0xF0), 6.5f)
                            continue
                        }
                        val color = if (enabled) BAR_COLORS[index % BAR_COLORS.size] else 0xFF5A5F66.toInt()
                        val delay = VfxTimelineOps.delay(emitter)
                        val duration = VfxTimelineOps.duration(emitter)
                        val left = xOf(delay)
                        val right = xOf(delay + duration)
                        val (delayLow, delayHigh) = VfxTimelineOps.delayRange(emitter)
                        if (delayHigh > delayLow) rect(xOf(delayLow), top + ROW - 5f, (xOf(delayHigh) - xOf(delayLow)).coerceAtLeast(2f), 2f, withAlpha(color, 0x90))
                        if (VfxTimelineOps.loop(emitter) && right < width) {
                            val starts = com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxSubTimeline.cycleStarts(emitter, timeOf(width).toFloat())
                            for (start in starts.drop(1)) {
                                val a = xOf(start)
                                if (a >= width) break
                                val b = minOf(xOf(start + duration), width)
                                rect(a, top + 6f, b - a, ROW - 12f, withAlpha(color, 0x30), radius = 2f)
                                var stripe = a + 6f
                                while (stripe < b) {
                                    line(stripe, top + 6f, stripe - 4f, top + ROW - 6f, 1f, withAlpha(color, 0x50))
                                    stripe += 8f
                                }
                            }
                            val count = VfxTree.number(emitter, "loop_count", 0.0).toInt()
                            text(if (count > 0) "⟳ ×$count" else "⟳ цикл", right + 4f, top + 7f, withAlpha(color, 0xC0), 6.5f)
                        }
                        rect(left, top + 4f, (right - left).coerceAtLeast(2f), ROW - 8f, withAlpha(color, 0xB0), radius = 3f)
                        rect((right - 3f).coerceAtLeast(left), top + 4f, 3f, ROW - 8f, color, radius = 1.5f)
                        val rate = VfxTimelineOps.rateLabel(emitter)
                        if (rate != null && right - left > 30f) text(rate, left + 4f, top + 7.5f, 0xE0101010.toInt(), 6.5f)
                        for (mark in VfxTimelineOps.marks(emitter)) {
                            val cx = xOf(mark.time)
                            val cy = top + ROW / 2f
                            val r = if (mark.cycle == 0) 5f else 3.5f
                            polygon(
                                listOf(P(cx, cy - r), P(cx + r, cy), P(cx, cy + r), P(cx - r, cy)),
                                if (enabled) 0xFFFFF0B0.toInt() else 0xFF9A9A9A.toInt(),
                            )
                        }
                    }
                    val head = xOf(scene.time)
                    line(head, 0f, head, height, 1.5f, 0xFFE5534B.toInt())
                    polygon(listOf(P(head - 4f, 0f), P(head + 4f, 0f), P(head, 6f)), 0xFFE5534B.toInt())
                }
            }
        }
        ContextMenu(
            menuAt,
            onDismiss = { menuAt = null },
            menu = menu {
                val emitter = emitters.getOrNull(menuRow)
                if (emitter != null) {
                    val mark = menuMark
                    if (mark != null) {
                        item("Удалить вспышку", image = "delete") {
                            menuAt = null
                            VfxTimelineOps.removeBurst(emitter, mark)
                            document.edited()
                        }
                        separator()
                    }
                    item("Вспышка здесь (${fmt(menuTime.toFloat())} с)", image = "add") {
                        menuAt = null
                        VfxTimelineOps.addBurst(emitter, menuTime)
                        document.edited()
                    }
                    item(if (VfxTimelineOps.loop(emitter)) "Не зацикливать" else "Зациклить", image = "loop") {
                        menuAt = null
                        VfxTimelineOps.setLoop(emitter, !VfxTimelineOps.loop(emitter))
                        document.edited()
                    }
                    separator()
                    item("Дублировать эмиттер", image = "duplicate") {
                        menuAt = null
                        rowOf(root, emitter)?.let { VfxObjectTree.duplicate(root, it) }
                        document.edited()
                    }
                    item("Удалить эмиттер", image = "delete") {
                        menuAt = null
                        rowOf(root, emitter)?.let { VfxObjectTree.removeEverywhere(root, it) }
                        state.selectedEmitter = 0
                        state.selectedObject = ""
                        document.edited()
                    }
                }
            },
        )
    }
}

internal fun rowOf(root: JsonObject, json: JsonObject) = VfxObjectTree.rows(root).firstOrNull { it.json === json }

internal fun selectEmitter(document: VfxDocument, state: VfxEditorState, index: Int) {
    val emitter = VfxTree.emitterList(document.root).getOrNull(index) ?: return
    state.selectedEmitter = index
    state.selectedObject = rowOf(document.root, emitter)?.path ?: state.selectedObject
    state.selectedNode = com.dimalab.storymodengine.client.vfx.definition.VfxNodes.emitter(VfxTree.name(emitter))
}

private fun fmt(value: Float): String = String.format(Locale.ROOT, "%.2f", value).trimEnd('0').trimEnd('.').ifEmpty { "0" }
