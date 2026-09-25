package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.isActive
import net.minecraft.client.Minecraft
import net.minecraft.world.item.ItemStack
import org.lwjgl.glfw.GLFW
import kotlin.math.max

class UiMenu internal constructor(val entries: List<UiMenuEntry>)

sealed interface UiMenuEntry {
    val label: String
    val enabled: Boolean

    class Action(
        override val label: String,
        val icon: ItemStack?,
        val image: String?,
        val shortcut: String?,
        override val enabled: Boolean,
        val onClick: () -> Unit,
    ) : UiMenuEntry

    class Check(override val label: String, val checked: Boolean, override val enabled: Boolean, val onChange: (Boolean) -> Unit) : UiMenuEntry

    class Radio(override val label: String, val selected: Boolean, override val enabled: Boolean, val onSelect: () -> Unit) : UiMenuEntry

    class Submenu(
        override val label: String,
        val icon: ItemStack?,
        val image: String?,
        override val enabled: Boolean,
        val menu: UiMenu,
    ) : UiMenuEntry

    object Separator : UiMenuEntry {
        override val label: String get() = ""
        override val enabled: Boolean get() = false
    }
}

class UiMenuBuilder internal constructor() {
    private val entries = ArrayList<UiMenuEntry>()

    fun item(
        label: String,
        icon: ItemStack? = null,
        image: String? = null,
        shortcut: String? = null,
        enabled: Boolean = true,
        onClick: () -> Unit,
    ) {
        entries += UiMenuEntry.Action(label, icon, image, shortcut, enabled, onClick)
    }

    fun check(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
        entries += UiMenuEntry.Check(label, checked, enabled, onChange)
    }

    fun radio(label: String, selected: Boolean, enabled: Boolean = true, onSelect: () -> Unit) {
        entries += UiMenuEntry.Radio(label, selected, enabled, onSelect)
    }

    fun separator() {
        entries += UiMenuEntry.Separator
    }

    fun submenu(label: String, icon: ItemStack? = null, image: String? = null, enabled: Boolean = true, build: UiMenuBuilder.() -> Unit) {
        entries += UiMenuEntry.Submenu(label, icon, image, enabled, menu(build))
    }

    internal fun build(): UiMenu = UiMenu(entries.toList())
}

fun menu(build: UiMenuBuilder.() -> Unit): UiMenu = UiMenuBuilder().apply(build).build()

@Composable
fun ContextMenu(position: UiPoint?, onDismiss: () -> Unit, menu: UiMenu, id: String? = null) {
    if (position == null) {
        return
    }
    Popup(anchorBounds = UiRect(position.x, position.y, 0f, 0f), onDismiss = onDismiss, id = id) {
        MenuPanel(menu, closeAll = onDismiss, closeSelf = null)
    }
}

@Composable
fun ContextMenuArea(menu: () -> UiMenu, modifier: Modifier = Modifier, id: String? = null, content: UiContent) {
    var position by remember { mutableStateOf<UiPoint?>(null) }
    Box(
        id = id,
        modifier = Modifier.onContextMenu { event ->
            position = UiPoint(event.x, event.y)
            true
        } then modifier,
    ) {
        content()
        val at = position
        if (at != null) {
            ContextMenu(at, onDismiss = { position = null }, menu = menu())
        }
    }
}

@Composable
private fun MenuPanel(menu: UiMenu, closeAll: () -> Unit, closeSelf: (() -> Unit)?) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val entries = menu.entries
    var highlight by remember { mutableStateOf(-1) }
    var hovered by remember { mutableStateOf(-1) }
    var openSubmenu by remember { mutableStateOf(-1) }
    val hasLeading = entries.any { (it is UiMenuEntry.Action && (it.icon != null || it.image != null)) || it is UiMenuEntry.Check || it is UiMenuEntry.Radio || (it is UiMenuEntry.Submenu && (it.icon != null || it.image != null)) }
    val width = remember(menu) { panelWidth(entries, hasLeading) }

    LaunchedEffect(hovered) {
        if (hovered < 0) {
            return@LaunchedEffect
        }
        val start = withFrameNanos { it }
        while (isActive && withFrameNanos { it } - start < SUBMENU_DELAY_NANOS) {
        }
        val entry = entries.getOrNull(hovered)
        openSubmenu = if (entry is UiMenuEntry.Submenu && entry.enabled) hovered else -1
    }

    fun selectable(index: Int): Boolean = entries.getOrNull(index)?.let { it !is UiMenuEntry.Separator && it.enabled } == true

    fun step(from: Int, delta: Int): Int {
        if (entries.isEmpty()) return -1
        var index = from
        repeat(entries.size) {
            index = ((index + delta) % entries.size + entries.size) % entries.size
            if (selectable(index)) return index
        }
        return -1
    }

    fun activate(index: Int, shift: Boolean) {
        when (val entry = entries.getOrNull(index)) {
            is UiMenuEntry.Action -> if (entry.enabled) {
                closeAll()
                entry.onClick()
            }
            is UiMenuEntry.Check -> if (entry.enabled) {
                entry.onChange(!entry.checked)
                if (!shift) closeAll()
            }
            is UiMenuEntry.Radio -> if (entry.enabled) {
                entry.onSelect()
                if (!shift) closeAll()
            }
            is UiMenuEntry.Submenu -> if (entry.enabled) {
                openSubmenu = index
            }
            else -> Unit
        }
    }

    Column(
        modifier = Modifier
            .width(UiLength.Px(width))
            .padding(3f)
            .gap(1f)
            .background(colors.surfaceRaised)
            .border(1f, colors.border, theme.radius)
            .then(theme.elevation(1))
            .foreground(colors.text)
            .focusable()
            .autoFocus()
            .onKeyInput { event ->
                when (event.key) {
                    GLFW.GLFW_KEY_DOWN -> { highlight = step(highlight, 1); true }
                    GLFW.GLFW_KEY_UP -> { highlight = step(if (highlight < 0) 0 else highlight, -1); true }
                    GLFW.GLFW_KEY_HOME -> { highlight = step(-1, 1); true }
                    GLFW.GLFW_KEY_END -> { highlight = step(0, -1); true }
                    GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> {
                        if (highlight >= 0) activate(highlight, event.isShift)
                        true
                    }
                    GLFW.GLFW_KEY_RIGHT -> {
                        if (entries.getOrNull(highlight) is UiMenuEntry.Submenu && selectable(highlight)) openSubmenu = highlight
                        true
                    }
                    GLFW.GLFW_KEY_LEFT -> {
                        closeSelf?.invoke()
                        closeSelf != null
                    }
                    else -> false
                }
            }
            .onCharInput { event ->
                val letter = event.char.lowercaseChar()
                val start = highlight
                var index = start
                var found = -1
                for (i in entries.indices) {
                    index = (index + 1 + entries.size) % entries.size
                    if (selectable(index) && entries[index].label.firstOrNull()?.lowercaseChar() == letter) {
                        found = index
                        break
                    }
                }
                if (found >= 0) highlight = found
                found >= 0
            },
    ) {
        entries.forEachIndexed { index, entry ->
            if (entry is UiMenuEntry.Separator) {
                Box(modifier = Modifier.width(UiLength.Percent(100f)).height(UiLength.Px(1f)).margin(2f, 2f).background(colors.border))
                return@forEachIndexed
            }
            MenuRow(
                entry = entry,
                highlighted = index == highlight || index == openSubmenu,
                hasLeading = hasLeading,
                theme = theme,
                onHover = {
                    highlight = if (entry.enabled) index else -1
                    hovered = index
                },
                onClick = { shift -> activate(index, shift) },
            ) {
                if (entry is UiMenuEntry.Submenu && openSubmenu == index) {
                    Popup(
                        alignment = UiPopupAlignment.END_TOP,
                        onDismiss = { openSubmenu = -1 },
                        modifier = Modifier.padding(4f, -4f, 4f, 0f),
                    ) {
                        MenuPanel(entry.menu, closeAll = closeAll, closeSelf = { openSubmenu = -1 })
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuRow(
    entry: UiMenuEntry,
    highlighted: Boolean,
    hasLeading: Boolean,
    theme: UiTheme,
    onHover: () -> Unit,
    onClick: (shift: Boolean) -> Unit,
    extra: UiContent,
) {
    val colors = theme.colors
    Row(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(ROW_PADDING_X, 2f)
            .gap(ROW_GAP)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .borderRadius(theme.radius - 1f)
            .background(if (highlighted && entry.enabled) colors.accent else withAlpha(colors.accent, 0))
            .foreground(if (highlighted && entry.enabled) colors.onAccent else colors.text)
            .cursor(if (entry.enabled) UiCursorShape.POINTER else UiCursorShape.DEFAULT)
            .opacity(if (entry.enabled) 1f else theme.disabledOpacity)
            .onHoverChange { if (it) onHover() }
            .onClick { event -> onClick(event.isShift) },
    ) {
        if (hasLeading) {
            Box(modifier = Modifier.size(UiLength.Px(ICON), UiLength.Px(ICON))) {
                when (entry) {
                    is UiMenuEntry.Action -> Leading(entry.icon, entry.image)
                    is UiMenuEntry.Submenu -> Leading(entry.icon, entry.image)
                    is UiMenuEntry.Check -> if (entry.checked) {
                        val bar = Modifier.background(if (highlighted) colors.onAccent else colors.accent).borderRadius(0.75f)
                        Box(modifier = bar.size(UiLength.Px(1.5f), UiLength.Px(3.5f)).position(2.6f, 4.4f).rotate(-45f))
                        Box(modifier = bar.size(UiLength.Px(1.5f), UiLength.Px(7f)).position(5.6f, 1.5f).rotate(39f))
                    }
                    is UiMenuEntry.Radio -> if (entry.selected) {
                        Box(
                            modifier = Modifier.size(UiLength.Px(4f), UiLength.Px(4f)).borderRadius(2f)
                                .background(if (highlighted) colors.onAccent else colors.accent)
                                .align(UiAlign.CENTER, UiAlign.CENTER),
                        )
                    }
                    else -> Unit
                }
            }
        }
        Text(entry.label, modifier = Modifier.grow().textWrap(false))
        when (entry) {
            is UiMenuEntry.Action -> entry.shortcut?.let {
                Text(it, modifier = Modifier.foreground(if (highlighted) colors.onAccent else colors.textMuted).textWrap(false))
            }
            is UiMenuEntry.Submenu -> Text("›", modifier = Modifier.textWrap(false))
            else -> Unit
        }
        extra()
    }
}

@Composable
private fun Leading(icon: ItemStack?, image: String?) {
    when {
        icon != null -> Item(icon, tooltip = false, decorations = false, modifier = Modifier.size(UiLength.Px(ICON), UiLength.Px(ICON)))
        image != null && UiIcons.has(image) -> Icon(image, ICON)
        image != null -> Image(image, modifier = Modifier.size(UiLength.Px(ICON), UiLength.Px(ICON)))
    }
}

private fun panelWidth(entries: List<UiMenuEntry>, hasLeading: Boolean): Float {
    val font = com.dimalab.storymodengine.client.ui.text.font.UiFonts.face(null, bold = false, italic = false)
    var widest = 0f
    for (entry in entries) {
        if (entry is UiMenuEntry.Separator) continue
        var row = font.width(entry.label)
        val hint = when (entry) {
            is UiMenuEntry.Action -> entry.shortcut
            is UiMenuEntry.Submenu -> "›"
            else -> null
        }
        if (hint != null) row += SHORTCUT_GAP + font.width(hint)
        if (hasLeading) row += ICON + ROW_GAP
        widest = max(widest, row)
    }
    return max(MIN_WIDTH, widest + ROW_PADDING_X * 2f + 6f + 2f)
}

private const val MIN_WIDTH = 110f
private const val ICON = 10f
private const val ROW_GAP = 5f
private const val ROW_PADDING_X = 5f
private const val SHORTCUT_GAP = 14f
private const val SUBMENU_DELAY_NANOS = 200_000_000L
