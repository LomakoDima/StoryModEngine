package com.dimalab.storymodengine.client.editor.assetedit.docs

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.creative.CreativeLayout
import com.dimalab.storymodengine.client.creative.CreativeTabDefinition
import com.dimalab.storymodengine.client.creative.CreativeTabs
import com.dimalab.storymodengine.client.editor.assetedit.AssetDocument
import com.dimalab.storymodengine.client.editor.assetedit.AssetProperty
import com.dimalab.storymodengine.client.editor.assetedit.AssetPropertyType
import com.dimalab.storymodengine.client.editor.assetedit.DocumentHistory
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.assets.AssetEntry
import com.dimalab.storymodengine.client.editor.assets.AssetKind
import com.dimalab.storymodengine.client.editor.assets.AssetSource
import com.dimalab.storymodengine.client.editor.ui.EditorNotifications
import com.google.gson.JsonObject
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.item.CreativeModeTab
import net.minecraft.world.item.ItemStack
import java.util.Locale

enum class CreativeSlotZone { MANUAL, ADDITIONS }

class CreativeTabsDocument(entry: AssetEntry) : AssetDocument(entry) {

    val namespace: String = entry.id.namespace

    var order: List<ResourceLocation> = emptyList()
        private set
    var hidden: Set<ResourceLocation> = emptySet()
        private set
    var additions: Map<ResourceLocation, List<CreativeTabDefinition.Entry>> = emptyMap()
        private set
    var definitions: Map<ResourceLocation, CreativeTabDefinition> = emptyMap()
        private set

    private var savedDefinitions: Map<ResourceLocation, CreativeTabDefinition> = emptyMap()
    private var savedLayout: String = ""
    private var builtin: Set<ResourceLocation> = emptySet()

    var selectedTab by mutableStateOf<ResourceLocation?>(null)
    var selectedSlot by mutableStateOf(-1)
    var selectedZone by mutableStateOf(CreativeSlotZone.MANUAL)

    val history = DocumentHistory()

    override val editable: Boolean get() = true
    override val reloadOnSave: Boolean get() = false
    override val saveHint: String get() = "Вкладки и раскладка запишутся в assets/*/sme_creative пакета «${ProjectPack.NAME}» (Ctrl+S)"
    override val title: String get() = "Вкладки креатива"

    override fun read() {
        CreativeTabs.ensureContents()
        val loaded = LinkedHashMap<ResourceLocation, CreativeTabDefinition>()
        CreativeTabs.tabs().values.forEach { loaded[it.id()] = it.definition() }
        for (file in ProjectPack.listAssets(CreativeTabDefinition.FOLDER)) {
            val id = CreativeTabDefinition.tabIdOfFile(file) ?: continue
            val json = ProjectPack.readJson(file) ?: continue
            loaded[id] = try { CreativeTabDefinition.parse(id, json) } catch (e: Exception) { continue }
        }
        definitions = loaded
        savedDefinitions = LinkedHashMap(loaded)
        builtin = loaded.keys.filter { isBuiltin(it) }.toSet()

        val layout = ProjectPack.readJson(CreativeLayout.fileId(namespace))?.let {
            try { CreativeLayout.parse(it) } catch (e: Exception) { null }
        } ?: CreativeTabs.layout()
        val forge = CreativeTabs.forgeOrder().mapNotNull { CreativeTabs.idOf(it) }
        val known = LinkedHashSet<ResourceLocation>(forge).apply { addAll(loaded.keys) }
        order = CreativeTabs.orderIds(forge, loaded.keys.toList(), layout.order(), known)
        hidden = layout.hidden().toSet()
        additions = layout.additions().filterKeys { it !in loaded }
        savedLayout = layoutJson().toString()
        history.reset()
        if (selectedTab == null || selectedTab !in order) selectedTab = order.firstOrNull { it in definitions } ?: order.firstOrNull()
        selectedSlot = -1
    }

    private fun isBuiltin(id: ResourceLocation): Boolean = try {
        Minecraft.getInstance().resourceManager.getResourceStack(CreativeTabDefinition.fileId(id)).any { it.sourcePackId() != ProjectPack.ID }
    } catch (e: Exception) {
        false
    }

    fun isCustom(id: ResourceLocation): Boolean = id in definitions

    fun canDelete(id: ResourceLocation): Boolean = id in definitions && id !in builtin

    fun canRename(id: ResourceLocation): Boolean = canDelete(id)

    fun tab(id: ResourceLocation): CreativeModeTab? = CreativeTabs.byId(id)

    fun titleOf(id: ResourceLocation): String {
        definitions[id]?.let { return it.title().ifBlank { id.path } }
        return tab(id)?.displayName?.string ?: id.toString()
    }

    fun iconOf(id: ResourceLocation): ItemStack {
        definitions[id]?.let { definition ->
            if (definition.iconItem().isNotBlank()) CreativeTabDefinition.Entry.of(definition.iconItem()).toStack()?.let { return it }
            definition.items().firstNotNullOfOrNull { it.toStack() }?.let { return it }
            return ItemStack(net.minecraft.world.item.Items.CHEST)
        }
        return tab(id)?.iconItem ?: ItemStack.EMPTY
    }

    fun iconTextureOf(id: ResourceLocation): ResourceLocation? =
        definitions[id]?.takeIf { it.usesTexture() }?.let { ResourceLocation.tryParse(it.iconTexture()) }

    fun entriesOf(id: ResourceLocation, zone: CreativeSlotZone): List<CreativeTabDefinition.Entry> =
        if (zone == CreativeSlotZone.MANUAL) definitions[id]?.items() ?: emptyList() else additions[id] ?: emptyList()

    fun zoneFor(id: ResourceLocation): CreativeSlotZone = if (isCustom(id)) CreativeSlotZone.MANUAL else CreativeSlotZone.ADDITIONS

    private fun snapshot(): JsonObject {
        val root = JsonObject()
        root.add("layout", layoutJson())
        val tabs = JsonObject()
        definitions.forEach { (id, definition) -> tabs.add(id.toString(), definition.toJson()) }
        root.add("tabs", tabs)
        return root
    }

    private fun restore(root: JsonObject) {
        val layout = CreativeLayout.parse(root.getAsJsonObject("layout"))
        order = layout.order()
        hidden = layout.hidden().toSet()
        additions = layout.additions()
        val next = LinkedHashMap<ResourceLocation, CreativeTabDefinition>()
        for ((key, value) in root.getAsJsonObject("tabs").entrySet()) {
            val id = ResourceLocation.tryParse(key) ?: continue
            next[id] = CreativeTabDefinition.parse(id, value.asJsonObject)
        }
        definitions = next
        if (selectedTab !in order) selectedTab = order.firstOrNull()
        selectedSlot = -1
    }

    private fun layoutJson(): JsonObject =
        CreativeLayout(order, hidden.toList(), additions).toJson()

    fun undo() {
        val previous = history.undo(snapshot()) ?: return
        restore(previous)
        changed()
    }

    fun redo() {
        val next = history.redo(snapshot()) ?: return
        restore(next)
        changed()
    }

    private fun edit(merge: String? = null, block: () -> Unit) {
        history.record(snapshot(), merge)
        block()
        changed()
    }

    fun select(id: ResourceLocation) {
        if (selectedTab != id) {
            selectedTab = id
            selectedSlot = -1
            selectedZone = zoneFor(id)
            touch()
        }
    }

    fun selectSlot(zone: CreativeSlotZone, index: Int) {
        selectedZone = zone
        selectedSlot = index
        touch()
    }

    fun move(id: ResourceLocation, target: ResourceLocation, after: Boolean) {
        if (id == target) return
        edit {
            val list = order.toMutableList()
            list.remove(id)
            val index = list.indexOf(target).let { if (it < 0) list.size else if (after) it + 1 else it }
            list.add(index, id)
            order = list
        }
    }

    fun setHidden(id: ResourceLocation, value: Boolean) {
        if ((id in hidden) == value) return
        edit { hidden = if (value) hidden + id else hidden - id }
    }

    fun createTab(): ResourceLocation {
        var index = 1
        var id: ResourceLocation
        do {
            id = ResourceLocation(namespace, if (index == 1) "new_tab" else "new_tab_$index")
            index++
        } while (id in definitions || CreativeTabs.byId(id) != null)
        val created = id
        edit {
            definitions = LinkedHashMap(definitions).apply { put(created, CreativeTabDefinition(created, "Новая вкладка", "", "", listOf(), listOf())) }
            insertAfterSelection(created)
        }
        select(created)
        return created
    }

    fun duplicate(id: ResourceLocation) {
        val source = definitions[id] ?: return
        var index = 2
        var next: ResourceLocation
        do {
            next = ResourceLocation(namespace, "${id.path}_$index")
            index++
        } while (next in definitions || CreativeTabs.byId(next) != null)
        val created = next
        edit {
            val copy = CreativeTabDefinition(created, source.title() + " (копия)", source.iconItem(), source.iconTexture(), source.items(), source.rules())
            definitions = LinkedHashMap(definitions).apply { put(created, copy) }
            insertAfterSelection(created)
        }
        select(created)
    }

    private fun insertAfterSelection(id: ResourceLocation) {
        val list = order.toMutableList()
        val at = selectedTab?.let { list.indexOf(it) } ?: -1
        list.add(if (at < 0) list.size else at + 1, id)
        order = list
    }

    fun delete(id: ResourceLocation) {
        if (!canDelete(id)) return
        edit {
            definitions = LinkedHashMap(definitions).apply { remove(id) }
            order = order - id
            hidden = hidden - id
        }
        if (selectedTab == id) selectedTab = order.firstOrNull()
    }

    fun rename(id: ResourceLocation, raw: String) {
        if (!canRename(id)) return
        val path = sanitize(raw)
        val next = ResourceLocation(namespace, path)
        if (next == id) return
        if (next in definitions || CreativeTabs.byId(next) != null) {
            EditorNotifications.error("Не переименовано", "Вкладка $next уже есть")
            return
        }
        val definition = definitions[id] ?: return
        edit {
            val map = LinkedHashMap<ResourceLocation, CreativeTabDefinition>()
            definitions.forEach { (key, value) -> if (key == id) map[next] = definition.withId(next) else map[key] = value }
            definitions = map
            order = order.map { if (it == id) next else it }
            hidden = hidden.map { if (it == id) next else it }.toSet()
        }
        selectedTab = next
    }

    fun updateDefinition(id: ResourceLocation, merge: String? = null, block: (CreativeTabDefinition) -> CreativeTabDefinition) {
        val current = definitions[id] ?: return
        val next = block(current)
        if (next == current) return
        edit(merge) { definitions = LinkedHashMap(definitions).apply { put(id, next) } }
    }

    fun setEntries(id: ResourceLocation, zone: CreativeSlotZone, entries: List<CreativeTabDefinition.Entry>, merge: String? = null) {
        if (zone == CreativeSlotZone.MANUAL) {
            updateDefinition(id, merge) { CreativeTabDefinition(it.id(), it.title(), it.iconItem(), it.iconTexture(), entries, it.rules()) }
        } else {
            if (additions[id] == entries) return
            edit(merge) { additions = LinkedHashMap(additions).apply { if (entries.isEmpty()) remove(id) else put(id, entries) } }
        }
    }

    fun insertItem(id: ResourceLocation, zone: CreativeSlotZone, itemId: String, index: Int = -1) {
        val list = entriesOf(id, zone).toMutableList()
        val entry = CreativeTabDefinition.Entry.of(itemId)
        if (list.contains(entry)) {
            EditorNotifications.warning("Уже есть", "$itemId уже во вкладке")
            return
        }
        list.add(if (index < 0 || index > list.size) list.size else index, entry)
        setEntries(id, zone, list)
        selectSlot(zone, list.indexOf(entry))
    }

    fun moveItem(id: ResourceLocation, zone: CreativeSlotZone, from: Int, to: Int) {
        val list = entriesOf(id, zone).toMutableList()
        if (from !in list.indices) return
        val entry = list.removeAt(from)
        val target = (if (to > from) to - 1 else to).coerceIn(0, list.size)
        list.add(target, entry)
        if (target == from) return
        setEntries(id, zone, list)
        selectSlot(zone, target)
    }

    fun removeItem(id: ResourceLocation, zone: CreativeSlotZone, index: Int) {
        val list = entriesOf(id, zone).toMutableList()
        if (index !in list.indices) return
        list.removeAt(index)
        setEntries(id, zone, list)
        selectedSlot = -1
    }

    fun setRules(id: ResourceLocation, rules: List<CreativeTabDefinition.Rule>, merge: String? = null) {
        updateDefinition(id, merge) { CreativeTabDefinition(it.id(), it.title(), it.iconItem(), it.iconTexture(), it.items(), rules) }
    }

    fun addToSelected(itemId: String) {
        val id = selectedTab ?: return
        insertItem(id, zoneFor(id), itemId)
    }

    override fun write() {
        for ((id, definition) in definitions) {
            if (savedDefinitions[id] == definition) continue
            ProjectPack.write(CreativeTabDefinition.fileId(id), definition.toPrettyJson().toByteArray(Charsets.UTF_8))
        }
        for (id in savedDefinitions.keys - definitions.keys) {
            ProjectPack.delete(CreativeTabDefinition.fileId(id))
        }
        val layout = CreativeLayout(order, hidden.toList(), additions)
        if (layout.toJson().toString() != savedLayout || !ProjectPack.contains(CreativeLayout.fileId(namespace))) {
            ProjectPack.write(CreativeLayout.fileId(namespace), layout.toPrettyJson().toByteArray(Charsets.UTF_8))
        }
        ProjectPack.ensureEnabled()
        CreativeTabs.reload(Minecraft.getInstance().resourceManager)
        savedDefinitions = LinkedHashMap(definitions)
        savedLayout = layoutJson().toString()
        builtin = definitions.keys.filter { isBuiltin(it) }.toSet()
    }

    override fun properties(): List<AssetProperty> {
        val id = selectedTab ?: return emptyList()
        val list = ArrayList<AssetProperty>()
        val definition = definitions[id]
        if (definition != null) {
            list += AssetProperty("id", "ID", "Вкладка", AssetPropertyType.STRING, { id.path },
                if (canRename(id)) { v -> rename(id, v as String) } else null,
                hint = if (canRename(id)) "имя файла sme_creative/tabs/<id>.json" else "вкладка из мода — только переопределение")
            list += AssetProperty("title", "Название", "Вкладка", AssetPropertyType.STRING, { definition.title() },
                { v -> updateDefinition(id, "title") { CreativeTabDefinition(it.id(), v as String, it.iconItem(), it.iconTexture(), it.items(), it.rules()) } })
            list += AssetProperty("iconMode", "Иконка", "Иконка", AssetPropertyType.CHOICE, { if (definition.usesTexture()) "texture" else "item" },
                { v -> updateDefinition(id) {
                    if (v == "texture") CreativeTabDefinition(it.id(), it.title(), it.iconItem(), it.iconTexture().ifBlank { "${namespace}:textures/gui/sme_tabs/${id.path}.png" }, it.items(), it.rules())
                    else CreativeTabDefinition(it.id(), it.title(), it.iconItem(), "", it.items(), it.rules())
                } },
                choices = listOf("item", "texture"), choiceLabel = { if (it == "item") "Предмет" else "Картинка .png" })
            if (definition.usesTexture()) {
                list += AssetProperty("iconTexture", "Текстура", "Иконка", AssetPropertyType.STRING, { definition.iconTexture() },
                    { v -> updateDefinition(id, "iconTexture") { CreativeTabDefinition(it.id(), it.title(), it.iconItem(), (v as String).trim(), it.items(), it.rules()) } },
                    hint = "полный путь: ns:textures/gui/sme_tabs/имя.png, 16×16",
                    path = com.dimalab.storymodengine.client.editor.assetedit.AssetPathKind.TEXTURE_FILE)
            } else {
                list += AssetProperty("iconItem", "Предмет", "Иконка", AssetPropertyType.STRING, { definition.iconItem() },
                    { v -> updateDefinition(id, "iconItem") { CreativeTabDefinition(it.id(), it.title(), (v as String).trim(), "", it.items(), it.rules()) } },
                    hint = "id предмета; пусто — первый предмет вкладки")
            }
        } else {
            list += AssetProperty("id", "ID", "Вкладка", AssetPropertyType.STRING, { id.toString() })
            list += AssetProperty("title", "Название", "Вкладка", AssetPropertyType.STRING, { titleOf(id) })
        }
        list += AssetProperty("hidden", "Скрыта", "Вкладка", AssetPropertyType.BOOL, { id in hidden }, { v -> setHidden(id, v as Boolean) },
            hint = "вкладка пропадёт из креатива, предметы останутся в поиске")
        val entries = entriesOf(id, selectedZone)
        val slot = selectedSlot
        if (slot in entries.indices) {
            val entry = entries[slot]
            list += AssetProperty("slotId", "Предмет", "Слот", AssetPropertyType.STRING, { entry.id() })
            list += AssetProperty("slotNbt", "NBT", "Слот", AssetPropertyType.STRING, { entry.nbt() }, { v ->
                val next = entriesOf(id, selectedZone).toMutableList()
                if (slot in next.indices) {
                    next[slot] = CreativeTabDefinition.Entry(entry.id(), (v as String).trim())
                    setEntries(id, selectedZone, next, "nbt$slot")
                }
            }, hint = "например {Potion:\"minecraft:healing\"}")
        }
        return list
    }

    override fun info(): List<Pair<String, String>> {
        val id = selectedTab ?: return emptyList()
        return listOf(
            "Вкладка" to id.toString(),
            "Тип" to when {
                id !in definitions -> "чужая (ваниль или мод)"
                id in builtin -> "SME, поставляется модом"
                else -> "SME, из «${ProjectPack.NAME}»"
            },
            "Раскладка" to "assets/$namespace/${CreativeLayout.PATH}",
        )
    }

    companion object {
        fun sanitize(raw: String): String {
            val cleaned = raw.trim().lowercase(Locale.ROOT).map { if (it in 'a'..'z' || it in '0'..'9' || it == '_' || it == '/') it else '_' }.joinToString("")
            return cleaned.trim('_', '/').ifEmpty { "new_tab" }
        }

        fun entry(namespace: String): AssetEntry =
            AssetEntry(CreativeLayout.fileId(namespace), AssetKind.CREATIVE_TABS, AssetSource.RESOURCE_PACK, ProjectPack.ID, "Вкладки креатива", "creative_tabs")
    }
}
