package com.dimalab.storymodengine.client.editor.assetedit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assets.AssetDrag
import com.dimalab.storymodengine.client.editor.assets.AssetEntry
import com.dimalab.storymodengine.client.editor.assets.AssetIndex
import com.dimalab.storymodengine.client.editor.assets.AssetKind
import com.dimalab.storymodengine.client.editor.assets.AssetSnapshot
import com.dimalab.storymodengine.client.editor.assets.ContentDrag
import com.dimalab.storymodengine.client.editor.viewport.ModelPreviews
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.IconButton
import com.dimalab.storymodengine.client.ui.Image
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Popup
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TextField
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.bringIntoView
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.dragOver
import com.dimalab.storymodengine.client.ui.dropTarget
import com.dimalab.storymodengine.client.ui.elevation
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.maxSize
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.onHoverChange
import com.dimalab.storymodengine.client.ui.onKeyInput
import com.dimalab.storymodengine.client.ui.onPlaced
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.scrollbar
import com.dimalab.storymodengine.client.ui.shrink
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import org.lwjgl.glfw.GLFW
import java.util.Locale

enum class AssetPathKind(val icon: String) {
    MODEL("model"),
    TEXTURE_ID("texture"),
    TEXTURE_FILE("texture"),
    ARMOR("texture"),
}

class AssetSuggestion(val value: String, val source: String, val project: Boolean, val texture: String?)

object AssetPathSuggestions {

    private const val LIMIT = 200
    private val ARMOR = Regex("^textures/models/armor/(.+)_layer_1\\.png$")

    private var snapshot: AssetSnapshot? = null
    private val cache = HashMap<AssetPathKind, List<AssetSuggestion>>()

    fun of(kind: AssetPathKind): List<AssetSuggestion> {
        val current = AssetIndex.snapshot ?: return emptyList()
        if (current !== snapshot) {
            snapshot = current
            cache.clear()
        }
        return cache.getOrPut(kind) { build(current, kind) }
    }

    private fun build(current: AssetSnapshot, kind: AssetPathKind): List<AssetSuggestion> {
        val seen = HashSet<String>()
        val out = ArrayList<AssetSuggestion>()
        for (entry in current.all) {
            val value = valueOf(entry, kind) ?: continue
            if (!seen.add(value)) continue
            val project = entry.packId == ProjectPack.ID
            val texture = if (entry.kind == AssetKind.TEXTURE) entry.id.toString() else null
            out += AssetSuggestion(value, if (project) ProjectPack.NAME else entry.source.title, project, texture)
        }
        out.sortWith(compareBy<AssetSuggestion>({ !it.project }, { it.value }))
        return out
    }

    fun valueOf(entry: AssetEntry, kind: AssetPathKind): String? = when (kind) {
        AssetPathKind.MODEL -> if (entry.kind == AssetKind.MODEL) ModelPreviews.modelName(entry.id) else null
        AssetPathKind.TEXTURE_FILE -> if (entry.kind == AssetKind.TEXTURE) entry.id.toString() else null
        AssetPathKind.TEXTURE_ID -> {
            val path = entry.id.path
            if (entry.kind == AssetKind.TEXTURE && path.startsWith("textures/") && path.endsWith(".png")) {
                "${entry.id.namespace}:${path.removePrefix("textures/").removeSuffix(".png")}"
            } else {
                null
            }
        }
        AssetPathKind.ARMOR -> if (entry.kind == AssetKind.TEXTURE) ARMOR.find(entry.id.path)?.let { "${entry.id.namespace}:${it.groupValues[1]}" } else null
    }

    fun filter(all: List<AssetSuggestion>, query: String): List<AssetSuggestion> {
        val needle = query.trim().lowercase(Locale.ROOT)
        if (needle.isEmpty()) return all.take(LIMIT)
        val starts = ArrayList<AssetSuggestion>()
        val contains = ArrayList<AssetSuggestion>()
        for (suggestion in all) {
            val value = suggestion.value.lowercase(Locale.ROOT)
            val tail = value.substringAfter(':').substringAfterLast('/')
            when {
                tail.startsWith(needle) || value.startsWith(needle) -> starts += suggestion
                value.contains(needle) -> contains += suggestion
            }
            if (starts.size >= LIMIT) break
        }
        return (starts + contains).take(LIMIT)
    }
}

@Composable
fun AssetPathField(
    value: String,
    enabled: Boolean,
    kind: AssetPathKind,
    placeholder: String = "",
    modifier: Modifier = Modifier.width(UiLength.Percent(100f)),
    onCommit: (String) -> Unit,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    var editing by remember { mutableStateOf(false) }
    var buffer by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }
    var filtering by remember { mutableStateOf(false) }
    var highlight by remember { mutableStateOf(-1) }
    var anchorWidth by remember { mutableStateOf(180f) }
    val all = remember(AssetIndex.snapshot, kind) { AssetPathSuggestions.of(kind) }
    val matches = remember(all, buffer, filtering) { AssetPathSuggestions.filter(all, if (filtering) buffer else "") }

    fun commit(text: String) {
        pending = false
        val trimmed = text.trim()
        if (trimmed != value) onCommit(trimmed)
    }

    fun flush() {
        if (pending) commit(buffer)
    }

    fun pick(suggestion: AssetSuggestion) {
        buffer = suggestion.value
        open = false
        commit(suggestion.value)
    }

    fun openList() {
        if (!enabled) return
        filtering = false
        highlight = all.indexOfFirst { it.value == value }
        open = true
    }

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .width(UiLength.Percent(100f))
                .gap(2f)
                .alignItems(UiAlign.START, UiAlign.CENTER)
                .onPlaced { if (it.width != anchorWidth) anchorWidth = it.width }
                .dragOver { border(1f, colors.accent, theme.radius) }
                .dropTarget(
                    accepts = { payload -> enabled && droppedValue(payload, kind) != null },
                    onDrop = { payload, _ ->
                        val dropped = droppedValue(payload, kind) ?: return@dropTarget false
                        buffer = dropped
                        commit(dropped)
                        true
                    },
                ),
        ) {
            TextField(
                value = if (editing) buffer else value,
                onValueChange = { typed ->
                    buffer = typed
                    pending = true
                    filtering = true
                    highlight = 0
                    open = true
                },
                enabled = enabled,
                placeholder = placeholder,
                onSubmit = {
                    val chosen = matches.getOrNull(highlight)
                    if (open && chosen != null && (filtering || highlight >= 0)) pick(chosen) else commit(buffer)
                    open = false
                },
                onFocusChange = { focused ->
                    if (focused) {
                        buffer = value
                        editing = true
                        pending = false
                        openList()
                    } else {
                        editing = false
                        if (!open) flush()
                    }
                },
                modifier = Modifier
                    .width(UiLength.Px(24f))
                    .grow(1f)
                    .onKeyInput { event ->
                        when (event.key) {
                            GLFW.GLFW_KEY_DOWN -> {
                                if (!open) openList() else highlight = (highlight + 1).coerceAtMost(matches.lastIndex)
                                true
                            }
                            GLFW.GLFW_KEY_UP -> {
                                if (open) highlight = (highlight - 1).coerceAtLeast(0)
                                open
                            }
                            GLFW.GLFW_KEY_ESCAPE -> {
                                if (open) {
                                    open = false
                                    true
                                } else {
                                    false
                                }
                            }
                            else -> false
                        }
                    },
            )
            IconButton("chevron_down", { if (open) open = false else openList() }, enabled = enabled, tooltip = "Выбрать из списка")
        }
        if (open && matches.isNotEmpty()) {
            Popup(
                onDismiss = {
                    open = false
                    if (!editing) flush()
                },
                modifier = Modifier.padding(0f, 2f, 0f, 0f),
            ) {
                Column(
                    modifier = Modifier
                        .width(UiLength.Px(anchorWidth.coerceAtLeast(200f)))
                        .maxSize(maxHeight = 240f)
                        .scrollable()
                        .scrollbar(thickness = 3f)
                        .padding(3f)
                        .gap(1f)
                        .background(colors.surfaceRaised)
                        .border(1f, colors.border, theme.radius)
                        .then(theme.elevation(1))
                        .foreground(colors.text),
                ) {
                    matches.forEachIndexed { index, suggestion ->
                        Row(
                            modifier = Modifier
                                .width(UiLength.Percent(100f))
                                .padding(4f, 2f)
                                .gap(5f)
                                .alignItems(UiAlign.START, UiAlign.CENTER)
                                .borderRadius(3f)
                                .background(if (index == highlight) withAlpha(colors.accent, 0x70) else 0)
                                .cursor(UiCursorShape.POINTER)
                                .bringIntoView(index == highlight)
                                .onHoverChange { if (it) highlight = index }
                                .onClick { pick(suggestion) },
                        ) {
                            val texture = suggestion.texture
                            if (texture != null) {
                                Image(texture, modifier = Modifier.size(UiLength.Px(14f), UiLength.Px(14f)))
                            } else {
                                Icon(kind.icon, 10f, colors.textMuted)
                            }
                            Text(
                                suggestion.value,
                                modifier = Modifier.grow(1f).shrink().textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS)
                                    .let { if (suggestion.value == value) it.foreground(colors.accentHover) else it },
                            )
                            Text(
                                suggestion.source,
                                modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, if (suggestion.project) colors.accent else colors.textMuted),
                            )
                        }
                    }
                    if (matches.size >= 200) {
                        Text("Показаны первые 200 — уточните запрос", modifier = Modifier.padding(4f, 2f).textStyle(UiTextRole.CAPTION, colors.textMuted))
                    }
                }
            }
        }
    }
}

private fun droppedValue(payload: Any?, kind: AssetPathKind): String? = when (payload) {
    is AssetDrag -> if (kind == AssetPathKind.MODEL) payload.modelName else AssetPathSuggestions.valueOf(payload.entry, kind)
    is ContentDrag -> payload.entries.firstNotNullOfOrNull { AssetPathSuggestions.valueOf(it, kind) }
    else -> null
}
