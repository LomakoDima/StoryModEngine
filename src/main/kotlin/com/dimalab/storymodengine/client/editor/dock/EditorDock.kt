package com.dimalab.storymodengine.client.editor.dock

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.ContextMenu
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.IconOrText
import com.dimalab.storymodengine.client.ui.LocalUiDrag
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Popup
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.Tooltip
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiDragOffer
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiPoint
import com.dimalab.storymodengine.client.ui.UiPopupAlignment
import com.dimalab.storymodengine.client.ui.UiRadius
import com.dimalab.storymodengine.client.ui.UiRect
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.centerItems
import com.dimalab.storymodengine.client.ui.clip
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.dragOver
import com.dimalab.storymodengine.client.ui.dragSource
import com.dimalab.storymodengine.client.ui.dropTarget
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.height
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.inputTransparent
import com.dimalab.storymodengine.client.ui.maxSize
import com.dimalab.storymodengine.client.ui.menu
import com.dimalab.storymodengine.client.ui.minSize
import com.dimalab.storymodengine.client.ui.panel
import com.dimalab.storymodengine.client.ui.transitions
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.onContextMenu
import com.dimalab.storymodengine.client.ui.onDrag
import com.dimalab.storymodengine.client.ui.onEnter
import com.dimalab.storymodengine.client.ui.onPlaced
import com.dimalab.storymodengine.client.ui.onPress
import com.dimalab.storymodengine.client.ui.onRelease
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.position
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import kotlinx.coroutines.isActive

class DockTabDrag(val tabId: String)

const val DOCK_HEADER = 18f
private const val SPLITTER = 4f
private const val RAIL = 22f
private const val MIN_WEIGHT = 0.06f

val EditorChromeColor: Int @Composable get() = withAlpha(LocalUiTheme.current.colors.surface, 0xF2)

@Composable
fun DockRootView(node: DockNode, modifier: Modifier = Modifier) {
    val maximized = EditorLayout.maximized
    Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).then(modifier)) {
        if (maximized != null && EditorLayout.groups().any { it === maximized }) {
            DockGroupView(maximized)
        } else {
            DockNodeView(node)
        }
    }
}

@Composable
fun DockNodeView(node: DockNode) {
    when (node) {
        is DockSplit -> DockSplitView(node)
        is DockGroup -> DockGroupView(node)
    }
}

private fun foldable(group: DockGroup): Boolean =
    group.collapsed && group.tabs.all { DockTabs.resolve(it)?.collapsible != false }

private fun containsViewport(node: DockNode): Boolean = when (node) {
    is DockGroup -> DockTabs.VIEWPORT in node.tabs
    is DockSplit -> node.children.any { containsViewport(it) }
}

private fun spined(split: DockSplit): Boolean = split.vertical && !containsViewport(split) && !inBottomArea(split)

private fun focusHidden(node: DockNode): Boolean = when (node) {
    is DockGroup -> node.tabs.isNotEmpty() && node.tabs.all { it in com.dimalab.storymodengine.client.editor.assetedit.AssetEditorFullscreen.SCENE_PANELS }
    is DockSplit -> node.children.isNotEmpty() && node.children.all { focusHidden(it) }
}

private fun statusArea(split: DockSplit): Boolean = split.vertical && containsViewport(split)

private fun inBottomArea(node: DockNode): Boolean {
    var current = node
    while (true) {
        val parent = current.parent ?: return false
        if (statusArea(parent) && !containsViewport(current)) return true
        current = parent
    }
}

private fun hiddenIn(child: DockNode, focus: Boolean): Boolean =
    (focus && focusHidden(child)) || (folded(child) && inBottomArea(child))

fun statusStubGroups(): List<DockGroup> = DockTree.groups(EditorLayout.root).filter { foldable(it) && inBottomArea(it) }

fun collapsesToStatus(group: DockGroup): Boolean = inBottomArea(group)

fun isStubbed(tabId: String): Boolean = statusStubGroups().any { tabId in it.tabs }

private fun folded(node: DockNode): Boolean = when (node) {
    is DockGroup -> foldable(node)
    is DockSplit -> node.children.isNotEmpty() && node.children.all { folded(it) }
}

private fun foldedGroups(node: DockNode): List<DockGroup> = when (node) {
    is DockGroup -> if (foldable(node)) listOf(node) else emptyList()
    is DockSplit -> node.children.flatMap { foldedGroups(it) }
}

private fun spineOnLeft(split: DockSplit): Boolean {
    val parent = split.parent ?: return false
    if (parent.vertical) return false
    val index = parent.children.indexOfFirst { it === split }
    return index == 0 && parent.children.size > 1
}

@Composable
private fun DockSpine(groups: List<DockGroup>) {
    val colors = LocalUiTheme.current.colors
    Column(
        modifier = Modifier
            .size(UiLength.Px(RAIL), UiLength.Percent(100f))
            .gap(0f)
            .background(EditorChromeColor),
    ) {
        for ((index, group) in groups.withIndex()) {
            if (index > 0) {
                Box(modifier = Modifier.size(UiLength.Px(RAIL - 8f), UiLength.Px(1f)).align(UiAlign.CENTER, UiAlign.START).background(colors.borderSubtle))
            }
            key(group) { DockRail(group, forceVertical = true, compact = true) }
        }
        Box(modifier = Modifier.grow(1f))
    }
}

@Composable
private fun DockSplitView(split: DockSplit) {
    if (spined(split) && split.children.any { folded(it) }) {
        SpinedSplitView(split)
        return
    }
    PlainSplitView(split)
}

@Composable
private fun SpinedSplitView(split: DockSplit) {
    val focus = com.dimalab.storymodengine.client.editor.assetedit.AssetEditorFullscreen.active
    val groups = foldedGroups(split).filter { !focus || !focusHidden(it) }
    val open = split.children.filter { !folded(it) && !(focus && focusHidden(it)) }
    if (groups.isEmpty()) {
        PlainSplitView(split)
        return
    }
    if (open.isEmpty()) {
        DockSpine(groups)
        return
    }
    val left = spineOnLeft(split)
    Row(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).gap(0f)) {
        if (left) DockSpine(groups)
        Box(modifier = Modifier.grow(1f).height(UiLength.Percent(100f)).clip()) {
            PlainSplitView(split, skipFolded = true)
        }
        if (!left) DockSpine(groups)
    }
}

@Composable
private fun PlainSplitView(split: DockSplit, skipFolded: Boolean = false) {
    var extent by remember { mutableStateOf(0f) }
    val all = split.children.toList()
    if (all.isEmpty()) return
    val focus = com.dimalab.storymodengine.client.editor.assetedit.AssetEditorFullscreen.active
    val indices = all.indices.filter { (!skipFolded || !folded(all[it])) && !hiddenIn(all[it], focus) }
    val children = indices.map { all[it] }
    if (children.isEmpty()) return
    val gaps = SPLITTER * (children.size - 1)
    val collapsed = children.map { folded(it) }
    val railSpace = collapsed.count { it } * RAIL
    val available = (extent - gaps).coerceAtLeast(0f)
    val flexible = (available - railSpace).coerceAtLeast(0f)
    val weightSum = children.indices
        .filter { !collapsed[it] }
        .fold(0f) { sum, index -> sum + split.weights.getOrElse(indices[index]) { 0f } }
        .coerceAtLeast(0.0001f)
    val body: @Composable () -> Unit = {
        for (index in children.indices) {
            val child = children[index]
            val weight = split.weights.getOrElse(indices[index]) { 1f / children.size }
            val main = when {
                collapsed[index] -> UiLength.Px(RAIL)
                available > 0f -> UiLength.Px(flexible * weight / weightSum)
                else -> UiLength.Percent(weight * 100f)
            }
            val sizing = if (split.vertical) {
                Modifier.size(UiLength.Percent(100f), main)
            } else {
                Modifier.size(main, UiLength.Percent(100f))
            }
            key(child) {
                Box(modifier = sizing.clip()) {
                    if (child is DockSplit && collapsed[index]) DockSpine(foldedGroups(child)) else DockNodeView(child)
                }
            }
            if (index < children.size - 1) {
                if (indices[index + 1] == indices[index] + 1) {
                    DockSplitterView(split, indices[index], available)
                } else {
                    Box(modifier = if (split.vertical) Modifier.size(UiLength.Percent(100f), UiLength.Px(SPLITTER)) else Modifier.size(UiLength.Px(SPLITTER), UiLength.Percent(100f)))
                }
            }
        }
    }
    val container = Modifier
        .size(UiLength.Percent(100f), UiLength.Percent(100f))
        .onPlaced { extent = if (split.vertical) it.height else it.width }
    if (split.vertical) {
        Column(modifier = container, content = body)
    } else {
        Row(modifier = container, content = body)
    }
}

private class SplitterDrag {
    var start = 0f
    var first = 0f
    var second = 0f
}

@Composable
private fun DockSplitterView(split: DockSplit, index: Int, available: Float) {
    val colors = LocalUiTheme.current.colors
    val drag = remember { SplitterDrag() }
    val sizing = if (split.vertical) {
        Modifier.size(UiLength.Percent(100f), UiLength.Px(SPLITTER))
    } else {
        Modifier.size(UiLength.Px(SPLITTER), UiLength.Percent(100f))
    }
    val interactive = !EditorLayout.locked
    Box(
        modifier = sizing
            .background(withAlpha(colors.borderSubtle, 0xC0))
            .then(if (!interactive) Modifier else Modifier.cursor(if (split.vertical) UiCursorShape.RESIZE_NS else UiCursorShape.RESIZE_EW))
            .then(if (!interactive) Modifier else Modifier.hovered { background(colors.accent) })
            .then(
                if (!interactive) Modifier else Modifier
                    .onPress { event ->
                        drag.start = if (split.vertical) event.y else event.x
                        drag.first = split.weights.getOrElse(index) { 0.5f }
                        drag.second = split.weights.getOrElse(index + 1) { 0.5f }
                    }
                    .onDrag { event ->
                        if (available <= 0f) return@onDrag
                        val pointer = if (split.vertical) event.y else event.x
                        val shift = (pointer - drag.start) / available
                        val total = drag.first + drag.second
                        val first = (drag.first + shift).coerceIn(MIN_WEIGHT, total - MIN_WEIGHT)
                        split.weights[index] = first
                        split.weights[index + 1] = total - first
                    }
                    .onRelease { EditorLayout.save() },
            ),
    )
}

@Composable
private fun DockGroupView(group: DockGroup) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    if (foldable(group)) {
        DockRail(group)
        return
    }
    val activeTab = group.active?.takeIf { it in group.tabs } ?: group.tabs.firstOrNull()
    val info = activeTab?.let { DockTabs.resolve(it) }
    val opaque = info?.opaque != false
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
        DockTabBar(group)
        Box(
            modifier = Modifier
                .width(UiLength.Percent(100f))
                .grow(1f)
                .clip()
                .onPlaced { group.bounds = it }
                .then(if (opaque) Modifier.background(EditorChromeColor) else Modifier),
        ) {
            if (info != null) {
                key(activeTab) { info.content() }
            }
        }
    }
}

@Composable
private fun DockRail(group: DockGroup, forceVertical: Boolean = false, compact: Boolean = false) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    var anchor by remember { mutableStateOf(UiRect(0f, 0f, 0f, 0f)) }
    var peek by remember { mutableStateOf<String?>(null) }
    val vertical = forceVertical || group.parent?.vertical != true
    val sizing = when {
        compact -> Modifier.size(UiLength.Px(RAIL), UiLength.Fit)
        vertical -> Modifier.size(UiLength.Px(RAIL), UiLength.Percent(100f))
        else -> Modifier.size(UiLength.Percent(100f), UiLength.Px(RAIL))
    }
    val strip: @Composable () -> Unit = {
        for (tabId in group.tabs.toList()) {
            val info = DockTabs.resolve(tabId) ?: continue
            key(tabId) {
                Tooltip(info.title, delayMillis = 300L) {
                    Box(
                        modifier = Modifier
                            .size(UiLength.Px(RAIL - 4f), UiLength.Px(RAIL - 4f))
                            .centerItems()
                            .borderRadius(UiRadius.SM)
                            .cursor(UiCursorShape.POINTER)
                            .hovered { background(colors.surfaceHover) }
                            .onEnter { peek = tabId }
                            .onClick {
                                group.active = tabId
                                EditorLayout.toggleCollapsed(group)
                                peek = null
                            },
                    ) {
                        IconOrText(info.icon, theme.metrics.iconSmall, colors.textMuted)
                    }
                }
            }
        }
        if (!compact) Box(modifier = Modifier.grow(1f))
        Tooltip("Развернуть группу", delayMillis = 300L) {
            Box(
                modifier = Modifier
                    .size(UiLength.Px(RAIL - 4f), UiLength.Px(RAIL - 4f))
                    .centerItems()
                    .borderRadius(UiRadius.SM)
                    .cursor(UiCursorShape.POINTER)
                    .hovered { background(colors.surfaceHover) }
                    .onClick { EditorLayout.toggleCollapsed(group) },
            ) {
                Icon("expand", theme.metrics.iconSmall, colors.textMuted)
            }
        }
    }
    val container = sizing
        .padding(UiSpacing.XXS)
        .gap(UiSpacing.XXS)
        .centerItems()
        .then(if (compact) Modifier else Modifier.background(EditorChromeColor))
        .onPlaced { anchor = it }
    if (vertical) {
        Column(modifier = container, content = strip)
    } else {
        Row(modifier = container, content = strip)
    }
    val previewTab = peek
    if (previewTab != null) {
        val info = DockTabs.resolve(previewTab)
        if (info == null) {
            peek = null
        } else {
            Popup(
                anchorBounds = anchor,
                alignment = if (vertical) UiPopupAlignment.END_TOP else UiPopupAlignment.BELOW_START,
                onDismiss = { peek = null },
            ) {
                Column(
                    modifier = Modifier
                        .size(UiLength.Px(300f), UiLength.Px(240f))
                        .clip()
                        .then(theme.panel(level = 2, floating = true)),
                ) {
                    Row(
                        modifier = Modifier
                            .width(UiLength.Percent(100f))
                            .padding(UiSpacing.SM, UiSpacing.XS)
                            .gap(UiSpacing.XS)
                            .alignItems(UiAlign.SPACE_BETWEEN, UiAlign.CENTER)
                            .background(withAlpha(colors.surfaceRaised, 0xFF)),
                    ) {
                        Text(info.title, modifier = Modifier.textWrap(false).textStyle(UiTextRole.BODY_STRONG))
                        DockIconButton("dock", "Вернуть в раскладку") {
                            group.active = previewTab
                            EditorLayout.toggleCollapsed(group)
                            peek = null
                        }
                    }
                    Box(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).clip()) {
                        key(previewTab) { info.content() }
                    }
                }
            }
        }
    }
}

@Composable
private fun DockTabBar(group: DockGroup) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val metrics = theme.metrics
    var menu by remember { mutableStateOf<UiPoint?>(null) }
    val collapsible = group.tabs.all { DockTabs.resolve(it)?.collapsible != false }
    menu?.let { point ->
        ContextMenu(
            position = point,
            onDismiss = { menu = null },
            menu = menu {
                item("Развернуть группу", image = "maximize", shortcut = "Ctrl+Space") { EditorLayout.toggleMaximized(group) }
                if (collapsible) {
                    item(if (collapsesToStatus(group)) "Свернуть в строку состояния" else "Свернуть в корешок", image = "collapse") { EditorLayout.toggleCollapsed(group) }
                }
                separator()
                check("Заблокировать раскладку", EditorLayout.locked) { EditorLayout.toggleLocked() }
            },
        )
    }
    val rects = remember { mutableStateMapOf<String, UiRect>() }
    var strip by remember { mutableStateOf(UiRect(0f, 0f, 0f, 0f)) }
    Row(
        modifier = Modifier
            .size(UiLength.Percent(100f), UiLength.Px(metrics.controlHeight + UiSpacing.XS))
            .padding(UiSpacing.XXS, 0f)
            .gap(UiSpacing.XXS)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .background(withAlpha(colors.surfaceSunken, 0xF4))
            .onClick { event -> if (event.clickCount >= 2) EditorLayout.toggleMaximized(group) }
            .onContextMenu { event ->
                menu = UiPoint(event.x, event.y)
                true
            },
    ) {
        Box(
            modifier = Modifier
                .grow(1f)
                .height(UiLength.Percent(100f))
                .clip()
                .onPlaced { strip = it }
                .dropTarget(
                    accepts = { it is DockTabDrag && !EditorLayout.locked },
                    onDragOver = { _, event -> DockTabDrop.aim(group, insertionIndex(group, rects, event.x)) },
                    onDrop = { dropped, event ->
                        val index = insertionIndex(group, rects, event.x)
                        DockTabDrop.clear()
                        EditorLayout.moveTabToIndex((dropped as DockTabDrag).tabId, group, index)
                        true
                    },
                ),
        ) {
            Row(modifier = Modifier.height(UiLength.Percent(100f)).gap(UiSpacing.XXS).alignItems(UiAlign.START, UiAlign.CENTER)) {
                for (tabId in group.tabs.toList()) {
                    key(tabId) { DockTabView(group, tabId) { rects[tabId] = it } }
                }
            }
            val dragging = LocalUiDrag.current?.session?.payload
            if (dragging is DockTabDrag && !EditorLayout.locked && DockTabDrop.group === group) {
                Box(
                    modifier = Modifier
                        .position((caretX(group, rects, DockTabDrop.index) - strip.x - 1f).coerceAtLeast(0f), 2f)
                        .size(UiLength.Px(2f), UiLength.Px(metrics.controlHeight))
                        .borderRadius(1f)
                        .background(colors.accent)
                        .inputTransparent(),
                )
            }
        }
        if (EditorLayout.locked) {
            Icon("lock", metrics.iconSmall, colors.textDisabled)
        }
        DockIconButton(if (EditorLayout.maximized === group) "restore" else "maximize", "Развернуть группу") {
            EditorLayout.toggleMaximized(group)
        }
        if (collapsible) {
            DockIconButton("collapse", if (collapsesToStatus(group)) "Свернуть в строку состояния (рядом с консолью)" else "Свернуть в корешок") { EditorLayout.toggleCollapsed(group) }
        }
    }
}

@Composable
private fun DockIconButton(icon: String, tooltip: String, onClick: () -> Unit) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    Tooltip(tooltip, delayMillis = 400L, alignment = UiPopupAlignment.BELOW_END) {
        Box(
            modifier = Modifier
                .size(UiLength.Px(theme.metrics.controlHeightSmall), UiLength.Px(theme.metrics.controlHeightSmall))
                .centerItems()
                .borderRadius(UiRadius.SM)
                .cursor(UiCursorShape.POINTER)
                .hovered { background(colors.surfaceHover) }
                .onClick { onClick() },
        ) {
            Icon(icon, theme.metrics.iconSmall, colors.textMuted)
        }
    }
}

@Composable
private fun DockTabView(group: DockGroup, tabId: String, onBounds: (UiRect) -> Unit = {}) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val metrics = theme.metrics
    val info = DockTabs.resolve(tabId) ?: return
    val active = group.active == tabId
    val pinned = tabId in group.pinned
    var badge by remember(tabId) { mutableStateOf(0) }
    var menu by remember(tabId) { mutableStateOf<UiPoint?>(null) }
    if (!info.menu && menu != null) menu = null
    menu?.let { point ->
        ContextMenu(
            position = point,
            onDismiss = { menu = null },
            menu = menu {
                check("Закрепить", pinned) { EditorLayout.togglePinned(tabId) }
                if (info.floatable) {
                    item("Открепить в окно", image = "undock") { EditorLayout.float(tabId) }
                }
                separator()
                item("Разделить вправо", image = "split_h") { EditorLayout.splitGroup(group, tabId, DockZone.RIGHT) }
                item("Разделить вниз", image = "split_v") { EditorLayout.splitGroup(group, tabId, DockZone.BOTTOM) }
                submenu("В группу", image = "dock") {
                    for (other in EditorLayout.groups()) {
                        if (other === group) continue
                        val names = other.tabs.mapNotNull { DockTabs.resolve(it)?.title }
                        item(names.joinToString(", ").ifBlank { "Пустая группа" }) {
                            EditorLayout.moveTab(tabId, other, DockZone.CENTER)
                        }
                    }
                }
                separator()
                item("Закрыть", image = "close", enabled = info.closable && !pinned) { EditorLayout.closeTab(tabId) }
                item("Закрыть остальные", enabled = group.tabs.size > 1) { EditorLayout.closeOthers(tabId) }
            },
        )
    }
    if (info.badge != null) {
        LaunchedEffect(tabId) {
            while (isActive) {
                withFrameNanos { }
                val next = info.badge.invoke()
                if (next != badge) badge = next
            }
        }
    }
    val draggable = !EditorLayout.locked && !pinned
    Row(
        modifier = Modifier
            .minSize(minHeight = metrics.controlHeightSmall)
            .onPlaced { onBounds(it) }
            .padding(UiSpacing.SM, 0f)
            .gap(UiSpacing.XS)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .borderRadius(UiRadius.SM)
            .background(if (active) colors.surfaceRaised else 0)
            .foreground(if (active) colors.text else colors.textMuted)
            .cursor(UiCursorShape.POINTER)
            .then(theme.transitions("background", "color"))
            .hovered { background(if (active) colors.surfaceRaised else colors.surfaceHover) }
            .onClick { EditorLayout.activate(tabId) }
            .onContextMenu { event ->
                if (info.menu) menu = UiPoint(event.x, event.y)
                true
            }
            .then(
                if (!draggable) Modifier else Modifier.dragSource { start ->
                    if (start.button != 0) return@dragSource null
                    UiDragOffer(DockTabDrag(tabId)) { DockTabPreview(info) }
                },
            ),
    ) {
        IconOrText(info.icon, metrics.icon)
        Text(
            info.title,
            modifier = Modifier
                .textWrap(false)
                .maxSize(maxWidth = 140f)
                .textOverflow(UiTextOverflow.ELLIPSIS)
                .textStyle(UiTextRole.BODY),
        )
        if (info.dirty) {
            Box(modifier = Modifier.size(UiLength.Px(4f), UiLength.Px(4f)).borderRadius(UiRadius.PILL).background(colors.warning))
        }
        if (badge > 0) {
            Box(modifier = Modifier.padding(UiSpacing.XS, 0f).borderRadius(UiRadius.PILL).background(colors.danger)) {
                Text(badge.coerceAtMost(99).toString(), modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, colors.onAccent))
            }
        }
        if (pinned) {
            Icon("pin", metrics.iconSmall, colors.accent)
        } else if (info.closable) {
            Box(
                modifier = Modifier
                    .size(UiLength.Px(metrics.iconSmall + 4f), UiLength.Px(metrics.iconSmall + 4f))
                    .centerItems()
                    .borderRadius(UiRadius.SM)
                    .hovered { background(withAlpha(colors.danger, 0xC0)) }
                    .onClick { EditorLayout.closeTab(tabId) },
            ) {
                Icon("close", metrics.iconSmall, colors.textMuted)
            }
        }
    }
}

object DockTabDrop {
    var group by mutableStateOf<DockGroup?>(null)
        private set
    var index by mutableStateOf(0)
        private set

    fun aim(target: DockGroup, at: Int) {
        if (group !== target) group = target
        if (index != at) index = at
    }

    fun clear() {
        group = null
        index = 0
    }
}

private fun insertionIndex(group: DockGroup, rects: Map<String, UiRect>, pointerX: Float): Int {
    val tabs = group.tabs.toList()
    var index = 0
    for (tabId in tabs) {
        val rect = rects[tabId] ?: continue
        if (pointerX > rect.x + rect.width / 2f) index++ else break
    }
    return index.coerceIn(0, tabs.size)
}

private fun caretX(group: DockGroup, rects: Map<String, UiRect>, index: Int): Float {
    val tabs = group.tabs.toList()
    if (tabs.isEmpty()) return 0f
    val safe = index.coerceIn(0, tabs.size)
    if (safe < tabs.size) {
        val rect = rects[tabs[safe]]
        if (rect != null) return rect.x - UiSpacing.XXS / 2f
    }
    val last = rects[tabs.last()] ?: return 0f
    return last.x + last.width + UiSpacing.XXS / 2f
}

@Composable
private fun DockTabPreview(info: DockTabInfo) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    Row(
        modifier = Modifier
            .padding(UiSpacing.SM, UiSpacing.XS)
            .gap(UiSpacing.XS)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .borderRadius(UiRadius.SM)
            .background(colors.surfaceRaised)
            .border(1f, colors.accent, UiRadius.SM),
    ) {
        IconOrText(info.icon, theme.metrics.icon)
        Text(info.title, modifier = Modifier.textWrap(false).textStyle(UiTextRole.BODY))
    }
}

@Composable
fun DockDropZonesLayer() {
    val session = LocalUiDrag.current?.session ?: return
    if (session.payload !is DockTabDrag || EditorLayout.locked) return
    for (group in EditorLayout.groups()) {
        val rect = group.bounds ?: continue
        if (rect.width < 24f || rect.height < 24f) continue
        Box(
            modifier = Modifier
                .position(rect.x, rect.y)
                .size(UiLength.Px(rect.width), UiLength.Px(rect.height)),
        ) {
            DockDropZones(group)
        }
    }
}

@Composable
private fun DockDropZones(group: DockGroup) {
    val session = LocalUiDrag.current?.session ?: return
    val payload = session.payload
    if (payload !is DockTabDrag || EditorLayout.locked) return
    val colors = LocalUiTheme.current.colors
    val fill = withAlpha(colors.accent, 0x30)
    val hot = withAlpha(colors.accent, 0x80)
    for (zone in DockZone.values()) {
        val placement = when (zone) {
            DockZone.CENTER -> Modifier.align(UiAlign.CENTER, UiAlign.CENTER).size(UiLength.Percent(40f), UiLength.Percent(40f))
            DockZone.LEFT -> Modifier.align(UiAlign.START, UiAlign.CENTER).size(UiLength.Percent(28f), UiLength.Percent(100f))
            DockZone.RIGHT -> Modifier.align(UiAlign.END, UiAlign.CENTER).size(UiLength.Percent(28f), UiLength.Percent(100f))
            DockZone.TOP -> Modifier.align(UiAlign.CENTER, UiAlign.START).size(UiLength.Percent(100f), UiLength.Percent(24f))
            DockZone.BOTTOM -> Modifier.align(UiAlign.CENTER, UiAlign.END).size(UiLength.Percent(100f), UiLength.Percent(24f))
        }
        Box(
            modifier = placement
                .dragOver { background(hot).border(1f, colors.accent, UiRadius.SM) }
                .dropTarget(
                    accepts = { it is DockTabDrag },
                    onDrop = { dropped, _ ->
                        EditorLayout.moveTab((dropped as DockTabDrag).tabId, group, zone)
                        true
                    },
                ),
        )
    }
}

