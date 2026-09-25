package com.dimalab.storymodengine.client.editor.assetedit.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.editor.assetedit.AssetEditorParts
import com.dimalab.storymodengine.client.editor.assetedit.BigToolButton
import com.dimalab.storymodengine.client.editor.assetedit.HeaderLabel
import com.dimalab.storymodengine.client.editor.assetedit.HeaderToggle
import com.dimalab.storymodengine.client.editor.assetedit.NumberInput
import com.dimalab.storymodengine.client.editor.assetedit.ToolbarButton
import com.dimalab.storymodengine.client.editor.assetedit.docs.TextureDocument
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Canvas
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Dropdown
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.SegmentedControl
import com.dimalab.storymodengine.client.ui.Slider
import com.dimalab.storymodengine.client.ui.SeqGroup
import com.dimalab.storymodengine.client.ui.SeqInterp
import com.dimalab.storymodengine.client.ui.SeqKeyframe
import com.dimalab.storymodengine.client.ui.SequencerPlayback
import com.dimalab.storymodengine.client.ui.SeqSpan
import com.dimalab.storymodengine.client.ui.SeqTrack
import com.dimalab.storymodengine.client.ui.Sequencer
import com.dimalab.storymodengine.client.ui.rememberSequencerState
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCanvas
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.fontFamily
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.onDrag
import com.dimalab.storymodengine.client.ui.onPlaced
import com.dimalab.storymodengine.client.ui.onPress
import com.dimalab.storymodengine.client.ui.onWheel
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.common.logging.EngineLog
import kotlinx.coroutines.isActive
import net.minecraft.client.Minecraft
import kotlin.math.floor
import kotlin.math.pow

private enum class TextureChannel(val title: String, val tint: Int) {
    RGB("RGB", 0xFFFFFFFF.toInt()),
    R("R", 0xFFFF0000.toInt()),
    G("G", 0xFF00FF00.toInt()),
    B("B", 0xFF0000FF.toInt()),
}

private class TextureView {
    var zoom = 0f
    var panX = 0f
    var panY = 0f
    var width = 0f
    var height = 0f
    var lastX = 0f
    var lastY = 0f
    var hoverX = -1
    var hoverY = -1
    var hoverColor: Int? = null
}

private class TextureUi {
    var background by mutableStateOf(0)
    var grid by mutableStateOf(true)
    var tile by mutableStateOf(false)
    var channel by mutableStateOf(TextureChannel.RGB)
    var eyedropper by mutableStateOf(false)
    var zoomLabel by mutableStateOf("")
    var readout by mutableStateOf("")
    var playing by mutableStateOf(true)
    var position by mutableStateOf(0)
}

@Composable
fun rememberTextureParts(document: TextureDocument): AssetEditorParts {
    val revision = document.revision
    val info = remember(document, revision) { document.previewInfo() }
    val view = remember(document) { TextureView() }
    val ui = remember(document) { TextureUi() }

    LaunchedEffect(document) {
        while (isActive) {
            withFrameNanos { }
            val label = if (view.zoom > 0f) "${(view.zoom * 100f).toInt()}%" else ""
            if (label != ui.zoomLabel) ui.zoomLabel = label
            val color = view.hoverColor
            val text = if (view.hoverX >= 0 && color != null) "${view.hoverX}, ${view.hoverY} · ${hex(color)}" else ""
            if (text != ui.readout) ui.readout = text
        }
    }

    fun fit() {
        val fw = info.frameWidth.toFloat() * (if (ui.tile) 3 else 1)
        val fh = info.frameHeight.toFloat() * (if (ui.tile) 3 else 1)
        if (view.width <= 0f || fw <= 0f) return
        view.zoom = (minOf(view.width / fw, view.height / fh) * 0.85f).coerceIn(0.05f, 64f)
        view.panX = 0f
        view.panY = 0f
    }

    return AssetEditorParts(
        actions = {
            BigToolButton("focus", "Вписать", "Вписать в окно") { fit() }
            BigToolButton("search", "1:1", "Один пиксель текстуры — одна точка UI") {
                view.zoom = 1f
                view.panX = 0f
                view.panY = 0f
            }
            BigToolButton("filter", "Пипетка", "Клик по пикселю копирует цвет", active = ui.eyedropper) { ui.eyedropper = !ui.eyedropper }
        },
        header = {
            SegmentedControl(listOf("Шахматка", "Тёмный", "Светлый"), ui.background, { ui.background = it }, segmentWidth = 52f)
            HeaderToggle("Сетка", ui.grid, "grid_snap") { ui.grid = !ui.grid }
            HeaderToggle("3×3", ui.tile, "grid_view") {
                ui.tile = !ui.tile
                fit()
            }
            Dropdown(TextureChannel.values().toList(), ui.channel, { ui.channel = it }, label = { it.title }, modifier = Modifier.width(UiLength.Px(54f)))
            HeaderLabel(ui.zoomLabel, width = 44f)
            Box(modifier = Modifier.grow(1f))
            HeaderLabel(ui.readout, fixed = false)
        },
        viewport = { TextureViewport(document, info, view, ui) { fit() } },
        bottom = if (info.animated) ({ Timeline(document, ui.playing, ui.position, { ui.playing = it }, { ui.position = it }) }) else null,
        bottomTitle = "КАДРЫ",
    )
}

@Composable
private fun TextureViewport(document: TextureDocument, info: com.dimalab.storymodengine.client.editor.assets.TextureInfo, view: TextureView, ui: TextureUi, fit: () -> Unit) {
    val colors = LocalUiTheme.current.colors
    Canvas(
        modifier = Modifier
            .size(UiLength.Percent(100f), UiLength.Percent(100f))
            .cursor(if (ui.eyedropper) UiCursorShape.POINTER else UiCursorShape.GRAB)
            .onPlaced {
                val first = view.width <= 0f
                view.width = it.width
                view.height = it.height
                if (first || view.zoom <= 0f) fit()
            }
            .onWheel { event ->
                val old = view.zoom.coerceAtLeast(0.05f)
                val next = (old * 1.25f.pow(event.scrollAmount)).coerceIn(0.05f, 64f)
                val cx = event.localX - view.width / 2f - view.panX
                val cy = event.localY - view.height / 2f - view.panY
                view.panX -= cx * (next / old - 1f)
                view.panY -= cy * (next / old - 1f)
                view.zoom = next
                true
            }
            .onPress { event ->
                view.lastX = event.x
                view.lastY = event.y
                if (ui.eyedropper && event.button == 0) {
                    view.hoverColor?.let { color ->
                        Minecraft.getInstance().keyboardHandler.clipboard = hex(color)
                        EngineLog.channel("Editor").info("Цвет {} скопирован", hex(color))
                    }
                }
            }
            .cursor(if (ui.eyedropper) UiCursorShape.CROSSHAIR else UiCursorShape.GRAB)
            .onDrag { event ->
                if (!ui.eyedropper || event.button != 0) {
                    view.panX += event.x - view.lastX
                    view.panY += event.y - view.lastY
                }
                view.lastX = event.x
                view.lastY = event.y
            },
    ) {
        drawBackground(this, ui.background)
        val zoom = view.zoom.takeIf { it > 0f } ?: return@Canvas
        val fw = info.frameWidth.toFloat()
        val fh = info.frameHeight.toFloat()
        val drawW = fw * zoom
        val drawH = fh * zoom
        val originX = width / 2f + view.panX - drawW / 2f
        val originY = height / 2f + view.panY - drawH / 2f
        val frame = if (ui.playing) info.frameAt(frameNanos) else info.frameAtPosition(ui.position)
        val column = frame % info.columns
        val row = frame / info.columns
        val u0 = column * info.frameWidth / info.width.toFloat()
        val v0 = row * info.frameHeight / info.height.toFloat()
        val u1 = (column + 1) * info.frameWidth / info.width.toFloat()
        val v1 = (row + 1) * info.frameHeight / info.height.toFloat()
        val source = document.entry.id.toString()
        val range = if (ui.tile) -1..1 else 0..0
        for (ty in range) for (tx in range) {
            imageRegion(source, originX + tx * drawW, originY + ty * drawH, drawW, drawH, u0, v0, u1, v1, ui.channel.tint)
        }
        rect(originX - 1f, originY - 1f, drawW + 2f, drawH + 2f, 0, borderWidth = 1f, borderColor = withAlpha(colors.accent, 0x90))
        if (ui.grid && zoom >= 6f) drawPixelGrid(this, originX, originY, drawW, drawH, zoom, info.frameWidth, info.frameHeight)
        if (hovered) {
            val px = floor((pointerX - originX) / zoom).toInt()
            val py = floor((pointerY - originY) / zoom).toInt()
            if (px in 0 until info.frameWidth && py in 0 until info.frameHeight) {
                view.hoverX = px
                view.hoverY = py
                view.hoverColor = document.pixel(column * info.frameWidth + px, row * info.frameHeight + py)
                if (zoom >= 4f) rect(originX + px * zoom, originY + py * zoom, zoom, zoom, 0, borderWidth = 1f, borderColor = 0xFFFFFFFF.toInt())
                view.hoverColor?.let { color ->
                    val sx = (pointerX + 12f).coerceAtMost(width - 60f)
                    val sy = (pointerY + 12f).coerceAtMost(height - 22f)
                    rect(sx, sy, 56f, 18f, 0xE0101216.toInt(), radius = 3f)
                    rect(sx + 3f, sy + 3f, 12f, 12f, color, radius = 2f, borderWidth = 1f, borderColor = 0x80FFFFFF.toInt())
                    text(hex(color).substring(3), sx + 18f, sy + 5f, 0xFFFFFFFF.toInt(), 7f)
                }
            } else {
                view.hoverX = -1
            }
        } else {
            view.hoverX = -1
        }
        text("${info.width}×${info.height} · кадр ${info.frameWidth}×${info.frameHeight}", 6f, height - 12f, 0xA0FFFFFF.toInt(), 7f)
    }
}

private fun hex(color: Int): String = String.format("#%08X", color)

private fun drawBackground(canvas: UiCanvas, mode: Int) {
    with(canvas) {
        when (mode) {
            1 -> rect(0f, 0f, width, height, 0xFF101216.toInt())
            2 -> rect(0f, 0f, width, height, 0xFFE8EAED.toInt())
            else -> {
                rect(0f, 0f, width, height, 0xFF2A2E35.toInt())
                val cell = 10f
                var y = 0f
                var row = 0
                while (y < height) {
                    var x = if (row % 2 == 0) 0f else cell
                    while (x < width) {
                        rect(x, y, minOf(cell, width - x), minOf(cell, height - y), 0xFF353A42.toInt())
                        x += cell * 2f
                    }
                    y += cell
                    row++
                }
            }
        }
    }
}

private fun drawPixelGrid(canvas: UiCanvas, x: Float, y: Float, w: Float, h: Float, zoom: Float, columns: Int, rows: Int) {
    with(canvas) {
        val color = 0x40FFFFFF
        val startColumn = floor(-x / zoom).toInt().coerceIn(0, columns)
        val endColumn = (floor((width - x) / zoom).toInt() + 1).coerceIn(0, columns)
        for (i in startColumn..endColumn) rect(x + i * zoom, y, 1f, h, color)
        val startRow = floor(-y / zoom).toInt().coerceIn(0, rows)
        val endRow = (floor((height - y) / zoom).toInt() + 1).coerceIn(0, rows)
        for (i in startRow..endRow) rect(x, y + i * zoom, w, 1f, color)
    }
}

@Composable
private fun Timeline(document: TextureDocument, playing: Boolean, position: Int, setPlaying: (Boolean) -> Unit, setPosition: (Int) -> Unit) {
    val colors = LocalUiTheme.current.colors
    val sequence = document.sequence()
    val info = document.previewInfo()
    val editable = document.editable
    var livePosition by remember { mutableStateOf(0) }
    LaunchedEffect(playing, document.revision) {
        while (isActive && playing) {
            val now = withFrameNanos { it }
            val next = info.positionAt(now)
            if (next != livePosition) livePosition = next
        }
    }
    val current = if (playing) livePosition else position.coerceIn(0, sequence.lastIndex)
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(4f).gap(3f)) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            ToolbarButton(if (playing) "pause" else "play", null, if (playing) "Пауза" else "Воспроизвести") {
                if (playing) setPosition(livePosition)
                setPlaying(!playing)
            }
            ToolbarButton("undo", null, "Предыдущий кадр") {
                setPlaying(false)
                setPosition((current - 1 + sequence.size) % sequence.size)
            }
            ToolbarButton("redo", null, "Следующий кадр") {
                setPlaying(false)
                setPosition((current + 1) % sequence.size)
            }
            Box(modifier = Modifier.grow(1f))
            Text("${current + 1}/${sequence.size} · ${String.format(java.util.Locale.ROOT, "%.2f с", sequence.sumOf { it.second } / 20f)}", modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
            if (editable) {
                ToolbarButton("undo", null, "Сдвинуть кадр влево", enabled = current > 0) {
                    document.moveFrame(current, current - 1)
                    setPosition(current - 1)
                }
                ToolbarButton("redo", null, "Сдвинуть кадр вправо", enabled = current < sequence.lastIndex) {
                    document.moveFrame(current, current + 1)
                    setPosition(current + 1)
                }
                ToolbarButton("duplicate", null, "Дублировать кадр") { document.duplicateFrame(current) }
                ToolbarButton("delete", null, "Удалить из последовательности", enabled = sequence.size > 1) { document.removeFrame(current) }
                ToolbarButton("refresh", null, "Все кадры по порядку") { document.resetFrames() }
            }
        }
        val sequencer = rememberSequencerState()
        val starts = ArrayList<Float>(sequence.size)
        var cursor = 0f
        for ((_, ticks) in sequence) {
            starts += cursor
            cursor += ticks.coerceAtLeast(1) / 20f
        }
        val total = cursor.coerceAtLeast(0.05f)
        val track = SeqTrack(
            id = "frames",
            label = "Кадры",
            color = 0xFF8FB8FF.toInt(),
            spans = sequence.mapIndexed { index, (frameIndex, ticks) ->
                SeqSpan(starts[index], starts[index] + ticks.coerceAtLeast(1) / 20f, frameIndex.toString())
            },
            keys = starts.map { SeqKeyframe(it, 0f, SeqInterp.CONSTANT) },
        )
        Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Px(74f))) {
            Sequencer(
                groups = listOf(SeqGroup("frames", "Кадры", listOf(track), 0xFF8FB8FF.toInt())),
                duration = total,
                time = starts.getOrElse(current) { 0f },
                state = sequencer,
                headerWidth = 72f,
                playback = SequencerPlayback(
                    playing = playing,
                    onPlayPause = {
                        if (playing) setPosition(livePosition)
                        setPlaying(!playing)
                    },
                    onStep = { direction ->
                        setPlaying(false)
                        setPosition((current + direction + sequence.size) % sequence.size)
                    },
                ),
                onSeek = { value ->
                    setPlaying(false)
                    setPosition(starts.indexOfLast { it <= value }.coerceAtLeast(0))
                },
            )
        }
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).padding(0f, 0f, 0f, 3f).scrollable(vertical = false, horizontal = true)) {
            sequence.forEachIndexed { index, (frameIndex, time) ->
                val selected = index == current
                Column(
                    modifier = Modifier
                        .width(UiLength.Px(40f))
                        .padding(2f)
                        .gap(1f)
                        .borderRadius(3f)
                        .background(if (selected) withAlpha(colors.accent, 0x70) else withAlpha(0xFF000000.toInt(), 0x30))
                        .cursor(UiCursorShape.POINTER)
                        .hovered { background(if (selected) withAlpha(colors.accent, 0x90) else colors.surfaceHover) }
                        .onClick {
                            setPlaying(false)
                            setPosition(index)
                        },
                ) {
                    Canvas(modifier = Modifier.size(UiLength.Px(36f), UiLength.Px(28f))) {
                        val column = frameIndex % info.columns
                        val row = frameIndex / info.columns
                        val aspect = info.frameWidth / info.frameHeight.toFloat()
                        val h = minOf(height, width / aspect)
                        val w = h * aspect
                        imageRegion(
                            document.entry.id.toString(), (width - w) / 2f, (height - h) / 2f, w, h,
                            column * info.frameWidth / info.width.toFloat(), row * info.frameHeight / info.height.toFloat(),
                            (column + 1) * info.frameWidth / info.width.toFloat(), (row + 1) * info.frameHeight / info.height.toFloat(),
                        )
                    }
                    Text("#$frameIndex", modifier = Modifier.textStyle(UiTextRole.CAPTION).textWrap(false).foreground(colors.textMuted))
                    if (editable) {
                        NumberInput(time.toDouble(), 0, true, Modifier.width(UiLength.Percent(100f))) { value ->
                            document.setFrameTimeAt(index, value.toInt().takeIf { it != document.frameTime })
                        }
                    } else {
                        Text("${time}т", modifier = Modifier.textStyle(UiTextRole.CAPTION).textWrap(false))
                    }
                }
            }
        }
    }
}
