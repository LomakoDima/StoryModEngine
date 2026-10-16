package com.dimalab.storymodengine.client.editor.assetedit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.docs.ItemBlockDocument
import com.dimalab.storymodengine.client.editor.assetedit.docs.ModelDocument
import com.dimalab.storymodengine.client.editor.assetedit.docs.SoundEventDocument
import com.dimalab.storymodengine.client.editor.assetedit.docs.SoundFileDocument
import com.dimalab.storymodengine.client.editor.assetedit.docs.TextDocument
import com.dimalab.storymodengine.client.editor.assetedit.docs.TextureDocument
import com.dimalab.storymodengine.client.editor.assetedit.docs.VfxDocument
import com.dimalab.storymodengine.client.editor.assetedit.editors.rememberItemBlockParts
import com.dimalab.storymodengine.client.editor.assetedit.editors.rememberModelParts
import com.dimalab.storymodengine.client.editor.assetedit.editors.rememberSoundParts
import com.dimalab.storymodengine.client.editor.assetedit.editors.rememberTextParts
import com.dimalab.storymodengine.client.editor.assetedit.editors.rememberTextureParts
import com.dimalab.storymodengine.client.editor.assetedit.editors.rememberVfxParts
import com.dimalab.storymodengine.client.editor.assets.AssetKind
import com.dimalab.storymodengine.client.editor.assets.modelNameOf
import com.dimalab.storymodengine.client.editor.assets.revealInContentBrowser
import com.dimalab.storymodengine.client.editor.viewport.EditorViewport
import com.dimalab.storymodengine.client.ui.textAlign
import com.dimalab.storymodengine.client.ui.transitions
import com.dimalab.storymodengine.client.ui.centerItems
import com.dimalab.storymodengine.client.ui.UiRadius
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.CollapsibleSection
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.inputTransparent
import com.dimalab.storymodengine.client.ui.shrink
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
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.clip
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.height
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.onDrag
import com.dimalab.storymodengine.client.ui.opacity
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import net.minecraft.client.Minecraft

class AssetEditorParts(
    val viewport: @Composable () -> Unit,
    val actions: (@Composable () -> Unit)? = null,
    val header: (@Composable () -> Unit)? = null,
    val left: (@Composable () -> Unit)? = null,
    val leftTitle: String = "",
    val bottom: (@Composable () -> Unit)? = null,
    val bottomTitle: String = "",
    val details: (@Composable () -> Unit)? = null,
)

private object HostLayout {
    val left = mutableStateMapOf<AssetKind, Float>()
    val right = mutableStateMapOf<AssetKind, Float>()
    val bottom = mutableStateMapOf<AssetKind, Float>()
}

val ViewportBackground = com.dimalab.storymodengine.client.ui.UiTheme.Dark.colors.surfaceSunken
val PanelBackground = com.dimalab.storymodengine.client.ui.UiTheme.Dark.colors.surface
val HeaderBackground = com.dimalab.storymodengine.client.ui.UiTheme.Dark.colors.surfaceRaised

@Composable
fun AssetEditorHost(document: AssetDocument) {
    val colors = LocalUiTheme.current.colors
    val parts = when (document) {
        is TextureDocument -> rememberTextureParts(document)
        is SoundEventDocument -> rememberSoundParts(document)
        is SoundFileDocument -> rememberSoundParts(document)
        is ModelDocument -> rememberModelParts(document)
        is VfxDocument -> rememberVfxParts(document)
        is com.dimalab.storymodengine.client.editor.assetedit.docs.RecipeDocument ->
            com.dimalab.storymodengine.client.editor.assetedit.editors.rememberRecipeParts(document)
        is ItemBlockDocument -> rememberItemBlockParts(document)
        is com.dimalab.storymodengine.client.editor.assetedit.docs.ReplayDocument ->
            com.dimalab.storymodengine.client.editor.assetedit.editors.rememberReplayParts(document)
        is com.dimalab.storymodengine.client.editor.assetedit.docs.VideoDocument ->
            com.dimalab.storymodengine.client.editor.assetedit.editors.rememberVideoParts(document)
        is com.dimalab.storymodengine.client.editor.assetedit.docs.ItemDocument ->
            com.dimalab.storymodengine.client.editor.assetedit.editors.rememberItemParts(document)
        is com.dimalab.storymodengine.client.editor.assetedit.docs.CreativeTabsDocument ->
            com.dimalab.storymodengine.client.editor.assetedit.editors.rememberCreativeTabsParts(document)
        is com.dimalab.storymodengine.client.editor.assetedit.docs.NpcDocument ->
            com.dimalab.storymodengine.client.editor.assetedit.editors.rememberNpcParts(document)
        is com.dimalab.storymodengine.client.editor.assetedit.docs.ScriptDocument ->
            com.dimalab.storymodengine.client.editor.assetedit.editors.rememberScriptParts(document)
        is TextDocument -> rememberTextParts(document)
        else -> AssetEditorParts(viewport = { EmptyHint("Нет редактора для этого типа") })
    }
    val kind = document.entry.kind
    val leftWidth = HostLayout.left[kind] ?: 190f
    val rightWidth = HostLayout.right[kind] ?: 270f
    val bottomHeight = HostLayout.bottom[kind] ?: 120f

    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).background(0xFF101216.toInt())) {
        HostToolbar(document, parts.actions)
        Row(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f)) {
            val left = parts.left
            if (left != null) {
                Panel(parts.leftTitle, Modifier.size(UiLength.Px(leftWidth), UiLength.Percent(100f))) { left() }
                Splitter(vertical = true) { delta -> HostLayout.left[kind] = (leftWidth + delta).coerceIn(120f, 420f) }
            }
            Column(modifier = Modifier.grow(1f).height(UiLength.Percent(100f))) {
                Column(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).border(1f, withAlpha(colors.border, 0x50), 0f)) {
                    val header = parts.header
                    if (header != null) {
                        Row(
                            modifier = Modifier
                                .width(UiLength.Percent(100f))
                                .padding(4f, 2f)
                                .gap(4f)
                                .alignItems(UiAlign.START, UiAlign.CENTER)
                                .clip()
                                .background(HeaderBackground),
                        ) { header() }
                    }
                    Box(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).clip().background(ViewportBackground)) {
                        parts.viewport()
                    }
                }
                val bottom = parts.bottom
                if (bottom != null) {
                    Splitter(vertical = false) { delta -> HostLayout.bottom[kind] = (bottomHeight - delta).coerceIn(60f, 360f) }
                    Panel(parts.bottomTitle, Modifier.size(UiLength.Percent(100f), UiLength.Px(bottomHeight))) { bottom() }
                }
            }
            Splitter(vertical = true) { delta -> HostLayout.right[kind] = (rightWidth - delta).coerceIn(200f, 460f) }
            DetailsPanel(document, parts.details, Modifier.size(UiLength.Px(rightWidth), UiLength.Percent(100f)))
        }
    }
}

@Composable
private fun HostToolbar(document: AssetDocument, actions: (@Composable () -> Unit)?) {
    val colors = LocalUiTheme.current.colors
    val entry = document.entry
    Row(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(4f, 2f)
            .gap(2f)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .background(HeaderBackground)
            .border(1f, withAlpha(colors.border, 0x60), 0f),
    ) {
        if (document.editable) {
            BigToolButton("save", "Сохранить", "Сохранить в «${ProjectPack.NAME}» (Ctrl+S)", enabled = document.dirty && !document.saving, highlight = document.dirty) { document.save() }
            BigToolButton("undo", "Откатить", "Отменить несохранённые изменения", enabled = document.dirty) { document.revert() }
        }
        BigToolButton("refresh", "Перечитать", "Загрузить заново с диска", enabled = !document.dirty) { document.load() }
        ToolbarDivider()
        BigToolButton("folder_open", "В контенте", "Показать в браузере контента") { revealInContentBrowser(entry) }
        BigToolButton("copy", "ID", "Копировать ID") {
            Minecraft.getInstance().keyboardHandler.clipboard = modelNameOf(entry) ?: entry.id.toString()
        }
        ToolbarDivider()
        val fullscreen = AssetEditorFullscreen.hosts(document)
        BigToolButton(
            if (fullscreen) "collapse" else "fullscreen",
            if (fullscreen) "Панели сцены" else "Во весь экран",
            if (fullscreen) "Вернуть панели Сцена, Детали, История и Мир (Esc)" else "Скрыть панели Сцена, Детали, История и Мир",
            active = fullscreen,
        ) { AssetEditorFullscreen.toggle(document) }
        if (actions != null) {
            ToolbarDivider()
            actions()
        }
        Box(modifier = Modifier.grow(1f))
        Column(modifier = Modifier.gap(1f).padding(0f, 0f, 6f, 0f).alignItems(UiAlign.END, UiAlign.CENTER)) {
            Row(modifier = Modifier.gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                if (document.dirty) DirtyDot(6f)
                Icon(document.icon, 11f, colors.accentHover)
                Text(document.title, modifier = Modifier.textWrap(false).fontStyle(bold = true))
            }
            Text("${entry.kind.title} · ${modelNameOf(entry) ?: entry.id}", modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
        }
    }
}

@Composable
fun BigToolButton(icon: String, label: String, tooltip: String, enabled: Boolean = true, active: Boolean = false, highlight: Boolean = false, onClick: () -> Unit) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val metrics = theme.metrics
    Tooltip(tooltip, delayMillis = 400L, alignment = UiPopupAlignment.BELOW_START) {
        Column(
            modifier = Modifier
                .width(UiLength.Px(metrics.iconLarge * 3.6f))
                .shrink(false)
                .padding(UiSpacing.XXS, UiSpacing.XS)
                .gap(UiSpacing.XXS)
                .centerItems()
                .borderRadius(UiRadius.SM)
                .background(if (active) withAlpha(colors.accent, 0x60) else if (highlight) colors.accentSubtle else 0)
                .opacity(if (enabled) 1f else 0.4f)
                .cursor(if (enabled) UiCursorShape.POINTER else UiCursorShape.DEFAULT)
                .then(theme.transitions("background"))
                .hovered { background(if (enabled) (if (active) withAlpha(colors.accent, 0x80) else colors.surfaceHover) else 0) }
                .onClick { if (enabled) onClick() },
        ) {
            Icon(icon, metrics.iconLarge, if (active || highlight) colors.accent else colors.text)
            Text(
                label,
                modifier = Modifier
                    .width(UiLength.Percent(100f))
                    .textWrap(false)
                    .textOverflow(UiTextOverflow.ELLIPSIS)
                    .textAlign(UiAlign.CENTER)
                    .textStyle(UiTextRole.CAPTION, if (active) colors.text else colors.textMuted),
            )
        }
    }
}

@Composable
fun ToolbarDivider() {
    val colors = LocalUiTheme.current.colors
    Box(modifier = Modifier.size(UiLength.Px(1f), UiLength.Px(26f)).background(withAlpha(colors.border, 0x80)))
}

@Composable
fun HeaderToggle(label: String, active: Boolean, icon: String? = null, onClick: () -> Unit) {
    val colors = LocalUiTheme.current.colors
    Row(
        modifier = Modifier
            .shrink(false)
            .padding(5f, 2f)
            .gap(3f)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .borderRadius(3f)
            .background(if (active) withAlpha(colors.accent, 0x70) else withAlpha(0xFF000000.toInt(), 0x40))
            .cursor(UiCursorShape.POINTER)
            .hovered { background(if (active) withAlpha(colors.accent, 0x90) else colors.surfaceHover) }
            .onClick { onClick() },
    ) {
        if (icon != null) Icon(icon, 8f, if (active) colors.text else colors.textMuted)
        Text(label, modifier = Modifier.textWrap(false).textStyle(UiTextRole.BODY).foreground(if (active) colors.text else colors.textMuted))
    }
}

@Composable
fun HeaderLabel(text: String, fixed: Boolean = true, width: Float? = null) {
    val colors = LocalUiTheme.current.colors
    val sized = if (width != null) Modifier.width(UiLength.Px(width)) else Modifier
    Text(
        text,
        modifier = sized.shrink(!fixed).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS).textStyle(UiTextRole.BODY).foreground(colors.textMuted),
    )
}

@Composable
private fun Panel(title: String, modifier: Modifier, content: @Composable () -> Unit) {
    val colors = LocalUiTheme.current.colors
    Column(modifier = modifier.background(PanelBackground)) {
        if (title.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .width(UiLength.Percent(100f))
                    .padding(6f, 3f)
                    .alignItems(UiAlign.START, UiAlign.CENTER)
                    .background(HeaderBackground)
                    .border(1f, withAlpha(colors.border, 0x40), 0f),
            ) {
                Text(title, modifier = Modifier.textWrap(false).textStyle(UiTextRole.BODY).fontStyle(bold = true).foreground(colors.textMuted))
            }
        }
        Box(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f)) { content() }
    }
}

@Composable
private fun Splitter(vertical: Boolean, onDelta: (Float) -> Unit) {
    val colors = LocalUiTheme.current.colors
    Box(
        modifier = Modifier
            .size(if (vertical) UiLength.Px(3f) else UiLength.Percent(100f), if (vertical) UiLength.Percent(100f) else UiLength.Px(3f))
            .background(0xFF0C0E11.toInt())
            .cursor(if (vertical) UiCursorShape.RESIZE_EW else UiCursorShape.RESIZE_NS)
            .hovered { background(withAlpha(colors.accent, 0x90)) }
            .onDrag { event -> onDelta(if (vertical) event.localX - 1.5f else event.localY - 1.5f) },
    )
}

@Composable
private fun DetailsPanel(document: AssetDocument, extra: (@Composable () -> Unit)?, modifier: Modifier) {
    val colors = LocalUiTheme.current.colors
    var query by remember { mutableStateOf("") }
    val revision = document.revision
    val info = remember(document, revision) { document.info() }
    var fileOpen by remember { mutableStateOf(true) }
    var infoOpen by remember { mutableStateOf(true) }
    Column(modifier = modifier.background(PanelBackground)) {
        Row(
            modifier = Modifier
                .width(UiLength.Percent(100f))
                .padding(6f, 3f)
                .gap(4f)
                .alignItems(UiAlign.START, UiAlign.CENTER)
                .background(HeaderBackground)
                .border(1f, withAlpha(colors.border, 0x40), 0f),
        ) {
            Icon("properties", 9f, colors.textMuted)
            Text("Детали", modifier = Modifier.textWrap(false).textStyle(UiTextRole.BODY).fontStyle(bold = true).foreground(colors.textMuted))
        }
        Column(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).padding(5f).gap(5f).scrollable()) {
            TextField(query, { query = it }, placeholder = "Поиск свойств…", modifier = Modifier.width(UiLength.Percent(100f)))
            document.error?.let { Banner("error", colors.danger, "Не удалось открыть: $it") }
            if (!document.editable && document.error == null) Banner("lock", colors.textMuted, "Только просмотр")
            SaveBar(document)
            PropertyGrid(document, compact = false, labelWidth = 84f, filter = query)
            if (query.isBlank() && extra != null) extra()
            val needle = query.trim().lowercase()
            val fileLines = listOf("ID" to (modelNameOf(document.entry) ?: document.entry.id.toString()), "Тип" to document.entry.kind.title, "Источник" to document.entry.source.title)
                .filter { needle.isEmpty() || it.first.lowercase().contains(needle) || it.second.lowercase().contains(needle) }
            if (fileLines.isNotEmpty()) {
                CollapsibleSection("Файл", fileOpen, { fileOpen = !fileOpen }) {
                    Box(modifier = Modifier.width(UiLength.Percent(100f)).padding(2f, 2f, 0f, 2f)) { InfoGrid(fileLines, labelWidth = 70f) }
                }
            }
            val infoLines = info.filter { needle.isEmpty() || it.first.lowercase().contains(needle) || it.second.lowercase().contains(needle) }
            if (infoLines.isNotEmpty()) {
                CollapsibleSection("Сведения", infoOpen, { infoOpen = !infoOpen }) {
                    Box(modifier = Modifier.width(UiLength.Percent(100f)).padding(2f, 2f, 0f, 2f)) { InfoGrid(infoLines, labelWidth = 70f) }
                }
            }
        }
    }
}

@Composable
fun DetailsSection(title: String, content: @Composable () -> Unit) {
    var open by remember(title) { mutableStateOf(true) }
    CollapsibleSection(title, open, { open = !open }) {
        Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(2f).padding(2f, 2f, 0f, 2f)) { content() }
    }
}

@Composable
fun ToolbarButton(icon: String, label: String?, tooltip: String, enabled: Boolean = true, primary: Boolean = false, active: Boolean = false, onClick: () -> Unit) {
    if (label != null) {
        HeaderToggle(label, active || primary, icon) { if (enabled) onClick() }
        return
    }
    val colors = LocalUiTheme.current.colors
    Tooltip(tooltip, delayMillis = 350L, alignment = UiPopupAlignment.BELOW_START) {
        Box(
            modifier = Modifier
                .shrink(false)
                .padding(4f, 3f)
                .borderRadius(3f)
                .background(if (active) withAlpha(colors.accent, 0x70) else 0)
                .opacity(if (enabled) 1f else 0.4f)
                .cursor(UiCursorShape.POINTER)
                .hovered { background(if (enabled) colors.surfaceHover else 0) }
                .onClick { if (enabled) onClick() },
        ) {
            Icon(icon, 9f)
        }
    }
}

@Composable
fun Banner(icon: String, color: Int, text: String) {
    Row(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(4f, 3f)
            .gap(4f)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .borderRadius(3f)
            .background(withAlpha(color, 0x28)),
    ) {
        Icon(icon, 9f, color)
        Text(text, modifier = Modifier.grow(1f).textStyle(UiTextRole.CAPTION))
    }
}

@Composable
fun EmptyHint(text: String) {
    val colors = LocalUiTheme.current.colors
    Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
        Text(text, modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).foreground(colors.textMuted))
    }
}

@Composable
fun OverlayText(lines: List<String>, alignEnd: Boolean = false, bottom: Boolean = false, top: Float = 6f) {
    Column(
        modifier = Modifier
            .align(if (alignEnd) UiAlign.END else UiAlign.START, if (bottom) UiAlign.END else UiAlign.START)
            .padding(6f, if (bottom) 6f else top, 6f, 6f)
            .gap(1f)
            .alignItems(if (alignEnd) UiAlign.END else UiAlign.START, UiAlign.START)
            .inputTransparent(),
    ) {
        for (line in lines) {
            Text(line, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).textOverflow(UiTextOverflow.CLIP).foreground(0xC0FFFFFF.toInt()))
        }
    }
}
