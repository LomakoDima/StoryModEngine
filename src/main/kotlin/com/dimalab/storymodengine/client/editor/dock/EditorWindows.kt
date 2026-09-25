package com.dimalab.storymodengine.client.editor.dock

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.IconOrText
import com.dimalab.storymodengine.client.ui.LocalUiDrag
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.Tooltip
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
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
import com.dimalab.storymodengine.client.ui.dropTarget
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.inputTransparent
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.onDrag
import com.dimalab.storymodengine.client.ui.onPress
import com.dimalab.storymodengine.client.ui.onRelease
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.position
import com.dimalab.storymodengine.client.ui.shadow
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import com.google.gson.JsonArray
import com.google.gson.JsonObject

class FloatingWindow(root: DockNode, x: Float, y: Float, w: Float, h: Float) {
    val id: String = "win" + (counter++)
    var root by mutableStateOf(root)
    var x by mutableStateOf(x)
    var y by mutableStateOf(y)
    var w by mutableStateOf(w)
    var h by mutableStateOf(h)
    var collapsed by mutableStateOf(false)

    val tabs: List<String> get() = DockTree.tabs(root)

    companion object {
        private var counter = 0
    }
}

object EditorWindows {

    const val NODE_PREFIX = "sme_window:"
    const val HEADER = 18f
    private const val MIN_W = 180f
    private const val MIN_H = 110f
    private const val EDGE_ZONE = 30f

    val windows = mutableStateListOf<FloatingWindow>()
    var screen = UiRect(0f, 0f, 800f, 450f)
    var dragging by mutableStateOf<FloatingWindow?>(null)
    var dockTarget by mutableStateOf<DockZone?>(null)

    fun top(): FloatingWindow? = windows.lastOrNull()

    fun windowOf(tabId: String): FloatingWindow? = windows.firstOrNull { tabId in it.tabs }

    fun openWith(tabId: String, x: Float? = null, y: Float? = null): FloatingWindow {
        windowOf(tabId)?.let {
            bringToFront(it)
            return it
        }
        val document = DockTabs.isDocument(tabId)
        val width = if (document) 520f else 300f
        val height = if (document) 340f else 260f
        val offset = (windows.size % 6) * 16f
        val window = FloatingWindow(
            DockTree.group(listOf(tabId)),
            x ?: screen.x + (screen.width - width) / 2f + offset,
            y ?: screen.y + (screen.height - height) / 2f + offset,
            width, height,
        )
        clamp(window)
        windows += window
        return window
    }

    fun dropEmpty() {
        windows.removeIf { it.tabs.isEmpty() }
    }

    fun bringToFront(window: FloatingWindow) {
        if (windows.lastOrNull() !== window) {
            windows.remove(window)
            windows.add(window)
        }
    }

    @JvmStatic
    fun bringToFrontById(id: String) {
        windows.firstOrNull { NODE_PREFIX + it.id == id || it.id == id }?.let { bringToFront(it) }
    }

    fun clamp(window: FloatingWindow) {
        window.w = window.w.coerceIn(MIN_W, screen.width.coerceAtLeast(MIN_W))
        window.h = window.h.coerceIn(MIN_H, screen.height.coerceAtLeast(MIN_H))
        window.x = window.x.coerceIn(screen.x + 40f - window.w, (screen.x + screen.width - 40f).coerceAtLeast(screen.x))
        window.y = window.y.coerceIn(screen.y, (screen.y + screen.height - HEADER).coerceAtLeast(screen.y))
    }

    fun cascade() {
        windows.forEachIndexed { index, window ->
            window.x = screen.x + 40f + index * 20f
            window.y = screen.y + 30f + index * 20f
            window.collapsed = false
            clamp(window)
        }
        EditorLayout.save()
    }

    fun closeAll() {
        for (window in windows.toList()) closeWindow(window)
    }

    fun closeWindow(window: FloatingWindow) {
        for (tabId in window.tabs) {
            DockTabs.documentKey(tabId)?.let { com.dimalab.storymodengine.client.editor.assetedit.AssetDocuments.release(it) }
        }
        windows.remove(window)
        EditorLayout.save()
    }

    fun dockWindow(window: FloatingWindow, zone: DockZone) {
        val target = EditorLayout.defaultGroup()
        for (tabId in window.tabs) {
            val group = EditorLayout.groupOf(tabId) ?: continue
            group.remove(tabId)
            val updated = DockTree.insert(target, zone, tabId, EditorLayout.root)
            if (updated !== EditorLayout.root) EditorLayout.applyRoot(updated)
        }
        windows.remove(window)
        EditorLayout.touched()
    }

    fun zoneAt(x: Float, y: Float): DockZone? = when {
        x < screen.x + EDGE_ZONE -> DockZone.LEFT
        x > screen.x + screen.width - EDGE_ZONE -> DockZone.RIGHT
        y > screen.y + screen.height - EDGE_ZONE -> DockZone.BOTTOM
        y < screen.y + EDGE_ZONE -> DockZone.TOP
        else -> null
    }

    fun toJson(): JsonArray {
        val array = JsonArray()
        for (window in windows) {
            if (window.tabs.none { DockTabs.isPanel(it) }) continue
            array.add(JsonObject().apply {
                addProperty("x", window.x)
                addProperty("y", window.y)
                addProperty("w", window.w)
                addProperty("h", window.h)
                addProperty("collapsed", window.collapsed)
                add("root", DockTree.toJson(window.root))
            })
        }
        return array
    }

    fun fromJson(array: JsonArray?) {
        windows.clear()
        if (array == null) return
        for (element in array) {
            val entry = element.asJsonObject
            val stored = entry.getAsJsonObject("root") ?: continue
            val root = DockTree.prune(DockTree.fromJson(stored)) { DockTabs.exists(it) && DockTabs.isPanel(it) }
            if (DockTree.tabs(root).isEmpty()) continue
            val window = FloatingWindow(
                root,
                entry.get("x")?.asFloat ?: 80f, entry.get("y")?.asFloat ?: 80f,
                entry.get("w")?.asFloat ?: 300f, entry.get("h")?.asFloat ?: 260f,
            )
            window.collapsed = entry.get("collapsed")?.asBoolean ?: false
            windows += window
        }
    }
}

private class WindowGesture {
    var pointerX = 0f
    var pointerY = 0f
    var startX = 0f
    var startY = 0f
    var startW = 0f
    var startH = 0f
    var moved = false
}

@Composable
fun EditorWindowsLayer() {
    for (window in EditorWindows.windows.toList()) {
        key(window.id) { FloatingWindowView(window) }
    }
    val target = EditorWindows.dockTarget
    if (EditorWindows.dragging != null && target != null) DockPreview(target)
}

@Composable
fun FloatDropLayer() {
    val session = LocalUiDrag.current?.session ?: return
    val dragged = session.payload
    if (dragged !is DockTabDrag || DockTabs.resolve(dragged.tabId)?.floatable == false) return
    val colors = LocalUiTheme.current.colors
    Box(
        modifier = Modifier
            .size(UiLength.Percent(100f), UiLength.Percent(100f))
            .dropTarget(accepts = { it is DockTabDrag && DockTabs.resolve(it.tabId)?.floatable != false }, onDrop = { dropped, event ->
                EditorLayout.float((dropped as DockTabDrag).tabId, event.x - 60f, event.y - 8f)
                true
            })
            .border(1f, withAlpha(colors.accent, 0x40), 0f),
    ) {
        Text(
            "Отпустите, чтобы открыть в отдельном окне",
            modifier = Modifier.align(UiAlign.CENTER, UiAlign.END).padding(UiSpacing.SM, UiSpacing.XS).borderRadius(UiRadius.SM)
                .background(withAlpha(colors.surfaceOverlay, 0xE0)).foreground(colors.textMuted).inputTransparent(),
        )
    }
}

@Composable
private fun DockPreview(zone: DockZone) {
    val colors = LocalUiTheme.current.colors
    val screen = EditorWindows.screen
    val rect = when (zone) {
        DockZone.LEFT -> UiRect(screen.x, screen.y, screen.width * 0.22f, screen.height)
        DockZone.RIGHT -> UiRect(screen.x + screen.width * 0.78f, screen.y, screen.width * 0.22f, screen.height)
        DockZone.TOP -> UiRect(screen.x, screen.y, screen.width, screen.height * 0.24f)
        DockZone.BOTTOM -> UiRect(screen.x, screen.y + screen.height * 0.76f, screen.width, screen.height * 0.24f)
        DockZone.CENTER -> screen
    }
    Box(
        modifier = Modifier
            .position(rect.x, rect.y)
            .size(UiLength.Px(rect.width), UiLength.Px(rect.height))
            .background(withAlpha(colors.accent, 0x38))
            .border(2f, withAlpha(colors.accent, 0xC0), UiRadius.SM)
            .inputTransparent(),
    )
}

@Composable
private fun FloatingWindowView(window: FloatingWindow) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val focused = EditorWindows.top() === window
    val height = if (window.collapsed) EditorWindows.HEADER else window.h
    val gesture = remember { WindowGesture() }
    val tabs = window.tabs
    val info = tabs.firstNotNullOfOrNull { DockTabs.resolve(it) }
    val title = if (tabs.size > 1) "${info?.title ?: "Окно"} +${tabs.size - 1}" else info?.title ?: "Окно"

    fun begin(event: com.dimalab.storymodengine.client.ui.UiEvent) {
        gesture.pointerX = event.x
        gesture.pointerY = event.y
        gesture.startX = window.x
        gesture.startY = window.y
        gesture.startW = window.w
        gesture.startH = window.h
        gesture.moved = false
        EditorWindows.bringToFront(window)
    }

    Box(
        id = EditorWindows.NODE_PREFIX + window.id,
        modifier = Modifier
            .position(window.x, window.y)
            .size(UiLength.Px(window.w), UiLength.Px(height))
            .borderRadius(UiRadius.MD)
            .background(withAlpha(colors.surface, 0xF6))
            .border(1f, if (focused) withAlpha(colors.accent, 0xB0) else colors.border, UiRadius.MD)
            .shadow(0f, 4f, 14f, 0f, 0x80000000.toInt()),
    ) {
        Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).clip()) {
            Row(
                modifier = Modifier
                    .size(UiLength.Percent(100f), UiLength.Px(EditorWindows.HEADER))
                    .padding(UiSpacing.SM, 0f, UiSpacing.XXS, 0f)
                    .gap(UiSpacing.XS)
                    .alignItems(UiAlign.START, UiAlign.CENTER)
                    .background(if (focused) withAlpha(colors.accent, 0x30) else withAlpha(0xFF000000.toInt(), 0x40))
                    .cursor(UiCursorShape.GRAB)
                    .onPress { begin(it) }
                    .onDrag { event ->
                        val dx = event.x - gesture.pointerX
                        val dy = event.y - gesture.pointerY
                        if (!gesture.moved && dx * dx + dy * dy < 9f) return@onDrag
                        gesture.moved = true
                        window.x = gesture.startX + dx
                        window.y = gesture.startY + dy
                        EditorWindows.clamp(window)
                        EditorWindows.dragging = window
                        EditorWindows.dockTarget = EditorWindows.zoneAt(event.x, event.y)
                    }
                    .onRelease {
                        val zone = EditorWindows.dockTarget
                        val wasDragging = EditorWindows.dragging === window
                        EditorWindows.dragging = null
                        EditorWindows.dockTarget = null
                        if (wasDragging && zone != null) {
                            EditorWindows.dockWindow(window, zone)
                        } else if (wasDragging) {
                            EditorLayout.save()
                        }
                    }
                    .onClick { event -> if (event.clickCount >= 2 && !gesture.moved) window.collapsed = !window.collapsed },
            ) {
                IconOrText(info?.icon ?: "file", theme.metrics.iconSmall, if (focused) colors.accent else colors.textMuted)
                Text(
                    title,
                    modifier = Modifier.grow(1f).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS)
                        .textStyle(if (focused) UiTextRole.BODY_STRONG else UiTextRole.BODY),
                )
                WindowButton(if (window.collapsed) "expand" else "collapse", if (window.collapsed) "Развернуть" else "Свернуть") {
                    window.collapsed = !window.collapsed
                    EditorLayout.save()
                }
                WindowButton("dock", "Вернуть в раскладку") { EditorWindows.dockWindow(window, DockZone.RIGHT) }
                WindowButton("close", "Закрыть") { EditorWindows.closeWindow(window) }
            }
            if (!window.collapsed) {
                Box(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).clip()) {
                    DockNodeView(window.root)
                }
            }
        }
        if (!window.collapsed) {
            ResizeHandle(window, gesture, ::begin, left = false, right = true, bottom = false,
                Modifier.position(window.w - 4f, EditorWindows.HEADER).size(UiLength.Px(4f), UiLength.Px((window.h - EditorWindows.HEADER - 8f).coerceAtLeast(1f))))
            ResizeHandle(window, gesture, ::begin, left = true, right = false, bottom = false,
                Modifier.position(0f, EditorWindows.HEADER).size(UiLength.Px(4f), UiLength.Px((window.h - EditorWindows.HEADER - 8f).coerceAtLeast(1f))))
            ResizeHandle(window, gesture, ::begin, left = false, right = false, bottom = true,
                Modifier.position(8f, window.h - 4f).size(UiLength.Px((window.w - 16f).coerceAtLeast(1f)), UiLength.Px(4f)))
            ResizeHandle(window, gesture, ::begin, left = false, right = true, bottom = true,
                Modifier.position(window.w - 9f, window.h - 9f).size(UiLength.Px(9f), UiLength.Px(9f)))
            ResizeHandle(window, gesture, ::begin, left = true, right = false, bottom = true,
                Modifier.position(0f, window.h - 9f).size(UiLength.Px(9f), UiLength.Px(9f)))
        }
    }
}

@Composable
private fun ResizeHandle(
    window: FloatingWindow,
    gesture: WindowGesture,
    begin: (com.dimalab.storymodengine.client.ui.UiEvent) -> Unit,
    left: Boolean,
    right: Boolean,
    bottom: Boolean,
    placement: Modifier,
) {
    val colors = LocalUiTheme.current.colors
    val shape = when {
        bottom && left -> UiCursorShape.RESIZE_NESW
        bottom && right -> UiCursorShape.RESIZE_NWSE
        bottom -> UiCursorShape.RESIZE_NS
        else -> UiCursorShape.RESIZE_EW
    }
    Box(
        modifier = placement
            .cursor(shape)
            .hovered { background(withAlpha(colors.accent, 0x70)) }
            .onPress { begin(it) }
            .onDrag { event ->
                val dx = event.x - gesture.pointerX
                val dy = event.y - gesture.pointerY
                if (right) window.w = (gesture.startW + dx).coerceAtLeast(180f)
                if (left) {
                    val width = (gesture.startW - dx).coerceAtLeast(180f)
                    window.x = gesture.startX + gesture.startW - width
                    window.w = width
                }
                if (bottom) window.h = (gesture.startH + dy).coerceAtLeast(110f)
            }
            .onRelease {
                EditorWindows.clamp(window)
                EditorLayout.save()
            },
    )
}

@Composable
private fun WindowButton(icon: String, tooltip: String, onClick: () -> Unit) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    Tooltip(tooltip, delayMillis = 400L, alignment = UiPopupAlignment.BELOW_END) {
        Box(
            modifier = Modifier
                .size(UiLength.Px(theme.metrics.controlHeightSmall), UiLength.Px(theme.metrics.controlHeightSmall))
                .centerItems()
                .borderRadius(UiRadius.SM)
                .cursor(UiCursorShape.POINTER)
                .hovered { background(if (icon == "close") withAlpha(colors.danger, 0xC0) else colors.surfaceHover) }
                .onClick { onClick() },
        ) {
            Icon(icon, theme.metrics.iconSmall, colors.textMuted)
        }
    }
}
