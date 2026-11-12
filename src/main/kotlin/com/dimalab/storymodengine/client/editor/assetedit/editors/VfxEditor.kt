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
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxSubEmitters
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxSubLink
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
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.client.ui.ColorField
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import net.minecraft.client.Minecraft
import org.lwjgl.glfw.GLFW
import java.util.Locale

class VfxEditorState(document: com.dimalab.storymodengine.client.editor.assetedit.docs.VfxDocument) {
    val scene = VfxPreviewScene()
    val camera = OrbitCamera()
    var selectedEmitter by mutableStateOf(0)
    var selectedNode by mutableStateOf<String?>(null)
    var selectedObject by mutableStateOf("")
    var renamingObject by mutableStateOf("")
    val gizmo = com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxGizmoSettings()
    val gizmoDriver = VfxGizmo(gizmo)
    var gizmoRevision by mutableStateOf(0)
    var gizmoDrag: com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxGizmoDrag? = null
    var gizmoHover: com.dimalab.storymodengine.client.editor.gizmo.GizmoHandleId? = null
    var gizmoView: VfxGizmoView? = null
    var viewportWidth = 0f
    var viewportHeight = 0f
    var bottomTab by mutableStateOf(0)
    var timelineZoom by mutableStateOf(0f)
    var addingModule by mutableStateOf(false)
    var addingRule by mutableStateOf(false)
    var moduleQuery by mutableStateOf("")
    var inWorld by mutableStateOf(false)
    var lastCompile = -1
    val expanded = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()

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
    BigToolButton("step_forward", "Кадр", "Один шаг симуляции") { scene.stepOnce() }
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
    @Suppress("UNUSED_VARIABLE") val history = document.historyRevision
    BigToolButton("undo", "Отменить", "Отменить последнее изменение (Ctrl+Z)", enabled = document.history.canUndo) { document.undo() }
    BigToolButton("redo", "Повторить", "Повторить отменённое (Ctrl+Y)", enabled = document.history.canRedo) { document.redo() }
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
                val view = state.gizmoDriver.build(state.scene, state.camera, target, width, height, document.root, document.compiled)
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
                document.compileError?.let { "Ошибка: ${friendlyError(it)}" } ?: "",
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
private fun ParameterList(document: VfxDocument) {
    val colors = LocalUiTheme.current.colors
    val parameters = VfxTree.parameters(document.root)
    if (parameters.size() == 0) {
        Text(
            "Параметры задаются при запуске эффекта (например, \$intensity) и меняются из катсцен и .sme.",
            modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
        )
    }
    for (entry in parameters.entrySet().toList()) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Text(entry.key, modifier = Modifier.width(UiLength.Px(80f)).textStyle(UiTextRole.BODY).textOverflow(UiTextOverflow.ELLIPSIS))
            val value = entry.value
            Box(modifier = Modifier.grow(1f)) {
                if (value.isJsonPrimitive && value.asJsonPrimitive.isString) {
                    ColorField(VfxFields.parseHex(value.asString) ?: -1, { color ->
                        parameters.addProperty(entry.key, VfxFields.hexOf(color))
                        document.edited(fieldMerge(parameters, entry.key))
                    }, alpha = false)
                } else {
                    NumberInput(if (value.isJsonPrimitive) value.asDouble else 0.0, 3, true) { next ->
                        parameters.addProperty(entry.key, VfxTree.trim(next))
                        document.edited(fieldMerge(parameters, entry.key))
                    }
                }
            }
            com.dimalab.storymodengine.client.ui.IconButton("delete", {
                parameters.remove(entry.key)
                document.edited()
            }, size = 8f, tooltip = "Удалить параметр")
        }
    }
    var name by remember { mutableStateOf("") }
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
        Box(modifier = Modifier.grow(1f)) {
            com.dimalab.storymodengine.client.ui.TextField(name, { name = it }, placeholder = "имя параметра")
        }
        SmallButton("+ число") {
            val clean = name.trim()
            if (clean.isNotEmpty()) {
                VfxTree.parameters(document.root).addProperty(clean, 1.0)
                name = ""
                document.edited()
            }
        }
        SmallButton("+ цвет") {
            val clean = name.trim()
            if (clean.isNotEmpty()) {
                VfxTree.parameters(document.root).addProperty(clean, "#FFFFFF")
                name = ""
                document.edited()
            }
        }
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

private val GROUP_EFFECT = 0xFF6BA8E0.toInt()
private val GROUP_EMITTER = 0xFFE0913A.toInt()
private val GROUP_PARTICLE = 0xFF5FC27E.toInt()
private val GROUP_RENDER = 0xFFE06464.toInt()
private val GROUP_SUB = 0xFFB07CE8.toInt()

@Composable
private fun StatusStrip(document: VfxDocument) {
    val colors = LocalUiTheme.current.colors
    @Suppress("UNUSED_VARIABLE") val history = document.historyRevision
    val error = document.compileError
    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(2f)) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            when {
                error != null -> {
                    Icon("warning", 9f, colors.danger)
                    Text("Эффект не собирается", modifier = Modifier.grow(1f).textStyle(UiTextRole.BODY_STRONG).foreground(colors.danger))
                }
                document.dirty -> {
                    Icon("save", 9f, colors.warning)
                    Text("Не сохранено · Ctrl+S", modifier = Modifier.grow(1f).textStyle(UiTextRole.BODY_STRONG).foreground(colors.warning))
                }
                else -> {
                    Icon("success", 9f, colors.success)
                    Text("Сохранено", modifier = Modifier.grow(1f).textStyle(UiTextRole.BODY).foreground(colors.textMuted))
                }
            }
            com.dimalab.storymodengine.client.ui.IconButton("undo", { document.undo() }, enabled = document.history.canUndo, size = 9f, tooltip = "Отменить (Ctrl+Z)")
            com.dimalab.storymodengine.client.ui.IconButton("redo", { document.redo() }, enabled = document.history.canRedo, size = 9f, tooltip = "Повторить (Ctrl+Y)")
        }
        if (error != null) {
            Box(modifier = Modifier.width(UiLength.Percent(100f)).padding(4f).background(0x30E5534B).border(1f, colors.danger, 3f)) {
                Text(
                    friendlyError(error),
                    modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).foreground(colors.danger),
                )
            }
            Text(
                "В превью и в мире пока играет последняя рабочая версия. Отменить последнее изменение — Ctrl+Z.",
                modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
            )
        } else {
            Text(
                "Правки сразу видны в превью и в мире; сохранение пишет файл в «${com.dimalab.storymodengine.client.editor.assetedit.ProjectPack.NAME}».",
                modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
            )
        }
    }
}

@Composable
private fun StackSection(
    state: VfxEditorState,
    id: String,
    title: String,
    color: Int,
    defaultExpanded: Boolean = true,
    action: Pair<String, () -> Unit>? = null,
    content: @Composable () -> Unit,
) {
    val colors = LocalUiTheme.current.colors
    val expanded = state.sectionExpanded(id, defaultExpanded)
    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(0f).border(1f, withAlpha(color, 0x60), 3f).background(colors.surface)) {
        Row(
            modifier = Modifier
                .width(UiLength.Percent(100f))
                .gap(4f)
                .alignItems(UiAlign.START, UiAlign.CENTER)
                .background(withAlpha(color, 0x2A)),
        ) {
            Box(modifier = Modifier.size(UiLength.Px(3f), UiLength.Px(18f)).background(color))
            Row(
                modifier = Modifier
                    .grow(1f)
                    .padding(0f, 3f)
                    .gap(4f)
                    .alignItems(UiAlign.START, UiAlign.CENTER)
                    .cursor(UiCursorShape.POINTER)
                    .onClick { state.toggleSection(id, defaultExpanded) },
            ) {
                Icon(if (expanded) "chevron_down" else "chevron_right", 8f, colors.textMuted)
                Text(title, modifier = Modifier.grow(1f).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS).textStyle(UiTextRole.BODY_STRONG))
            }
            if (action != null) {
                Box(modifier = Modifier.padding(0f, 0f, 4f, 0f)) { SmallButton(action.first, action.second) }
            }
        }
        if (expanded) {
            Column(modifier = Modifier.width(UiLength.Percent(100f)).padding(6f, 4f).gap(3f)) { content() }
        }
    }
}

@Composable
private fun SubHeader(title: String) {
    val colors = LocalUiTheme.current.colors
    Text(title, modifier = Modifier.padding(0f, 3f, 0f, 0f).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
}

@Composable
internal fun VfxStack(document: VfxDocument, state: VfxEditorState) {
    val colors = LocalUiTheme.current.colors
    @Suppress("UNUSED_VARIABLE") val revision = document.revision
    val rows = com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxObjectTree.rows(document.root)
    val selectedRow = rows.firstOrNull { it.path == state.selectedObject }
    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(5f).padding(4f)) {
        StatusStrip(document)
        if (selectedRow == null) {
            Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                Icon("vfx", 10f, colors.accent)
                Text(document.title, modifier = Modifier.grow(1f).textStyle(UiTextRole.BODY_STRONG))
            }
            EffectSection(document, state, true)
            Text(
                "Выберите эмиттер или объект в панели «Сцена», чтобы настроить его.",
                modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
            )
            return@Column
        }
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Icon(selectedRow.kind.icon, 10f, colors.accent)
            Text(selectedRow.name, modifier = Modifier.grow(1f).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS).textStyle(UiTextRole.BODY_STRONG))
            Text(selectedRow.kind.title, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
        }
        when (selectedRow.kind) {
            com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.EMITTER -> EmitterSections(document, state, selectedRow.json)
            com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.SCREEN -> ScreenSection(document, state, selectedRow.json)
            com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.GROUP -> Text(
                "Группа объединяет узлы: двигайте, вращайте и масштабируйте её гизмо во вьюпорте (W / E / R).",
                modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
            )
            else -> ObjectSection(document, state, selectedRow)
        }
        TimeSection(document, state, selectedRow)
        EffectSection(document, state, false)
    }
}

@Composable
private fun EffectSection(document: VfxDocument, state: VfxEditorState, expanded: Boolean) {
    StackSection(state, if (expanded) "effect-root" else "effect", "Эффект: лимиты и параметры", GROUP_EFFECT, defaultExpanded = expanded) {
        for (field in VfxFieldSchema.effectFields) VfxFieldEditor(document, document.root, field)
        val cull = VfxTree.obj(document.root, "cull")
        for (field in VfxFieldSchema.cullFields) VfxFieldEditor(document, cull, field)
        SubHeader("Параметры эффекта")
        ParameterList(document)
    }
}

@Composable
private fun TimeSection(document: VfxDocument, state: VfxEditorState, row: com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxObjectRow) {
    val fields = VfxFieldSchema.timeFields(row.kind)
    if (fields.isEmpty()) return
    StackSection(state, "time", "Во времени эффекта", GROUP_EFFECT) {
        Text(
            "Множители, которые меняются по ходу эффекта: выберите режим «Кривая» и нарисуйте, например, рост и затухание ударной волны." +
                if (row.kind == com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.GROUP) " Действует на всё внутри группы." else "",
            modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).foreground(LocalUiTheme.current.colors.textMuted),
        )
        for (field in fields) VfxFieldEditor(document, row.json, field)
    }
}

@Composable
private fun ObjectSection(document: VfxDocument, state: VfxEditorState, row: com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxObjectRow) {
    val fields = VfxFieldSchema.objectFields(row.kind)
    StackSection(state, "object", row.kind.title, GROUP_PARTICLE) {
        for (field in fields) VfxFieldEditor(document, row.json, field)
        Text(
            "Положение, поворот и масштаб — гизмо во вьюпорте (W / E / R).",
            modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).foreground(LocalUiTheme.current.colors.textMuted),
        )
    }
    if (VfxFieldSchema.hasMaterial(row.kind)) {
        StackSection(state, "material", "Материал", GROUP_RENDER) {
            val material = VfxTree.obj(row.json, "material")
            for (field in VfxFieldSchema.materialFields) VfxFieldEditor(document, material, field)
        }
    }
}

@Composable
private fun ScreenSection(document: VfxDocument, state: VfxEditorState, node: JsonObject) {
    StackSection(state, "screen", "Эффект экрана", GROUP_RENDER) {
        val effect = node.get("effect")?.takeIf { it.isJsonPrimitive }?.asString
            ?: com.dimalab.storymodengine.client.postfx.PostFxRegistry
                .legacyMode(node.get("mode")?.takeIf { it.isJsonPrimitive }?.asString).id
        VfxFieldEditor(document, node, VfxFieldSchema.screenEffectField(effect))
        for (field in VfxFieldSchema.screenNodeFields) VfxFieldEditor(document, node, field)
        val params = VfxTree.obj(node, "params")
        for (field in VfxFieldSchema.screenParamFields(effect)) VfxFieldEditor(document, params, field)
        ScreenEffectHint(effect)
    }
}

@Composable
private fun EmitterSections(document: VfxDocument, state: VfxEditorState, emitter: JsonObject) {
    StackSection(state, "emitter", "Эмиттер · жизнь и лимиты", GROUP_EMITTER) {
        for (field in VfxFieldSchema.emitterFields(emitter)) {
            if (field.key == "name") continue
            VfxFieldEditor(document, emitter, field)
        }
        Text(
            "Задержку и длительность удобнее тянуть мышью на таймлайне внизу.",
            modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).foreground(LocalUiTheme.current.colors.textMuted),
        )
    }
    StackSection(
        state, "spawn", "Спавн · сколько частиц рождается", GROUP_EMITTER,
        action = "+ Вспышка" to {
            com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxTimelineOps.addBurst(
                emitter, com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxTimelineOps.delay(emitter).toDouble(),
            )
            document.edited()
        },
    ) {
        val links = VfxSubEmitters.parentsOf(document.root, VfxTree.name(emitter))
        if (links.isNotEmpty()) SubTargetBanner(document, state, emitter, links)
        if (links.isEmpty() || VfxSubEmitters.spawnsItself(emitter)) {
            val spawn = VfxTree.spawn(emitter)
            for (field in VfxFieldSchema.spawnFields) VfxFieldEditor(document, spawn, field)
            BurstList(document, emitter)
        }
    }
    StackSection(state, "shape", "Форма · где рождаются частицы", GROUP_PARTICLE) {
        val shape = VfxTree.shape(emitter)
        val type = VfxTree.string(shape, "type", "point")
        FieldRow("Тип") {
            Dropdown(
                options = VfxFieldSchema.shapes.map { it.id },
                selected = type,
                onSelect = { next ->
                    shape.addProperty("type", next)
                    VfxFieldSchema.shape(next)?.fields?.forEach { field ->
                        val initial = field.initial
                        if (initial != null && !shape.has(field.key)) shape.add(field.key, initial.deepCopy())
                    }
                    document.edited()
                },
                label = { VfxFieldSchema.shape(it)?.title ?: it },
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
        }
        VfxFieldSchema.shape(type)?.fields?.forEach { field -> VfxFieldEditor(document, shape, field) }
    }
    StackSection(state, "init", "Рождение частицы · начальные значения", GROUP_PARTICLE) {
        val init = VfxTree.init(emitter)
        for (field in VfxFieldSchema.initFields) VfxFieldEditor(document, init, field)
        SubHeader("Скорость при рождении")
        val velocity = VfxTree.obj(init, "velocity")
        for (field in VfxFieldSchema.velocityFields) VfxFieldEditor(document, velocity, field)
    }
    ModuleSection(document, state, emitter)
    SubEmitterSection(document, state, emitter)
    StackSection(state, "renderer", "Отрисовка", GROUP_RENDER) {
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
        VfxFieldSchema.rendererFields(type, renderer).forEach { field -> VfxFieldEditor(document, renderer, field) }
    }
}

@Composable
private fun ModuleSection(document: VfxDocument, state: VfxEditorState, emitter: JsonObject) {
    val colors = LocalUiTheme.current.colors
    val emitterName = VfxTree.name(emitter)
    val modules = VfxTree.moduleList(emitter)
    StackSection(
        state, "modules", "Модули · что происходит с частицей каждый кадр", GROUP_PARTICLE,
        action = (if (state.addingModule) "Закрыть" else "+ Модуль") to {
            state.addingModule = !state.addingModule
            state.moduleQuery = ""
            if (state.addingModule) state.expanded["modules"] = true
        },
    ) {
        if (state.addingModule) ModulePicker(document, state, emitter)
        if (modules.isEmpty() && !state.addingModule) {
            Text(
                "Модулей нет. Гравитация, шум, размер и цвет по жизни частицы, столкновения — кнопкой «+ Модуль».",
                modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
            )
        }
        for ((index, module) in modules.withIndex()) {
            ModuleCard(document, state, emitter, emitterName, index, module, modules.size)
        }
    }
}

@Composable
private fun ModulePicker(document: VfxDocument, state: VfxEditorState, emitter: JsonObject) {
    val colors = LocalUiTheme.current.colors
    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(2f).padding(4f).border(1f, colors.accent, 3f).background(colors.surfaceRaised)) {
        com.dimalab.storymodengine.client.ui.TextField(state.moduleQuery, { state.moduleQuery = it }, placeholder = "Поиск модуля…")
        val query = state.moduleQuery.trim()
        var any = false
        for (category in VfxFieldSchema.categories()) {
            val matching = VfxFieldSchema.modules.filter {
                it.category == category && (query.isEmpty() || it.title.contains(query, ignoreCase = true) || it.id.contains(query, ignoreCase = true))
            }
            if (matching.isEmpty()) continue
            any = true
            SubHeader(category)
            for (schema in matching) {
                Row(
                    modifier = Modifier
                        .width(UiLength.Percent(100f))
                        .padding(4f, 2f)
                        .gap(4f)
                        .alignItems(UiAlign.START, UiAlign.CENTER)
                        .cursor(UiCursorShape.POINTER)
                        .hovered { background(colors.surfaceHover) }
                        .onClick {
                            addModule(document, emitter, schema.id)
                            state.addingModule = false
                            state.moduleQuery = ""
                        },
                ) {
                    Icon("add", 8f, colors.accent)
                    Text(schema.title, modifier = Modifier.grow(1f).textStyle(UiTextRole.BODY))
                }
            }
        }
        if (!any) Text("Ничего не найдено", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
    }
}

@Composable
private fun ModuleCard(
    document: VfxDocument,
    state: VfxEditorState,
    emitter: JsonObject,
    emitterName: String,
    index: Int,
    module: JsonObject,
    count: Int,
) {
    val colors = LocalUiTheme.current.colors
    val type = VfxTree.moduleType(module)
    val schema = VfxFieldSchema.module(type)
    val enabled = VfxTree.bool(module, "enabled", true)
    val key = "module:$emitterName#$index:$type"
    val open = state.sectionExpanded(key, true)
    var menuAt by remember(key) { mutableStateOf<UiPoint?>(null) }
    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(0f).border(1f, colors.border, 3f).background(colors.surfaceRaised)) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).padding(3f, 2f).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Checkbox(enabled, { value ->
                if (value) module.remove("enabled") else module.addProperty("enabled", false)
                document.edited()
            })
            Row(
                modifier = Modifier.grow(1f).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER).cursor(UiCursorShape.POINTER)
                    .onClick { state.toggleSection(key, true) },
            ) {
                Icon(if (open) "chevron_down" else "chevron_right", 8f, colors.textMuted)
                Text(
                    schema?.title ?: type,
                    modifier = Modifier.grow(1f).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS).textStyle(UiTextRole.BODY_STRONG)
                        .foreground(if (enabled) colors.text else colors.textMuted),
                )
            }
            com.dimalab.storymodengine.client.ui.IconButton("chevron_up", {
                VfxTree.move(VfxTree.modules(emitter), index, index - 1)
                document.edited()
            }, enabled = index > 0, size = 8f, tooltip = "Выше — выполняется раньше")
            com.dimalab.storymodengine.client.ui.IconButton("chevron_down", {
                VfxTree.move(VfxTree.modules(emitter), index, index + 1)
                document.edited()
            }, enabled = index < count - 1, size = 8f, tooltip = "Ниже — выполняется позже")
            Box(modifier = Modifier.onClick { event -> menuAt = UiPoint(event.x, event.y) }) {
                Icon("more_vertical", 9f, colors.textMuted)
            }
            com.dimalab.storymodengine.client.ui.IconButton("delete", {
                VfxTree.removeAt(VfxTree.modules(emitter), index)
                document.edited()
            }, size = 8f, tooltip = "Удалить модуль")
            ContextMenu(
                menuAt,
                onDismiss = { menuAt = null },
                menu = menu {
                    item("Дублировать", image = "duplicate") {
                        menuAt = null
                        val modules = VfxTree.modules(emitter)
                        modules.add(module.deepCopy())
                        VfxTree.move(modules, modules.size() - 1, index + 1)
                        document.edited()
                    }
                    item("Сбросить к значениям по умолчанию", image = "restore") {
                        menuAt = null
                        val keep = setOf("type", "enabled", "emitter")
                        for (name in module.keySet().toList()) if (name !in keep) module.remove(name)
                        schema?.fields?.forEach { applyFieldDefault(module, it) }
                        document.edited()
                    }
                    separator()
                    item("Удалить", image = "delete") {
                        menuAt = null
                        VfxTree.removeAt(VfxTree.modules(emitter), index)
                        document.edited()
                    }
                },
            )
        }
        if (open) {
            Column(modifier = Modifier.width(UiLength.Percent(100f)).padding(6f, 3f).gap(3f)) {
                if (schema == null) {
                    Text("Неизвестный модуль «$type»", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.danger))
                } else {
                    for (field in schema.fields) VfxFieldEditor(document, module, field)
                }
            }
        }
    }
}

internal fun friendlyError(raw: String): String {
    val emitter = Regex("""emitters\[\d+:([^\]]+)]""").find(raw)?.groupValues?.get(1)
    val message = raw.substringAfter(": ")
    val text = when {
        message.startsWith("a sub emitter needs") -> "Саб-эмиттер: не выбран эмиттер, который рождать."
        message.contains("sub emitters form a loop") -> "Саб-эмиттеры зациклены (${message.substringAfter("loop: ")}): уберите одно из правил «При рождении», «Постоянно» или «По пути»."
        message.contains("cannot spawn into itself") -> "Эмиттер не может рождать сам себя при рождении, постоянно или по пути — только при смерти или столкновении."
        message.startsWith("a looping emitter needs a positive duration") -> "Зацикленному эмиттеру нужна длительность больше нуля."
        message.startsWith("a mesh renderer needs a model") -> "Отрисовка «Модель»: не выбрана модель."
        message.contains("do not fit a") -> "Кадров больше, чем ячеек флипбука: увеличьте колонки или строки."
        message.startsWith("unknown parameter") -> "Используется параметр, которого нет в разделе «Эффект → Параметры»: $message"
        message.startsWith("unknown emitter") || message.contains("no emitter named") -> "Ссылка на несуществующий эмиттер: $message"
        message.startsWith("must be between") -> "Значение вне допустимого диапазона: $message"
        else -> message
    }
    return if (emitter != null) "Эмиттер «$emitter»: $text" else text
}

@Composable
private fun SubEmitterSection(document: VfxDocument, state: VfxEditorState, emitter: JsonObject) {
    val colors = LocalUiTheme.current.colors
    val emitterName = VfxTree.name(emitter)
    val rules = VfxSubEmitters.ruleList(emitter)
    StackSection(
        state, "subs", "Саб-эмиттеры · частицы из частиц", GROUP_SUB,
        action = (if (state.addingRule) "Закрыть" else "+ Правило") to {
            state.addingRule = !state.addingRule
            if (state.addingRule) state.expanded["subs"] = true
        },
    ) {
        if (state.addingRule) {
            Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(1f).padding(4f).border(1f, colors.accent, 3f).background(colors.surfaceRaised)) {
                SubHeader("Когда рождать частицы другого эмиттера")
                for ((trigger, title) in VfxSubEmitters.TRIGGERS) {
                    Row(
                        modifier = Modifier
                            .width(UiLength.Percent(100f))
                            .padding(4f, 2f)
                            .gap(4f)
                            .alignItems(UiAlign.START, UiAlign.CENTER)
                            .cursor(UiCursorShape.POINTER)
                            .hovered { background(colors.surfaceHover) }
                            .onClick {
                                val target = VfxTree.emitterList(document.root).map { VfxTree.name(it) }.firstOrNull { it != emitterName && !VfxSubEmitters.isTarget(document.root, it) } ?: ""
                                VfxSubEmitters.addRule(emitter, trigger, target)
                                state.addingRule = false
                                document.edited()
                            },
                    ) {
                        Icon("add", 8f, colors.accent)
                        Column(modifier = Modifier.grow(1f).gap(0f)) {
                            Text(title, modifier = Modifier.textStyle(UiTextRole.BODY))
                            Text(TRIGGER_HINTS[trigger] ?: "", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
                        }
                    }
                }
            }
        }
        if (rules.isEmpty() && !state.addingRule) {
            Text(
                "Саб-эмиттер рождает частицы другого эмиттера из каждой частицы этого: искры при смерти, шлейф за полётом, брызги при ударе. Кнопка «+ Правило».",
                modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
            )
        }
        for ((index, rule) in rules.withIndex()) SubRuleCard(document, state, emitter, emitterName, index, rule)
    }
}

private val TRIGGER_HINTS = mapOf(
    "death" to "Взрыв искр, когда частица гаснет: фейерверк, осколки",
    "birth" to "Сопровождение при появлении: вспышка, кольцо",
    "collision" to "Брызги и пыль при ударе о блок",
    "over_time" to "Непрерывно из летящей частицы: дым, искры",
    "over_distance" to "Ровный шлейф: чем быстрее летит, тем гуще",
)

@Composable
private fun SubRuleCard(document: VfxDocument, state: VfxEditorState, emitter: JsonObject, emitterName: String, index: Int, rule: JsonObject) {
    val colors = LocalUiTheme.current.colors
    val trigger = VfxSubEmitters.trigger(rule)
    val target = VfxSubEmitters.target(rule)
    val effect = VfxTree.string(rule, "effect", "")
    val enabled = VfxSubEmitters.enabled(rule)
    val key = "sub:$emitterName#$index"
    val open = state.sectionExpanded(key, true)
    var menuAt by remember(key) { mutableStateOf<UiPoint?>(null) }
    val others = VfxTree.emitterList(document.root).map { VfxTree.name(it) }.filter { it != emitterName || trigger == "death" || trigger == "collision" }
    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(0f).border(1f, withAlpha(GROUP_SUB, 0x70), 3f).background(colors.surfaceRaised)) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).padding(3f, 2f).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Checkbox(enabled, { value ->
                if (value) rule.remove("enabled") else rule.addProperty("enabled", false)
                document.edited()
            })
            Row(
                modifier = Modifier.grow(1f).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER).cursor(UiCursorShape.POINTER)
                    .onClick { state.toggleSection(key, true) },
            ) {
                Icon(if (open) "chevron_down" else "chevron_right", 8f, colors.textMuted)
                Text(
                    "${VfxSubEmitters.SHORT[trigger] ?: trigger} → ${target.ifEmpty { effect.ifEmpty { "?" } }}",
                    modifier = Modifier.grow(1f).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS).textStyle(UiTextRole.BODY_STRONG)
                        .foreground(if (enabled) colors.text else colors.textMuted),
                )
            }
            Box(modifier = Modifier.onClick { event -> menuAt = UiPoint(event.x, event.y) }) {
                Icon("more_vertical", 9f, colors.textMuted)
            }
            com.dimalab.storymodengine.client.ui.IconButton("delete", {
                VfxTree.removeAt(VfxSubEmitters.rules(emitter), index)
                if (VfxSubEmitters.rules(emitter).size() == 0) emitter.remove(VfxSubEmitters.KEY)
                document.edited()
            }, size = 8f, tooltip = "Удалить правило")
            ContextMenu(
                menuAt,
                onDismiss = { menuAt = null },
                menu = menu {
                    item("Дублировать", image = "duplicate") {
                        menuAt = null
                        val array = VfxSubEmitters.rules(emitter)
                        array.add(rule.deepCopy())
                        VfxTree.move(array, array.size() - 1, index + 1)
                        document.edited()
                    }
                    if (target.isNotEmpty()) {
                        item("Перейти к «$target»", image = "link") {
                            menuAt = null
                            val at = VfxTree.emitterList(document.root).indexOfFirst { VfxTree.name(it) == target }
                            if (at >= 0) selectEmitter(document, state, at)
                        }
                    }
                    separator()
                    item("Удалить", image = "delete") {
                        menuAt = null
                        VfxTree.removeAt(VfxSubEmitters.rules(emitter), index)
                        if (VfxSubEmitters.rules(emitter).size() == 0) emitter.remove(VfxSubEmitters.KEY)
                        document.edited()
                    }
                },
            )
        }
        if (open) {
            Column(modifier = Modifier.width(UiLength.Percent(100f)).padding(6f, 3f).gap(3f)) {
                FieldRow("Когда") {
                    Dropdown(
                        options = VfxSubEmitters.TRIGGERS.keys.toList(),
                        selected = trigger,
                        onSelect = { next ->
                            if (next != trigger) {
                                rule.addProperty("on", next)
                                if (!VfxSubEmitters.continuous(next)) {
                                    rule.remove("max_per_step")
                                    rule.remove("spacing")
                                }
                                rule.addProperty("count", VfxSubEmitters.defaultCount(next))
                                document.edited()
                            }
                        },
                        label = { VfxSubEmitters.TRIGGERS[it] ?: it },
                        modifier = Modifier.width(UiLength.Percent(100f)),
                    )
                }
                if (effect.isNotEmpty() && target.isEmpty()) {
                    FieldRow("Запускает эффект") {
                        Text(effect, modifier = Modifier.textStyle(UiTextRole.BODY).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS))
                    }
                } else {
                    FieldRow("Кого рождать", "эмиттер, чьи частицы появятся из частиц «$emitterName»") {
                        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                            if (others.isNotEmpty()) {
                                Box(modifier = Modifier.grow(1f)) {
                                    Dropdown(
                                        options = others,
                                        selected = target.takeIf { it in others },
                                        onSelect = { name ->
                                            rule.addProperty("emitter", name)
                                            document.edited()
                                        },
                                        label = { it },
                                        modifier = Modifier.width(UiLength.Percent(100f)),
                                    )
                                }
                            }
                            SmallButton("+ Новый") {
                                val created = createSubEmitter(document, emitterName, trigger)
                                rule.addProperty("emitter", created)
                                document.edited()
                            }
                        }
                    }
                    if (target.isEmpty() || target !in others) {
                        Text(
                            "Выберите эмиттер или создайте новый кнопкой «+ Новый».",
                            modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).foreground(colors.warning),
                        )
                    }
                }
                for (field in VfxFieldSchema.subRuleFields[trigger] ?: emptyList()) VfxFieldEditor(document, rule, field)
                SubHeader("Наследовать от родительской частицы · 0 — нет, 1 — полностью")
                val inherit = VfxTree.obj(rule, "inherit")
                for (field in VfxFieldSchema.subInheritFields) VfxFieldEditor(document, inherit, field)
            }
        }
    }
}

@Composable
private fun SubTargetBanner(document: VfxDocument, state: VfxEditorState, emitter: JsonObject, links: List<VfxSubLink>) {
    val colors = LocalUiTheme.current.colors
    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(2f).padding(4f, 3f).border(1f, withAlpha(GROUP_SUB, 0x90), 3f).background(withAlpha(GROUP_SUB, 0x22))) {
        Text("Это саб-эмиттер: его частицы рождаются из частиц другого эмиттера", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
        for (link in links) {
            Row(
                modifier = Modifier
                    .width(UiLength.Percent(100f))
                    .gap(3f)
                    .alignItems(UiAlign.START, UiAlign.CENTER)
                    .cursor(UiCursorShape.POINTER)
                    .hovered { background(colors.surfaceHover) }
                    .onClick {
                        val at = VfxTree.emitterList(document.root).indexOfFirst { it === link.parent }
                        if (at >= 0) selectEmitter(document, state, at)
                    },
            ) {
                Icon("chevron_left", 8f, GROUP_SUB)
                Text(VfxSubEmitters.summary(link), modifier = Modifier.grow(1f).textStyle(UiTextRole.BODY))
            }
        }
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Checkbox(VfxSubEmitters.spawnsItself(emitter), { value ->
                val spawn = VfxTree.spawn(emitter)
                if (value) spawn.addProperty("self", true) else spawn.remove("self")
                document.edited()
            })
            Text("Также рождать частицы самостоятельно", modifier = Modifier.grow(1f).textStyle(UiTextRole.BODY))
        }
    }
}

private fun createSubEmitter(document: VfxDocument, parentName: String, trigger: String): String {
    val tree = com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxObjectTree.nodes(document.root)
    val emitters = tree ?: VfxTree.emitters(document.root)
    val emitter = JsonObject()
    if (tree != null) emitter.addProperty("type", com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.EMITTER.id)
    val name = VfxTree.uniqueName(document.root, "$parentName ${VfxSubEmitters.SHORT[trigger] ?: "саб"}")
    emitter.addProperty("name", name)
    emitter.addProperty("duration", 1)
    emitter.addProperty("max", 1000)
    emitter.add("spawn", JsonObject())
    val shape = JsonObject()
    shape.addProperty("type", "point")
    emitter.add("shape", shape)
    val init = JsonObject()
    val lifetime = JsonArray()
    lifetime.add(0.3)
    lifetime.add(0.7)
    init.add("lifetime", lifetime)
    init.addProperty("size", 0.08)
    val velocity = JsonObject()
    velocity.addProperty("direction", if (VfxSubEmitters.continuous(trigger)) "up" else "random")
    val speed = JsonArray()
    speed.add(if (VfxSubEmitters.continuous(trigger)) 0.1 else 1.0)
    speed.add(if (VfxSubEmitters.continuous(trigger)) 0.4 else 3.0)
    velocity.add("speed", speed)
    init.add("velocity", velocity)
    emitter.add("init", init)
    val modules = JsonArray()
    val fade = JsonObject()
    fade.addProperty("type", "alpha_over_life")
    val curve = JsonArray()
    curve.add(JsonArray().also { it.add(0); it.add(1) })
    curve.add(JsonArray().also { it.add(1); it.add(0) })
    fade.add("curve", curve)
    modules.add(fade)
    emitter.add("modules", modules)
    val renderer = JsonObject()
    renderer.addProperty("type", "sprite")
    renderer.addProperty("texture", "storymodengine:vfx/spark")
    renderer.addProperty("blend", "additive")
    renderer.addProperty("emissive", true)
    emitter.add("renderer", renderer)
    emitters.add(emitter)
    return name
}

@Composable
private fun BurstList(document: VfxDocument, emitter: JsonObject) {
    val colors = LocalUiTheme.current.colors
    val bursts = com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxTimelineOps.bursts(emitter)
    if (bursts == null || bursts.size() == 0) {
        Text(
            "Вспышек нет. «+ Вспышка» или двойной клик по строке эмиттера на таймлайне.",
            modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
        )
        return
    }
    for (index in 0 until bursts.size()) {
        val burst = bursts.get(index).takeIf { it.isJsonObject }?.asJsonObject ?: continue
        Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(2f).padding(4f, 3f).border(1f, colors.border, 3f).background(colors.surfaceRaised)) {
            Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                Text("Вспышка ${index + 1}", modifier = Modifier.grow(1f).textStyle(UiTextRole.BODY_STRONG))
                com.dimalab.storymodengine.client.ui.IconButton("delete", {
                    VfxTree.removeAt(bursts, index)
                    document.edited()
                }, size = 8f, tooltip = "Удалить вспышку")
            }
            for (field in VfxFieldSchema.burstFields) VfxFieldEditor(document, burst, field)
        }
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
            .textWrap(false)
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

internal fun addEmitter(document: VfxDocument, state: VfxEditorState) {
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
    document.edited()
    val index = VfxTree.emitterList(document.root).size - 1
    selectEmitter(document, state, index)
}

private fun addModule(document: VfxDocument, emitter: JsonObject, type: String) {
    val module = JsonObject()
    module.addProperty("type", type)
    val schema = VfxFieldSchema.module(type)
    if (schema != null) {
        for (field in schema.fields) applyFieldDefault(module, field)
    }
    VfxTree.modules(emitter).add(module)
    document.edited()
}

private fun format(value: Float): String = String.format(Locale.ROOT, "%.2f", value)

private fun formatSpeed(value: Float): String = if (value == value.toInt().toFloat()) value.toInt().toString() else value.toString()
