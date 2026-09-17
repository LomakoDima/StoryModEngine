package com.dimalab.storymodengine.client.editor.dock

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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

class DockState(val side: DockSide) {
    var size by mutableStateOf(defaultSize(side))
    var collapsed by mutableStateOf(false)
    val panels = mutableStateListOf<String>()
    var active by mutableStateOf<String?>(null)

    val visible: Boolean get() = panels.isNotEmpty()

    companion object {
        fun defaultSize(side: DockSide): Float = if (side == DockSide.BOTTOM) 140f else 200f
    }
}

object EditorLayout {

    val docks: Map<DockSide, DockState> = DockSide.values().associateWith { DockState(it) }

    private var loaded = false

    private val file get() = FMLPaths.CONFIGDIR.get().resolve("storymodengine").resolve("editor_layout.json")

    fun dock(side: DockSide): DockState = docks.getValue(side)

    fun dockOf(panelId: String): DockState? = docks.values.firstOrNull { panelId in it.panels }

    fun isOpen(panelId: String): Boolean = dockOf(panelId) != null

    fun open(panelId: String, side: DockSide? = null) {
        val panel = EditorPanels.get(panelId) ?: return
        val existing = dockOf(panelId)
        val target = dock(side ?: existing?.side ?: panel.defaultDock)
        if (existing != null && existing !== target) {
            detach(existing, panelId)
        }
        if (panelId !in target.panels) target.panels.add(panelId)
        target.active = panelId
        target.collapsed = false
        save()
    }

    fun close(panelId: String) {
        val dock = dockOf(panelId) ?: return
        detach(dock, panelId)
        save()
    }

    fun toggle(panelId: String) {
        if (isOpen(panelId)) close(panelId) else open(panelId)
    }

    fun move(panelId: String, side: DockSide) = open(panelId, side)

    private fun detach(dock: DockState, panelId: String) {
        val index = dock.panels.indexOf(panelId)
        dock.panels.remove(panelId)
        if (dock.active == panelId) {
            dock.active = dock.panels.getOrNull((index - 1).coerceAtLeast(0))
        }
    }

    fun reset() {
        for (dock in docks.values) {
            dock.panels.clear()
            dock.active = null
            dock.collapsed = false
            dock.size = DockState.defaultSize(dock.side)
        }
        for (panel in EditorPanels.all()) {
            val dock = dock(panel.defaultDock)
            dock.panels.add(panel.id)
            if (dock.active == null) dock.active = panel.id
        }
        save()
    }

    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        try {
            if (Files.exists(file)) {
                val root = JsonParser.parseString(Files.readString(file)).asJsonObject
                val seen = HashSet<String>()
                for (dock in docks.values) {
                    val entry = root.getAsJsonObject(dock.side.name) ?: continue
                    dock.size = entry.get("size")?.asFloat ?: dock.size
                    dock.collapsed = entry.get("collapsed")?.asBoolean ?: false
                    for (element in entry.getAsJsonArray("panels") ?: JsonArray()) {
                        val id = element.asString
                        if (EditorPanels.get(id) != null && seen.add(id)) dock.panels.add(id)
                    }
                    val active = entry.get("active")?.takeIf { !it.isJsonNull }?.asString
                    dock.active = active?.takeIf { it in dock.panels } ?: dock.panels.firstOrNull()
                }
                if (root.get("known") == null) {
                    return
                }
                val known = root.getAsJsonArray("known").map { it.asString }.toSet()
                for (panel in EditorPanels.all()) {
                    if (panel.id !in known && panel.id !in seen) {
                        dock(panel.defaultDock).panels.add(panel.id)
                    }
                }
                return
            }
        } catch (e: Exception) {
            EngineLog.channel("Editor").warn("Editor layout could not be read, using the default: {}", e.toString())
            for (dock in docks.values) {
                dock.panels.clear()
                dock.active = null
            }
        }
        reset()
    }

    fun save() {
        if (!loaded) return
        try {
            val root = JsonObject()
            for (dock in docks.values) {
                val entry = JsonObject()
                entry.addProperty("size", dock.size)
                entry.addProperty("collapsed", dock.collapsed)
                val panels = JsonArray()
                dock.panels.forEach { panels.add(it) }
                entry.add("panels", panels)
                entry.addProperty("active", dock.active)
                root.add(dock.side.name, entry)
            }
            val known = JsonArray()
            EditorPanels.all().forEach { known.add(it.id) }
            root.add("known", known)
            Files.createDirectories(file.parent)
            Files.writeString(file, GsonBuilder().setPrettyPrinting().create().toJson(root))
        } catch (e: Exception) {
            EngineLog.channel("Editor").warn("Editor layout could not be saved: {}", e.toString())
        }
    }
}
