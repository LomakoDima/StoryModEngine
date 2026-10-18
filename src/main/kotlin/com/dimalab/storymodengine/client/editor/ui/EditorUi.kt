package com.dimalab.storymodengine.client.editor.ui

import com.dimalab.storymodengine.client.ui.UiButtonVariant
import com.dimalab.storymodengine.client.ui.Button
import com.dimalab.storymodengine.client.ui.UiTheme
import com.dimalab.storymodengine.client.ui.UiThemeProvider
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.position
import com.dimalab.storymodengine.client.ui.rotate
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
import com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments
import com.dimalab.storymodengine.client.editor.assetedit.DocumentCloseDialog
import com.dimalab.storymodengine.client.editor.dock.EditorChromeColor
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.ContextMenu
import com.dimalab.storymodengine.client.ui.Dialog
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Divider
import com.dimalab.storymodengine.client.ui.FlowRow
import com.dimalab.storymodengine.client.ui.ShortcutRow
import com.dimalab.storymodengine.client.ui.TileButton
import com.dimalab.storymodengine.client.ui.UiDialogSize
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.textStyle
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
import com.dimalab.storymodengine.client.ui.centerItems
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
    UiThemeProvider(UiTheme.Dark.copy(density = EditorSession.density)) {
        EditorShell()
    }
}

@Composable
private fun EditorShell() {
    Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
        Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
            EditorMenuBar()
            Divider()
            Box(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).onPlaced { com.dimalab.storymodengine.client.editor.dock.EditorWindows.screen = it }) {
                com.dimalab.storymodengine.client.editor.dock.DockRootView(com.dimalab.storymodengine.client.editor.dock.EditorLayout.root)
                com.dimalab.storymodengine.client.editor.dock.FloatDropLayer()
                com.dimalab.storymodengine.client.editor.assets.EditorDrawerLayer()
                com.dimalab.storymodengine.client.editor.settings.EditorSettingsPageLayer()
            }
            Divider()
            EditorStatusBar()
        }
        com.dimalab.storymodengine.client.editor.dock.EditorWindowsLayer()
        com.dimalab.storymodengine.client.editor.dock.DockDropZonesLayer()
        EditorNotificationLayer()
        if (EditorSession.paletteOpen) {
            CommandPalette()
        }
        DocumentCloseDialog()
        EditorDialogs()
    }
}

@Composable
private fun EditorStatusBar() {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    Row(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(UiSpacing.SM, UiSpacing.XXS)
            .gap(UiSpacing.SM)
            .background(colors.surface)
            .alignItems(UiAlign.START, UiAlign.CENTER),
    ) {
        val stubs = com.dimalab.storymodengine.client.editor.dock.statusStubGroups()
        for (group in stubs) {
            val tabs = group.tabs.toList()
            for (tabId in tabs) StatusStubButton(group, tabId)
            StatusStubExpand(group, tabs.lastOrNull())
        }
        if (stubs.isNotEmpty()) {
            Box(modifier = Modifier.size(UiLength.Px(1f), UiLength.Px(12f)).background(colors.borderSubtle))
        }
        StatusDrawerButton("console", "Ctrl+Space")
        StatusDrawerButton("diagnostics", null)
        Text(
            if (com.dimalab.storymodengine.client.editor.dock.EditorLayout.locked) "Раскладка заблокирована" else "",
            modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
        )
        Box(modifier = Modifier.grow(1f))
        Box(modifier = Modifier.width(UiLength.Px(COMMAND_BAR_WIDTH))) {
            com.dimalab.storymodengine.client.editor.panels.ConsoleCommandBar()
        }
    }
}

@Composable
private fun StatusStubButton(group: com.dimalab.storymodengine.client.editor.dock.DockGroup, tabId: String) {
    val colors = LocalUiTheme.current.colors
    val drawer = com.dimalab.storymodengine.client.editor.assets.EditorDrawer
    val info = com.dimalab.storymodengine.client.editor.dock.DockTabs.resolve(tabId) ?: return
    val panelId = com.dimalab.storymodengine.client.editor.dock.DockTabs.panelId(tabId)
    val active = panelId != null && drawer.hosts(panelId)
    Tooltip(if (panelId != null) "Клик — открыть поверх, двойной клик — вернуть в раскладку" else "Вернуть в раскладку", delayMillis = 500L) {
        Box(
            modifier = Modifier
                .padding(UiSpacing.XS, UiSpacing.XXS)
                .borderRadius(3f)
                .background(if (active) withAlpha(colors.accent, 0x60) else 0)
                .cursor(UiCursorShape.POINTER)
                .hovered { background(if (active) withAlpha(colors.accent, 0x80) else colors.surfaceHover) }
                .onClick { event ->
                    if (panelId == null || event.clickCount >= 2) {
                        drawer.close()
                        com.dimalab.storymodengine.client.editor.dock.EditorLayout.restoreStub(group, tabId)
                    } else {
                        drawer.toggle(panelId)
                    }
                },
        ) {
            Row(modifier = Modifier.gap(UiSpacing.XS).alignItems(UiAlign.START, UiAlign.CENTER)) {
                Icon(info.icon, 10f, colors.textMuted)
                Text(info.title, modifier = Modifier.textWrap(false))
                val badge = info.badge?.invoke() ?: 0
                if (badge > 0) {
                    Text(badge.toString(), modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.accentHover))
                }
            }
        }
    }
}

@Composable
private fun StatusStubExpand(group: com.dimalab.storymodengine.client.editor.dock.DockGroup, tabId: String?) {
    val colors = LocalUiTheme.current.colors
    Tooltip("Развернуть обратно в раскладку", delayMillis = 400L) {
        Box(
            modifier = Modifier
                .size(UiLength.Px(16f), UiLength.Px(16f))
                .centerItems()
                .borderRadius(3f)
                .cursor(UiCursorShape.POINTER)
                .hovered { background(colors.surfaceHover) }
                .onClick {
                    com.dimalab.storymodengine.client.editor.assets.EditorDrawer.close()
                    com.dimalab.storymodengine.client.editor.dock.EditorLayout.restoreStub(group, group.active ?: tabId ?: return@onClick)
                },
        ) {
            Icon("expand", 10f, colors.textMuted)
        }
    }
}

@Composable
private fun StatusDrawerButton(panelId: String, shortcut: String?) {
    val colors = LocalUiTheme.current.colors
    val drawer = com.dimalab.storymodengine.client.editor.assets.EditorDrawer
    val panel = com.dimalab.storymodengine.client.editor.dock.EditorPanels.get(panelId) ?: return
    val active = drawer.hosts(panelId)
    Box(
        modifier = Modifier
            .padding(UiSpacing.XS, UiSpacing.XXS)
            .borderRadius(3f)
            .background(if (active) withAlpha(colors.accent, 0x60) else 0)
            .cursor(UiCursorShape.POINTER)
            .hovered { background(if (active) withAlpha(colors.accent, 0x80) else colors.surfaceHover) }
            .onClick { drawer.toggle(panelId) },
    ) {
        Row(modifier = Modifier.gap(UiSpacing.XS).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Icon(panel.icon, 10f, colors.textMuted)
            Text(panel.title, modifier = Modifier.textWrap(false))
            if (shortcut != null) {
                Text(shortcut, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textDisabled))
            }
        }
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
            .padding(UiSpacing.MD, 0f)
            .gap(UiSpacing.XXS)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .background(EditorChromeColor),
    ) {
        Row(modifier = Modifier.gap(4f).padding(0f, 0f, 8f, 0f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Box(modifier = Modifier.padding(4f, 1f).borderRadius(3f).background(0xFFE8792B.toInt())) {
                Text("SME", modifier = Modifier.textWrap(false).fontStyle(bold = true).foreground(0xFFFFFFFF.toInt()))
            }
            Text("StoryModEngine", modifier = Modifier.textWrap(false).fontStyle(bold = true))
            Text(version, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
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
                Row(modifier = Modifier.gap(5f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                    Text(menu.title, modifier = Modifier.textWrap(false))
                    MenuChevron(open, if (open) colors.text else colors.textMuted)
                }
            }
        }
        Box(modifier = Modifier.grow(1f))
        StatusInfo()
        Tooltip("Масштаб UI движка: Ctrl+= / Ctrl+− / Ctrl+0. Клик — сбросить", delayMillis = 300L, alignment = UiPopupAlignment.BELOW_END) {
            Box(
                modifier = Modifier
                    .padding(5f, 2f)
                    .borderRadius(3f)
                    .background(if (com.dimalab.storymodengine.client.ui.UiScale.factor != 1f) withAlpha(colors.accent, 0x50) else colors.surfaceRaised)
                    .cursor(UiCursorShape.POINTER)
                    .hovered { background(colors.surfaceHover) }
                    .onClick { com.dimalab.storymodengine.client.ui.UiScale.reset() },
            ) {
                Text("${com.dimalab.storymodengine.client.ui.UiScale.percent()}%", modifier = Modifier.textWrap(false).foreground(colors.textMuted))
            }
        }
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

@Composable
private fun MenuChevron(open: Boolean, color: Int) {
    val turn by com.dimalab.storymodengine.client.ui.animateFloatAsState(if (open) 180f else 0f, durationMillis = LocalUiTheme.current.transitionMillis)
    Box(modifier = Modifier.size(UiLength.Px(8f), UiLength.Px(5f)).rotate(turn)) {
        val bar = Modifier.background(color).borderRadius(0.75f)
        Box(modifier = bar.size(UiLength.Px(1.5f), UiLength.Px(5.9f)).position(1.5f, -0.7f).rotate(-45f))
        Box(modifier = bar.size(UiLength.Px(1.5f), UiLength.Px(5.9f)).position(5f, -0.7f).rotate(45f))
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
    var vfx by remember { mutableStateOf("") }
    var vfxDebug by remember { mutableStateOf(com.dimalab.storymodengine.client.vfx.debug.VfxDebug.enabled) }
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
            val effects = com.dimalab.storymodengine.client.vfx.VfxEngine.activeEffects()
            val nextVfx = if (effects.isEmpty()) "" else "VFX ${effects.size} · ${effects.sumOf { it.particleCount }}"
            if (nextVfx != vfx) vfx = nextVfx
            vfxDebug = com.dimalab.storymodengine.client.vfx.debug.VfxDebug.enabled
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
            ) + String.format(
                java.util.Locale.ROOT,
                "\nБатчей %d · вызовов отрисовки %d · бюджет %.1f мс",
                stats.batches, stats.drawCalls, UiFrameStats.budgetMs,
            ),
            delayMillis = 200L,
            alignment = UiPopupAlignment.BELOW_END,
        ) {
            Text(
                String.format(java.util.Locale.ROOT, "UI %.1f мс", total),
                modifier = Modifier.textWrap(false).padding(0f, 0f, 6f, 0f)
                    .foreground(if (stats.overBudget) colors.danger else if (total > UiFrameStats.budgetMs * 0.7f) colors.warning else colors.textMuted),
            )
        }
    }
    if (vfx.isNotEmpty() || vfxDebug) {
        Tooltip(
            "Эффекты · частицы. Клик — отладка VFX (HUD и рамки эффектов)",
            delayMillis = 300L,
            alignment = UiPopupAlignment.BELOW_END,
        ) {
            Text(
                vfx.ifEmpty { "VFX 0" },
                modifier = Modifier.textWrap(false).padding(3f, 1f).borderRadius(3f)
                    .background(if (vfxDebug) withAlpha(0xFFFF8FD8.toInt(), 0x40) else 0)
                    .foreground(if (vfxDebug) 0xFFFFB8E6.toInt() else colors.textMuted)
                    .cursor(UiCursorShape.POINTER)
                    .hovered { background(colors.surfaceHover) }
                    .onClick { vfxDebug = com.dimalab.storymodengine.client.vfx.debug.VfxDebug.toggle() },
            )
        }
        Box(modifier = Modifier.width(UiLength.Px(6f)))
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
        anchorBounds = UiRect(com.dimalab.storymodengine.client.ui.UiScale.toEngine(window.guiScaledWidth.toFloat()) / 2f - PALETTE_WIDTH / 2f, 36f, 0f, 0f),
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
                Text("Недавние", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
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
                        Text(action.category, modifier = Modifier.width(UiLength.Px(62f)).textOverflow(UiTextOverflow.ELLIPSIS).textStyle(UiTextRole.BODY).foreground(colors.textMuted))
                        RichText(highlightMarkup(action.title, match.matched, if (enabled) colors.text else colors.textMuted), modifier = Modifier.grow(1f))
                        action.checked?.let { checked ->
                            if (checked()) Text("✔", modifier = Modifier.textWrap(false).foreground(colors.accentHover))
                        }
                        action.shortcut?.let {
                            Text(it.label, modifier = Modifier.textWrap(false).textStyle(UiTextRole.BODY).foreground(colors.textMuted))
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
        title = "О программе",
        confirmText = "Закрыть",
        cancelText = null,
        size = UiDialogSize.LARGE,
    ) {
        AboutPanel()
    }
    val content = com.dimalab.storymodengine.client.editor.assets.ContentCreation
    Dialog(
        open = content.folderDialogOpen,
        onDismiss = { content.folderDialogOpen = false },
        onConfirm = { content.createFolder() },
        title = "Новая папка",
        confirmText = "Создать",
    ) {
        TextField(
            content.folderName,
            { content.folderName = it },
            placeholder = "Имя папки",
            onSubmit = { content.createFolder() },
            modifier = Modifier.width(UiLength.Percent(100f)).autoFocus(),
        )
    }
    Dialog(
        open = content.textureDialogOpen,
        onDismiss = { content.textureDialogOpen = false },
        onConfirm = { content.createTexture() },
        title = "Новая текстура",
        confirmText = "Создать",
    ) {
        Column(modifier = Modifier.gap(UiSpacing.SM).width(UiLength.Percent(100f))) {
            TextField(
                content.textureName,
                { content.textureName = it },
                placeholder = "Имя текстуры",
                onSubmit = { content.createTexture() },
                modifier = Modifier.width(UiLength.Percent(100f)).autoFocus(),
            )
            Row(modifier = Modifier.gap(UiSpacing.XS).alignItems(UiAlign.START, UiAlign.CENTER)) {
                Text("Размер", modifier = Modifier.foreground(colors.textMuted))
                for (size in content.textureSizes) {
                    Button(
                        size.toString(),
                        { content.textureSize = size },
                        variant = if (content.textureSize == size) UiButtonVariant.PRIMARY else UiButtonVariant.GHOST,
                    )
                }
            }
        }
    }
    Dialog(
        open = content.soundDialogOpen,
        onDismiss = { content.soundDialogOpen = false },
        onConfirm = { content.createSound() },
        title = "Новое звуковое событие",
        confirmText = "Создать",
    ) {
        Column(modifier = Modifier.gap(UiSpacing.SM).width(UiLength.Percent(100f))) {
            TextField(
                content.soundName,
                { content.soundName = it },
                placeholder = "Имя события, например ambient.cave_wind",
                modifier = Modifier.width(UiLength.Percent(100f)).autoFocus(),
            )
            TextField(
                content.soundFile,
                { content.soundFile = it },
                placeholder = "Звуковой файл, например minecraft:sounds/ambient/cave/cave1.ogg",
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
            for (suggestion in content.soundSuggestions(content.soundFile)) {
                Box(
                    modifier = Modifier
                        .width(UiLength.Percent(100f))
                        .padding(4f, 1f)
                        .borderRadius(2f)
                        .background(withAlpha(0xFF000000.toInt(), 0x50))
                        .cursor(UiCursorShape.POINTER)
                        .hovered { background(colors.surfaceHover) }
                        .onClick { content.soundFile = suggestion },
                ) {
                    Text(suggestion, modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).textOverflow(UiTextOverflow.ELLIPSIS))
                }
            }
        }
    }
    val creation = com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxCreation
    Dialog(
        open = creation.dialogOpen,
        onDismiss = { creation.dialogOpen = false },
        onConfirm = { creation.create() },
        title = "Новый VFX-эффект",
        confirmText = "Создать",
        size = UiDialogSize.MEDIUM,
    ) {
        Column(modifier = Modifier.gap(UiSpacing.SM).width(UiLength.Percent(100f))) {
            TextField(
                creation.name,
                { creation.name = it },
                placeholder = "Имя эффекта, например torch_flame",
                onSubmit = { creation.create() },
                modifier = Modifier.width(UiLength.Percent(100f)).autoFocus(),
            )
            Text("Шаблон", modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted))
            FlowRow(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XS)) {
                for (template in com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxTemplates.all) {
                    TileButton(
                        title = template.title,
                        icon = template.icon,
                        selected = creation.template == template.id,
                        onClick = { creation.template = template.id },
                    )
                }
            }
            Text(
                "Файл: sme_vfx/${creation.sanitize(creation.name.ifBlank { "effect" })}.smevfx в SME Project",
                modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted),
            )
        }
    }
    val rename = com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeRename
    Dialog(
        open = rename.target != null,
        onDismiss = { rename.dismiss() },
        onConfirm = { rename.apply() },
        title = "Переименовать рецепт",
        confirmText = "Переименовать",
        size = UiDialogSize.SMALL,
    ) {
        Column(modifier = Modifier.gap(UiSpacing.SM).width(UiLength.Percent(100f))) {
            TextField(
                rename.name,
                { rename.name = it },
                onSubmit = { rename.apply() },
                modifier = Modifier.width(UiLength.Percent(100f)).autoFocus(),
            )
            Text(
                "Ачивка-анлок переедет вместе с рецептом.",
                modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted),
            )
        }
    }
    Dialog(
        open = rename.deleting != null,
        onDismiss = { rename.dismissDelete() },
        onConfirm = { rename.applyDelete() },
        title = "Удалить рецепт?",
        confirmText = "Удалить",
        size = UiDialogSize.SMALL,
    ) {
        Column(modifier = Modifier.gap(UiSpacing.SM).width(UiLength.Percent(100f))) {
            Text(
                "«${rename.deleting?.path?.substringAfterLast('/') ?: ""}» будет удалён вместе с ачивкой-анлоком.",
                modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.BODY, colors.text),
            )
        }
    }
    val runtime = com.dimalab.storymodengine.client.runtime.SmeRuntimeClient
    Dialog(
        open = runtime.conflict != null,
        onDismiss = { runtime.resolveConflictKeep() },
        onConfirm = { runtime.resolveConflictPull() },
        title = "Файл изменён снаружи",
        confirmText = "Подтянуть с диска",
        cancelText = "Оставить своё",
        size = UiDialogSize.SMALL,
    ) {
        Column(modifier = Modifier.gap(UiSpacing.SM).width(UiLength.Percent(100f))) {
            Text(
                "«${runtime.conflictTitle}» изменён другой программой, а у вас есть несохранённые правки.",
                modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.BODY, colors.text),
            )
            Text(
                "Подтянуть — документ перечитается с диска, ваши правки пропадут. Оставить своё — файл перезапишется при следующем сохранении.",
                modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.textMuted),
            )
        }
    }
    val recipes = com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeCreation
    Dialog(
        open = recipes.dialogOpen,
        onDismiss = { recipes.dialogOpen = false },
        onConfirm = { recipes.create() },
        title = "Новый рецепт",
        confirmText = "Создать",
        size = UiDialogSize.MEDIUM,
    ) {
        Column(modifier = Modifier.gap(UiSpacing.SM).width(UiLength.Percent(100f))) {
            TextField(
                recipes.name,
                { recipes.name = it },
                placeholder = "Имя рецепта, например stone_torch",
                onSubmit = { recipes.create() },
                modifier = Modifier.width(UiLength.Percent(100f)).autoFocus(),
            )
            Text("Тип", modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted))
            FlowRow(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XS)) {
                for (type in com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeType.entries) {
                    TileButton(
                        title = type.title,
                        icon = type.icon,
                        selected = recipes.type == type,
                        onClick = { recipes.type = type },
                    )
                }
            }
            Text("Пространство имён", modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted))
            TextField(
                recipes.namespace,
                { recipes.namespace = it },
                placeholder = "storymodengine",
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
            if (recipes.type.station == com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeStation.COOKING) {
                com.dimalab.storymodengine.client.ui.Checkbox(
                    recipes.allCooking,
                    { value -> recipes.allCooking = value },
                    label = "Сразу печь, домна, коптильня и костёр",
                )
            }
            Text(
                "Файл: data/${recipes.sanitizeNamespace(recipes.namespace)}/recipes/${recipes.sanitize(recipes.name.ifBlank { "recipe" })}.json в SME Project",
                modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted),
            )
        }
    }
    val items = com.dimalab.storymodengine.client.editor.assets.ItemCreation
    Dialog(
        open = items.dialogOpen,
        onDismiss = { items.dialogOpen = false },
        onConfirm = { items.create() },
        title = "Новый предмет",
        confirmText = "Создать",
        size = UiDialogSize.MEDIUM,
    ) {
        Column(modifier = Modifier.gap(UiSpacing.SM).width(UiLength.Percent(100f))) {
            TextField(
                items.displayName,
                { items.displayName = it },
                placeholder = "Название в игре, например «Огненный меч»",
                modifier = Modifier.width(UiLength.Percent(100f)).autoFocus(),
            )
            TextField(
                items.fileName,
                { items.fileName = it },
                placeholder = "id латиницей, например fire_sword",
                onSubmit = { items.create() },
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
            Text("Шаблон", modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted))
            FlowRow(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XS)) {
                for (template in com.dimalab.storymodengine.client.editor.assets.ItemTemplate.entries) {
                    TileButton(
                        title = template.title,
                        icon = template.icon,
                        selected = items.template == template,
                        onClick = { items.template = template },
                    )
                }
            }
            if (items.template == com.dimalab.storymodengine.client.editor.assets.ItemTemplate.ARMOR) {
                Text("Слот брони", modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted))
                FlowRow(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XS)) {
                    for (slot in listOf("armor_head", "armor_chest", "armor_legs", "armor_feet")) {
                        TileButton(
                            title = com.dimalab.storymodengine.client.editor.assetedit.docs.ItemDocument.KIND_TITLES[slot] ?: slot,
                            icon = "item",
                            selected = items.armorSlot == slot,
                            onClick = { items.armorSlot = slot },
                        )
                    }
                }
            }
            Text("Пространство имён", modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted))
            TextField(
                items.namespace,
                { items.namespace = it },
                placeholder = "storymodengine",
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
            Text(
                "id: ${items.sanitizeNamespace(items.namespace)}:${items.sanitize(items.fileName.ifBlank { items.displayName })}. Новый предмет появится в игре после перезапуска; свойства, вид и логика потом меняются сразу.",
                modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.textMuted),
            )
        }
    }
    val actions = com.dimalab.storymodengine.client.editor.assets.ContentActions
    Dialog(
        open = actions.renaming != null,
        onDismiss = { actions.dismissRename() },
        onConfirm = { actions.applyRename() },
        title = "Переименовать",
        confirmText = "Переименовать",
        size = UiDialogSize.MEDIUM,
    ) {
        Column(modifier = Modifier.gap(UiSpacing.SM).width(UiLength.Percent(100f))) {
            TextField(
                actions.renameText,
                { actions.renameText = it },
                placeholder = "новое имя латиницей",
                onSubmit = { actions.applyRename() },
                modifier = Modifier.width(UiLength.Percent(100f)).autoFocus(),
            )
            Text(
                "Связанные файлы (.mcmeta, .smemeta, логика .sme) переименуются вместе с ним. Ссылки на старое имя в других ассетах не меняются. Ctrl+Z — отменить.",
                modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.textMuted),
            )
        }
    }
    Dialog(
        open = actions.deleting.isNotEmpty(),
        onDismiss = { actions.dismissDelete() },
        onConfirm = { actions.applyDelete() },
        title = if (actions.deleting.size == 1) "Удалить «${actions.deleting.firstOrNull()?.name}»?" else "Удалить ассеты: ${actions.deleting.size}?",
        confirmText = "Удалить",
        danger = true,
        size = UiDialogSize.MEDIUM,
    ) {
        Column(modifier = Modifier.gap(UiSpacing.XS).width(UiLength.Percent(100f))) {
            val files = remember(actions.deleting) { actions.deletingFiles() }
            for (file in files.take(12)) {
                Text(file, modifier = Modifier.width(UiLength.Percent(100f)).textWrap(false).textStyle(UiTextRole.CAPTION, colors.text))
            }
            if (files.size > 12) Text("…и ещё ${files.size - 12}", modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted))
            Text(
                "Файлы уйдут в корзину sme_trash рядом с игрой. Вернуть — Ctrl+Z или «Восстановить последнее удалённое» в меню браузера.",
                modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.textMuted),
            )
        }
    }
    val npcs = com.dimalab.storymodengine.client.editor.assets.NpcCreation
    Dialog(
        open = npcs.dialogOpen,
        onDismiss = { npcs.dialogOpen = false },
        onConfirm = { npcs.create() },
        title = "Новый NPC",
        confirmText = "Создать",
        size = UiDialogSize.MEDIUM,
    ) {
        Column(modifier = Modifier.gap(UiSpacing.SM).width(UiLength.Percent(100f))) {
            TextField(
                npcs.displayName,
                { npcs.displayName = it },
                placeholder = "Имя в игре, например «Стражник Олег»",
                modifier = Modifier.width(UiLength.Percent(100f)).autoFocus(),
            )
            TextField(
                npcs.fileName,
                { npcs.fileName = it },
                placeholder = "id латиницей, например guard",
                onSubmit = { npcs.create() },
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
            Text("Заготовка", modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted))
            FlowRow(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XS)) {
                for (preset in com.dimalab.storymodengine.client.editor.assets.NpcPreset.entries) {
                    TileButton(
                        title = preset.title,
                        icon = preset.icon,
                        selected = npcs.preset == preset,
                        onClick = { npcs.preset = preset },
                    )
                }
            }
            Text(npcs.preset.hint, modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted))
            Text("Пространство имён", modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted))
            TextField(
                npcs.namespace,
                { npcs.namespace = it },
                placeholder = "storymodengine",
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
            Text(
                "Шаблон: data/${com.dimalab.storymodengine.client.editor.assets.ItemCreation.sanitizeNamespace(npcs.namespace)}/storymodengine/npcs/" +
                    "${com.dimalab.storymodengine.client.editor.assets.ItemCreation.sanitize(npcs.fileName.ifBlank { npcs.displayName })}.json. " +
                    "Поставить в мир — через «Разместить» → NPC; правки шаблона сразу получают все его NPC.",
                modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.textMuted),
            )
        }
    }
    val scripts = com.dimalab.storymodengine.client.editor.assets.ScriptCreation
    Dialog(
        open = scripts.dialogOpen,
        onDismiss = { scripts.dialogOpen = false },
        onConfirm = { scripts.create() },
        title = "Новый сценарий",
        confirmText = "Создать",
        size = UiDialogSize.MEDIUM,
    ) {
        Column(modifier = Modifier.gap(UiSpacing.SM).width(UiLength.Percent(100f))) {
            TextField(
                scripts.name,
                { scripts.name = it },
                placeholder = "Имя истории, например village_intro",
                onSubmit = { scripts.create() },
                modifier = Modifier.width(UiLength.Percent(100f)).autoFocus(),
            )
            Text("Пространство имён", modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted))
            TextField(
                scripts.namespace,
                { scripts.namespace = it },
                placeholder = "storymodengine",
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
            Text(
                "Файл: data/${scripts.sanitizeNamespace(scripts.namespace)}/storymodengine/stories/${scripts.sanitize(scripts.name)}.sme в SME Project. Сценарий применится к миру при первом сохранении (Ctrl+S).",
                modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.textMuted),
            )
        }
    }
    com.dimalab.storymodengine.client.editor.cutscene.CutsceneDialogs()
    var layoutName by remember { mutableStateOf("") }
    Dialog(
        open = kind == EditorDialogKind.LAYOUTS,
        onDismiss = { EditorSession.dialog = null },
        onConfirm = {
            com.dimalab.storymodengine.client.editor.dock.DockPresets.saveCurrent(layoutName)
            layoutName = ""
        },
        title = "Мои раскладки",
        confirmText = "Сохранить текущую",
        cancelText = "Закрыть",
        size = UiDialogSize.MEDIUM,
    ) {
        Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.SM)) {
            TextField(
                layoutName,
                { layoutName = it },
                placeholder = "Имя раскладки",
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
            val saved = com.dimalab.storymodengine.client.editor.dock.EditorLayout.presets.keys.sorted()
            if (saved.isEmpty()) {
                Text("Сохранённых раскладок пока нет", modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textDisabled))
            }
            for (name in saved) {
                Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XS).alignItems(UiAlign.SPACE_BETWEEN, UiAlign.CENTER)) {
                    Text(name, modifier = Modifier.grow(1f).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS).textStyle(UiTextRole.BODY, colors.text))
                    Button("Применить", onClick = { com.dimalab.storymodengine.client.editor.dock.DockPresets.apply(name) })
                    Button("Удалить", onClick = { com.dimalab.storymodengine.client.editor.dock.DockPresets.delete(name) }, variant = UiButtonVariant.GHOST)
                }
            }
        }
    }
    val prefabs = com.dimalab.storymodengine.client.editor.prefab.Prefabs
    var prefabName by remember { mutableStateOf("") }
    fun savePrefab() {
        if (prefabName.isBlank()) return
        prefabs.saveSelection(prefabName)
        prefabs.saveDialogOpen = false
        prefabName = ""
    }
    Dialog(
        open = prefabs.saveDialogOpen,
        onDismiss = { prefabs.saveDialogOpen = false },
        onConfirm = { savePrefab() },
        title = "Сохранить как префаб",
        confirmText = "Сохранить",
    ) {
        Column(modifier = Modifier.gap(UiSpacing.SM).width(UiLength.Percent(100f))) {
            Text("Выделено объектов: ${com.dimalab.storymodengine.client.editor.EditorSelection.count}", modifier = Modifier.foreground(colors.textMuted))
            TextField(prefabName, { prefabName = it }, placeholder = "Имя префаба, например village_well", onSubmit = { savePrefab() }, modifier = Modifier.width(UiLength.Percent(100f)).autoFocus())
            Text(
                "Файл: sme_prefabs/${prefabs.sanitize(prefabName.ifBlank { "prefab" })}.json в SME Project",
                modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted),
            )
        }
    }
    Dialog(
        open = kind == EditorDialogKind.SHORTCUTS,
        onDismiss = { EditorSession.dialog = null },
        onConfirm = { EditorSession.dialog = null },
        title = "Горячие клавиши",
        cancelText = "Закрыть",
        size = UiDialogSize.LARGE,
    ) {
        Column(modifier = Modifier.gap(UiSpacing.XXS).width(UiLength.Percent(100f))) {
            for (action in EditorActions.all().filter { it.shortcut != null }) {
                ShortcutRow(action.title, action.shortcut!!.label)
            }
            for ((title, keys) in VIEWPORT_SHORTCUTS) {
                ShortcutRow(title, keys)
            }
        }
    }
}

private val VIEWPORT_SHORTCUTS = listOf(
    "Выбор / перемещение / поворот / масштаб" to "Q W E R",
    "Добавить к выделению / убрать" to "Ctrl/Shift + ЛКМ",
    "Выделение рамкой" to "ЛКМ по пустому месту + тянуть",
    "Копия перетаскиванием" to "Alt + гизмо",
    "Опустить на землю" to "End",
    "Мировые / локальные оси" to "T",
    "Скрыть / показать всё / изолировать" to "H / Alt+H / Shift+H",
    "Игровой вид" to "G",
    "Закладка камеры: перейти / сохранить" to "1–9 / Ctrl+1–9",
    "Полёт камеры" to "ПКМ + WASD",
    "Фокус на выделенном" to "F",
    "Камера к игроку" to "Home",
    "Удалить выделенное" to "Del",
    "Закрыть меню / палитру / редактор" to "Esc",
    "Сохранить ассет / закрыть вкладку" to "Ctrl+S / Ctrl+W",
    "Следующая вкладка" to "Ctrl+Tab",
)

const val MENU_BAR_HEIGHT = 22f
private const val PALETTE_WIDTH = 320f
private const val MAX_PALETTE_ROWS = 40

private const val COMMAND_BAR_WIDTH = 260f
