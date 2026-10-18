package com.dimalab.storymodengine.client.editor.assets

import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.position
import com.dimalab.storymodengine.client.ui.IconOrText
import com.dimalab.storymodengine.client.ui.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.editor.assetedit.AssetDocuments
import com.dimalab.storymodengine.client.editor.assetedit.DirtyDot
import com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments
import com.dimalab.storymodengine.client.editor.assetedit.PropertyGrid
import com.dimalab.storymodengine.client.editor.assetedit.SaveBar
import com.dimalab.storymodengine.client.editor.dock.EditorLayout
import com.dimalab.storymodengine.client.editor.viewport.ModelPreviews
import com.dimalab.storymodengine.client.editor.viewport.PropPlacement
import com.dimalab.storymodengine.client.ui.Divider
import com.dimalab.storymodengine.client.ui.IconButton
import com.dimalab.storymodengine.client.ui.UiRect
import com.dimalab.storymodengine.client.ui.UiSpacing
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
import com.dimalab.storymodengine.client.ui.clip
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
import com.dimalab.storymodengine.client.ui.dragOver
import com.dimalab.storymodengine.client.ui.dropTarget
import com.dimalab.storymodengine.client.ui.focusable
import com.dimalab.storymodengine.client.ui.onKeyInput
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

class ContentDrag(val entries: List<AssetEntry>)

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
    var folderKey by mutableStateOf(AssetIndex.ALL_KEY)
    var search by mutableStateOf("")
    var kindFilter by mutableStateOf<AssetKind?>(null)
    var sourceFilter by mutableStateOf<AssetSource?>(null)
    var favoritesOnly by mutableStateOf(false)
    var listMode by mutableStateOf(false)
    var tileSize by mutableStateOf(48f)
    var treeWidth by mutableStateOf(140f)
    var selected by mutableStateOf<AssetEntry?>(null)
    val selection = mutableStateListOf<String>()
    var anchorKey by mutableStateOf<String?>(null)
    var visible: List<AssetEntry> = emptyList()
    var dragKeys: List<String> = emptyList()
    var hoveredFolder by mutableStateOf<String?>(null)
    var pendingReveal by mutableStateOf<net.minecraft.resources.ResourceLocation?>(null)
    val backStack = mutableStateListOf<String>()
    val forwardStack = mutableStateListOf<String>()
}

object ContentBrowserView {
    var tileSize: Float
        get() = ContentBrowserState.tileSize
        set(value) {
            ContentBrowserState.tileSize = value
        }

    var listMode: Boolean
        get() = ContentBrowserState.listMode
        set(value) {
            ContentBrowserState.listMode = value
        }
}

object ContentBrowserNavigation {

    val currentFolder: String get() = ContentBrowserState.folderKey

    fun dropTarget(): String = ContentBrowserState.hoveredFolder ?: ContentBrowserState.folderKey

    fun revealWhenIndexed(id: net.minecraft.resources.ResourceLocation) {
        ContentBrowserState.pendingReveal = id
    }

    internal fun resolvePendingReveal(snapshot: AssetSnapshot?) {
        val id = ContentBrowserState.pendingReveal ?: return
        if (snapshot == null) return
        ContentBrowserState.pendingReveal = null
        val entry = snapshot.all.firstOrNull { it.id == id } ?: return
        go(entry.folderKey)
        ContentBrowserState.selected = entry
    }

    val canGoBack: Boolean get() = ContentBrowserState.backStack.isNotEmpty()
    val canGoForward: Boolean get() = ContentBrowserState.forwardStack.isNotEmpty()

    fun go(key: String) {
        val state = ContentBrowserState
        if (state.folderKey == key && state.search.isBlank()) return
        if (state.folderKey != key) {
            state.backStack.add(state.folderKey)
            while (state.backStack.size > 40) state.backStack.removeAt(0)
            state.forwardStack.clear()
        }
        state.folderKey = key
        state.search = ""
    }

    fun back() {
        val state = ContentBrowserState
        val previous = state.backStack.removeLastOrNull() ?: return
        state.forwardStack.add(state.folderKey)
        state.folderKey = previous
        state.search = ""
    }

    fun forward() {
        val state = ContentBrowserState
        val next = state.forwardStack.removeLastOrNull() ?: return
        state.backStack.add(state.folderKey)
        state.folderKey = next
        state.search = ""
    }
}

private fun isSelected(entry: AssetEntry): Boolean =
    entry.key in ContentBrowserState.selection || ContentBrowserState.selected?.key == entry.key

private fun clickSelect(entry: AssetEntry, ctrl: Boolean, shift: Boolean) {
    val state = ContentBrowserState
    val anchor = state.anchorKey
    when {
        ctrl -> {
            if (state.selection.isEmpty()) state.selected?.let { state.selection.add(it.key) }
            if (entry.key in state.selection) state.selection.remove(entry.key) else state.selection.add(entry.key)
            state.anchorKey = entry.key
        }
        shift && anchor != null -> {
            val keys = state.visible.map { it.key }
            val from = keys.indexOf(anchor)
            val to = keys.indexOf(entry.key)
            if (from >= 0 && to >= 0) {
                state.selection.clear()
                state.selection.addAll(keys.subList(minOf(from, to), maxOf(from, to) + 1))
            }
        }
        else -> {
            state.selection.clear()
            state.selection.add(entry.key)
            state.anchorKey = entry.key
        }
    }
    state.selected = entry
}

private fun selectedEntries(): List<AssetEntry> {
    val state = ContentBrowserState
    val keys = state.selection.toSet()
    val list = state.visible.filter { it.key in keys }
    return list.ifEmpty { listOfNotNull(state.selected) }
}

private fun actionTargets(entry: AssetEntry): List<AssetEntry> =
    if (entry.key in ContentBrowserState.selection) selectedEntries() else listOf(entry)

private fun startDrag(entry: AssetEntry) {
    ContentBrowserState.dragKeys = actionTargets(entry).map { it.key }
}

private fun draggedEntries(): List<AssetEntry> {
    val keys = ContentBrowserState.dragKeys.toSet()
    if (keys.isEmpty()) return emptyList()
    return AssetIndex.snapshot?.all?.filter { it.key in keys }?.distinctBy { it.key }.orEmpty()
}

private fun browserPayload(payload: Any?): Boolean =
    payload is AssetDrag || payload is ContentDrag || payload is com.dimalab.storymodengine.client.editor.viewport.PlaceDrag ||
        payload is com.dimalab.storymodengine.client.editor.assetedit.recipe.ItemDrag

private fun Modifier.folderDrop(folderKey: String): Modifier = this.dropTarget(
    accepts = { payload -> browserPayload(payload) && ContentActions.canMove(draggedEntries(), folderKey) },
    onDrop = { _, _ ->
        ContentActions.move(draggedEntries(), folderKey)
        ContentBrowserState.dragKeys = emptyList()
        true
    },
)

private fun browserKey(event: com.dimalab.storymodengine.client.ui.UiEvent): Boolean {
    val ctrl = event.isControl
    return when (event.key) {
        org.lwjgl.glfw.GLFW.GLFW_KEY_DELETE -> {
            val targets = selectedEntries().filter { ContentActions.editable(it) }
            if (targets.isEmpty()) return false
            ContentActions.requestDelete(targets)
            true
        }
        org.lwjgl.glfw.GLFW.GLFW_KEY_F2 -> {
            val target = selectedEntries().firstOrNull { ContentActions.renamable(it) } ?: return false
            ContentActions.requestRename(target)
            true
        }
        org.lwjgl.glfw.GLFW.GLFW_KEY_D -> {
            if (!ctrl) return false
            ContentActions.duplicate(selectedEntries())
            true
        }
        org.lwjgl.glfw.GLFW.GLFW_KEY_A -> {
            if (!ctrl) return false
            val state = ContentBrowserState
            state.selection.clear()
            state.selection.addAll(state.visible.map { it.key })
            true
        }
        else -> false
    }
}

private const val MAX_SEARCH_RESULTS = 3000
private const val DETAILS_WIDTH = 176f
private const val PREVIEW_HEIGHT = 104f
private const val RESTING_YAW = 215f

fun modelNameOf(entry: AssetEntry): String? =
    if (entry.kind == AssetKind.MODEL) ModelPreviews.modelName(entry.id) else null

private fun vfxPlaceItem(entry: AssetEntry) =
    AssetIndex.vfxEffectId(entry)?.let { com.dimalab.storymodengine.client.editor.viewport.VfxEffects.placeItem(it) }

private fun placeEntry(entry: AssetEntry) {
    val world = WorldContent.placeItem(entry)
    if (world != null) {
        EditorDocuments.showLevel()
        PropPlacement.beginItem(world)
        return
    }
    if (entry.kind == AssetKind.VFX) {
        vfxPlaceItem(entry)?.let {
            EditorDocuments.showLevel()
            PropPlacement.beginItem(it)
        }
        return
    }
    if (entry.kind == AssetKind.PREFAB) {
        EditorDocuments.showLevel()
        PropPlacement.beginItem(com.dimalab.storymodengine.client.editor.prefab.Prefabs.placeItem(entry.id))
        return
    }
    modelNameOf(entry)?.let {
        EditorDocuments.showLevel()
        PropPlacement.begin(it)
    }
}

private fun openEntry(entry: AssetEntry) {
    if (AssetDocuments.supports(entry)) {
        EditorDocuments.openEditor(entry)
        return
    }
    when (entry.kind) {
        AssetKind.MODEL, AssetKind.PREFAB, AssetKind.STRUCTURE, AssetKind.FEATURE, AssetKind.WORLD_STRUCTURE -> placeEntry(entry)
        AssetKind.SOUND_EVENT, AssetKind.SOUND_FILE -> AssetPreviews.toggleSound(entry)
        else -> Unit
    }
}

fun revealInContentBrowser(entry: AssetEntry) {
    ContentBrowserState.kindFilter = null
    ContentBrowserState.sourceFilter = null
    ContentBrowserState.favoritesOnly = false
    ContentBrowserNavigation.go(entry.folderKey)
    ContentBrowserState.selected = entry
    if (!EditorLayout.isPanelOpen("content")) EditorDrawer.show("content") else EditorLayout.openPanel("content")
}

private fun copyId(entry: AssetEntry) {
    val text = modelNameOf(entry) ?: entry.id.toString()
    Minecraft.getInstance().keyboardHandler.clipboard = text
}

@Composable
fun ContentBrowserPanel() {
    val drawer = EditorDrawer.hosts("content")
    val colors = LocalUiTheme.current.colors
    val state = ContentBrowserState
    val snapshot = AssetIndex.snapshot
    if (state.pendingReveal != null) ContentBrowserNavigation.resolvePendingReveal(snapshot)
    var centerWidth by remember { mutableStateOf(320f) }
    var menuAt by remember { mutableStateOf<UiPoint?>(null) }
    var menuEntry by remember { mutableStateOf<AssetEntry?>(null) }
    var emptyMenuAt by remember { mutableStateOf<UiPoint?>(null) }
    var treeMenuAt by remember { mutableStateOf<UiPoint?>(null) }
    var treeMenuFolder by remember { mutableStateOf<AssetFolder?>(null) }
    val treeState = rememberTreeState()

    LaunchedEffect(snapshot) {
        if (snapshot != null) treeState.expand(AssetIndex.ALL_KEY)
    }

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
    val wholeOnly = WorldContent.wholeStructuresOnly
    val items: List<BrowserItem> = remember(snapshot, state.folderKey, state.search, state.kindFilter, state.sourceFilter, state.favoritesOnly, favoriteCount, wholeOnly) {
        if (snapshot == null) return@remember emptyList()
        val query = state.search.trim().lowercase(Locale.ROOT)
        val favoriteKeys = AssetIndex.favorites.toSet()
        fun matches(entry: AssetEntry): Boolean =
            (state.kindFilter == null || entry.kind == state.kindFilter) &&
                (state.sourceFilter == null || entry.source == state.sourceFilter) &&
                (!state.favoritesOnly || entry.key in favoriteKeys) &&
                !WorldContent.hiddenStructure(entry)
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
                    folder.childList().filter { !wholeOnly || !WorldContent.onlyParts(it, snapshot) }.map { BrowserItem.Folder(it) } +
                        folder.assets.filter { matches(it) }.map { BrowserItem.Asset(it) }
                }
            }
        }
    }

    state.visible = items.mapNotNull { (it as? BrowserItem.Asset)?.entry }

    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(3f).gap(3f)) {
        BrowserToolbar(snapshot)
        Row(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).gap(0f)) {
            Box(modifier = Modifier.width(UiLength.Px(state.treeWidth)).size(UiLength.Px(state.treeWidth), UiLength.Percent(100f)).background(withAlpha(0xFF000000.toInt(), 0x30)).borderRadius(3f)) {
                if (snapshot != null) {
                    TreeView(
                        roots = snapshot.roots,
                        children = { folder ->
                            folder.childList().filter { !wholeOnly || !WorldContent.onlyParts(it, snapshot) }.takeIf { it.isNotEmpty() }
                        },
                        key = { it.key },
                        selectedKey = state.folderKey,
                        onSelect = { folder -> ContentBrowserNavigation.go(folder.key) },
                        state = treeState,
                        modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)),
                    ) { folder, _ ->
                        Row(
                            modifier = Modifier
                                .grow(1f)
                                .gap(3f)
                                .alignItems(UiAlign.START, UiAlign.CENTER)
                                .dragOver { background(withAlpha(colors.accent, 0x50)) }
                                .folderDrop(folder.key)
                                .onContextMenu { event ->
                                    treeMenuFolder = folder
                                    treeMenuAt = UiPoint(event.x, event.y)
                                    true
                                },
                        ) {
                            IconOrText(folder.icon, 10f, if (folder.key == AssetIndex.FAVORITES_KEY) 0xFFF0C24A.toInt() else colors.textMuted)
                            Text(folder.name, modifier = Modifier.grow(1f).textOverflow(UiTextOverflow.ELLIPSIS))
                            val count = if (folder.key == AssetIndex.FAVORITES_KEY) favoriteCount else folder.total
                            Text(count.toString(), modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .size(UiLength.Px(4f), UiLength.Percent(100f))
                    .cursor(UiCursorShape.RESIZE_EW)
                    .hovered { background(withAlpha(colors.accent, 0x80)) }
                    .onDrag { event -> state.treeWidth = (state.treeWidth + event.localX - 2f).coerceIn(80f, 360f) },
            )
            Column(
                modifier = Modifier
                    .grow(1f)
                    .height(UiLength.Percent(100f))
                    .gap(2f)
                    .onPlaced { centerWidth = it.width }
                    .focusable()
                    .onKeyInput { event -> browserKey(event) }
                    .onContextMenu { event ->
                        emptyMenuAt = UiPoint(event.x, event.y)
                        true
                    },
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
                    modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted).padding(2f, 0f),
                )
            }
            AssetDetails(state.selected)
        }
    }

    if (emptyMenuAt != null) {
        ContextMenu(
            position = emptyMenuAt,
            onDismiss = { emptyMenuAt = null },
            menu = browserMenu(drawer, state.folderKey, state.selected),
        )
    }

    val treeFolder = treeMenuFolder
    if (treeMenuAt != null && treeFolder != null) {
        ContextMenu(
            position = treeMenuAt,
            onDismiss = { treeMenuAt = null },
            menu = menu {
                item("Открыть", image = "folder") { ContentBrowserNavigation.go(treeFolder.key) }
                item("Новая папка", image = "folder", enabled = ContentCreation.canCreateFolder(treeFolder.key)) { ContentCreation.openFolder(treeFolder.key) }
                separator()
                item("Обновить индекс", image = "refresh") { refreshIndex() }
                item("Открыть папку ресурспака", image = "import") { AssetImport.openPackFolder() }
            },
        )
    }

    val entry = menuEntry
    if (menuAt != null && entry != null) {
        ContextMenu(
            position = menuAt,
            onDismiss = { menuAt = null },
            menu = menu {
                if (entry.kind == AssetKind.VFX) {
                    item("Открыть в редакторе VFX", shortcut = "2×ЛКМ") { EditorDocuments.openEditor(entry) }
                    item("Разместить в мире") { placeEntry(entry) }
                    item("Копировать ID эффекта") { AssetIndex.vfxEffectId(entry)?.let { Minecraft.getInstance().keyboardHandler.clipboard = it.toString() } }
                    separator()
                } else if (AssetDocuments.supports(entry)) {
                    item("Открыть в редакторе", shortcut = "2×ЛКМ") { EditorDocuments.openEditor(entry) }
                    item("Открыть в отдельном окне") { EditorDocuments.openEditorInWindow(entry) }
                    separator()
                }
                if (entry.kind == AssetKind.RECIPE && entry.packId != com.dimalab.storymodengine.client.editor.assetedit.ProjectPack.ID) {
                    item("Скопировать в проект") {
                        com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeCatalog.copyToProject(
                            com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeCatalog.recipeIdOf(entry.id),
                        )
                    }
                    separator()
                }
                if (ContentActions.editable(entry)) {
                    val targets = actionTargets(entry)
                    val many = targets.size > 1
                    val suffix = if (many) " (${targets.size})" else ""
                    item("Дублировать$suffix", image = "duplicate", shortcut = "Ctrl+D", enabled = targets.any { ContentActions.renamable(it) }) {
                        ContentActions.duplicate(targets)
                    }
                    if (!many) {
                        item("Переименовать…", image = "rename", shortcut = "F2", enabled = ContentActions.renamable(entry)) {
                            ContentActions.requestRename(entry)
                        }
                    }
                    item("Удалить$suffix", image = "delete", shortcut = "Del") { ContentActions.requestDelete(targets) }
                    item("Показать в проводнике", image = "folder_open") { ContentActions.reveal(entry) }
                    separator()
                }
                item("Копировать ID") { copyId(entry) }
                item(if (AssetIndex.isFavorite(entry)) "Убрать из избранного" else "В избранное") { AssetIndex.toggleFavorite(entry) }
                if (entry.kind == AssetKind.MODEL || entry.kind == AssetKind.PREFAB || WorldContent.kindOf(entry) != null) {
                    separator()
                    item("Разместить в мире") { placeEntry(entry) }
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

private fun refreshIndex() {
    AssetIndex.invalidate()
    AssetIndex.ensureBuilt()
}

private fun browserMenu(drawer: Boolean, folderKey: String, selected: AssetEntry?) = menu {
    submenu("Добавить", image = "add") { contentAddEntries(folderKey, selected) }
    separator()
    submenu("Вид", image = "grid_view") {
        radio("Сетка", !ContentBrowserState.listMode) { ContentBrowserState.listMode = false }
        radio("Список", ContentBrowserState.listMode) { ContentBrowserState.listMode = true }
        separator()
        check("Только избранное", ContentBrowserState.favoritesOnly) { ContentBrowserState.favoritesOnly = it }
    }
    item("Обновить индекс", image = "refresh") { refreshIndex() }
    separator()
    if (drawer) {
        item("Закрепить в раскладке", image = "dock") { EditorDrawer.dockInLayout() }
    } else {
        item("Открепить в ящик", image = "undock") { EditorDrawer.undock("content") }
    }
    item("Открыть папку ресурспака", image = "import") { AssetImport.openPackFolder() }
    separator()
    item("Восстановить последнее удалённое", image = "restore") { ContentActions.restoreLast() }
    item("Открыть корзину", image = "delete") { ContentActions.openTrash() }
}

private fun filterMenu() = menu {
    submenu("Тип", image = "filter") {
        radio("Все типы", ContentBrowserState.kindFilter == null) { ContentBrowserState.kindFilter = null }
        separator()
        for (kind in AssetKind.values()) {
            radio(kind.title, ContentBrowserState.kindFilter == kind) { ContentBrowserState.kindFilter = kind }
        }
    }
    submenu("Источник", image = "content") {
        radio("Все источники", ContentBrowserState.sourceFilter == null) { ContentBrowserState.sourceFilter = null }
        separator()
        for (source in AssetSource.values()) {
            radio(source.title, ContentBrowserState.sourceFilter == source) { ContentBrowserState.sourceFilter = source }
        }
    }
    separator()
    check("Только избранное", ContentBrowserState.favoritesOnly) { ContentBrowserState.favoritesOnly = it }
    check("Постройки без частей", WorldContent.wholeStructuresOnly) { WorldContent.wholeStructuresOnly = it }
    item("Сбросить фильтры", image = "close") {
        ContentBrowserState.kindFilter = null
        ContentBrowserState.sourceFilter = null
        ContentBrowserState.favoritesOnly = false
    }
}

@Composable
private fun BrowserToolbar(snapshot: AssetSnapshot?) {
    val state = ContentBrowserState
    val crumbs = remember(snapshot, state.folderKey) { breadcrumbsFor(snapshot, state.folderKey) }
    var addAnchor by remember { mutableStateOf(UiRect(0f, 0f, 0f, 0f)) }
    var addOpen by remember { mutableStateOf(false) }
    var filterAnchor by remember { mutableStateOf(UiRect(0f, 0f, 0f, 0f)) }
    var filterOpen by remember { mutableStateOf(false) }
    var viewAnchor by remember { mutableStateOf(UiRect(0f, 0f, 0f, 0f)) }
    var viewOpen by remember { mutableStateOf(false) }
    val filtered = state.kindFilter != null || state.sourceFilter != null || state.favoritesOnly

    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XS)) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XS).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Box(modifier = Modifier.onPlaced { addAnchor = it }) {
                Button({ addOpen = true }, variant = UiButtonVariant.PRIMARY) {
                    Row(modifier = Modifier.gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                        Icon("add", 10f)
                        Text("Добавить", modifier = Modifier.textWrap(false))
                    }
                }
            }
            Button({ com.dimalab.storymodengine.client.replay.ReplayRecordFlow.open() }, variant = UiButtonVariant.SECONDARY) {
                Row(modifier = Modifier.gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                    Icon("record", 10f, 0xFFE04848.toInt())
                    Text("Запись", modifier = Modifier.textWrap(false))
                }
            }
            Button({ AssetImport.openPackFolder() }, variant = UiButtonVariant.SECONDARY) {
                Row(modifier = Modifier.gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                    Icon("import", 10f)
                    Text("Импорт", modifier = Modifier.textWrap(false))
                }
            }
            Divider(vertical = true, modifier = Modifier.size(UiLength.Px(1f), UiLength.Px(14f)))
            IconButton("chevron_left", { ContentBrowserNavigation.back() }, enabled = ContentBrowserNavigation.canGoBack, tooltip = "Назад")
            IconButton("chevron_right", { ContentBrowserNavigation.forward() }, enabled = ContentBrowserNavigation.canGoForward, tooltip = "Вперёд")
            val crumbLabels = if (state.search.isNotBlank()) listOf("Поиск: " + state.search) else crumbs.map { it.first }
            if (crumbLabels.isEmpty()) {
                Box(modifier = Modifier.grow(1f))
            } else {
                Breadcrumbs(
                    items = crumbLabels,
                    onSelect = { index -> crumbs.getOrNull(index)?.let { ContentBrowserNavigation.go(it.second) } },
                    maxVisible = 5,
                    modifier = Modifier.grow(1f).clip(),
                )
            }
            Box(modifier = Modifier.onPlaced { viewAnchor = it }) {
                IconButton("settings", { viewOpen = true }, tooltip = "Настройки браузера")
            }
        }
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XS).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Box(modifier = Modifier.onPlaced { filterAnchor = it }) {
                IconButton("filter", { filterOpen = true }, selected = filtered, tooltip = "Фильтры")
            }
            TextField(state.search, { state.search = it }, placeholder = "Поиск ассетов…", modifier = Modifier.grow(1f))
            IconButton(
                if (state.favoritesOnly) "star_filled" else "star",
                { state.favoritesOnly = !state.favoritesOnly },
                selected = state.favoritesOnly,
                tooltip = "Только избранное",
            )
            IconButton("grid_view", { state.listMode = false }, selected = !state.listMode, tooltip = "Сетка")
            IconButton("list_view", { state.listMode = true }, selected = state.listMode, tooltip = "Список")
            Slider(
                value = state.tileSize,
                min = 32f,
                max = 96f,
                step = 4f,
                onValueChange = { state.tileSize = it },
                enabled = !state.listMode,
                modifier = Modifier.width(UiLength.Px(54f)),
            )
        }
    }

    if (addOpen) {
        ContextMenu(
            position = UiPoint(addAnchor.x, addAnchor.y + addAnchor.height),
            onDismiss = { addOpen = false },
            menu = menu { contentAddEntries(state.folderKey, state.selected) },
        )
    }
    if (filterOpen) {
        ContextMenu(
            position = UiPoint(filterAnchor.x, filterAnchor.y + filterAnchor.height),
            onDismiss = { filterOpen = false },
            menu = filterMenu(),
        )
    }
    if (viewOpen) {
        ContextMenu(
            position = UiPoint(viewAnchor.x, viewAnchor.y + viewAnchor.height),
            onDismiss = { viewOpen = false },
            menu = browserMenu(EditorDrawer.hosts("content"), state.folderKey, state.selected),
        )
    }
}

private fun breadcrumbsFor(snapshot: AssetSnapshot?, key: String): List<Pair<String, String>> {
    if (snapshot == null) return emptyList()
    if (key == AssetIndex.FAVORITES_KEY) return listOf("Избранное" to key)
    val parts = key.split('/')
    val result = ArrayList<Pair<String, String>>()
    if (key != AssetIndex.ALL_KEY) result += "Все" to AssetIndex.ALL_KEY
    var current = ""
    for (part in parts) {
        current = if (current.isEmpty()) part else current + "/" + part
        val folder = snapshot.folders[current] ?: continue
        result += folder.name to current
    }
    if (result.isEmpty()) result += "Все" to AssetIndex.ALL_KEY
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
    val selected = entry != null && isSelected(entry)
    Column(
        modifier = Modifier
            .width(UiLength.Px(tile + 10f))
            .padding(3f)
            .gap(2f)
            .borderRadius(4f)
            .background(if (selected) withAlpha(colors.accent, 0x60) else withAlpha(0xFF000000.toInt(), 0x28))
            .cursor(UiCursorShape.POINTER)
            .hovered { background(if (selected) withAlpha(colors.accent, 0x80) else colors.surfaceHover) }
            .onHoverChange {
                hovered = it
                if (item is BrowserItem.Folder) {
                    if (it) state.hoveredFolder = item.folder.key else if (state.hoveredFolder == item.folder.key) state.hoveredFolder = null
                }
            }
            .onClick { event ->
                when (item) {
                    is BrowserItem.Folder -> if (event.clickCount >= 2) ContentBrowserNavigation.go(item.folder.key)
                    is BrowserItem.Asset -> {
                        clickSelect(item.entry, event.isControl, event.isShift)
                        if (event.clickCount >= 2) openEntry(item.entry)
                    }
                }
            }
            .onContextMenu { event ->
                if (entry != null) {
                    if (!isSelected(entry)) clickSelect(entry, ctrl = false, shift = false)
                    onMenu(UiPoint(event.x, event.y), entry)
                    true
                } else false
            }
            .then(if (item is BrowserItem.Folder) Modifier.dragOver { background(withAlpha(colors.accent, 0x60)) }.folderDrop(item.folder.key) else Modifier)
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
            if (entry != null && AssetDocuments.get(entry.key)?.dirty == true) {
                Box(modifier = Modifier.align(UiAlign.START, UiAlign.START).position(3f, 3f)) { DirtyDot() }
            }
        }
        val label = when (item) {
            is BrowserItem.Folder -> item.folder.name
            is BrowserItem.Asset -> item.entry.name
        }
        Text(label, modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).textOverflow(if (hovered) UiTextOverflow.MARQUEE else UiTextOverflow.ELLIPSIS))
    }
}

private fun modelDragSource(entry: AssetEntry?): Modifier {
    if (entry != null && WorldContent.kindOf(entry) != null) {
        return Modifier.dragSource { start ->
            if (start.button != 0) return@dragSource null
            startDrag(entry)
            val item = WorldContent.placeItem(entry) ?: return@dragSource null
            UiDragOffer(com.dimalab.storymodengine.client.editor.viewport.PlaceDrag(item)) {
                Box(modifier = Modifier.padding(5f, 3f).borderRadius(3f).background(0xE0202630.toInt()).border(1f, item.color, 3f)) {
                    Text("▣ ${item.title}", modifier = Modifier.textWrap(false).foreground(item.color))
                }
            }
        }
    }
    if (entry != null && (entry.kind == AssetKind.PREFAB || entry.kind == AssetKind.VFX)) {
        return Modifier.dragSource { start ->
            if (start.button != 0) return@dragSource null
            startDrag(entry)
            val item = if (entry.kind == AssetKind.VFX) vfxPlaceItem(entry) ?: return@dragSource null
            else com.dimalab.storymodengine.client.editor.prefab.Prefabs.placeItem(entry.id)
            UiDragOffer(com.dimalab.storymodengine.client.editor.viewport.PlaceDrag(item)) {
                Box(modifier = Modifier.padding(5f, 3f).borderRadius(3f).background(0xE0202630.toInt()).border(1f, item.color, 3f)) {
                    Text("▣ ${item.title}", modifier = Modifier.textWrap(false).foreground(item.color))
                }
            }
        }
    }
    if (entry != null && (entry.kind == AssetKind.ITEM || entry.kind == AssetKind.BLOCK || entry.kind == AssetKind.CUSTOM_ITEM)) {
        val id = if (entry.kind == AssetKind.CUSTOM_ITEM) {
            (com.dimalab.storymodengine.common.item.ItemDefinitions.itemIdOfFile(entry.id) ?: entry.id).toString()
        } else {
            entry.id.toString()
        }
        return Modifier.dragSource { start ->
            if (start.button != 0) return@dragSource null
            startDrag(entry)
            UiDragOffer(com.dimalab.storymodengine.client.editor.assetedit.recipe.ItemDrag(id)) {
                Box(modifier = Modifier.padding(5f, 3f).borderRadius(3f).background(0xE0202630.toInt()).border(1f, 0xFF7FB2FF.toInt(), 3f)) {
                    Text("◆ $id", modifier = Modifier.textWrap(false).foreground(0xFFBBD4FF.toInt()))
                }
            }
        }
    }
    if (entry == null) return Modifier
    val name = modelNameOf(entry) ?: return Modifier.dragSource { start ->
        if (start.button != 0) return@dragSource null
        startDrag(entry)
        val dragged = actionTargets(entry)
        UiDragOffer(ContentDrag(dragged)) {
            Box(modifier = Modifier.padding(5f, 3f).borderRadius(3f).background(0xE0202630.toInt()).border(1f, 0xFF8FB8FF.toInt(), 3f)) {
                Text(if (dragged.size > 1) "▤ ${entry.name} +${dragged.size - 1}" else "▤ ${entry.name}", modifier = Modifier.textWrap(false).foreground(0xFFBBD4FF.toInt()))
            }
        }
    }
    return Modifier.dragSource { start ->
        if (start.button != 0) return@dragSource null
        startDrag(entry)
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
            if (entry.sequence || AssetPreviews.texture(entry)?.animated == true) {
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
                    .cursor(UiCursorShape.POINTER)
                .onClick { AssetPreviews.toggleSound(entry) },
            ) {
                Icon(if (playing) "stop" else "play", 7f)
            }
        }
        AssetKind.VIDEO -> {
            val source = com.dimalab.storymodengine.client.video.VideoSource.Asset(entry.id)
            val textureId = com.dimalab.storymodengine.client.video.VideoThumbnails.textureId(source)
            if (textureId != null) {
                Canvas(modifier = Modifier.size(UiLength.Px(size), UiLength.Px(size))) {
                    val imageHeight = (width - 2f) * 9f / 16f
                    texture(textureId, 1f, (height - imageHeight) / 2f, width - 2f, imageHeight)
                }
                com.dimalab.storymodengine.client.video.VideoThumbnails.info(source)?.let { info ->
                    Text(
                        com.dimalab.storymodengine.client.video.MediaInfo.formatTime(info.duration),
                        modifier = Modifier.align(UiAlign.END, UiAlign.END).position(-2f, -2f).padding(2f, 0f)
                            .borderRadius(2f).background(0xC0000000.toInt()).foreground(0xFFE8E8E8.toInt()).textWrap(false),
                    )
                }
                Icon(entry.kind.icon, 7f, 0xFF8FB8FF.toInt(), modifier = Modifier.align(UiAlign.START, UiAlign.END).position(2f, -2f))
            } else {
                val failed = com.dimalab.storymodengine.client.video.VideoThumbnails.failure(source) != null
                Icon(if (failed) "warning" else entry.kind.icon, size * 0.5f, if (failed) 0xFFE5534B.toInt() else colors.textMuted, modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER))
            }
        }
        AssetKind.REPLAY -> {
            val summary = com.dimalab.storymodengine.client.replay.TakeLibrary.peekSummary(entry.id)
            val failed = com.dimalab.storymodengine.client.replay.TakeLibrary.summaryFailed(entry.id)
            val png = summary?.thumbnail
            if (png != null) {
                Canvas(modifier = Modifier.size(UiLength.Px(size), UiLength.Px(size))) {
                    val textureId = com.dimalab.storymodengine.client.editor.cutscene.CutsceneThumbnails.textureId("replay:" + entry.key, png)
                    val imageHeight = (width - 2f) * 9f / 16f
                    texture(textureId, 1f, (height - imageHeight) / 2f, width - 2f, imageHeight)
                }
            } else {
                Icon(if (failed) "warning" else entry.kind.icon, size * 0.5f, if (failed) 0xFFE5534B.toInt() else colors.textMuted, modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER))
            }
            if (summary != null) {
                Text(
                    com.dimalab.storymodengine.client.replay.ReplayRecorder.format(summary.header.durationTicks),
                    modifier = Modifier.align(UiAlign.END, UiAlign.END).position(-2f, -2f).padding(2f, 0f)
                        .borderRadius(2f).background(0xC0000000.toInt()).foreground(0xFFE8E8E8.toInt()).textWrap(false),
                )
                Icon(entry.kind.icon, 7f, 0xFFE0907A.toInt(), modifier = Modifier.align(UiAlign.START, UiAlign.END).position(2f, -2f))
            }
        }
        AssetKind.CUTSCENE -> {
            val png = com.dimalab.storymodengine.client.editor.cutscene.CutsceneThumbnails.forFile(entry.id)
            if (png != null) {
                Canvas(modifier = Modifier.size(UiLength.Px(size), UiLength.Px(size))) {
                    val textureId = com.dimalab.storymodengine.client.editor.cutscene.CutsceneThumbnails.textureId(entry.key, png)
                    val imageHeight = (width - 2f) * 9f / 16f
                    texture(textureId, 1f, (height - imageHeight) / 2f, width - 2f, imageHeight)
                }
                Icon(entry.kind.icon, 7f, 0xFF8FB8FF.toInt(), modifier = Modifier.align(UiAlign.START, UiAlign.END).position(2f, -2f))
            } else {
                Icon(entry.kind.icon, size * 0.5f, colors.textMuted, modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER))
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
            val selected = entry != null && isSelected(entry)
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
                            is BrowserItem.Folder -> ContentBrowserNavigation.go(item.folder.key)
                            is BrowserItem.Asset -> {
                                clickSelect(item.entry, event.isControl, event.isShift)
                                if (event.clickCount >= 2) openEntry(item.entry)
                            }
                        }
                    }
                    .onContextMenu { event ->
                        if (entry != null) {
                            if (!isSelected(entry)) clickSelect(entry, ctrl = false, shift = false)
                            onMenu(UiPoint(event.x, event.y), entry)
                            true
                        } else false
                    }
                    .then(if (item is BrowserItem.Folder) Modifier.dragOver { background(withAlpha(colors.accent, 0x60)) }.folderDrop(item.folder.key) else Modifier)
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
            Text("${entry.kind.title} · ${entry.source.title}", modifier = Modifier.grow(1f).textStyle(UiTextRole.CAPTION).textOverflow(UiTextOverflow.ELLIPSIS).foreground(colors.textMuted))
        }
        DetailsPreview(entry)
        QuickInspector(entry)
        for ((label, value) in detailLines(entry)) {
            Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                Text(label, modifier = Modifier.width(UiLength.Px(50f)).textStyle(UiTextRole.CAPTION).textWrap(false).foreground(colors.textMuted))
                Text(value, modifier = Modifier.grow(1f).textStyle(UiTextRole.CAPTION).textOverflow(UiTextOverflow.ELLIPSIS))
            }
        }
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f)) {
            Button("Копировать ID", { copyId(entry) }, variant = UiButtonVariant.GHOST)
            Button({ AssetIndex.toggleFavorite(entry) }, variant = UiButtonVariant.GHOST) {
                Icon(if (AssetIndex.isFavorite(entry)) "star_filled" else "star", 10f, 0xFFF0C24A.toInt())
            }
        }
        if (entry.kind == AssetKind.MODEL || entry.kind == AssetKind.PREFAB || entry.kind == AssetKind.VFX || WorldContent.kindOf(entry) != null) {
            Button("+ Разместить в мире", { placeEntry(entry) }, variant = UiButtonVariant.SECONDARY, modifier = Modifier.width(UiLength.Percent(100f)))
            Text("или перетащите плитку во вьюпорт", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
        }
    }
}

@Composable
private fun QuickInspector(entry: AssetEntry) {
    if (!AssetDocuments.supports(entry)) return
    val document = remember(entry.key) { AssetDocuments.acquire(entry) }
    DisposableEffect(entry.key) {
        onDispose { AssetDocuments.release(entry.key) }
    }
    Button({ EditorDocuments.openEditor(entry) }, variant = UiButtonVariant.PRIMARY, modifier = Modifier.width(UiLength.Percent(100f))) {
        Row(modifier = Modifier.gap(3f).alignItems(UiAlign.CENTER, UiAlign.CENTER)) {
            Icon("properties", 10f)
            Text("Открыть редактор", modifier = Modifier.textWrap(false))
        }
    }
    SaveBar(document)
    PropertyGrid(document, compact = true, labelWidth = 54f)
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
            AssetKind.VIDEO -> com.dimalab.storymodengine.client.ui.Video(
                entry.id.toString(),
                autoplay = true,
                loop = true,
                muted = true,
                owner = "browser",
                modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)),
            )
            AssetKind.REPLAY -> com.dimalab.storymodengine.client.replay.TakeLibrary.peekSummary(entry.id)?.thumbnail?.let { png ->
                Canvas(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
                    val textureId = com.dimalab.storymodengine.client.editor.cutscene.CutsceneThumbnails.textureId("replay:" + entry.key, png)
                    var imageWidth = width - 8f
                    var imageHeight = imageWidth * 9f / 16f
                    if (imageHeight > height - 8f) {
                        imageHeight = height - 8f
                        imageWidth = imageHeight * 16f / 9f
                    }
                    texture(textureId, (width - imageWidth) / 2f, (height - imageHeight) / 2f, imageWidth, imageHeight)
                }
            }
            AssetKind.CUTSCENE -> com.dimalab.storymodengine.client.editor.cutscene.CutsceneThumbnails.forFile(entry.id)?.let { png ->
                Canvas(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
                    val textureId = com.dimalab.storymodengine.client.editor.cutscene.CutsceneThumbnails.textureId(entry.key, png)
                    var imageWidth = width - 8f
                    var imageHeight = imageWidth * 9f / 16f
                    if (imageHeight > height - 8f) {
                        imageHeight = height - 8f
                        imageWidth = imageHeight * 16f / 9f
                    }
                    texture(textureId, (width - imageWidth) / 2f, (height - imageHeight) / 2f, imageWidth, imageHeight)
                }
            }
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
            Text("${frame.toInt() + 1}/${info.frames.size}", modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
        }
    }
    if (entry.kind == AssetKind.SOUND_EVENT || entry.kind == AssetKind.SOUND_FILE) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Text("Громк.", modifier = Modifier.width(UiLength.Px(34f)).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
            Slider(value = volume, min = 0f, max = 1f, onValueChange = { volume = it }, modifier = Modifier.grow(1f))
        }
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Text("Тон", modifier = Modifier.width(UiLength.Px(34f)).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
            Slider(value = pitch, min = 0.5f, max = 2f, onValueChange = { pitch = it }, modifier = Modifier.grow(1f))
        }
    }
}

private fun detailLines(entry: AssetEntry): List<Pair<String, String>> {
    val lines = ArrayList<Pair<String, String>>()
    lines += "ID" to (modelNameOf(entry) ?: AssetIndex.vfxEffectId(entry)?.toString() ?: entry.id.toString())
    if (entry.sequence) lines += "Кадров" to entry.frames.size.toString()
    if (entry.kind == AssetKind.STRUCTURE) {
        val size = WorldContent.templateSize(entry.id)
        lines += "Размер" to (size?.let { "${it.x}×${it.y}×${it.z}" } ?: "—")
    }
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
        AssetKind.VFX -> {
            val id = AssetIndex.vfxEffectId(entry)
            val compiled = id?.let { com.dimalab.storymodengine.client.vfx.compile.VfxRegistry.get(it) }
            if (compiled != null) {
                lines += "Эмиттеров" to compiled.emitters.size.toString()
                lines += "Параметры" to compiled.params.names.joinToString(", ").ifEmpty { "нет" }
                lines += "Макс. частиц" to compiled.maxParticles.toString()
                lines += "Отсечение" to String.format(Locale.ROOT, "%.0f бл.", compiled.cullDistance)
            } else {
                lines += "Ошибка" to (id?.let { com.dimalab.storymodengine.client.vfx.compile.VfxRegistry.errors()[it] } ?: "не загружен")
            }
        }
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

