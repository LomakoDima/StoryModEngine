package com.dimalab.storymodengine.client.editor.assetedit.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.editor.assetedit.AssetEditorParts
import com.dimalab.storymodengine.client.editor.assetedit.BigToolButton
import com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments
import com.dimalab.storymodengine.client.editor.assetedit.EmptyHint
import com.dimalab.storymodengine.client.editor.assetedit.HeaderLabel
import com.dimalab.storymodengine.client.editor.assetedit.HeaderToggle
import com.dimalab.storymodengine.client.editor.assetedit.OverlayText
import com.dimalab.storymodengine.client.editor.assetedit.ToolbarButton
import com.dimalab.storymodengine.client.editor.assetedit.anim.ClipEditSession
import com.dimalab.storymodengine.client.editor.assetedit.docs.ModelDocument
import com.dimalab.storymodengine.client.editor.assetedit.viewport3d.ModelScene
import com.dimalab.storymodengine.client.editor.assetedit.viewport3d.ViewPreset
import com.dimalab.storymodengine.client.editor.viewport.EditorViewport
import com.dimalab.storymodengine.client.editor.viewport.PropPlacement
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Canvas
import com.dimalab.storymodengine.client.ui.Checkbox
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Dropdown
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.shrink
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.SegmentedControl
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TreeView
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.focusable
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.inputTransparent
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.onDrag
import com.dimalab.storymodengine.client.ui.onKeyInput
import com.dimalab.storymodengine.client.ui.onPlaced
import com.dimalab.storymodengine.client.ui.onPress
import com.dimalab.storymodengine.client.ui.onWheel
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.rememberTreeState
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.common.model.AlphaMode
import com.dimalab.storymodengine.common.model.ModelNode
import com.dimalab.storymodengine.common.model.physics.ModelPhysics
import kotlinx.coroutines.isActive
import net.minecraft.client.Minecraft
import org.lwjgl.glfw.GLFW
import java.util.Locale

private class DragState {
    var lastX = 0f
    var lastY = 0f
    var button = 0
}

private class ModelUi {
    var clip by mutableStateOf<String?>(null)
    var playing by mutableStateOf(true)
    var loop by mutableStateOf(true)
    var speed by mutableStateOf(1f)
    var time by mutableStateOf(0f)
    var duration by mutableStateOf(0f)
    var preset by mutableStateOf(ViewPreset.PERSPECTIVE)
    var grid by mutableStateOf(true)
    var axes by mutableStateOf(true)
    var bounds by mutableStateOf(false)
    var turntable by mutableStateOf(false)
    var tab by mutableStateOf(0)
    var selectedNode by mutableStateOf<Int?>(null)
    var editing by mutableStateOf<ClipEditSession?>(null)
}

@Composable
fun rememberModelParts(document: ModelDocument): AssetEditorParts {
    val name = document.modelName
    val definition = remember(document, document.revision) { document.definition() }
    if (name == null || definition == null) {
        return AssetEditorParts(viewport = { EmptyHint(if (name == null) "Файл вне storymodengine/models — предпросмотр недоступен" else "Модель не загружена") })
    }
    val scene = remember(definition) { ModelScene(definition, ModelPhysics.bounds(name)) }
    DisposableEffect(scene) {
        onDispose { scene.dispose() }
    }
    val ui = remember(document) { ModelUi().also { it.clip = definition.animations().firstOrNull()?.name() } }
    LaunchedEffect(scene) {
        var lastSent = !ui.playing
        while (isActive) {
            withFrameNanos { }
            scene.control.clip = ui.clip
            scene.control.loop = ui.loop
            scene.control.speed = ui.speed
            if (ui.playing != lastSent) {
                scene.control.playing = ui.playing
                lastSent = ui.playing
            } else if (ui.playing && !scene.control.playing) {
                ui.playing = false
                lastSent = false
            }
            scene.showGrid = ui.grid
            scene.showAxes = ui.axes
            scene.showBounds = ui.bounds
            scene.turntable = ui.turntable
            if (scene.control.time() != ui.time) ui.time = scene.control.time()
            if (scene.control.duration() != ui.duration) ui.duration = scene.control.duration()
        }
    }
    val clips = definition.animations()
    val materials = remember(document, document.revision) { document.materials() }
    return AssetEditorParts(
        actions = {
            BigToolButton("add_prop", "В мир", "Разместить во вьюпорте уровня") {
                EditorDocuments.showLevel()
                PropPlacement.begin(name)
            }
            BigToolButton("focus", "Вписать", "Вписать модель в кадр (F)") { scene.camera.frame(scene.bounds) }
            BigToolButton("rotate", "Турнтейбл", "Камера вращается вокруг модели", active = ui.turntable) { ui.turntable = !ui.turntable }
        },
        header = {
            Dropdown(ViewPreset.values().toList(), ui.preset, {
                ui.preset = it
                scene.camera.apply(it)
            }, label = { it.title }, modifier = Modifier.width(UiLength.Px(96f)))
            HeaderToggle("Сетка", ui.grid, "grid_snap") { ui.grid = !ui.grid }
            HeaderToggle("Оси", ui.axes, "move") { ui.axes = !ui.axes }
            HeaderToggle("Габариты", ui.bounds, "scale") { ui.bounds = !ui.bounds }
            Box(modifier = Modifier.grow(1f))
            HeaderLabel(formatGrid(scene.gridStep()).let { "Сетка: $it" })
        },
        viewport = { ModelViewport(scene, ui, definition.allNodes().size, materials.size) },
        left = { ModelOutline(document, ui, materials) },
        leftTitle = "СТРУКТУРА",
        bottom = if (clips.isEmpty()) null else ({
            val session = ui.editing
            if (session != null) ClipEditorBar(scene, ui, session) else AnimationBar(scene, ui, definition, clips.map { it.name() })
        }),
        bottomTitle = "АНИМАЦИЯ",
    )
}

@Composable
private fun ModelViewport(scene: ModelScene, ui: ModelUi, nodes: Int, materials: Int) {
    val drag = remember { DragState() }
    var fps by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (isActive) {
            val now = withFrameNanos { it }
            if (now - last > 500_000_000L) {
                last = now
                fps = Minecraft.getInstance().fps
            }
        }
    }
    Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
        Canvas(
            modifier = Modifier
                .size(UiLength.Percent(100f), UiLength.Percent(100f))
                .focusable()
                .cursor(UiCursorShape.RESIZE_ALL)
                .onPress { event ->
                    drag.lastX = event.x
                    drag.lastY = event.y
                    drag.button = event.button
                    if (event.clickCount >= 2 && event.button == 0) scene.camera.frame(scene.bounds)
                }
                .onDrag { event ->
                    val dx = event.x - drag.lastX
                    val dy = event.y - drag.lastY
                    drag.lastX = event.x
                    drag.lastY = event.y
                    if (drag.button == 0) {
                        scene.camera.orbit(dx, dy)
                        ui.turntable = false
                    } else {
                        scene.camera.pan(dx, dy)
                    }
                }
                .onWheel { event ->
                    scene.camera.zoom(event.scrollAmount)
                    true
                }
                .onKeyInput { event ->
                    if (event.key == GLFW.GLFW_KEY_F) {
                        scene.camera.frame(scene.bounds)
                        true
                    } else false
                },
        ) {
            rect(0f, 0f, width, height, 0xFF1D2129.toInt(), gradientTo = 0xFF101217.toInt(), gradientAngle = 90f)
            scene3D { w, h -> scene.render(w, h) }
            val size = 26f
            val cx = width - size - 8f
            val cy = height - size - 8f
            circle(cx, cy, size, 0x40000000)
            for ((x, y, color) in scene.axisScreen()) {
                line(cx, cy, cx + x * size * 0.8f, cy + y * size * 0.8f, 1.5f, color)
                circle(cx + x * size * 0.8f, cy + y * size * 0.8f, 2.5f, color)
            }
        }
        OverlayText(
            listOf(
                ui.preset.title,
                "Треугольников: ${scene.triangles}",
                "Узлов: $nodes · материалов: $materials",
                "Камера: ${String.format(Locale.ROOT, "%.2f", scene.camera.distance)} бл. · $fps FPS",
            ),
        )
        OverlayText(listOf("ЛКМ — орбита · ПКМ/СКМ — сдвиг · колесо — зум · F — вписать"), bottom = true)
    }
}

private fun formatGrid(step: Float): String = when {
    step < 1f -> "1/${(1f / step).toInt()} бл."
    else -> "${step.toInt()} бл."
}

@Composable
private fun ModelOutline(document: ModelDocument, ui: ModelUi, materials: List<com.dimalab.storymodengine.common.model.MaterialData>) {
    val colors = LocalUiTheme.current.colors
    val definition = document.definition() ?: return
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(3f).gap(3f)) {
        SegmentedControl(listOf("Узлы", "Материалы", "Клипы"), ui.tab, { ui.tab = it }, segmentWidth = 58f)
        Box(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f)) {
            when (ui.tab) {
                0 -> {
                    val treeState = rememberTreeState()
                    TreeView(
                        roots = definition.roots(),
                        children = { node: ModelNode -> node.children().takeIf { it.isNotEmpty() } },
                        key = { it.index() },
                        selectedKey = ui.selectedNode,
                        onSelect = { ui.selectedNode = it.index() },
                        state = treeState,
                        modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)),
                    ) { node, _ ->
                        Row(modifier = Modifier.grow(1f).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                            Icon(if (node.mesh() != null) "model" else "objects", 8f, if (node.mesh() != null) 0xFF6BD68A.toInt() else colors.textMuted)
                            Text(node.name().ifEmpty { "#${node.index()}" }, modifier = Modifier.grow(1f).textStyle(UiTextRole.BODY).textOverflow(UiTextOverflow.ELLIPSIS))
                            if (node.skin() != null) Badge("skin", 0xFFB58AF0.toInt())
                        }
                    }
                }
                1 -> Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).gap(2f).scrollable()) {
                    if (materials.isEmpty()) Text("Нет материалов", modifier = Modifier.textStyle(UiTextRole.BODY).foreground(colors.textMuted))
                    materials.forEachIndexed { index, material ->
                        Column(modifier = Modifier.width(UiLength.Percent(100f)).padding(3f).gap(2f).borderRadius(3f).background(withAlpha(0xFF000000.toInt(), 0x30))) {
                            Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                                Box(modifier = Modifier.size(UiLength.Px(12f), UiLength.Px(12f)).borderRadius(2f).background(argb(material.baseColorFactor())).border(1f, withAlpha(colors.border, 0xA0), 2f))
                                Text("$index · ${material.name() ?: "без имени"}", modifier = Modifier.grow(1f).textStyle(UiTextRole.BODY).textOverflow(UiTextOverflow.ELLIPSIS))
                            }
                            Row(modifier = Modifier.gap(2f)) {
                                if (material.hasTexture()) Badge("цвет", 0xFF8FB8FF.toInt())
                                if (material.normal() != null) Badge("нормали", 0xFF8FB8FF.toInt())
                                if (material.metallicRoughness() != null) Badge("MR", 0xFFF0B84A.toInt())
                                if (material.emissive() != null) Badge("свечение", 0xFFF08A5A.toInt())
                                Badge(material.alphaMode().name.lowercase(Locale.ROOT), colors.textMuted)
                            }
                        }
                    }
                }
                else -> Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).gap(1f).scrollable()) {
                    val clips = definition.animations()
                    if (clips.isEmpty()) Text("Нет анимаций", modifier = Modifier.textStyle(UiTextRole.BODY).foreground(colors.textMuted))
                    for (clip in clips) {
                        val active = ui.clip == clip.name()
                        Row(
                            modifier = Modifier
                                .width(UiLength.Percent(100f))
                                .padding(3f, 2f)
                                .gap(4f)
                                .alignItems(UiAlign.START, UiAlign.CENTER)
                                .borderRadius(3f)
                                .background(if (active) withAlpha(colors.accent, 0x60) else 0)
                                .cursor(UiCursorShape.POINTER)
                                .hovered { background(if (active) withAlpha(colors.accent, 0x80) else colors.surfaceHover) }
                                .onClick {
                                    ui.clip = clip.name()
                                    ui.playing = true
                                },
                        ) {
                            Icon("play", 7f, if (active) colors.text else colors.textMuted)
                            Text(clip.name(), modifier = Modifier.grow(1f).textStyle(UiTextRole.BODY).textOverflow(UiTextOverflow.ELLIPSIS))
                            Text(String.format(Locale.ROOT, "%.2f с", clip.duration()), modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnimationBar(scene: ModelScene, ui: ModelUi, definition: com.dimalab.storymodengine.common.model.ModelDefinition, clips: List<String>) {
    val colors = LocalUiTheme.current.colors
    val drag = remember { DragState() }
    var barWidth by remember { mutableStateOf(1f) }
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(4f).gap(4f)) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            ToolbarButton("stop", null, "В начало") {
                ui.playing = false
                scene.control.seek(0f)
            }
            ToolbarButton(if (ui.playing) "pause" else "play", null, if (ui.playing) "Пауза" else "Воспроизвести", enabled = ui.clip != null) {
                if (!ui.playing && ui.duration > 0f && ui.time >= ui.duration - 0.001f) scene.control.seek(0f)
                ui.playing = !ui.playing
            }
            Dropdown(listOf<String?>(null) + clips, ui.clip, {
                ui.clip = it
                ui.playing = true
            }, label = { it ?: "Без клипа" }, modifier = Modifier.width(UiLength.Px(150f)))
            Checkbox(ui.loop, { ui.loop = it }, label = "Цикл", modifier = Modifier.shrink(false))
            val source = ui.clip?.let { ClipEditSession.sourceOf(definition, it) }
            Text(
                if (ui.clip == null) "" else source?.let { "библиотека ${it.path}" } ?: "клип модели",
                modifier = Modifier.shrink(false).textWrap(false).foreground(colors.textMuted),
            )
            if (source != null) {
                ToolbarButton("sequencer", "Редактировать", "Открыть клип в секвенсоре: ключи костей, кривые, сохранение в «SME Project»") {
                    ui.playing = false
                    ui.editing = ClipEditSession(definition, source, ui.clip!!)
                }
            }
            Dropdown(SPEEDS, ui.speed, { ui.speed = it }, label = { "×" + formatSpeed(it) }, modifier = Modifier.width(UiLength.Px(54f)))
            Box(modifier = Modifier.grow(1f))
            Text(String.format(Locale.ROOT, "%.2f / %.2f с", ui.time, ui.duration), modifier = Modifier.shrink(false).textWrap(false).foreground(colors.text))
        }
        Canvas(
            modifier = Modifier
                .width(UiLength.Percent(100f))
                .grow(1f)
                .cursor(UiCursorShape.POINTER)
                .onPlaced { barWidth = it.width.coerceAtLeast(1f) }
                .onPress { event ->
                    drag.lastX = event.localX
                    if (ui.duration > 0f) {
                        ui.playing = false
                        scene.control.seek((event.localX / barWidth).coerceIn(0f, 1f) * ui.duration)
                    }
                }
                .onDrag { event ->
                    if (ui.duration > 0f) scene.control.seek((event.localX / barWidth).coerceIn(0f, 1f) * ui.duration)
                },
        ) {
            rect(0f, 0f, width, height, 0xFF121418.toInt(), radius = 3f)
            val duration = ui.duration
            if (duration <= 0f) {
                text("Выберите клип", 6f, height / 2f - 4f, colors.textMuted, 8f)
                return@Canvas
            }
            val step = when {
                duration > 20f -> 5f
                duration > 6f -> 1f
                duration > 2f -> 0.5f
                else -> 0.1f
            }
            var t = 0f
            var index = 0
            while (t <= duration + 0.0001f) {
                val x = t / duration * width
                val major = index % 5 == 0
                rect(x, 0f, 1f, if (major) 10f else 5f, if (major) 0x80FFFFFF.toInt() else 0x40FFFFFF)
                if (major) text(String.format(Locale.ROOT, "%.1f", t), x + 2f, 2f, 0x90FFFFFF.toInt(), 6f)
                t += step
                index++
            }
            rect(0f, height * 0.45f, width, height * 0.4f, withAlpha(colors.accent, 0x30), radius = 3f)
            text(ui.clip ?: "", 6f, height * 0.45f + 3f, colors.text, 8f)
            val x = (ui.time / duration).coerceIn(0f, 1f) * width
            rect(x - 0.75f, 0f, 1.5f, height, 0xFFF0B84A.toInt())
            rect(x - 4f, 0f, 8f, 6f, 0xFFF0B84A.toInt(), radius = 2f)
        }
    }
}

@Composable
private fun ClipEditorBar(scene: ModelScene, ui: ModelUi, session: ClipEditSession) {
    val colors = LocalUiTheme.current.colors
    var playing by remember(session) { mutableStateOf(false) }
    LaunchedEffect(session) {
        var last = 0L
        while (isActive) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1_000_000_000f).coerceAtMost(0.1f)
                last = now
                if (playing) {
                    val end = session.timeline.workAreaEnd
                    var t = session.timeline.currentTime + dt
                    if (t >= end) {
                        if (session.loop && end > 0f) {
                            t %= end
                        } else {
                            t = end
                            playing = false
                        }
                    }
                    session.timeline.followPlayhead(t)
                }
                scene.editingClip = session.baked
                scene.editTime = session.timeline.currentTime
            }
        }
    }
    DisposableEffect(session) {
        onDispose { scene.editingClip = null }
    }
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(4f).gap(4f)) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(6f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Text(
                "${session.clipName} · ${session.library.path}" + if (session.dirty) " ●" else "",
                modifier = Modifier.shrink(false).textWrap(false).foreground(colors.text),
            )
            Text("Длительность, с", modifier = Modifier.shrink(false).textWrap(false).foreground(colors.textMuted))
            com.dimalab.storymodengine.client.ui.NumberField(
                session.timeline.workAreaEnd.toDouble(), { session.setDuration(it.toFloat()) },
                min = 0.05, max = 60.0, step = 0.05, decimals = 2, modifier = Modifier.width(UiLength.Px(56f)),
            )
            Checkbox(session.loop, { session.setLooping(it) }, label = "Цикл", modifier = Modifier.shrink(false))
            val present = session.timeline.groups.map { it.id }.toSet()
            Dropdown(listOf<String?>(null) + session.bones.filter { it !in present }, null, { bone ->
                if (bone != null) session.addBone(bone)
            }, label = { it ?: "Добавить кость…" }, modifier = Modifier.width(UiLength.Px(130f)))
            ToolbarButton("duplicate", "Копия", "Дублировать клип под новым именем и редактировать копию") {
                session.duplicate(uniqueName(session))
            }
            Box(modifier = Modifier.grow(1f))
            ToolbarButton("check", "Сохранить", "Записать библиотеку в «SME Project»; игроки и NPC подхватят клип сразу", enabled = session.dirty, primary = true) {
                session.save()
            }
            ToolbarButton("close", "Закрыть", "Вернуться к просмотру клипов") {
                ui.editing = null
            }
        }
        Box(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f)) {
            com.dimalab.storymodengine.client.ui.Sequencer(
                controller = session.timeline,
                playback = com.dimalab.storymodengine.client.ui.SequencerPlayback(
                    playing = playing,
                    onPlayPause = {
                        if (!playing && session.timeline.currentTime >= session.timeline.workAreaEnd - 0.001f) session.timeline.followPlayhead(0f)
                        playing = !playing
                    },
                    onStep = { direction -> session.timeline.seek(session.timeline.currentTime + direction / 30f) },
                    onRestart = { session.timeline.followPlayhead(0f) },
                ),
            )
        }
    }
}

private fun uniqueName(session: ClipEditSession): String {
    val base = session.clipName.substringBefore("_copy")
    return base + "_copy" + (System.currentTimeMillis() % 10000)
}

private val SPEEDS = listOf(0.1f, 0.25f, 0.5f, 1f, 1.5f, 2f)

private fun formatSpeed(value: Float): String = if (value == value.toInt().toFloat()) value.toInt().toString() else value.toString()

@Composable
private fun Badge(text: String, color: Int) {
    Box(modifier = Modifier.padding(2f, 0f).borderRadius(2f).background(withAlpha(color, 0x40))) {
        Text(text, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(color))
    }
}

private fun argb(factor: FloatArray?): Int {
    if (factor == null || factor.size < 3) return 0xFFFFFFFF.toInt()
    fun channel(value: Float) = (value.coerceIn(0f, 1f) * 255f).toInt()
    val alpha = if (factor.size > 3) channel(factor[3]) else 255
    return (alpha shl 24) or (channel(factor[0]) shl 16) or (channel(factor[1]) shl 8) or channel(factor[2])
}
