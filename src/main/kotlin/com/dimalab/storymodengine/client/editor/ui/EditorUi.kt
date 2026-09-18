package com.dimalab.storymodengine.client.editor.ui

import com.dimalab.storymodengine.client.ui.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.editor.EditorAction
import com.dimalab.storymodengine.client.editor.EditorActions
import com.dimalab.storymodengine.client.editor.EditorBuiltins
import com.dimalab.storymodengine.client.editor.EditorDialogKind
import com.dimalab.storymodengine.client.editor.EditorMenuEntry
import com.dimalab.storymodengine.client.editor.EditorSession
import com.dimalab.storymodengine.client.editor.dock.DockDropZones
import com.dimalab.storymodengine.client.editor.dock.DockSide
import com.dimalab.storymodengine.client.editor.dock.EditorChromeColor
import com.dimalab.storymodengine.client.editor.dock.EditorDockView
import com.dimalab.storymodengine.client.editor.viewport.EditorViewportArea
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.ContextMenu
import com.dimalab.storymodengine.client.ui.Dialog
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Popup
import com.dimalab.storymodengine.client.ui.RichText
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TextField
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiFrameStats
import com.dimalab.storymodengine.client.ui.UiPopupAlignment
import com.dimalab.storymodengine.client.ui.Tooltip
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiMenuBuilder
import com.dimalab.storymodengine.client.ui.UiPoint
import com.dimalab.storymodengine.client.ui.UiRect
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.autoFocus
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.bringIntoView
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.elevation
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.inputTransparent
import com.dimalab.storymodengine.client.ui.maxSize
import com.dimalab.storymodengine.client.ui.menu
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.onEnter
import com.dimalab.storymodengine.client.ui.onKeyInput
import com.dimalab.storymodengine.client.ui.onPlaced
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import kotlinx.coroutines.isActive
import net.minecraft.client.Minecraft
import net.minecraftforge.fml.ModList
import org.lwjgl.glfw.GLFW

@Composable
fun EditorRoot() {
    Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
        Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
            EditorMenuBar()
            Row(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f)) {
                EditorDockView(DockSide.LEFT)
                Column(modifier = Modifier.grow(1f)) {
                    Box(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f)) {
                        EditorViewportArea()
                        DockDropZones()
                    }
                    EditorDockView(DockSide.BOTTOM)
                }
                EditorDockView(DockSide.RIGHT)
            }
        }
        if (EditorSession.paletteOpen) {
            CommandPalette()
        }
        EditorDialogs()
    }
}

@Composable
private fun EditorMenuBar() {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    var openMenu by remember { mutableStateOf(-1) }
    val anchors = remember { HashMap<Int, UiRect>() }
    val menus = EditorBuiltins.menus
    val version = remember { ModList.get().getModContainerById("storymodengine").map { it.modInfo.version.toString() }.orElse("") }

    Row(
        modifier = Modifier
            .size(UiLength.Percent(100f), UiLength.Px(MENU_BAR_HEIGHT))
            .padding(6f, 0f)
            .gap(2f)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .background(EditorChromeColor)
            .border(1f, withAlpha(colors.border, 0x60), 0f),
    ) {
        Row(modifier = Modifier.gap(4f).padding(0f, 0f, 8f, 0f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Box(modifier = Modifier.padding(4f, 1f).borderRadius(3f).background(0xFFE8792B.toInt())) {
                Text("SME", modifier = Modifier.textWrap(false).fontStyle(bold = true).foreground(0xFFFFFFFF.toInt()))
            }
            Text("StoryModEngine", modifier = Modifier.textWrap(false).fontStyle(bold = true))
            Text(version, modifier = Modifier.textWrap(false).fontSize(7f).foreground(colors.textMuted))
        }
        menus.forEachIndexed { index, menu ->
            val open = openMenu == index
            Box(
                modifier = Modifier
                    .padding(6f, 3f)
                    .borderRadius(3f)
                    .background(if (open) withAlpha(colors.accent, 0x50) else 0)
                    .cursor(UiCursorShape.POINTER)
                    .hovered { background(if (open) withAlpha(colors.accent, 0x60) else colors.surfaceHover) }
                    .onPlaced { anchors[index] = it }
                    .onEnter { if (openMenu >= 0 && openMenu != index) openMenu = index }
                    .onClick { openMenu = if (open) -1 else index },
            ) {
                Text(menu.title, modifier = Modifier.textWrap(false))
            }
        }
        Box(modifier = Modifier.grow(1f))
        StatusInfo()
        Box(
            modifier = Modifier
                .padding(6f, 2f)
                .borderRadius(3f)
                .background(colors.surfaceRaised)
                .border(1f, colors.border, 3f)
                .cursor(UiCursorShape.POINTER)
                .hovered { background(colors.surfaceHover) }
                .onClick { EditorSession.paletteOpen = true },
        ) {
            Text("Команды  Ctrl+P", modifier = Modifier.textWrap(false).foreground(colors.textMuted))
        }
        Box(
            modifier = Modifier
                .padding(6f, 2f)
                .borderRadius(3f)
                .cursor(UiCursorShape.POINTER)
                .hovered { background(colors.danger) }
                .onClick { EditorSession.closeEditor() },
        ) {
            Icon("close", 10f)
        }
    }

    val current = menus.getOrNull(openMenu)
    val anchor = anchors[openMenu]
    if (current != null && anchor != null) {
        ContextMenu(
            position = UiPoint(anchor.x, anchor.y + anchor.height + 1f),
            onDismiss = { openMenu = -1 },
            menu = menu { current.entries.forEach { addEntry(it) } },
        )
    }
}

private fun UiMenuBuilder.addEntry(entry: EditorMenuEntry) {
    when (entry) {
        is EditorMenuEntry.Action -> {
            val action = EditorActions.get(entry.id) ?: return
            val checked = action.checked
            if (checked != null) {
                check(action.title, checked(), action.enabled()) { EditorActions.execute(action) }
            } else {
                item(action.title, shortcut = action.shortcut?.label, enabled = action.enabled()) { EditorActions.execute(action) }
            }
        }
        is EditorMenuEntry.Soon -> item("${entry.title} — скоро", enabled = false) {}
        is EditorMenuEntry.Submenu -> submenu(entry.title) { entry.entries().forEach { addEntry(it) } }
        EditorMenuEntry.Separator -> separator()
    }
}

@Composable
private fun StatusInfo() {
    val colors = LocalUiTheme.current.colors
    var status by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        var last = 0L
        while (isActive) {
            val now = withFrameNanos { it }
            if (now - last < 250_000_000L) continue
            last = now
            val minecraft = Minecraft.getInstance()
            val world = minecraft.singleplayerServer?.worldData?.levelName ?: minecraft.currentServer?.name ?: "Мир"
            val fps = minecraft.fpsString.substringBefore(" fps")
            val player = minecraft.player?.name?.string ?: ""
            val next = "$world  ·  $player  ·  $fps FPS"
            if (next != status) status = next
        }
    }
    val stats = UiFrameStats.latest
    if (UiFrameStats.enabled && stats != null) {
        val total = stats.composeMs + stats.layoutMs + stats.renderMs + stats.worldMs
        Tooltip(
            String.format(
                java.util.Locale.ROOT,
                "Композиция %.2f мс · вёрстка %.2f мс · отрисовка %.2f мс · мир %.2f мс\nУзлов %d · измерений %d (кэш %d) · слоёв %d · 3D %d",
                stats.composeMs, stats.layoutMs, stats.renderMs, stats.worldMs,
                stats.nodes, stats.measureCalls, stats.measureHits, stats.layers, stats.entities,
            ),
            delayMillis = 200L,
            alignment = UiPopupAlignment.BELOW_END,
        ) {
            Text(
                String.format(java.util.Locale.ROOT, "UI %.1f мс", total),
                modifier = Modifier.textWrap(false).padding(0f, 0f, 6f, 0f)
                    .foreground(if (total > 8f) colors.danger else if (total > 4f) 0xFFF0B84A.toInt() else colors.textMuted),
            )
        }
    }
    Text(status, modifier = Modifier.textWrap(false).padding(0f, 0f, 6f, 0f).foreground(colors.textMuted))
}

private data class PaletteMatch(val action: EditorAction, val score: Int, val matched: Set<Int>)

private fun fuzzy(query: String, action: EditorAction): PaletteMatch? {
    val title = action.title
    if (query.isBlank()) return PaletteMatch(action, 0, emptySet())
    val haystack = "${action.category} ${title}".lowercase()
    val offset = action.category.length + 1
    val needle = query.lowercase().filter { !it.isWhitespace() }
    var score = 0
    var position = 0
    var previous = -2
    val matched = HashSet<Int>()
    for (char in needle) {
        val found = haystack.indexOf(char, position)
        if (found < 0) return null
        score += if (found == previous + 1) 6 else 1
        if (found == 0 || haystack[found - 1] == ' ' || haystack[found - 1] == ':') score += 4
        if (found >= offset) matched += found - offset
        previous = found
        position = found + 1
    }
    return PaletteMatch(action, score, matched)
}

@Composable
private fun CommandPalette() {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    var query by remember { mutableStateOf("") }
    var highlight by remember { mutableStateOf(0) }
    val window = Minecraft.getInstance().window

    val matches = remember(query, EditorActions.recent.toList()) {
        val all = EditorActions.all().mapNotNull { fuzzy(query, it) }
        if (query.isBlank()) {
            val recent = EditorActions.recent.mapNotNull { id -> all.firstOrNull { it.action.id == id } }
            recent + all.filter { it !in recent }
        } else {
            all.sortedByDescending { it.score }
        }.take(MAX_PALETTE_ROWS)
    }
    if (highlight >= matches.size) highlight = (matches.size - 1).coerceAtLeast(0)

    fun run(index: Int) {
        val match = matches.getOrNull(index) ?: return
        if (!match.action.enabled()) return
        EditorSession.paletteOpen = false
        EditorActions.execute(match.action)
    }

    Popup(
        anchorBounds = UiRect(window.guiScaledWidth / 2f - PALETTE_WIDTH / 2f, 36f, 0f, 0f),
        modal = true,
        onDismiss = { EditorSession.paletteOpen = false },
    ) {
        Column(
            modifier = Modifier
                .width(UiLength.Px(PALETTE_WIDTH))
                .padding(6f)
                .gap(4f)
                .background(withAlpha(colors.surface, 0xF8))
                .border(1f, colors.border, theme.radius * 2f)
                .then(theme.elevation(3))
                .onKeyInput { event ->
                    when (event.key) {
                        GLFW.GLFW_KEY_DOWN -> {
                            if (matches.isNotEmpty()) highlight = (highlight + 1) % matches.size
                            true
                        }
                        GLFW.GLFW_KEY_UP -> {
                            if (matches.isNotEmpty()) highlight = (highlight - 1 + matches.size) % matches.size
                            true
                        }
                        GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                            run(highlight)
                            true
                        }
                        else -> false
                    }
                },
        ) {
            TextField(
                value = query,
                onValueChange = {
                    query = it
                    highlight = 0
                },
                placeholder = "Введите команду…",
                onSubmit = { run(highlight) },
                modifier = Modifier.width(UiLength.Percent(100f)).autoFocus(),
            )
            if (query.isBlank() && EditorActions.recent.isNotEmpty()) {
                Text("Недавние", modifier = Modifier.fontSize(7f).foreground(colors.textMuted))
            }
            Column(modifier = Modifier.width(UiLength.Percent(100f)).maxSize(maxHeight = 220f).scrollable()) {
                if (matches.isEmpty()) {
                    Text("Ничего не найдено", modifier = Modifier.padding(4f).foreground(colors.textMuted))
                }
                matches.forEachIndexed { index, match ->
                    val action = match.action
                    val lit = index == highlight
                    val enabled = action.enabled()
                    Row(
                        modifier = Modifier
                            .width(UiLength.Percent(100f))
                            .padding(5f, 3f)
                            .gap(6f)
                            .alignItems(UiAlign.START, UiAlign.CENTER)
                            .borderRadius(3f)
                            .background(if (lit) withAlpha(colors.accent, 0x60) else 0)
                            .cursor(UiCursorShape.POINTER)
                            .bringIntoView(lit)
                            .onEnter { highlight = index }
                            .onClick { run(index) },
                    ) {
                        Text(action.category, modifier = Modifier.width(UiLength.Px(62f)).textOverflow(UiTextOverflow.ELLIPSIS).fontSize(8f).foreground(colors.textMuted))
                        RichText(highlightMarkup(action.title, match.matched, if (enabled) colors.text else colors.textMuted), modifier = Modifier.grow(1f))
                        action.checked?.let { checked ->
                            if (checked()) Text("✔", modifier = Modifier.textWrap(false).foreground(colors.accentHover))
                        }
                        action.shortcut?.let {
                            Text(it.label, modifier = Modifier.textWrap(false).fontSize(8f).foreground(colors.textMuted))
                        }
                    }
                }
            }
        }
    }
}

private fun highlightMarkup(title: String, matched: Set<Int>, baseColor: Int): String {
    val base = String.format("#%06X", baseColor and 0xFFFFFF)
    val builder = StringBuilder("<color=$base>")
    title.forEachIndexed { index, char ->
        val escaped = when (char) {
            '<' -> "&lt;"
            '>' -> "&gt;"
            '&' -> "&amp;"
            else -> char.toString()
        }
        if (index in matched) builder.append("<b><color=#8FB8FF>").append(escaped).append("</color></b>") else builder.append(escaped)
    }
    builder.append("</color>")
    return builder.toString()
}

@Composable
private fun EditorDialogs() {
    val colors = LocalUiTheme.current.colors
    val kind = EditorSession.dialog
    Dialog(
        open = kind == EditorDialogKind.ABOUT,
        onDismiss = { EditorSession.dialog = null },
        onConfirm = { EditorSession.dialog = null },
        title = "О StoryModEngine",
        cancelText = "Закрыть",
    ) {
        Column(modifier = Modifier.gap(3f).width(UiLength.Px(240f))) {
            val version = ModList.get().getModContainerById("storymodengine").map { it.modInfo.version.toString() }.orElse("?")
            Text("StoryModEngine $version", modifier = Modifier.fontStyle(bold = true))
            Text("Движок для историй в Minecraft 1.20.1 (Forge): NPC, диалоги, квесты, катсцены, модели glTF и UI-фреймворк.", modifier = Modifier.foreground(colors.textMuted))
            Text("Редактор: меню, палитра команд, док-панели, консоль, браузер контента, размещение пропов, гизмо и свободная камера.", modifier = Modifier.foreground(colors.textMuted))
        }
    }
    Dialog(
        open = kind == EditorDialogKind.SHORTCUTS,
        onDismiss = { EditorSession.dialog = null },
        onConfirm = { EditorSession.dialog = null },
        title = "Горячие клавиши",
        cancelText = "Закрыть",
    ) {
        Column(modifier = Modifier.gap(2f).width(UiLength.Px(240f))) {
            for (action in EditorActions.all().filter { it.shortcut != null }) {
                Row(modifier = Modifier.width(UiLength.Percent(100f)).alignItems(UiAlign.SPACE_BETWEEN, UiAlign.CENTER)) {
                    Text(action.title, modifier = Modifier.textWrap(false))
                    Text(action.shortcut!!.label, modifier = Modifier.textWrap(false).foreground(colors.accentHover))
                }
            }
            for ((title, keys) in VIEWPORT_SHORTCUTS) {
                Row(modifier = Modifier.width(UiLength.Percent(100f)).alignItems(UiAlign.SPACE_BETWEEN, UiAlign.CENTER)) {
                    Text(title, modifier = Modifier.textWrap(false))
                    Text(keys, modifier = Modifier.textWrap(false).foreground(colors.accentHover))
                }
            }
        }
    }
}

private val VIEWPORT_SHORTCUTS = listOf(
    "Выбор / перемещение / поворот / масштаб" to "Q W E R",
    "Полёт камеры" to "ПКМ + WASD",
    "Фокус на выделенном" to "F",
    "Камера к игроку" to "Home",
    "Удалить выделенное" to "Del",
    "Закрыть меню / палитру / редактор" to "Esc",
)

const val MENU_BAR_HEIGHT = 22f
private const val PALETTE_WIDTH = 320f
private const val MAX_PALETTE_ROWS = 40
