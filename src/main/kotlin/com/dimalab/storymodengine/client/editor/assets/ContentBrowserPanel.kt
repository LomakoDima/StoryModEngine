package com.dimalab.storymodengine.client.editor.assets

import com.dimalab.storymodengine.client.ui.position
import com.dimalab.storymodengine.client.ui.IconOrText
import com.dimalab.storymodengine.client.ui.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.editor.viewport.ModelPreviews
import com.dimalab.storymodengine.client.editor.viewport.PropPlacement
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Breadcrumbs
import com.dimalab.storymodengine.client.ui.Button
import com.dimalab.storymodengine.client.ui.Canvas
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.ContextMenu
import com.dimalab.storymodengine.client.ui.Dropdown
import com.dimalab.storymodengine.client.ui.Entity
import com.dimalab.storymodengine.client.ui.Item
import com.dimalab.storymodengine.client.ui.LazyColumn
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.SegmentedControl
import com.dimalab.storymodengine.client.ui.Slider
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TextField
import com.dimalab.storymodengine.client.ui.TreeView
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiButtonVariant
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiDragOffer
import com.dimalab.storymodengine.client.ui.UiEntityRotation
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiPoint
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.dragSource
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.height
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.items
import com.dimalab.storymodengine.client.ui.menu
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.onContextMenu
import com.dimalab.storymodengine.client.ui.onDrag
import com.dimalab.storymodengine.client.ui.onHoverChange
import com.dimalab.storymodengine.client.ui.onPlaced
import com.dimalab.storymodengine.client.ui.onPress
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.rememberLazyListState
import com.dimalab.storymodengine.client.ui.rememberTreeState
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.common.entity.custom.ModelEntity
import com.dimalab.storymodengine.common.model.physics.ModelPhysics
import kotlinx.coroutines.isActive
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.world.item.ItemStack
import net.minecraftforge.registries.ForgeRegistries
import java.util.Locale
import kotlin.math.floor

class AssetDrag(val entry: AssetEntry, val modelName: String)

private sealed interface BrowserItem {
    val key: String

    class Folder(val folder: AssetFolder) : BrowserItem {
        override val key: String get() = "folder|${folder.key}"
    }

    class Asset(val entry: AssetEntry) : BrowserItem {
        override val key: String get() = entry.key
    }
}

private object ContentBrowserState {
    var folderKey by mutableStateOf("models")
    var search by mutableStateOf("")
    var kindFilter by mutableStateOf<AssetKind?>(null)
    var sourceFilter by mutableStateOf<AssetSource?>(null)
    var favoritesOnly by mutableStateOf(false)
    var listMode by mutableStateOf(false)
    var tileSize by mutableStateOf(48f)
    var treeWidth by mutableStateOf(140f)
    var selected by mutableStateOf<AssetEntry?>(null)
}

private const val MAX_SEARCH_RESULTS = 3000
private const val DETAILS_WIDTH = 176f
private const val PREVIEW_HEIGHT = 104f
private const val RESTING_YAW = 215f

fun modelNameOf(entry: AssetEntry): String? =
    if (entry.kind == AssetKind.MODEL) ModelPreviews.modelName(entry.id) else null

private fun openEntry(entry: AssetEntry) {
    when (entry.kind) {
        AssetKind.MODEL -> modelNameOf(entry)?.let { PropPlacement.begin(it) }
        AssetKind.SOUND_EVENT, AssetKind.SOUND_FILE -> AssetPreviews.toggleSound(entry)
        else -> Unit
    }
}

private fun copyId(entry: AssetEntry) {
    val text = modelNameOf(entry) ?: entry.id.toString()
    Minecraft.getInstance().keyboardHandler.clipboard = text
}

@Composable
fun ContentBrowserPanel() {
    val colors = LocalUiTheme.current.colors
    val state = ContentBrowserState
    val snapshot = AssetIndex.snapshot
    var centerWidth by remember { mutableStateOf(320f) }
    var menuAt by remember { mutableStateOf<UiPoint?>(null) }
    var menuEntry by remember { mutableStateOf<AssetEntry?>(null) }
    val treeState = rememberTreeState()

    LaunchedEffect(Unit) {
        var last = 0L
        while (isActive) {
            val now = withFrameNanos { it }
            if (AssetIndex.snapshot == null && !AssetIndex.building) AssetIndex.ensureBuilt()
            if (now - last > 250_000_000L) {
                last = now
                AssetPreviews.isPlaying()
            }
        }
    }

    val favoriteCount = AssetIndex.favorites.size
    val items: List<BrowserItem> = remember(snapshot, state.folderKey, state.search, state.kindFilter, state.sourceFilter, state.favoritesOnly, favoriteCount) {
        if (snapshot == null) return@remember emptyList()
        val query = state.search.trim().lowercase(Locale.ROOT)
        val favoriteKeys = AssetIndex.favorites.toSet()
        fun matches(entry: AssetEntry): Boolean =
            (state.kindFilter == null || entry.kind == state.kindFilter) &&
                (state.sourceFilter == null || entry.source == state.sourceFilter) &&
                (!state.favoritesOnly || entry.key in favoriteKeys)
        when {
            query.isNotEmpty() -> snapshot.all.asSequence()
                .filter { matches(it) && (it.name.lowercase(Locale.ROOT).contains(query) || it.id.toString().contains(query)) }
                .take(MAX_SEARCH_RESULTS)
                .map { BrowserItem.Asset(it) }
                .toList()
            state.folderKey == AssetIndex.FAVORITES_KEY -> AssetIndex.favoriteEntries(snapshot).filter { matches(it) }.map { BrowserItem.Asset(it) }
            else -> {
                val folder = snapshot.folders[state.folderKey]
                if (folder == null) emptyList() else {
                    folder.childList().map { BrowserItem.Folder(it) } + folder.assets.filter { matches(it) }.map { BrowserItem.Asset(it) }
                }
            }
        }
    }

    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(3f).gap(3f)) {
        BrowserToolbar(snapshot)
        Row(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).gap(0f)) {
            Box(modifier = Modifier.width(UiLength.Px(state.treeWidth)).size(UiLength.Px(state.treeWidth), UiLength.Percent(100f)).background(withAlpha(0xFF000000.toInt(), 0x30)).borderRadius(3f)) {
                if (snapshot != null) {
                    TreeView(
                        roots = snapshot.roots,
                        children = { folder -> folder.childList().takeIf { it.isNotEmpty() } },
                        key = { it.key },
                        selectedKey = state.folderKey,
                        onSelect = { folder ->
                            state.folderKey = folder.key
                            state.search = ""
                        },
                        state = treeState,
                        modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)),
                    ) { folder, _ ->
                        Row(modifier = Modifier.grow(1f).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                            IconOrText(folder.icon, 10f, if (folder.key == AssetIndex.FAVORITES_KEY) 0xFFF0C24A.toInt() else colors.textMuted)
                            Text(folder.name, modifier = Modifier.grow(1f).textOverflow(UiTextOverflow.ELLIPSIS))
                            val count = if (folder.key == AssetIndex.FAVORITES_KEY) favoriteCount else folder.total
                            Text(count.toString(), modifier = Modifier.textWrap(false).fontSize(7f).foreground(colors.textMuted))
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .size(UiLength.Px(4f), UiLength.Percent(100f))
                    .cursor(UiCursorShape.GRAB)
                    .hovered { background(withAlpha(colors.accent, 0x80)) }
                    .onDrag { event -> state.treeWidth = (state.treeWidth + event.localX - 2f).coerceIn(80f, 360f) },
            )
            Column(
                modifier = Modifier
                    .grow(1f)
                    .height(UiLength.Percent(100f))
                    .gap(2f)
                    .onPlaced { centerWidth = it.width },
            ) {
                when {
                    snapshot == null -> Box(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f)) {
                        Text("Индексация ресурсов…", modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).foreground(colors.textMuted))
                    }
                    items.isEmpty() -> Box(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f)) {
                        Text(if (state.folderKey == AssetIndex.FAVORITES_KEY) "Отметьте ассеты звёздочкой ☆" else "Ничего не найдено", modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).foreground(colors.textMuted))
                    }
                    state.listMode -> AssetList(items, onMenu = { point, entry -> menuAt = point; menuEntry = entry })
                    else -> AssetGrid(items, centerWidth, onMenu = { point, entry -> menuAt = point; menuEntry = entry })
                }
                Text(
                    when {
                        AssetIndex.building -> "Индексация…"
                        state.search.isNotBlank() -> "Найдено: ${items.size}${if (items.size >= MAX_SEARCH_RESULTS) "+" else ""}"
                        else -> "Элементов: ${items.size}"
                    },
                    modifier = Modifier.textWrap(false).fontSize(7f).foreground(colors.textMuted).padding(2f, 0f),
                )
            }
            AssetDetails(state.selected)
        }
    }

    val entry = menuEntry
    if (menuAt != null && entry != null) {
        ContextMenu(
            position = menuAt,
            onDismiss = { menuAt = null },
            menu = menu {
                item("Копировать ID") { copyId(entry) }
                item(if (AssetIndex.isFavorite(entry)) "Убрать из избранного" else "В избранное") { AssetIndex.toggleFavorite(entry) }
                if (entry.kind == AssetKind.MODEL) {
                    separator()
                    item("Разместить в мире") { openEntry(entry) }
                }
                if (entry.kind == AssetKind.SOUND_EVENT || entry.kind == AssetKind.SOUND_FILE) {
                    separator()
                    item(if (AssetPreviews.playingKey == entry.key) "Остановить" else "Воспроизвести") { AssetPreviews.toggleSound(entry) }
                }
                if (entry.source == AssetSource.RESOURCE_PACK && entry.packId == "file/${AssetImport.PACK_NAME}") {
                    separator()
                    item("Открыть папку ресурспака") { AssetImport.openPackFolder() }
                }
            },
        )
    }
}

@Composable
private fun BrowserToolbar(snapshot: AssetSnapshot?) {
    val colors = LocalUiTheme.current.colors
    val state = ContentBrowserState
    val crumbs = remember(snapshot, state.folderKey) { breadcrumbsFor(snapshot, state.folderKey) }
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
        val crumbLabels = if (state.search.isNotBlank()) listOf("Поиск: ${state.search}") else crumbs.map { it.first }
        if (crumbLabels.isEmpty()) {
            Box(modifier = Modifier.grow(1f))
        } else {
            Breadcrumbs(
                items = crumbLabels,
                onSelect = { index -> crumbs.getOrNull(index)?.let { state.folderKey = it.second } },
                maxVisible = 4,
                modifier = Modifier.grow(1f),
            )
        }
        TextField(state.search, { state.search = it }, placeholder = "Поиск ассетов…", modifier = Modifier.width(UiLength.Px(110f)))
        Dropdown(
            options = listOf<AssetKind?>(null) + AssetKind.values(),
            selected = state.kindFilter,
            onSelect = { state.kindFilter = it },
            label = { it?.title ?: "Все типы" },
            placeholder = "Все типы",
            modifier = Modifier.width(UiLength.Px(100f)),
        )
        Dropdown(
            options = listOf<AssetSource?>(null) + AssetSource.values(),
            selected = state.sourceFilter,
            onSelect = { state.sourceFilter = it },
            label = { it?.title ?: "Все источники" },
            placeholder = "Все источники",
            modifier = Modifier.width(UiLength.Px(112f)),
        )
        Box(
            modifier = Modifier
                .padding(4f, 2f)
                .borderRadius(3f)
                .background(if (state.favoritesOnly) withAlpha(0xFFF0C24A.toInt(), 0x50) else colors.surfaceRaised)
                .cursor(UiCursorShape.POINTER)
                .hovered { background(colors.surfaceHover) }
                .onClick { state.favoritesOnly = !state.favoritesOnly },
        ) {
            Icon(if (state.favoritesOnly) "star_filled" else "star", 10f, 0xFFF0C24A.toInt())
        }
        ViewToggle("grid_view", !state.listMode) { state.listMode = false }
        ViewToggle("list_view", state.listMode) { state.listMode = true }
        Slider(
            value = state.tileSize,
            min = 32f,
            max = 96f,
            step = 4f,
            onValueChange = { state.tileSize = it },
            enabled = !state.listMode,
            modifier = Modifier.width(UiLength.Px(54f)),
        )
        Button({ AssetImport.openPackFolder() }, variant = UiButtonVariant.GHOST) {
            Row(modifier = Modifier.gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                Icon("import", 10f)
                Text("Импорт…", modifier = Modifier.textWrap(false))
            }
        }
    }
}

private fun breadcrumbsFor(snapshot: AssetSnapshot?, key: String): List<Pair<String, String>> {
    if (snapshot == null) return emptyList()
    val parts = key.split('/')
    val result = ArrayList<Pair<String, String>>()
    var current = ""
    for (part in parts) {
        current = if (current.isEmpty()) part else "$current/$part"
        val folder = snapshot.folders[current] ?: continue
        result += folder.name to current
    }
    if (result.isEmpty() && key == AssetIndex.FAVORITES_KEY) result += "Избранное" to key
    return result
}

@Composable
private fun AssetGrid(items: List<BrowserItem>, width: Float, onMenu: (UiPoint, AssetEntry) -> Unit) {
    val state = ContentBrowserState
    val tile = state.tileSize
    val cellWidth = tile + 10f
    val columns = floor((width - 10f) / (cellWidth + 4f)).toInt().coerceAtLeast(1)
    val rows = remember(items, columns) { items.chunked(columns) }
    val listState = rememberLazyListState()
    LazyColumn(
        state = listState,
        gap = 4f,
        modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).padding(2f),
    ) {
        items(rows, key = { row -> row.first().key }) { row ->
            Row(modifier = Modifier.gap(4f)) {
                for (item in row) {
                    AssetTile(item, tile, onMenu)
                }
            }
        }
    }
}

@Composable
private fun AssetTile(item: BrowserItem, tile: Float, onMenu: (UiPoint, AssetEntry) -> Unit) {
    val colors = LocalUiTheme.current.colors
    val state = ContentBrowserState
    var hovered by remember { mutableStateOf(false) }
    val entry = (item as? BrowserItem.Asset)?.entry
    val selected = entry != null && state.selected?.key == entry.key
    Column(
        modifier = Modifier
            .width(UiLength.Px(tile + 10f))
            .padding(3f)
            .gap(2f)
            .borderRadius(4f)
            .background(if (selected) withAlpha(colors.accent, 0x60) else withAlpha(0xFF000000.toInt(), 0x28))
            .cursor(UiCursorShape.POINTER)
            .hovered { background(if (selected) withAlpha(colors.accent, 0x80) else colors.surfaceHover) }
            .onHoverChange { hovered = it }
            .onClick { event ->
                when (item) {
                    is BrowserItem.Folder -> if (event.clickCount >= 2) {
                        state.folderKey = item.folder.key
                        state.search = ""
                    }
                    is BrowserItem.Asset -> {
                        state.selected = item.entry
                        if (event.clickCount >= 2) openEntry(item.entry)
                    }
                }
            }
            .onContextMenu { event ->
                if (entry != null) {
                    state.selected = entry
                    onMenu(UiPoint(event.x, event.y), entry)
                    true
                } else false
            }
            .then(modelDragSource(entry)),
    ) {
        Box(modifier = Modifier.size(UiLength.Px(tile), UiLength.Px(tile)).borderRadius(3f).background(withAlpha(0xFF000000.toInt(), 0x40))) {
            when (item) {
                is BrowserItem.Folder -> Icon("folder", tile * 0.55f, 0xFFE0B35A.toInt(), modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER))
                is BrowserItem.Asset -> AssetThumbnail(item.entry, tile, hovered)
            }
            if (entry != null && AssetIndex.isFavorite(entry)) {
                Icon("star_filled", 8f, 0xFFF0C24A.toInt(), modifier = Modifier.align(UiAlign.END, UiAlign.START).position(-2f, 2f))
            }
        }
        val label = when (item) {
            is BrowserItem.Folder -> item.folder.name
            is BrowserItem.Asset -> item.entry.name
        }
        Text(label, modifier = Modifier.width(UiLength.Percent(100f)).fontSize(7f).textOverflow(if (hovered) UiTextOverflow.MARQUEE else UiTextOverflow.ELLIPSIS))
    }
}

private fun modelDragSource(entry: AssetEntry?): Modifier {
    val name = entry?.let { modelNameOf(it) } ?: return Modifier
    return Modifier.dragSource { start ->
        if (start.button != 0) return@dragSource null
        UiDragOffer(AssetDrag(entry, name)) {
            Box(modifier = Modifier.padding(5f, 3f).borderRadius(3f).background(0xE0202630.toInt()).border(1f, 0xFF6BD68A.toInt(), 3f)) {
                Text("◆ $name", modifier = Modifier.textWrap(false).foreground(0xFFA6EBB9.toInt()))
            }
        }
    }
}

@Composable
private fun AssetThumbnail(entry: AssetEntry, size: Float, hovered: Boolean) {
    val colors = LocalUiTheme.current.colors
    when (entry.kind) {
        AssetKind.TEXTURE -> {
            Canvas(modifier = Modifier.size(UiLength.Px(size), UiLength.Px(size))) {
                AssetPreviews.drawTexture(this, entry, 2f, 2f, width - 4f, height - 4f)
            }
            if (entry.animated) {
                Icon("play", 7f, 0xFF8FB8FF.toInt(), modifier = Modifier.align(UiAlign.START, UiAlign.END).position(2f, -2f))
            }
        }
        AssetKind.ITEM, AssetKind.BLOCK -> {
            val inner = (size * 0.7f).coerceAtLeast(16f)
            Item(entry.id.toString(), tooltip = false, decorations = false, modifier = Modifier.size(UiLength.Px(inner), UiLength.Px(inner)).align(UiAlign.CENTER, UiAlign.CENTER))
        }
        AssetKind.MODEL -> {
            val name = modelNameOf(entry)
            if (name != null && size >= 24f) {
                SpinningModel(name, Modifier.size(UiLength.Px(size - 4f), UiLength.Px(size - 4f)).align(UiAlign.CENTER, UiAlign.CENTER), spinning = hovered)
            } else {
                Icon("model", size * 0.8f, 0xFF6BD68A.toInt(), modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER))
            }
        }
        AssetKind.SOUND_EVENT, AssetKind.SOUND_FILE -> {
            Icon(entry.kind.icon, size * 0.5f, 0xFFB58AF0.toInt(), modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER))
            val playing = AssetPreviews.playingKey == entry.key
            Box(
                modifier = Modifier
                    .align(UiAlign.END, UiAlign.END)
                    .padding(3f, 1f)
                    .borderRadius(3f)
                    .background(if (playing) colors.accent else withAlpha(0xFF000000.toInt(), 0x90))
                    .hovered { background(colors.accentHover) }
                    .onClick { AssetPreviews.toggleSound(entry) },
            ) {
                Icon(if (playing) "stop" else "play", 7f)
            }
        }
        else -> Icon(entry.kind.icon, size * 0.5f, colors.textMuted, modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER))
    }
}

@Composable
fun SpinningModel(name: String, modifier: Modifier, spinning: Boolean = true) {
    val entity = remember(name) { ModelPreviews.create(name) } ?: return
    LaunchedEffect(entity, spinning) {
        if (!spinning) {
            entity.setModelRotation(ModelEntity.yawRotation(RESTING_YAW))
            return@LaunchedEffect
        }
        val start = withFrameNanos { it }
        while (isActive) {
            val now = withFrameNanos { it }
            entity.setModelRotation(ModelEntity.yawRotation(RESTING_YAW + ((now - start) / 1_000_000L % 6000L) * 0.06f))
        }
    }
    Entity(entity, rotation = UiEntityRotation.Fixed(0f, 12f), modifier = modifier)
}

@Composable
private fun AssetList(items: List<BrowserItem>, onMenu: (UiPoint, AssetEntry) -> Unit) {
    val colors = LocalUiTheme.current.colors
    val state = ContentBrowserState
    LazyColumn(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f)) {
        items(items, key = { it.key }) { item ->
            val entry = (item as? BrowserItem.Asset)?.entry
            val selected = entry != null && state.selected?.key == entry.key
            Row(
                modifier = Modifier
                    .width(UiLength.Percent(100f))
                    .padding(3f, 1f)
                    .gap(5f)
                    .alignItems(UiAlign.START, UiAlign.CENTER)
                    .background(if (selected) withAlpha(colors.accent, 0x60) else 0)
                    .cursor(UiCursorShape.POINTER)
                    .hovered { background(if (selected) withAlpha(colors.accent, 0x80) else colors.surfaceHover) }
                    .onClick { event ->
                        when (item) {
                            is BrowserItem.Folder -> {
                                state.folderKey = item.folder.key
                                state.search = ""
                            }
                            is BrowserItem.Asset -> {
                                state.selected = item.entry
                                if (event.clickCount >= 2) openEntry(item.entry)
                            }
                        }
                    }
                    .onContextMenu { event ->
                        if (entry != null) {
                            state.selected = entry
                            onMenu(UiPoint(event.x, event.y), entry)
                            true
                        } else false
                    }
                    .then(modelDragSource(entry)),
            ) {
                Box(modifier = Modifier.size(UiLength.Px(14f), UiLength.Px(14f))) {
                    when (item) {
                        is BrowserItem.Folder -> Icon("folder", 12f, 0xFFE0B35A.toInt(), modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER))
                        is BrowserItem.Asset -> AssetThumbnail(item.entry, 14f, false)
                    }
                }
                when (item) {
                    is BrowserItem.Folder -> {
                        Text(item.folder.name, modifier = Modifier.grow(1f).textOverflow(UiTextOverflow.ELLIPSIS))
                        Text("${item.folder.total}", modifier = Modifier.textWrap(false).foreground(colors.textMuted))
                    }
                    is BrowserItem.Asset -> {
                        Text(item.entry.name, modifier = Modifier.grow(1f).textOverflow(UiTextOverflow.ELLIPSIS))
                        Text(item.entry.kind.title, modifier = Modifier.width(UiLength.Px(72f)).textOverflow(UiTextOverflow.ELLIPSIS).foreground(colors.textMuted))
                        Text(item.entry.source.title, modifier = Modifier.width(UiLength.Px(56f)).textOverflow(UiTextOverflow.ELLIPSIS).foreground(colors.textMuted))
                    }
                }
            }
        }
    }
}

@Composable
private fun AssetDetails(entry: AssetEntry?) {
    val colors = LocalUiTheme.current.colors
    Column(
        modifier = Modifier
            .size(UiLength.Px(DETAILS_WIDTH), UiLength.Percent(100f))
            .padding(4f)
            .gap(3f)
            .background(withAlpha(0xFF000000.toInt(), 0x30))
            .borderRadius(3f)
            .scrollable(),
    ) {
        if (entry == null) {
            Text("Выберите ассет", modifier = Modifier.width(UiLength.Percent(100f)).padding(4f, 12f).foreground(colors.textMuted))
            return@Column
        }
        Text(entry.name, modifier = Modifier.width(UiLength.Percent(100f)).textOverflow(UiTextOverflow.ELLIPSIS).fontStyle(bold = true))
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Icon(entry.kind.icon, 8f, colors.textMuted)
            Text("${entry.kind.title} · ${entry.source.title}", modifier = Modifier.grow(1f).fontSize(7f).textOverflow(UiTextOverflow.ELLIPSIS).foreground(colors.textMuted))
        }
        DetailsPreview(entry)
        for ((label, value) in detailLines(entry)) {
            Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                Text(label, modifier = Modifier.width(UiLength.Px(50f)).fontSize(7f).textWrap(false).foreground(colors.textMuted))
                Text(value, modifier = Modifier.grow(1f).fontSize(7f).textOverflow(UiTextOverflow.ELLIPSIS))
            }
        }
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f)) {
            Button("Копировать ID", { copyId(entry) }, variant = UiButtonVariant.GHOST)
            Button({ AssetIndex.toggleFavorite(entry) }, variant = UiButtonVariant.GHOST) {
                Icon(if (AssetIndex.isFavorite(entry)) "star_filled" else "star", 10f, 0xFFF0C24A.toInt())
            }
        }
        if (entry.kind == AssetKind.MODEL) {
            Button("+ Разместить в мире", { openEntry(entry) }, variant = UiButtonVariant.PRIMARY, modifier = Modifier.width(UiLength.Percent(100f)))
            Text("или перетащите плитку во вьюпорт", modifier = Modifier.fontSize(7f).foreground(colors.textMuted))
        }
    }
}

@Composable
private fun DetailsPreview(entry: AssetEntry) {
    val colors = LocalUiTheme.current.colors
    var volume by remember(entry.key) { mutableStateOf(1f) }
    var pitch by remember(entry.key) { mutableStateOf(1f) }
    var paused by remember(entry.key) { mutableStateOf(false) }
    var frame by remember(entry.key) { mutableStateOf(0f) }
    Box(
        modifier = Modifier
            .size(UiLength.Percent(100f), UiLength.Px(PREVIEW_HEIGHT))
            .borderRadius(3f)
            .background(0xFF15181D.toInt())
            .border(1f, withAlpha(colors.border, 0x80), 3f),
    ) {
        when (entry.kind) {
            AssetKind.TEXTURE -> Canvas(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
                val checker = 8f
                var y = 0f
                var row = 0
                while (y < height) {
                    var x = 0f
                    var column = row
                    while (x < width) {
                        if (column % 2 == 0) rect(x, y, minOf(checker, width - x), minOf(checker, height - y), 0xFF1F242B.toInt())
                        x += checker
                        column++
                    }
                    y += checker
                    row++
                }
                AssetPreviews.drawTexture(this, entry, 4f, 4f, width - 8f, height - 8f, if (paused) frame.toInt() else null)
            }
            AssetKind.MODEL -> modelNameOf(entry)?.let { SpinningModel(it, Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) }
            AssetKind.ITEM, AssetKind.BLOCK -> Item(entry.id.toString(), tooltip = true, decorations = false, modifier = Modifier.size(UiLength.Px(48f), UiLength.Px(48f)).align(UiAlign.CENTER, UiAlign.CENTER))
            AssetKind.SOUND_EVENT, AssetKind.SOUND_FILE -> {
                val playing = AssetPreviews.playingKey == entry.key
                Box(
                    modifier = Modifier
                        .align(UiAlign.CENTER, UiAlign.CENTER)
                        .size(UiLength.Px(36f), UiLength.Px(36f))
                        .borderRadius(18f)
                        .background(if (playing) colors.accent else colors.surfaceRaised)
                        .cursor(UiCursorShape.POINTER)
                        .hovered { background(colors.accentHover) }
                        .onClick { AssetPreviews.toggleSound(entry, volume, pitch) },
                ) {
                    Icon(if (playing) "stop" else "play", 16f, modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER))
                }
            }
            else -> Icon(entry.kind.icon, 36f, colors.textMuted, modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER))
        }
    }
    val info = if (entry.kind == AssetKind.TEXTURE) AssetPreviews.texture(entry) else null
    if (info != null && info.animated) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Button(if (paused) "Пуск" else "Пауза", {
                if (!paused) frame = info.positionAt(System.nanoTime()).toFloat()
                paused = !paused
            }, variant = UiButtonVariant.GHOST)
            Slider(
                value = frame,
                min = 0f,
                max = info.frames.lastIndex.toFloat().coerceAtLeast(1f),
                step = 1f,
                onValueChange = {
                    paused = true
                    frame = it
                },
                modifier = Modifier.grow(1f),
            )
            Text("${frame.toInt() + 1}/${info.frames.size}", modifier = Modifier.textWrap(false).fontSize(7f).foreground(colors.textMuted))
        }
    }
    if (entry.kind == AssetKind.SOUND_EVENT || entry.kind == AssetKind.SOUND_FILE) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Text("Громк.", modifier = Modifier.width(UiLength.Px(34f)).fontSize(7f).foreground(colors.textMuted))
            Slider(value = volume, min = 0f, max = 1f, onValueChange = { volume = it }, modifier = Modifier.grow(1f))
        }
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Text("Тон", modifier = Modifier.width(UiLength.Px(34f)).fontSize(7f).foreground(colors.textMuted))
            Slider(value = pitch, min = 0.5f, max = 2f, onValueChange = { pitch = it }, modifier = Modifier.grow(1f))
        }
    }
}

private fun detailLines(entry: AssetEntry): List<Pair<String, String>> {
    val lines = ArrayList<Pair<String, String>>()
    lines += "ID" to (modelNameOf(entry) ?: entry.id.toString())
    if (entry.packId.isNotEmpty()) lines += "Пак" to entry.packId
    when (entry.kind) {
        AssetKind.TEXTURE -> {
            val info = AssetPreviews.texture(entry)
            if (info != null) {
                lines += "Размер" to "${info.width}×${info.height}"
                if (info.animated) {
                    lines += "Кадр" to "${info.frameWidth}×${info.frameHeight}"
                    lines += "Кадров" to "${info.frames.size}"
                    lines += "Длина" to String.format(Locale.ROOT, "%.2f с", info.totalTicks / 20f)
                    if (info.interpolated) lines += "Интерп." to "да"
                }
            }
        }
        AssetKind.SOUND_EVENT -> lines += AssetPreviews.soundInfo(entry)
        AssetKind.MODEL -> {
            val name = modelNameOf(entry)
            val definition = name?.let { ModelPhysics.resolve(it) }
            if (definition != null) {
                lines += "Узлов" to definition.allNodes().size.toString()
                lines += "Мешей" to definition.meshCount().toString()
                lines += "Анимаций" to definition.animations().size.toString()
                if (definition.animations().isNotEmpty()) {
                    lines += "Клипы" to definition.animations().joinToString(", ") { it.name() }
                }
                lines += "Скелет" to if (definition.hasSkin()) "да" else "нет"
                val bounds = ModelPhysics.bounds(name)
                lines += "Габариты" to String.format(Locale.ROOT, "%.2f×%.2f×%.2f", bounds.sizeX(), bounds.sizeY(), bounds.sizeZ())
            } else {
                lines += "Статус" to "не загружена"
            }
        }
        AssetKind.ITEM, AssetKind.BLOCK -> {
            val item = ForgeRegistries.ITEMS.getValue(entry.id)
            if (item != null) {
                val stack = ItemStack(item)
                lines += "Название" to stack.hoverName.string
                lines += "Стак" to stack.maxStackSize.toString()
                lines += "Редкость" to stack.rarity.name.lowercase(Locale.ROOT)
            }
        }
        else -> Unit
    }
    return lines
}

fun openResourcePacksFolder() {
    Util.getPlatform().openFile(Minecraft.getInstance().resourcePackDirectory.toFile())
}

@Composable
private fun ViewToggle(icon: String, active: Boolean, onClick: () -> Unit) {
    val colors = LocalUiTheme.current.colors
    Box(
        modifier = Modifier
            .padding(3f, 2f)
            .borderRadius(3f)
            .background(if (active) withAlpha(colors.accent, 0xA0) else colors.surfaceRaised)
            .cursor(UiCursorShape.POINTER)
            .hovered { background(if (active) colors.accent else colors.surfaceHover) }
            .onClick { onClick() },
    ) {
        Icon(icon, 10f)
    }
}
