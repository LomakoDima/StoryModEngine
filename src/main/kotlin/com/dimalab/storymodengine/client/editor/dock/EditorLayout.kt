package com.dimalab.storymodengine.client.editor.dock

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.common.logging.EngineLog
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraftforge.fml.loading.FMLPaths
import java.nio.file.Files

enum class DockSide { LEFT, RIGHT, BOTTOM }

class EditorPanel(
    val id: String,
    val title: String,
    val icon: String,
    val defaultDock: DockSide,
    val badge: (() -> Int)? = null,
    val autoOpen: Boolean = true,
    val content: @Composable () -> Unit,
)

object EditorPanels {
    private val panels = LinkedHashMap<String, EditorPanel>()

    fun register(panel: EditorPanel) {
        panels[panel.id] = panel
    }

    fun get(id: String): EditorPanel? = panels[id]

    fun all(): List<EditorPanel> = panels.values.toList()
}

object EditorLayout {

    var root: DockNode by mutableStateOf(DockTree.group(listOf(DockTabs.VIEWPORT)))
        private set

    var maximized by mutableStateOf<DockGroup?>(null)
    var locked by mutableStateOf(false)
    var focused by mutableStateOf<DockGroup?>(null)
    var revision by mutableStateOf(0)

    val presets = mutableStateMapOf<String, JsonObject>()

    private var loaded = false

    private const val LAYOUT_VERSION = 5

    private val file get() = FMLPaths.CONFIGDIR.get().resolve("storymodengine").resolve("editor_layout.json")

    fun groups(): List<DockGroup> = DockTree.groups(root) + EditorWindows.windows.flatMap { DockTree.groups(it.root) }

    fun groupOf(tabId: String): DockGroup? = groups().firstOrNull { tabId in it.tabs }

    fun rootOf(group: DockGroup): DockNode {
        if (DockTree.groups(root).any { it === group }) return root
        return EditorWindows.windows.firstOrNull { window -> DockTree.groups(window.root).any { it === group } }?.root ?: root
    }

    fun isOpen(tabId: String): Boolean = groupOf(tabId) != null

    fun isFloating(tabId: String): Boolean =
        EditorWindows.windows.any { window -> DockTree.groups(window.root).any { tabId in it.tabs } }

    fun applyRoot(node: DockNode) {
        root = node
    }

    fun touched() {
        revision++
        save()
    }

    fun focus(group: DockGroup) {
        focused = group
    }

    fun activate(tabId: String) {
        val group = groupOf(tabId) ?: return
        group.active = tabId
        group.collapsed = false
        focused = group
        touched()
    }

    fun defaultGroup(): DockGroup {
        val viewport = DockTree.find(root, DockTabs.VIEWPORT)
        if (viewport != null) return viewport
        val existing = DockTree.groups(root).firstOrNull()
        if (existing != null) return existing
        val fresh = DockTree.group(emptyList())
        root = fresh
        return fresh
    }

    fun openTab(tabId: String, target: DockGroup? = null) {
        if (!DockTabs.exists(tabId)) return
        val existing = groupOf(tabId)
        if (existing != null) {
            activate(tabId)
            return
        }
        val group = target ?: sideGroupFor(tabId)
        group.add(tabId)
        focused = group
        touched()
    }

    private fun sideGroupFor(tabId: String): DockGroup {
        val panelId = DockTabs.panelId(tabId)
        val panel = panelId?.let { EditorPanels.get(it) }
        if (panel != null) {
            val sibling = DockTree.groups(root).firstOrNull { group ->
                group.tabs.any { other -> DockTabs.panelId(other)?.let { EditorPanels.get(it)?.defaultDock } == panel.defaultDock }
            }
            if (sibling != null) return sibling
            val fresh = DockTree.group(emptyList())
            root = DockTree.insert(defaultGroup(), zoneFor(panel.defaultDock), tabId, root)
            return groupOf(tabId) ?: fresh
        }
        return defaultGroup()
    }

    private fun zoneFor(side: DockSide): DockZone = when (side) {
        DockSide.LEFT -> DockZone.LEFT
        DockSide.RIGHT -> DockZone.RIGHT
        DockSide.BOTTOM -> DockZone.BOTTOM
    }

    fun closeTab(tabId: String) {
        val group = groupOf(tabId) ?: return
        if (tabId in group.pinned) return
        group.remove(tabId)
        DockTabs.documentKey(tabId)?.let { com.dimalab.storymodengine.client.editor.assetedit.AssetDocuments.release(it) }
        cleanup(group)
        touched()
    }

    fun moveTab(tabId: String, target: DockGroup, zone: DockZone) {
        val source = groupOf(tabId) ?: return
        if (source === target && zone == DockZone.CENTER) return
        source.remove(tabId)
        val container = rootOf(target)
        val updated = DockTree.insert(target, zone, tabId, container)
        assignRoot(container, updated)
        cleanup(source)
        focused = groupOf(tabId)
        touched()
    }

    fun moveTabToIndex(tabId: String, target: DockGroup, index: Int) {
        val source = groupOf(tabId) ?: return
        if (source === target) {
            val current = target.tabs.indexOf(tabId)
            if (current < 0) return
            var destination = index.coerceIn(0, target.tabs.size)
            if (destination > current) destination -= 1
            if (destination == current) {
                target.active = tabId
                return
            }
            target.tabs.removeAt(current)
            target.tabs.add(destination.coerceIn(0, target.tabs.size), tabId)
            target.active = tabId
            focused = target
            touched()
            return
        }
        source.remove(tabId)
        target.add(tabId, index.coerceIn(0, target.tabs.size))
        cleanup(source)
        focused = target
        touched()
    }

    fun splitGroup(group: DockGroup, tabId: String, zone: DockZone) = moveTab(tabId, group, zone)

    private fun assignRoot(previous: DockNode, updated: DockNode) {
        if (previous === updated) return
        if (previous === root) {
            root = updated
            return
        }
        EditorWindows.windows.firstOrNull { it.root === previous }?.let { it.root = updated }
    }

    fun cleanup(group: DockGroup) {
        if (!group.isEmpty) return
        if (maximized === group) maximized = null
        if (focused === group) focused = null
        val container = rootOf(group)
        val updated = DockTree.detach(group, container)
        assignRoot(container, updated)
        EditorWindows.dropEmpty()
    }

    fun toggle(tabId: String) {
        if (isOpen(tabId)) closeTab(tabId) else openTab(tabId)
    }

    fun togglePinned(tabId: String) {
        val group = groupOf(tabId) ?: return
        if (tabId in group.pinned) group.pinned.remove(tabId) else group.pinned.add(tabId)
        touched()
    }

    fun toggleCollapsed(group: DockGroup) {
        group.collapsed = !group.collapsed
        touched()
    }

    fun restoreStub(group: DockGroup, tabId: String) {
        if (tabId in group.tabs) group.active = tabId
        group.collapsed = false
        focused = group
        touched()
    }

    fun toggleMaximized(group: DockGroup) {
        maximized = if (maximized === group) null else group
        touched()
    }

    fun toggleLocked() {
        locked = !locked
        touched()
    }

    fun closeOthers(tabId: String) {
        val group = groupOf(tabId) ?: return
        for (other in group.tabs.toList()) {
            if (other != tabId && other !in group.pinned) closeTab(other)
        }
    }

    fun float(tabId: String, x: Float? = null, y: Float? = null) {
        val source = groupOf(tabId) ?: return
        source.remove(tabId)
        EditorWindows.openWith(tabId, x, y)
        cleanup(source)
        touched()
    }

    fun dockBack(tabId: String) {
        val source = groupOf(tabId) ?: return
        source.remove(tabId)
        defaultGroup().add(tabId)
        cleanup(source)
        EditorWindows.dropEmpty()
        touched()
    }

    fun openPanel(panelId: String) = openTab(DockTabs.panel(panelId))

    fun reveal(panelId: String) {
        val tabId = DockTabs.panel(panelId)
        val group = groupOf(tabId)
        if (group == null) {
            openTab(tabId)
            return
        }
        if (group.active == tabId && !group.collapsed) return
        group.active = tabId
        group.collapsed = false
        touched()
    }

    fun closePanel(panelId: String) = closeTab(DockTabs.panel(panelId))

    fun togglePanel(panelId: String) = toggle(DockTabs.panel(panelId))

    fun isPanelOpen(panelId: String): Boolean = isOpen(DockTabs.panel(panelId))

    fun applyTree(node: DockNode) {
        maximized = null
        focused = null
        EditorWindows.windows.clear()
        root = DockTree.prune(node) { DockTabs.exists(it) }
        ensureViewport()
        ensureKnownPanels()
        touched()
    }

    fun reset() {
        applyTree(DockPresets.defaultTree())
    }

    private fun ensureViewport() {
        if (DockTree.find(root, DockTabs.VIEWPORT) == null) {
            defaultGroup().add(DockTabs.VIEWPORT)
        }
    }

    private fun ensureKnownPanels(known: Set<String> = emptySet()) {
        val present = DockTree.tabs(root).toMutableSet()
        for (window in EditorWindows.windows) present.addAll(DockTree.tabs(window.root))
        for (panel in EditorPanels.all()) {
            val tabId = DockTabs.panel(panel.id)
            if (tabId in present || panel.id in known || !panel.autoOpen) continue
            root = DockTree.insert(defaultGroup(), zoneFor(panel.defaultDock), tabId, root)
        }
    }

    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        try {
            if (Files.exists(file)) {
                val json = JsonParser.parseString(Files.readString(file)).asJsonObject
                readDensity(json)
                locked = json.get("locked")?.asBoolean ?: false
                json.getAsJsonObject("presets")?.entrySet()?.forEach { (name, tree) ->
                    presets[name] = tree.asJsonObject
                }
                val stored = json.getAsJsonObject("root")
                root = if (stored != null) DockTree.fromJson(stored) else migrate(json)
                root = DockTree.prune(root) { DockTabs.exists(it) }
                val version = json.get("version")?.asInt ?: 1
                if (version < 3) moveOutlinerRight()
                if (version < 4) dropTab(DockTabs.panel("content"))
                if (version < 5) swapDrawerPanels()
                EditorWindows.fromJson(json.getAsJsonArray("windows"))
                val known = HashSet<String>()
                json.getAsJsonArray("known")?.forEach { known.add(it.asString) }
                ensureViewport()
                ensureKnownPanels(known)
                return
            }
        } catch (e: Exception) {
            EngineLog.channel("Editor").warn("Editor layout could not be read, using the default: {}", e.toString())
        }
        root = DockPresets.defaultTree()
        ensureViewport()
        ensureKnownPanels()
        save()
    }

    private fun readDensity(json: JsonObject) {
        if (!json.has("density")) return
        runCatching {
            com.dimalab.storymodengine.client.editor.EditorSession.density =
                com.dimalab.storymodengine.client.ui.UiDensity.valueOf(json.get("density").asString)
        }
    }

    private fun dropTab(tabId: String) {
        val group = DockTree.find(root, tabId) ?: return
        group.remove(tabId)
        cleanup(group)
    }

    private fun swapDrawerPanels() {
        dropTab(DockTabs.panel("console"))
        if (DockTree.find(root, DockTabs.panel("content")) == null) {
            root = DockTree.insert(defaultGroup(), DockZone.BOTTOM, DockTabs.panel("content"), root)
        }
    }

    private fun moveOutlinerRight() {
        val outliner = DockTabs.panel("objects")
        val source = DockTree.find(root, outliner) ?: return
        val details = DockTree.find(root, DockTabs.panel("properties")) ?: return
        if (source === details) return
        source.remove(outliner)
        val updated = DockTree.insert(details, DockZone.TOP, outliner, root)
        if (updated !== root) root = updated
        cleanup(source)
    }

    private fun migrate(json: JsonObject): DockNode {
        val bySide = LinkedHashMap<DockSide, MutableList<String>>()
        for (side in DockSide.values()) {
            val entry = json.getAsJsonObject(side.name) ?: continue
            val list = bySide.getOrPut(side) { ArrayList() }
            entry.getAsJsonArray("panels")?.forEach { list.add(DockTabs.panel(it.asString)) }
        }
        if (bySide.values.all { it.isEmpty() }) return DockPresets.defaultTree()
        return DockPresets.build(
            outliner = bySide[DockSide.LEFT].orEmpty(),
            details = bySide[DockSide.RIGHT].orEmpty(),
            bottom = bySide[DockSide.BOTTOM].orEmpty(),
        )
    }

    fun save() {
        if (!loaded) return
        try {
            val json = JsonObject()
            json.addProperty("version", LAYOUT_VERSION)
            json.add("root", DockTree.toJson(root))
            json.add("windows", EditorWindows.toJson())
            json.addProperty("locked", locked)
            json.addProperty("density", com.dimalab.storymodengine.client.editor.EditorSession.density.name)
            val stored = JsonObject()
            for ((name, tree) in presets) stored.add(name, tree)
            json.add("presets", stored)
            val known = JsonArray()
            EditorPanels.all().forEach { known.add(it.id) }
            json.add("known", known)
            Files.createDirectories(file.parent)
            Files.writeString(file, GsonBuilder().setPrettyPrinting().create().toJson(json))
        } catch (e: Exception) {
            EngineLog.channel("Editor").warn("Editor layout could not be saved: {}", e.toString())
        }
    }
}
