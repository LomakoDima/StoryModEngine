package com.dimalab.storymodengine.client.editor.cutscene

import androidx.compose.runtime.Composable
import com.dimalab.storymodengine.client.editor.assets.AssetIndex
import com.dimalab.storymodengine.client.editor.assets.AssetKind
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Button
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Divider
import com.dimalab.storymodengine.client.ui.Dropdown
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.IconButton
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.NumberField
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Sequencer
import com.dimalab.storymodengine.client.ui.SequencerPlayback
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiButtonVariant
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha

private const val NO_CAMERA = "—"

@Composable
fun CutscenePanel() {
    val document = CutsceneEditing.document
    val session = CutsceneEditing.session
    if (document == null || session == null) {
        EmptyState()
        return
    }
    document.revision
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).gap(0f)) {
        Header(document)
        Divider()
        if (!document.editable) {
            LegacyNotice(document)
            return@Column
        }
        document.problem?.let { problem ->
            Text(
                "Ошибка разбора: $problem",
                modifier = Modifier.width(UiLength.Percent(100f)).padding(UiSpacing.SM, UiSpacing.XXS)
                    .textStyle(UiTextRole.CAPTION, LocalUiTheme.current.colors.danger),
            )
        }
        ShotStrip(session)
        Divider()
        OriginStrip(session)
        Divider()
        Box(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f)) {
            Sequencer(
                controller = session.timeline,
                playback = SequencerPlayback(
                    playing = CutsceneEditing.playing,
                    onPlayPause = { CutsceneEditing.togglePlay() },
                    onStep = { CutsceneEditing.step(it) },
                    onRestart = { CutsceneEditing.restart() },
                ),
                actions = { CameraActions() },
                clipInspector = { lane, clip -> CutsceneClipInspector(session, lane, clip) },
                inlineInspector = false,
            )
            androidx.compose.runtime.SideEffect { SequencerDetails.observe() }
        }
    }
}

@Composable
private fun Header(document: CutsceneDocument) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    Row(
        modifier = Modifier
            .size(UiLength.Percent(100f), UiLength.Px(theme.metrics.controlHeight + UiSpacing.XS))
            .padding(UiSpacing.SM, 0f)
            .gap(UiSpacing.XS)
            .background(colors.surfaceRaised)
            .alignItems(UiAlign.START, UiAlign.CENTER),
    ) {
        Icon("sequencer", 10f, colors.accent)
        Text(
            document.title + if (document.dirty) " •" else "",
            modifier = Modifier.textWrap(false).textStyle(UiTextRole.BODY_STRONG),
        )
        if (document.container) {
            Dropdown(
                options = document.names,
                selected = document.current,
                onSelect = { CutsceneEditing.selectCutscene(it) },
                modifier = Modifier.width(UiLength.Px(96f)),
            )
            IconButton("add", { CutsceneEditing.addCutscene() }, enabled = document.editable, tooltip = "Новая катсцена в этом файле")
            IconButton("rename", { CutsceneCreation.openRename(document.current) }, enabled = document.editable, tooltip = "Переименовать катсцену")
            IconButton(
                "delete",
                { CutsceneEditing.removeCutscene(document.current) },
                enabled = document.editable && document.names.size > 1,
                tooltip = "Удалить катсцену из файла (Ctrl+Z вернёт)",
            )
        }
        Text(
            "${document.cutsceneId} · v${document.version}" + if (document.inProject) "" else " · из мода",
            modifier = Modifier.grow(1f).textOverflow(UiTextOverflow.ELLIPSIS).textStyle(UiTextRole.CAPTION, colors.textMuted),
        )
        val missing = CutsceneDependencies.missing(document.file)
        if (missing.isNotEmpty()) {
            com.dimalab.storymodengine.client.ui.Tooltip(missing.joinToString("\n") { CutsceneDependencies.describe(it) }, delayMillis = 200L) {
                Text(
                    "⚠ не найдено: ${missing.size}",
                    modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, colors.warning),
                )
            }
        }
        if (!document.container) {
            IconButton(
                "export",
                { CutsceneEditing.convertToContainer() },
                enabled = document.editable,
                tooltip = "Преобразовать в .${com.dimalab.storymodengine.common.cinematic.format.SmeCutscene.EXTENSION}",
            )
        } else {
            IconButton(
                "camera_preview",
                { CutsceneEditing.captureThumbnail() },
                tooltip = "Снять превью для «Контента» из вьюпорта (включите «Смотреть через камеру» для кадра катсцены)",
            )
        }
        IconButton("undo", { CutsceneEditing.undo() }, enabled = document.history.canUndo, tooltip = "Отменить (Ctrl+Z)")
        IconButton("redo", { CutsceneEditing.redo() }, enabled = document.history.canRedo, tooltip = "Повторить (Ctrl+Y)")
        IconButton("save", { document.save() }, enabled = document.editable && document.dirty, tooltip = document.saveHint)
        IconButton("play", { CutsceneEditing.playInGame() }, enabled = document.compiled != null, tooltip = "Сохранить и проиграть в игре")
        IconButton("render", { RenderDialog.show() }, enabled = document.compiled != null, tooltip = "Рендер в MP4")
        IconButton("record", { com.dimalab.storymodengine.client.replay.ReplayRecordFlow.open() }, tooltip = "Записать дубль (replay) — потом он ляжет в эту катсцену")
        IconButton("close", { CutsceneEditing.requestClose() }, tooltip = "Закрыть катсцену")
    }
}

@Composable
private fun LegacyNotice(document: CutsceneDocument) {
    val colors = LocalUiTheme.current.colors
    Column(modifier = Modifier.width(UiLength.Percent(100f)).padding(UiSpacing.MD, UiSpacing.SM).gap(UiSpacing.SM)) {
        Text(
            "Катсцена в формате v1: кадры по тикам, без кривых. Секвенсер работает с форматом v2.",
            modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.BODY, colors.text),
        )
        Text(
            "Преобразование переведёт тики в секунды, ключи камеры станут линейными кривыми, остальное сохранится. " +
                "Файл запишется в «SME Project» при сохранении.",
            modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.textMuted),
        )
        Button("Преобразовать в v2", { document.convertToV2() }, variant = UiButtonVariant.PRIMARY)
    }
}

@Composable
private fun ShotStrip(session: CutsceneSession) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val count = session.shotCount()
    val selected = session.selectedShot.coerceIn(0, (count - 1).coerceAtLeast(0))
    val shot = session.shotJson(selected)
    Row(
        modifier = Modifier
            .size(UiLength.Percent(100f), UiLength.Px(theme.metrics.controlHeight + UiSpacing.XS))
            .padding(UiSpacing.SM, 0f)
            .gap(UiSpacing.XS)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .scrollable(horizontal = true),
    ) {
        Text("Кадры", modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, colors.textMuted))
        for (index in 0 until count) {
            Chip("${index + 1}", index == selected) {
                session.selectedShot = index
                val start = session.shotJson(index)?.let { CutsceneJson.number(it, "start", 0f) } ?: 0f
                session.timeline.seek(start)
            }
        }
        IconButton("add", { session.addShot() }, tooltip = "Новый кадр после последнего")
        if (shot != null) {
            Divider(vertical = true, modifier = Modifier.size(UiLength.Px(1f), UiLength.Px(14f)))
            Label("Начало")
            NumberField(
                CutsceneJson.number(shot, "start", 0f).toDouble(),
                { session.setShotTiming(selected, it.toFloat(), null) },
                min = 0.0, step = 0.05, decimals = 2,
                modifier = Modifier.width(UiLength.Px(52f)),
            )
            Label("Длит.")
            NumberField(
                CutsceneJson.number(shot, "duration", 1f).toDouble(),
                { session.setShotTiming(selected, null, it.toFloat()) },
                min = 0.05, step = 0.05, decimals = 2,
                modifier = Modifier.width(UiLength.Px(52f)),
            )
            val transition = ShotTransition.of(CutsceneJson.string(shot, "transition", "cut"))
            Label("Переход")
            Dropdown(
                options = ShotTransition.entries.toList(),
                selected = transition,
                onSelect = { session.setTransition(selected, it) },
                label = { it.title },
                modifier = Modifier.width(UiLength.Px(92f)),
            )
            if (transition != ShotTransition.CUT) {
                NumberField(
                    CutsceneJson.number(shot, "transitionDuration", 0f).toDouble(),
                    { session.setTransitionDuration(selected, it.toFloat()) },
                    min = 0.0, step = 0.05, decimals = 2,
                    modifier = Modifier.width(UiLength.Px(48f)),
                )
            }
            Label("Камера")
            val cameras = listOf(NO_CAMERA) + CutsceneEditing.cameraActors().map { it.actorName() }.filter { it.isNotBlank() }.distinct()
            val bound = session.cameraBinding(selected)
            Dropdown(
                options = if (bound != null && bound !in cameras) cameras + bound else cameras,
                selected = bound ?: NO_CAMERA,
                onSelect = { session.bindCamera(selected, it.takeIf { name -> name != NO_CAMERA }) },
                modifier = Modifier.width(UiLength.Px(110f)),
            )
            IconButton("delete", { session.removeShot(selected) }, enabled = count > 1, tooltip = "Удалить кадр")
        }
    }
}

@Composable
private fun OriginStrip(session: CutsceneSession) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val origin = CutsceneJson.origin(session.document.root)
    Row(
        modifier = Modifier
            .size(UiLength.Percent(100f), UiLength.Px(theme.metrics.controlHeight + UiSpacing.XS))
            .padding(UiSpacing.SM, 0f)
            .gap(UiSpacing.XS)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .scrollable(horizontal = true),
    ) {
        Icon("pin", 9f, colors.textMuted)
        Text("Начало координат", modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, colors.textMuted))
        OriginField("X", origin.x()) { session.setOrigin(it, origin.y(), origin.z(), origin.yaw(), false) }
        OriginField("Y", origin.y()) { session.setOrigin(origin.x(), it, origin.z(), origin.yaw(), false) }
        OriginField("Z", origin.z()) { session.setOrigin(origin.x(), origin.y(), it, origin.yaw(), false) }
        OriginField("Поворот", origin.yaw()) { session.setOrigin(origin.x(), origin.y(), origin.z(), it, false) }
        Button("Перенести сюда", { CutsceneEditing.originHere(false) }, variant = UiButtonVariant.GHOST, icon = "home")
        Button("Перепривязать сюда", { CutsceneEditing.originHere(true) }, variant = UiButtonVariant.GHOST, icon = "pin")
    }
}

@Composable
private fun OriginField(label: String, value: Float, onChange: (Float) -> Unit) {
    Label(label)
    NumberField(
        value.toDouble(),
        { onChange(it.toFloat()) },
        step = 0.5, decimals = 2,
        modifier = Modifier.width(UiLength.Px(60f)),
    )
}

@Composable
private fun CameraActions() {
    IconButton("camera", { CutsceneEditing.keyFromCamera() }, tooltip = "Ключ из актёра-камеры (привязанной к кадру или выделенной)")
    IconButton("keyframe_add", { CutsceneEditing.keyFromView() }, enabled = !CutsceneEditing.lookThrough, tooltip = "Ключ из вида редактора")
    IconButton(
        "focus",
        { CutsceneEditing.changeLookThrough(!CutsceneEditing.lookThrough) },
        selected = CutsceneEditing.lookThrough,
        tooltip = "Смотреть через камеру катсцены",
    )
    IconButton(
        "curve",
        { CutsceneEditing.showPath = !CutsceneEditing.showPath },
        selected = CutsceneEditing.showPath,
        tooltip = "Путь камеры во вьюпорте",
    )
    IconButton(
        "light",
        { CutsceneEditing.previewWorld = !CutsceneEditing.previewWorld },
        selected = CutsceneEditing.previewWorld,
        tooltip = "Превью окружения, эффектов экрана, звука и VFX",
    )
}

@Composable
private fun Label(text: String) {
    Text(text, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, LocalUiTheme.current.colors.textMuted))
}

@Composable
private fun Chip(label: String, active: Boolean, onClick: () -> Unit) {
    val colors = LocalUiTheme.current.colors
    Box(
        modifier = Modifier
            .padding(UiSpacing.XS, UiSpacing.XXS)
            .borderRadius(3f)
            .background(if (active) withAlpha(colors.accent, 0x90) else colors.surfaceRaised)
            .cursor(UiCursorShape.POINTER)
            .hovered { background(if (active) colors.accent else colors.surfaceHover) }
            .onClick { onClick() },
    ) {
        Text(label, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, if (active) colors.onAccent else colors.text))
    }
}

@Composable
private fun EmptyState() {
    val colors = LocalUiTheme.current.colors
    val cutscenes = AssetIndex.snapshot?.all?.filter { it.kind == AssetKind.CUTSCENE }?.distinctBy { it.key }.orEmpty()
    Column(
        modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(UiSpacing.MD, UiSpacing.SM)
            .gap(UiSpacing.XS).scrollable(vertical = true),
    ) {
        Text("Катсцена не открыта", modifier = Modifier.textStyle(UiTextRole.BODY_STRONG))
        Text(
            "Откройте катсцену двойным щелчком в «Контенте» (папка «Катсцены») или создайте новую.",
            modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.textMuted),
        )
        Button("Новая катсцена…", { CutsceneCreation.open() }, variant = UiButtonVariant.PRIMARY, icon = "add")
        for (entry in cutscenes) {
            Row(
                modifier = Modifier
                    .size(UiLength.Percent(100f), UiLength.Px(LocalUiTheme.current.metrics.rowHeight))
                    .padding(UiSpacing.XS, 0f)
                    .gap(UiSpacing.XS)
                    .cursor(UiCursorShape.POINTER)
                    .hovered { background(colors.surfaceHover) }
                    .alignItems(UiAlign.START, UiAlign.CENTER)
                    .onClick { CutsceneEditing.open(entry) },
            ) {
                Icon("sequencer", 9f, colors.textMuted)
                Text("${entry.id.namespace}:${entry.name}", modifier = Modifier.grow(1f).textOverflow(UiTextOverflow.ELLIPSIS))
                Text(entry.source.title, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, colors.textDisabled))
            }
        }
    }
}
