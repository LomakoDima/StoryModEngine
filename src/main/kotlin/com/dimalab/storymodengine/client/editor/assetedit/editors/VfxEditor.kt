package com.dimalab.storymodengine.client.editor.assetedit.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.EditorSelection
import com.dimalab.storymodengine.client.editor.assetedit.AssetEditorParts
import com.dimalab.storymodengine.client.editor.assetedit.BigToolButton
import com.dimalab.storymodengine.client.editor.assetedit.CommitTextField
import com.dimalab.storymodengine.client.editor.assetedit.EmptyHint
import com.dimalab.storymodengine.client.editor.assetedit.HeaderLabel
import com.dimalab.storymodengine.client.editor.assetedit.HeaderToggle
import com.dimalab.storymodengine.client.editor.assetedit.NumberInput
import com.dimalab.storymodengine.client.editor.assetedit.OverlayText
import com.dimalab.storymodengine.client.editor.assetedit.docs.VfxDocument
import com.dimalab.storymodengine.client.editor.assetedit.viewport3d.OrbitCamera
import com.dimalab.storymodengine.client.editor.assetedit.viewport3d.ViewPreset
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxField
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxFieldSchema
import com.dimalab.storymodengine.client.editor.gizmo.GizmoEditMode
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxGizmo
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxGizmoTargets
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxGizmoView
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxTree
import com.dimalab.storymodengine.client.vfx.preview.VfxPreview
import com.dimalab.storymodengine.client.vfx.preview.VfxPreviewRenderer
import com.dimalab.storymodengine.client.vfx.preview.VfxPreviewScene
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Canvas
import com.dimalab.storymodengine.client.ui.Checkbox
import com.dimalab.storymodengine.client.ui.CollapsibleSection
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.ContextMenu
import com.dimalab.storymodengine.client.ui.Dropdown
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.SegmentedControl
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiPoint
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.focusable
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.menu
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.onDrag
import com.dimalab.storymodengine.client.ui.onKeyInput
import com.dimalab.storymodengine.client.ui.onPress
import com.dimalab.storymodengine.client.ui.onPlaced
import com.dimalab.storymodengine.client.ui.onRelease
import com.dimalab.storymodengine.client.ui.onHover
import com.dimalab.storymodengine.client.ui.onHoverChange
import com.dimalab.storymodengine.client.ui.onWheel
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.shrink
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.width
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import net.minecraft.client.Minecraft
import org.lwjgl.glfw.GLFW
import java.util.Locale

class VfxEditorState(document: com.dimalab.storymodengine.client.editor.assetedit.docs.VfxDocument) {
    val scene = VfxPreviewScene()
    val camera = OrbitCamera()
    val session = com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxSession(document)
    var selectedEmitter by mutableStateOf(0)
    var selectedNode by mutableStateOf<String?>(null)
    var selectedObject by mutableStateOf("")
    val gizmo = com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxGizmoSettings()
    val gizmoDriver = VfxGizmo(gizmo)
    var gizmoRevision by mutableStateOf(0)
    var gizmoDrag: com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxGizmoDrag? = null
    var gizmoHover: com.dimalab.storymodengine.client.editor.gizmo.GizmoHandleId? = null
    var gizmoView: VfxGizmoView? = null
    var viewportWidth = 0f
    var viewportHeight = 0f
    var bottomTab by mutableStateOf(0)
    var curveOwner by mutableStateOf<JsonObject?>(null)
    var curveKey by mutableStateOf("")
    var curveIsGradient by mutableStateOf(false)
    var inWorld by mutableStateOf(false)
    var lastCompile = -1
    var expanded = HashMap<String, Boolean>()

    fun sync(document: com.dimalab.storymodengine.client.editor.assetedit.docs.VfxDocument) {
        VfxPreview.activate(scene)
        VfxPreview.inWorld = inWorld
        if (scene.compiled !== document.compiled || lastCompile != document.compileRevision) {
            lastCompile = document.compileRevision
            scene.setEffect(document.compiled)
            camera.distance = camera.distance.coerceAtLeast(3f)
        }
    }

    fun sectionExpanded(id: String, default: Boolean = true): Boolean = expanded[id] ?: default

    fun toggleSection(id: String, default: Boolean = true) {
        expanded[id] = !sectionExpanded(id, default)
    }
}

@Composable
fun rememberVfxParts(document: VfxDocument): AssetEditorParts {
    val state = remember(document) { VfxEditorState(document) }
    state.sync(document)
    DisposableEffect(state) {
        onDispose {
            VfxPreview.release(state.scene)
            state.scene.dispose()
        }
    }
    return AssetEditorParts(
        viewport = { VfxViewport(document, state) },
        actions = { VfxToolbar(document, state) },
        header = { VfxViewportHeader(state) },
        left = { VfxSceneTree(document, state) },
        leftTitle = "Сцена",
        details = { VfxNodeInspector(document, state) },
        bottom = { VfxTimelineHost(document, state) },
        bottomTitle = "Таймлайн",
    )
}

@Composable
private fun VfxToolbar(document: VfxDocument, state: VfxEditorState) {
    val scene = state.scene
    BigToolButton(if (scene.playing) "pause" else "play", if (scene.playing) "Пауза" else "Играть", "Пробел") {
        scene.playing = !scene.playing
    }
    BigToolButton("refresh", "Заново", "Перезапустить с тем же зерном") { scene.restart(false) }
    BigToolButton("redo", "Кадр", "Один шаг симуляции") { scene.stepOnce() }
    BigToolButton("select", "Зерно", "Новое случайное зерно") { scene.restart(true) }
    BigToolButton("camera", if (state.inWorld) "В мире" else "Изолировано", "Где показывать эффект", active = state.inWorld) {
        state.inWorld = !state.inWorld
        VfxPreview.inWorld = state.inWorld
        if (state.inWorld) placeInWorld(scene) else scene.moveTo(0.0, 0.0, 0.0)
    }
    if (state.inWorld) {
        BigToolButton("focus", "Сюда", "Переместить превью к камере") { placeInWorld(scene) }
    }
    BigToolButton("add_prop", "Эмиттер", "Добавить эмиттер") { addEmitter(document, state) }
}

@Composable
private fun VfxViewportHeader(state: VfxEditorState) {
    val scene = state.scene
    @Suppress("UNUSED_VARIABLE") val gizmoRevision = state.gizmoRevision
    HeaderLabel("Скорость")
    Dropdown(
        options = listOf(0.1f, 0.25f, 0.5f, 1f, 2f),
        selected = scene.speed,
        onSelect = { scene.speed = it },
        label = { "${formatSpeed(it)}×" },
        modifier = Modifier.width(UiLength.Px(56f)),
    )
    HeaderToggle("Цикл", scene.loop) { scene.loop = !scene.loop }
    HeaderToggle("Сетка", VfxPreviewRenderer.showGrid) { VfxPreviewRenderer.showGrid = !VfxPreviewRenderer.showGrid }
    HeaderToggle("Оси", VfxPreviewRenderer.showAxes) { VfxPreviewRenderer.showAxes = !VfxPreviewRenderer.showAxes }
    HeaderToggle("Габариты", VfxPreviewRenderer.showBounds) { VfxPreviewRenderer.showBounds = !VfxPreviewRenderer.showBounds }
    HeaderLabel("Гизмо")
    for (mode in com.dimalab.storymodengine.client.editor.gizmo.GizmoEditMode.values()) {
        HeaderToggle(VfxGizmo.title(mode), mode in state.gizmo.modes) {
            state.gizmo.toggle(mode)
            state.gizmoRevision++
        }
    }
    HeaderToggle("Каркас", state.gizmo.wireframe) {
        state.gizmo.wireframe = !state.gizmo.wireframe
        state.gizmoRevision++
    }
    HeaderToggle("Привязка", state.gizmo.enabled) {
        state.gizmo.enabled = !state.gizmo.enabled
        state.gizmoRevision++
    }
    if (state.gizmo.enabled) {
        HeaderLabel("Шаг")
        Box(modifier = Modifier.width(UiLength.Px(48f))) {
            NumberInput(state.gizmo.translation, 3, true) { next ->
                state.gizmo.translation = next.coerceIn(0.001, 64.0)
                state.gizmoRevision++
            }
        }
        Box(modifier = Modifier.width(UiLength.Px(48f))) {
            NumberInput(state.gizmo.rotation, 2, true) { next ->
                state.gizmo.rotation = next.coerceIn(0.1, 180.0)
                state.gizmoRevision++
            }
        }
        Box(modifier = Modifier.width(UiLength.Px(48f))) {
            NumberInput(state.gizmo.scale, 3, true) { next ->
                state.gizmo.scale = next.coerceIn(0.001, 10.0)
                state.gizmoRevision++
            }
        }
    }
    HeaderLabel("Вид")
    Dropdown(
        options = ViewPreset.values().toList(),
        selected = ViewPreset.PERSPECTIVE,
        onSelect = { state.camera.apply(it) },
        label = { it.title },
        modifier = Modifier.width(UiLength.Px(84f)),
    )
}

@Composable
private fun VfxViewport(document: VfxDocument, state: VfxEditorState) {
    val colors = LocalUiTheme.current.colors
    val scene = state.scene
    var lastX by remember { mutableStateOf(0f) }
    var lastY by remember { mutableStateOf(0f) }
    var button by remember { mutableStateOf(0) }
    Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
        Canvas(
            modifier = Modifier
                .size(UiLength.Percent(100f), UiLength.Percent(100f))
                .focusable()
                .cursor(UiCursorShape.RESIZE_ALL)
                .onPlaced { rect ->
                    state.viewportWidth = rect.width
                    state.viewportHeight = rect.height
                }
                .onPress { event ->
                    lastX = event.x
                    lastY = event.y
                    button = event.button
                    state.gizmoDrag = null
                    val view = state.gizmoView
                    if (event.button == 0 && view != null) {
                        val picked = state.gizmoDriver.pick(view, event.localX, event.localY)
                        if (picked != null) {
                            state.gizmoDrag = state.gizmoDriver.begin(view, picked, event.localX, event.localY)
                        }
                    }
                    if (event.clickCount >= 2 && event.button == 0 && state.gizmoDrag == null) frameCamera(state)
                }
                .onDrag { event ->
                    val dx = event.x - lastX
                    val dy = event.y - lastY
                    lastX = event.x
                    lastY = event.y
                    val session = state.gizmoDrag
                    val active = state.gizmoView
                    if (session != null && active != null) {
                        val changed = state.gizmoDriver.update(active, session, event.localX, event.localY, event.modifiers)
                        if (changed) {
                            if (session.scalar == null) liveTransform(document, active) else document.editedLive()
                        }
                        return@onDrag
                    }
                    if (button == 0) state.camera.orbit(dx, dy) else state.camera.pan(dx, dy)
                }
                .onRelease {
                    if (state.gizmoDrag != null) {
                        state.gizmoDrag = null
                        document.edited()
                    }
                }
                .onHover { event ->
                    val view = state.gizmoView
                    if (state.gizmoDrag == null && view != null) {
                        state.gizmoHover = state.gizmoDriver.pick(view, event.localX, event.localY)
                    }
                }
                .onHoverChange { inside -> if (!inside) state.gizmoHover = null }
                .onWheel { event ->
                    state.camera.zoom(event.scrollAmount)
                    true
                }
                .onKeyInput { event ->
                    when (event.key) {
                        GLFW.GLFW_KEY_F -> {
                            frameCamera(state)
                            true
                        }
                        GLFW.GLFW_KEY_SPACE -> {
                            scene.playing = !scene.playing
                            true
                        }
                        GLFW.GLFW_KEY_W -> {
                            state.gizmo.toggle(GizmoEditMode.TRANSLATE)
                            state.gizmoRevision++
                            true
                        }
                        GLFW.GLFW_KEY_E -> {
                            state.gizmo.toggle(GizmoEditMode.ROTATE)
                            state.gizmoRevision++
                            true
                        }
                        GLFW.GLFW_KEY_R -> {
                            state.gizmo.toggle(GizmoEditMode.SCALE)
                            state.gizmoRevision++
                            true
                        }
                        else -> false
                    }
                },
        ) {
            rect(0f, 0f, width, height, 0xFF15181D.toInt(), gradientTo = 0xFF0C0E12.toInt(), gradientAngle = 90f)
            state.sync(document)
            if (state.inWorld) {
                state.gizmoView = null
            } else {
                scene3D { w, h -> com.dimalab.storymodengine.client.vfx.preview.VfxPostFxPreview.render(state.scene, state.camera, w, h) }
                val target = VfxGizmoTargets.resolve(document.root, document.compiled, state.selectedObject, state.selectedNode)
                val view = state.gizmoDriver.build(state.scene, state.camera, target, width, height)
                state.gizmoView = view
                state.gizmoDriver.draw(this, view, state.gizmoDrag, state.gizmoHover)
            }
        }
        if (state.inWorld) {
            EmptyHint("Эффект играет в мире у выбранного актёра — сверните панели или нажмите «Изолировано»")
        }
        OverlayText(
            listOf(
                "Частиц: ${scene.particleCount} · пик ${scene.peakParticles}",
                "Симуляция: ${format(scene.simulationMillis)} мс/шаг",
                "Время: ${format(scene.time)} с из ${format(scene.duration)}",
                document.compileError?.let { "Ошибка: $it" } ?: "",
            ).filter { it.isNotEmpty() },
        )
        OverlayText(
            listOf(
                "ЛКМ — орбита · ПКМ — сдвиг · колесо — зум · F — вписать · Пробел — пауза",
                "W/E/R — гизмо · Shift — точно · Ctrl — привязка",
            ),
            bottom = true,
        )
    }
}

@Composable
private fun VfxEmitterList(document: VfxDocument, state: VfxEditorState) {
    val colors = LocalUiTheme.current.colors
    val emitters = VfxTree.emitterList(document.root)
    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(2f)) {
        if (emitters.isEmpty()) {
            Text("Нет эмиттеров", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
        }
        for ((index, emitter) in emitters.withIndex()) {
            val name = VfxTree.name(emitter)
            val selected = index == state.selectedEmitter
            val stats = state.scene.emitterStats.getOrNull(index)
            var at by remember(name, index) { mutableStateOf<UiPoint?>(null) }
            Row(
                modifier = Modifier
                    .width(UiLength.Percent(100f))
                    .padding(3f, 2f)
                    .gap(3f)
                    .alignItems(UiAlign.START, UiAlign.CENTER)
                    .background(if (selected) colors.surfaceHover else 0)
                    .border(1f, if (selected) colors.accent else 0, 3f)
                    .cursor(UiCursorShape.POINTER)
                    .hovered { background(colors.surfaceHover) }
                    .onClick { state.selectedEmitter = index }
                    .onPress { event -> if (event.button == 1) at = UiPoint(event.x, event.y) },
            ) {
                ToggleIcon(if (document.mutedEmitters.contains(name)) "eye_off" else "eye", document.mutedEmitters.contains(name)) {
                    document.muteEmitter(name, !document.mutedEmitters.contains(name))
                }
                ToggleIcon("star", document.solo == name) { document.toggleSolo(name) }
                Column(modifier = Modifier.grow(1f)) {
                    Text(name, modifier = Modifier.textStyle(UiTextRole.BODY).textOverflow(UiTextOverflow.ELLIPSIS))
                    Text(
                        "${stats?.particles ?: 0} / ${stats?.max ?: 0}",
                        modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
                    )
                }
                ContextMenu(
                    at,
                    onDismiss = { at = null },
                    menu = menu {
                        item("Дублировать") {
                            at = null
                            duplicateEmitter(document, state, index)
                        }
                        item("Вверх", enabled = index > 0) {
                            at = null
                            VfxTree.move(VfxTree.emitters(document.root), index, index - 1)
                            state.selectedEmitter = index - 1
                            document.edited()
                        }
                        item("Вниз", enabled = index < emitters.size - 1) {
                            at = null
                            VfxTree.move(VfxTree.emitters(document.root), index, index + 1)
                            state.selectedEmitter = index + 1
                            document.edited()
                        }
                        separator()
                        item("Удалить", enabled = emitters.size > 1) {
                            at = null
                            VfxTree.removeAt(VfxTree.emitters(document.root), index)
                            state.selectedEmitter = 0
                            document.edited()
                        }
                    },
                )
            }
        }
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).padding(0f, 4f)) {
            SmallButton("+ эмиттер") { addEmitter(document, state) }
        }
        Text("Параметры", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted).padding(0f, 4f))
        ParameterList(document)
    }
}

@Composable
private fun ParameterList(document: VfxDocument) {
    val colors = LocalUiTheme.current.colors
    val parameters = VfxTree.parameters(document.root)
    for (entry in parameters.entrySet().toList()) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Text(entry.key, modifier = Modifier.width(UiLength.Px(60f)).textStyle(UiTextRole.CAPTION).textOverflow(UiTextOverflow.ELLIPSIS))
            val value = entry.value
            if (value.isJsonPrimitive && value.asJsonPrimitive.isString) {
                Box(modifier = Modifier.grow(1f)) {
                    CommitTextField(value.asString, true) { next ->
                        parameters.addProperty(entry.key, next)
                        document.edited()
                    }
                }
            } else {
                Box(modifier = Modifier.grow(1f)) {
                    NumberInput(if (value.isJsonPrimitive) value.asDouble else 0.0, 3, true) { next ->
                        parameters.addProperty(entry.key, VfxTree.trim(next))
                        document.edited()
                    }
                }
            }
            Icon(
                "delete", size = 8f, color = colors.textMuted,
                modifier = Modifier.cursor(UiCursorShape.POINTER).onClick {
                    parameters.remove(entry.key)
                    document.edited()
                },
            )
        }
    }
    var name by remember { mutableStateOf("") }
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
        Box(modifier = Modifier.grow(1f)) {
            CommitTextField(name, true) { next ->
                val clean = next.trim()
                if (clean.isNotEmpty()) {
                    VfxTree.parameters(document.root).addProperty(clean, 1.0)
                    document.edited()
                }
                name = ""
            }
        }
        Text("+ параметр", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(LocalUiTheme.current.colors.textMuted))
    }
}

@Composable
private fun ScreenEffectHint(effect: String) {
    val colors = LocalUiTheme.current.colors
    val definition = com.dimalab.storymodengine.client.postfx.PostFxRegistry.of(effect)
    val caps = com.dimalab.storymodengine.client.postfx.PostFxCapabilities
    val message: Pair<String, Int>? = when {
        definition == null -> "Цепочка «$effect» не найдена — эффект не отрисуется" to colors.warning
        definition.shader != null && com.dimalab.storymodengine.client.postfx.PostFxShaders.get(definition.shader) == null ->
            "Шейдер эффекта не загрузился, подробности в логе" to colors.warning
        definition.chain != null && com.dimalab.storymodengine.client.postfx.PostFxChain.isBroken(definition.chain) ->
            "Шейдер не собрался, подробности в логе" +
                if (definition.fallback != com.dimalab.storymodengine.client.postfx.PostFxFallbackKind.NONE) {
                    " — показывается запасная заливка поверх интерфейса"
                } else {
                    " — эффект не отрисуется"
                } to colors.warning
        !caps.enabled -> (
            "Постобработка выключена в настройках" +
                if (definition.fallback != com.dimalab.storymodengine.client.postfx.PostFxFallbackKind.NONE) {
                    " — работает запасная заливка"
                } else {
                    " — этот эффект без неё не виден"
                }
            ) to colors.textMuted
        caps.shaderPack() -> "Активен пакет шейдеров — врезка после композита" to colors.textMuted
        else -> null
    }
    if (message != null) {
        Text(message.first, modifier = Modifier.textStyle(UiTextRole.CAPTION, message.second))
    }
}

@Composable
internal fun VfxStack(document: VfxDocument, state: VfxEditorState) {
    val colors = LocalUiTheme.current.colors
    val emitters = VfxTree.emitterList(document.root)
    val emitter = emitters.getOrNull(state.selectedEmitter)
    val onCurve: (JsonObject, String) -> Unit = { owner, key ->
        state.curveOwner = owner
        state.curveKey = key
        state.curveIsGradient = false
        state.bottomTab = 1
    }
    val onGradient: (JsonObject, String) -> Unit = { owner, key ->
        state.curveOwner = owner
        state.curveKey = key
        state.curveIsGradient = true
        state.bottomTab = 1
    }
    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f)) {
        document.compileError?.let { error ->
            Box(modifier = Modifier.width(UiLength.Percent(100f)).padding(4f).background(0x30E5534B).border(1f, colors.danger, 3f)) {
                Text(error, modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.danger))
            }
        }
        Section(state, "effect", "Эффект") {
            for (field in VfxFieldSchema.effectFields) VfxFieldEditor(document, document.root, field, onCurve, onGradient)
            for (field in VfxFieldSchema.cullFields) VfxFieldEditor(document, VfxTree.obj(document.root, "cull"), field, onCurve, onGradient)
        }
        val screenRow = com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxObjectTree.rows(document.root)
            .firstOrNull {
                it.path == state.selectedObject &&
                    it.kind == com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.SCREEN
            }
        if (screenRow != null) {
            Section(state, "screen", "Эффект экрана") {
                val node = screenRow.json
                val effect = node.get("effect")?.takeIf { it.isJsonPrimitive }?.asString
                    ?: com.dimalab.storymodengine.client.postfx.PostFxRegistry
                        .legacyMode(node.get("mode")?.takeIf { it.isJsonPrimitive }?.asString).id
                VfxFieldEditor(document, node, VfxFieldSchema.screenEffectField(effect), onCurve, onGradient)
                for (field in VfxFieldSchema.screenNodeFields) VfxFieldEditor(document, node, field, onCurve, onGradient)
                val params = VfxTree.obj(node, "params")
                for (field in VfxFieldSchema.screenParamFields(effect)) {
                    VfxFieldEditor(document, params, field, onCurve, onGradient)
                }
                ScreenEffectHint(effect)
            }
        }
        if (emitter == null) {
            Text("Выберите эмиттер слева", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
            return@Column
        }
        Section(state, "emitter", "Эмиттер") {
            for (field in VfxFieldSchema.emitterFields) VfxFieldEditor(document, emitter, field, onCurve, onGradient)
        }
        Section(state, "spawn", "Спавн") {
            for (field in VfxFieldSchema.spawnFields) VfxFieldEditor(document, VfxTree.spawn(emitter), field, onCurve, onGradient)
            BurstList(document, emitter)
        }
        Section(state, "shape", "Форма") {
            val shape = VfxTree.shape(emitter)
            val type = VfxTree.string(shape, "type", "point")
            FieldRow("Тип") {
                Dropdown(
                    options = VfxFieldSchema.shapes.map { it.id },
                    selected = type,
                    onSelect = { next ->
                        shape.addProperty("type", next)
                        document.edited()
                    },
                    label = { VfxFieldSchema.shape(it)?.title ?: it },
                    modifier = Modifier.width(UiLength.Percent(100f)),
                )
            }
            VfxFieldSchema.shape(type)?.fields?.forEach { field -> VfxFieldEditor(document, shape, field, onCurve, onGradient) }
        }
        Section(state, "init", "Начальные значения") {
            val init = VfxTree.init(emitter)
            for (field in VfxFieldSchema.initFields) VfxFieldEditor(document, init, field, onCurve, onGradient)
            Text("Скорость", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
            val velocity = VfxTree.obj(init, "velocity")
            for (field in VfxFieldSchema.velocityFields) VfxFieldEditor(document, velocity, field, onCurve, onGradient)
        }
        ModuleStack(document, state, emitter, onCurve, onGradient)
        Section(state, "renderer", "Рендерер") {
            val renderer = VfxTree.renderer(emitter)
            val type = VfxTree.string(renderer, "type", "sprite")
            FieldRow("Тип") {
                Dropdown(
                    options = VfxFieldSchema.renderers.map { it.id },
                    selected = type,
                    onSelect = { next ->
                        renderer.addProperty("type", next)
                        document.edited()
                    },
                    label = { VfxFieldSchema.renderer(it)?.title ?: it },
                    modifier = Modifier.width(UiLength.Percent(100f)),
                )
            }
            VfxFieldSchema.renderer(type)?.fields?.forEach { field -> VfxFieldEditor(document, renderer, field, onCurve, onGradient) }
        }
    }
}

@Composable
private fun ModuleStack(
    document: VfxDocument,
    state: VfxEditorState,
    emitter: JsonObject,
    onCurve: (JsonObject, String) -> Unit,
    onGradient: (JsonObject, String) -> Unit,
) {
    val colors = LocalUiTheme.current.colors
    val emitterName = VfxTree.name(emitter)
    val modules = VfxTree.moduleList(emitter)
    var adding by remember { mutableStateOf<UiPoint?>(null) }
    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f)) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).alignItems(UiAlign.START, UiAlign.CENTER).gap(4f)) {
            Text("Модули", modifier = Modifier.textStyle(UiTextRole.BODY).grow(1f))
            SmallButton("+ модуль") { adding = UiPoint(200f, 120f) }
            ContextMenu(
                adding,
                onDismiss = { adding = null },
                menu = menu {
                    for (category in VfxFieldSchema.categories()) {
                        submenu(category) {
                            for (schema in VfxFieldSchema.modules.filter { it.category == category }) {
                                item(schema.title) {
                                    adding = null
                                    addModule(document, emitter, schema.id)
                                }
                            }
                        }
                    }
                },
            )
        }
        for ((index, module) in modules.withIndex()) {
            val type = VfxTree.moduleType(module)
            val schema = VfxFieldSchema.module(type)
            val muted = document.moduleMuted(emitterName, index)
            var at by remember(emitterName, index, type) { mutableStateOf<UiPoint?>(null) }
            Column(
                modifier = Modifier
                    .width(UiLength.Percent(100f))
                    .background(colors.surface)
                    .border(1f, colors.border, 3f)
                    .padding(4f, 3f)
                    .gap(2f),
            ) {
                Row(modifier = Modifier.width(UiLength.Percent(100f)).alignItems(UiAlign.START, UiAlign.CENTER).gap(3f)) {
                    ToggleIcon(if (muted) "eye_off" else "eye", muted) { document.muteModule(emitterName, index, !muted) }
                    Text(
                        schema?.title ?: type,
                        modifier = Modifier.grow(1f).textStyle(UiTextRole.BODY)
                            .foreground(if (muted) colors.textMuted else colors.text)
                            .textOverflow(UiTextOverflow.ELLIPSIS),
                    )
                    Icon(
                        "more", size = 8f, color = colors.textMuted,
                        modifier = Modifier.cursor(UiCursorShape.POINTER).onClick { event -> at = UiPoint(event.x, event.y) },
                    )
                    ContextMenu(
                        at,
                        onDismiss = { at = null },
                        menu = menu {
                            item("Вверх", enabled = index > 0) {
                                at = null
                                VfxTree.move(VfxTree.modules(emitter), index, index - 1)
                                document.edited()
                            }
                            item("Вниз", enabled = index < modules.size - 1) {
                                at = null
                                VfxTree.move(VfxTree.modules(emitter), index, index + 1)
                                document.edited()
                            }
                            item("Дублировать") {
                                at = null
                                VfxTree.modules(emitter).add(module.deepCopy())
                                document.edited()
                            }
                            separator()
                            item("Удалить") {
                                at = null
                                VfxTree.removeAt(VfxTree.modules(emitter), index)
                                document.edited()
                            }
                        },
                    )
                }
                if (schema == null) {
                    Text("Неизвестный модуль «$type»", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.danger))
                } else {
                    for (field in schema.fields) VfxFieldEditor(document, module, field, onCurve, onGradient)
                }
            }
        }
        if (modules.isEmpty()) {
            Text("Модулей нет", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
        }
    }
}

@Composable
private fun BurstList(document: VfxDocument, emitter: JsonObject) {
    val colors = LocalUiTheme.current.colors
    val spawn = VfxTree.spawn(emitter)
    val bursts = spawn.get("bursts")?.takeIf { it.isJsonArray }?.asJsonArray
    Row(modifier = Modifier.width(UiLength.Percent(100f)).alignItems(UiAlign.START, UiAlign.CENTER).gap(4f)) {
        Text("Бурсты", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted).grow(1f))
        SmallButton("+ бурст") {
            val array = VfxTree.array(spawn, "bursts")
            val burst = JsonObject()
            burst.addProperty("time", 0)
            burst.addProperty("count", 10)
            array.add(burst)
            document.edited()
        }
    }
    if (bursts != null) {
        for (index in 0 until bursts.size()) {
            val burst = bursts.get(index).takeIf { it.isJsonObject }?.asJsonObject ?: continue
            Column(modifier = Modifier.width(UiLength.Percent(100f)).background(colors.surface).border(1f, colors.border, 3f).padding(4f, 3f).gap(2f)) {
                Row(modifier = Modifier.width(UiLength.Percent(100f)).alignItems(UiAlign.START, UiAlign.CENTER)) {
                    Text("Бурст ${index + 1}", modifier = Modifier.textStyle(UiTextRole.CAPTION).grow(1f))
                    Icon(
                        "delete", size = 8f, color = colors.textMuted,
                        modifier = Modifier.cursor(UiCursorShape.POINTER).onClick {
                            bursts.remove(index)
                            document.edited()
                        },
                    )
                }
                for (field in VfxFieldSchema.burstFields) VfxFieldEditor(document, burst, field, { _, _ -> }, { _, _ -> })
            }
        }
    }
}

@Composable
private fun Section(state: VfxEditorState, id: String, title: String, content: @Composable () -> Unit) {
    val expanded = state.sectionExpanded(id)
    CollapsibleSection(title, expanded, { state.toggleSection(id) }, modifier = Modifier.width(UiLength.Percent(100f))) {
        Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).padding(2f, 3f)) { content() }
    }
}

@Composable
fun ToggleIcon(icon: String, active: Boolean, onClick: () -> Unit) {
    val colors = LocalUiTheme.current.colors
    Icon(
        icon,
        size = 9f,
        color = if (active) colors.accent else colors.textMuted,
        modifier = Modifier.cursor(UiCursorShape.POINTER).onClick { onClick() },
    )
}

@Composable
fun SmallButton(label: String, onClick: () -> Unit) {
    val colors = LocalUiTheme.current.colors
    Text(
        label,
        modifier = Modifier
            .textStyle(UiTextRole.CAPTION)
            .padding(4f, 2f)
            .background(colors.surface)
            .border(1f, colors.border, 3f)
            .cursor(UiCursorShape.POINTER)
            .hovered { background(colors.surfaceHover) }
            .onClick { onClick() },
    )
}

private fun liveTransform(document: VfxDocument, view: VfxGizmoView) {
    val target = view.target
    val json = target?.transformJson()
    val compiled = document.compiled
    if (json == null || compiled == null || target.nodeIndex < 0) {
        document.editedLive()
        return
    }
    val node = compiled.nodes.firstOrNull { it.index == target.nodeIndex }
    if (node == null) {
        document.editedLive()
        return
    }
    node.transform = com.dimalab.storymodengine.client.vfx.compile.EffectCompiler.transformOf(json, compiled.params)
    node.identity = false
    document.editedLive()
}

private fun frameCamera(state: VfxEditorState) {
    val instance = state.scene.instances.firstOrNull()
    if (instance == null) {
        state.camera.target.set(0f, 1f, 0f)
        state.camera.distance = 5f
        return
    }
    val cx = (instance.boundsMinX + instance.boundsMaxX) / 2f
    val cy = (instance.boundsMinY + instance.boundsMaxY) / 2f
    val cz = (instance.boundsMinZ + instance.boundsMaxZ) / 2f
    state.camera.target.set(cx, cy, cz)
    val sizeX = instance.boundsMaxX - instance.boundsMinX
    val sizeY = instance.boundsMaxY - instance.boundsMinY
    val sizeZ = instance.boundsMaxZ - instance.boundsMinZ
    val radius = kotlin.math.sqrt(sizeX * sizeX + sizeY * sizeY + sizeZ * sizeZ) / 2f
    state.camera.distance = (radius / kotlin.math.sin(Math.toRadians(state.camera.fov / 2.0)).toFloat() * 1.2f).coerceIn(1f, 200f)
}

private fun placeInWorld(scene: VfxPreviewScene) {
    val minecraft = Minecraft.getInstance()
    val selected = EditorSelection.entityId?.let { minecraft.level?.getEntity(it) }
    if (selected != null) {
        scene.moveTo(selected.x, selected.y, selected.z)
        return
    }
    val camera = minecraft.cameraEntity ?: minecraft.player ?: return
    val look = camera.lookAngle
    scene.moveTo(camera.x + look.x * 4.0, camera.y + look.y * 4.0, camera.z + look.z * 4.0)
}

private fun addEmitter(document: VfxDocument, state: VfxEditorState) {
    val tree = com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxObjectTree.nodes(document.root)
    val emitters = tree ?: VfxTree.emitters(document.root)
    val emitter = JsonObject()
    if (tree != null) emitter.addProperty("type", com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.EMITTER.id)
    emitter.addProperty("name", VfxTree.uniqueName(document.root, "emitter"))
    emitter.addProperty("loop", true)
    emitter.addProperty("duration", 1)
    emitter.addProperty("max", 200)
    val spawn = JsonObject()
    spawn.addProperty("rate", 30)
    emitter.add("spawn", spawn)
    val shape = JsonObject()
    shape.addProperty("type", "sphere")
    shape.addProperty("radius", 0.3)
    emitter.add("shape", shape)
    val init = JsonObject()
    val lifetime = JsonArray()
    lifetime.add(0.5)
    lifetime.add(1.0)
    init.add("lifetime", lifetime)
    init.addProperty("size", 0.2)
    emitter.add("init", init)
    val renderer = JsonObject()
    renderer.addProperty("type", "sprite")
    renderer.addProperty("texture", "storymodengine:vfx/soft_glow")
    renderer.addProperty("blend", "additive")
    renderer.addProperty("emissive", true)
    emitter.add("renderer", renderer)
    emitters.add(emitter)
    state.selectedEmitter = VfxTree.emitterList(document.root).size - 1
    document.edited()
}

private fun duplicateEmitter(document: VfxDocument, state: VfxEditorState, index: Int) {
    val emitters = VfxTree.emitters(document.root)
    val source = emitters.get(index).takeIf { it.isJsonObject }?.asJsonObject ?: return
    val copy = source.deepCopy()
    copy.addProperty("name", VfxTree.uniqueName(document.root, VfxTree.name(source)))
    emitters.add(copy)
    state.selectedEmitter = emitters.size() - 1
    document.edited()
}

private fun addModule(document: VfxDocument, emitter: JsonObject, type: String) {
    val module = JsonObject()
    module.addProperty("type", type)
    val schema = VfxFieldSchema.module(type)
    if (schema != null) {
        for (field in schema.fields) applyDefault(module, field)
    }
    VfxTree.modules(emitter).add(module)
    document.edited()
}

private fun applyDefault(owner: JsonObject, field: VfxField) {
    when (field.type) {
        com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxFieldType.CURVE -> {
            val keys = JsonArray()
            val first = JsonArray()
            first.add(0)
            first.add(1)
            val last = JsonArray()
            last.add(1)
            last.add(0)
            keys.add(first)
            keys.add(last)
            owner.add(field.key, keys)
        }
        com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxFieldType.GRADIENT -> {
            val stops = JsonArray()
            for ((t, color) in listOf(0f to "#FFFFFF", 1f to "#202020")) {
                val stop = JsonArray()
                stop.add(t)
                stop.add(color)
                stops.add(stop)
            }
            owner.add(field.key, stops)
        }
        else -> Unit
    }
}

private fun format(value: Float): String = String.format(Locale.ROOT, "%.2f", value)

private fun formatSpeed(value: Float): String = if (value == value.toInt().toFloat()) value.toInt().toString() else value.toString()
