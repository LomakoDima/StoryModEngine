package com.dimalab.storymodengine.client.editor.assetedit.docs

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.AssetDocument
import com.dimalab.storymodengine.client.editor.assetedit.AssetDocuments
import com.dimalab.storymodengine.client.editor.assetedit.AssetProperty
import com.dimalab.storymodengine.client.editor.assetedit.AssetPropertyType
import com.dimalab.storymodengine.client.editor.assetedit.DocumentHistory
import com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.assets.AssetEntry
import com.dimalab.storymodengine.client.editor.assets.AssetIndex
import com.dimalab.storymodengine.client.editor.assets.AssetKind
import com.dimalab.storymodengine.client.editor.assets.AssetSource
import com.dimalab.storymodengine.client.editor.ui.EditorNotifications
import com.dimalab.storymodengine.common.entity.npc.NpcEntity
import com.dimalab.storymodengine.common.entity.npc.network.NpcOverridesPacket
import com.dimalab.storymodengine.common.entity.npc.template.NpcTemplate
import com.dimalab.storymodengine.common.entity.npc.template.NpcTemplates
import com.dimalab.storymodengine.common.network.Network
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.PackType
import java.util.UUID

enum class NpcSection(val title: String, val icon: String, val hint: String, val prefixes: List<String>) {
    OVERVIEW("Обзор", "info", "что настроено и что требует внимания", emptyList()),
    APPEARANCE("Внешность", "model", "имя, модель, скин, размер, анимация", listOf("appearance")),
    STATS("Характеристики", "stats", "здоровье, защита, урон", listOf("stats")),
    BEHAVIOR("Поведение", "flow", "как NPC ведёт себя сам по себе", listOf("behavior")),
    INTERACTIONS("Взаимодействия", "dialogue", "что происходит, когда игрок что-то делает с NPC", listOf("interaction")),
    INVENTORY("Инвентарь", "item", "экипировка и предметы", listOf("equipment", "inventory")),
    LOGIC("Логика", "script", "код .sme этого NPC", emptyList());

    fun owns(path: String): Boolean = prefixes.any { path == it || path.startsWith("$it.") }
}

abstract class NpcDocument(entry: AssetEntry) : AssetDocument(entry) {

    val history = DocumentHistory()

    abstract val instanceMode: Boolean
    abstract val templateId: ResourceLocation?

    var previewClip by mutableStateOf<String?>(null)

    var section by mutableStateOf(NpcSection.OVERVIEW)

    fun open(target: NpcSection) {
        section = if (target == NpcSection.LOGIC && instanceMode) NpcSection.INTERACTIONS else target
        touchView()
    }

    protected abstract fun touchView()

    var effective: NpcTemplate = NpcTemplate.defaults(ResourceLocation("storymodengine", "npc"))
        protected set
    var effectiveJson: JsonObject = effective.toJson()
        protected set

    protected abstract fun state(): JsonObject
    protected abstract fun restore(state: JsonObject)
    protected abstract fun putValue(path: String, value: JsonElement)
    protected abstract fun computeEffective(): NpcTemplate

    open fun isOverridden(path: String): Boolean = false

    open fun reset(path: String) {
    }

    protected fun refresh() {
        effective = computeEffective()
        effectiveJson = effective.toJson()
    }

    fun value(path: String): JsonElement? = NpcTemplate.at(effectiveJson, path)

    fun string(path: String): String = value(path)?.takeIf { it.isJsonPrimitive }?.asString ?: ""

    fun number(path: String): Double = value(path)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asDouble ?: 0.0

    fun bool(path: String): Boolean = value(path)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }?.asBoolean ?: false

    fun set(path: String, value: JsonElement, merge: String? = path) {
        history.record(state(), merge)
        putValue(path, value)
        refresh()
        changed()
    }

    fun set(path: String, value: String) = set(path, JsonPrimitive(value))

    fun set(path: String, value: Number) = set(path, JsonPrimitive(value))

    fun set(path: String, value: Boolean) = set(path, JsonPrimitive(value), null)

    protected fun resetPath(path: String, apply: () -> Unit) {
        history.record(state(), null)
        apply()
        refresh()
        changed()
    }

    fun undo() {
        val previous = history.undo(state()) ?: return
        restore(previous)
        refresh()
        changed()
    }

    fun redo() {
        val next = history.redo(state()) ?: return
        restore(next)
        refresh()
        changed()
    }

    override fun properties(): List<AssetProperty> = NpcProperties.build(this, section)

    override fun searchProperties(): List<AssetProperty> = NpcProperties.build(this, null)

    fun prop(
        path: String,
        label: String,
        group: String,
        type: AssetPropertyType,
        min: Double = Double.NEGATIVE_INFINITY,
        max: Double = Double.POSITIVE_INFINITY,
        choices: List<String> = emptyList(),
        choiceLabel: (String) -> String = { it },
        hint: String? = null,
        pathKind: com.dimalab.storymodengine.client.editor.assetedit.AssetPathKind? = null,
    ): AssetProperty = AssetProperty(
        key = path,
        label = label,
        group = group,
        type = type,
        get = {
            when (type) {
                AssetPropertyType.BOOL -> bool(path)
                AssetPropertyType.INT -> number(path).toInt()
                AssetPropertyType.FLOAT -> number(path).toFloat()
                else -> string(path)
            }
        },
        set = { v ->
            when (v) {
                is Boolean -> set(path, v)
                is Number -> set(path, v)
                else -> set(path, v?.toString()?.trim() ?: "")
            }
        },
        min = min,
        max = max,
        choices = choices,
        choiceLabel = choiceLabel,
        hint = hint,
        modified = instanceMode && isOverridden(path),
        onReset = if (instanceMode) ({ reset(path) }) else null,
        path = pathKind,
    )
}

class NpcTemplateDocument(entry: AssetEntry) : NpcDocument(entry) {

    override val instanceMode: Boolean get() = false
    override val templateId: ResourceLocation = NpcTemplates.idOfFile(entry.id) ?: entry.id
    val logicFileId: ResourceLocation = NpcTemplates.logicFileId(templateId)

    var json: JsonObject = NpcTemplate.defaults(templateId).toJson()
        private set
    var script: ScriptDocument? = null
    private var seeded = false

    override val editable: Boolean get() = true
    override val packType: PackType get() = PackType.SERVER_DATA
    override val saveHint: String get() = "Сохранить шаблон и его логику (Ctrl+S): все NPC этого шаблона обновятся сразу"
    override val startsDirty: Boolean get() = seeded

    override fun state(): JsonObject = json

    override fun restore(state: JsonObject) {
        json = state.deepCopy()
    }

    override fun putValue(path: String, value: JsonElement) {
        json = NpcTemplate.with(json, path, value)
    }

    override fun computeEffective(): NpcTemplate = NpcTemplate.parse(templateId, json)

    override fun touchView() = touch()

    fun logicSource(): String? {
        script?.let { return it.buffer.text() }
        ScriptDocument.draftText(logicFileId)?.let { return it }
        ProjectPack.readDataBytes(logicFileId)?.let { return String(it, Charsets.UTF_8).replace("\r\n", "\n") }
        val resource = Minecraft.getInstance().singleplayerServer?.resourceManager?.getResource(logicFileId)?.orElse(null) ?: return null
        return resource.open().use { String(it.readAllBytes(), Charsets.UTF_8).replace("\r\n", "\n") }
    }

    override fun read() {
        val draft = drafts.remove(entry.id)
        seeded = draft != null
        val source = draft ?: readSaved() ?: throw IllegalStateException("Шаблон NPC не найден")
        json = NpcTemplate.parse(templateId, source).toJson()
        history.reset()
        refresh()
    }

    private fun readSaved(): JsonObject? {
        ProjectPack.readDataBytes(entry.id)?.let { return JsonParser.parseString(String(it, Charsets.UTF_8)).asJsonObject }
        val server = Minecraft.getInstance().singleplayerServer
        server?.resourceManager?.getResource(entry.id)?.orElse(null)?.let { resource ->
            resource.openAsReader().use { return JsonParser.parseReader(it).asJsonObject }
        }
        return NpcTemplates.get(templateId)?.toJson()
    }

    fun markScriptChanged() {
        if (!dirty) changed() else touch()
    }

    fun scriptEntry(): AssetEntry = AssetIndex.scriptEntry(logicFileId, null, AssetSource.RESOURCE_PACK, ProjectPack.ID)

    fun mergeOverrides(overrides: JsonObject) {
        history.record(state(), null)
        json = NpcTemplate.merge(json, overrides)
        refresh()
        changed()
    }

    override fun write() {
        val existed = ProjectPack.containsData(entry.id)
        ProjectPack.writeDataBytes(entry.id, effective.toPrettyJson().toByteArray(Charsets.UTF_8))
        seeded = false
        script?.let { if (it.dirty) it.save() }
        if (!existed) AssetIndex.invalidate()
    }

    override fun info(): List<Pair<String, String>> = listOf(
        "ID" to templateId.toString(),
        "Файл" to "data/${entry.id.namespace}/${entry.id.path}",
        "Логика" to "data/${logicFileId.namespace}/${logicFileId.path}",
        "В скриптах" to "npc_spawn \"${templateId.path}\"",
    )

    companion object {
        private val drafts = HashMap<ResourceLocation, JsonObject>()

        fun putDraft(fileId: ResourceLocation, json: JsonObject) {
            drafts[fileId] = json
        }

        fun entry(templateId: ResourceLocation): AssetEntry =
            AssetIndex.npcEntry(NpcTemplates.fileId(templateId), templateId.path, null)
    }
}

class NpcInstanceDocument(entry: AssetEntry) : NpcDocument(entry) {

    val uuid: UUID = UUID.fromString(entry.id.path.substringAfterLast('/'))

    override val instanceMode: Boolean get() = true
    override var templateId: ResourceLocation? = null
        private set

    private var overrides = JsonObject()
    private var base: JsonObject? = null
    private var boundTemplate = false

    override val title: String get() = "NPC: ${entity()?.name?.string ?: uuid.toString().take(8)}"
    override val editable: Boolean get() = entity() != null
    override val reloadOnSave: Boolean get() = false
    override val saveHint: String get() = "Применить изменения к этому NPC (Ctrl+S); шаблон не меняется"

    fun entity(): NpcEntity? {
        val level = Minecraft.getInstance().level ?: return null
        for (entity in level.entitiesForRendering()) {
            if (entity is NpcEntity && entity.uuid == uuid) return entity
        }
        return null
    }

    fun overrides(): JsonObject = overrides

    override fun state(): JsonObject = JsonObject().also {
        it.add("overrides", overrides.deepCopy())
        it.addProperty("template", templateId?.toString() ?: "")
    }

    override fun restore(state: JsonObject) {
        overrides = state.getAsJsonObject("overrides")?.deepCopy() ?: JsonObject()
        val template = state.get("template")?.asString.orEmpty()
        bindTemplate(if (template.isEmpty()) null else ResourceLocation.tryParse(template))
    }

    override fun putValue(path: String, value: JsonElement) {
        overrides = NpcTemplate.with(overrides, path, value)
    }

    override fun isOverridden(path: String): Boolean = NpcTemplate.overridden(overrides, path)

    override fun touchView() = touch()

    fun logicSource(): String? {
        val id = templateId ?: return null
        val file = NpcTemplates.logicFileId(id)
        ScriptDocument.draftText(file)?.let { return it }
        ProjectPack.readDataBytes(file)?.let { return String(it, Charsets.UTF_8).replace("\r\n", "\n") }
        val resource = Minecraft.getInstance().singleplayerServer?.resourceManager?.getResource(file)?.orElse(null) ?: return null
        return resource.open().use { String(it.readAllBytes(), Charsets.UTF_8).replace("\r\n", "\n") }
    }

    fun overridePaths(): List<String> {
        val out = ArrayList<String>()
        fun walk(prefix: String, json: JsonObject) {
            for ((key, value) in json.entrySet()) {
                val path = if (prefix.isEmpty()) key else "$prefix.$key"
                if (value.isJsonObject && !path.startsWith("stats.attributes")) walk(path, value.asJsonObject) else out += path
            }
        }
        walk("", overrides)
        return out
    }

    override fun reset(path: String) = resetPath(path) { overrides = NpcTemplate.without(overrides, path) }

    fun resetAll() = resetPath("") { overrides = JsonObject() }

    override fun computeEffective(): NpcTemplate {
        val id = templateId ?: ResourceLocation("storymodengine", "unbound")
        val baseJson = base ?: fallbackBase()
        return NpcTemplate.parse(id, NpcTemplate.merge(baseJson, overrides))
    }

    private fun fallbackBase(): JsonObject {
        val npc = entity()
        val json = NpcTemplate.defaults(ResourceLocation("storymodengine", "unbound")).toJson()
        if (npc == null) return json
        var result = NpcTemplate.with(json, "appearance.model", JsonPrimitive(npc.modelName().ifEmpty { "player_model" }))
        result = NpcTemplate.with(result, "appearance.skin", JsonPrimitive(npc.skinOwner()))
        result = NpcTemplate.with(result, "appearance.displayName", JsonPrimitive(npc.customName?.string ?: ""))
        return result
    }

    fun bindTemplate(id: ResourceLocation?) {
        templateId = id
        base = id?.let { templateJson(it) }
    }

    fun chooseTemplate(id: ResourceLocation?) {
        history.record(state(), null)
        bindTemplate(id)
        boundTemplate = true
        refresh()
        changed()
    }

    private fun templateJson(id: ResourceLocation): JsonObject? {
        ProjectPack.readDataBytes(NpcTemplates.fileId(id))?.let {
            return NpcTemplate.parse(id, String(it, Charsets.UTF_8)).toJson()
        }
        return NpcTemplates.get(id)?.toJson()
    }

    override fun read() {
        val npc = entity() ?: throw IllegalStateException("NPC не найден рядом — подойдите ближе")
        overrides = npc.overrides().deepCopy()
        bindTemplate(npc.templateId())
        boundTemplate = false
        history.reset()
        refresh()
    }

    override fun blockSave(): String? = when {
        entity() == null -> "NPC не найден рядом"
        templateId == null -> "Выберите шаблон или создайте его из этого NPC"
        !NpcOverridesPacket.fits(templateId.toString(), overrides.toString()) ->
            "Изменения этого NPC занимают ${NpcOverridesPacket.payloadBytes(templateId.toString(), overrides.toString()) / 1024} КБ, а сервер принимает до ${NpcOverridesPacket.MAX_PAYLOAD_BYTES / 1024} КБ — перенесите часть в шаблон"
        else -> null
    }

    override fun write() {
        val id = templateId ?: return
        Network.sendToServer(NpcOverridesPacket(uuid, id.toString(), if (overrides.size() == 0) "" else overrides.toString(), false))
        boundTemplate = false
    }

    fun openTemplate() {
        val id = templateId ?: return
        EditorDocuments.openEditor(NpcTemplateDocument.entry(id))
    }

    fun pushToTemplate() {
        val id = templateId ?: return
        if (overrides.size() == 0) return
        val entry = NpcTemplateDocument.entry(id)
        val document = AssetDocuments.acquire(entry) as? NpcTemplateDocument
        if (document == null) {
            AssetDocuments.release(entry.key)
            return
        }
        document.mergeOverrides(overrides)
        EditorDocuments.openEditor(entry)
        AssetDocuments.release(entry.key)
        resetAll()
        EditorNotifications.success("Перенесено в шаблон", "Сохраните шаблон $id, чтобы изменения получили все его NPC")
    }

    fun createTemplateFromNpc(path: String) {
        val namespace = com.dimalab.storymodengine.client.editor.settings.EditorSettings.projectNamespace
        val id = ResourceLocation.tryBuild(namespace, path) ?: return
        if (ProjectPack.containsData(NpcTemplates.fileId(id)) || NpcTemplates.get(id) != null) {
            EditorNotifications.error("Не создано", "Шаблон $id уже есть")
            return
        }
        val json = effective.toJson()
        ProjectPack.writeDataBytes(NpcTemplates.fileId(id), NpcTemplate.parse(id, json).toPrettyJson().toByteArray(Charsets.UTF_8))
        com.dimalab.storymodengine.client.runtime.SmeRuntimeClient.notifyChanged(
            com.dimalab.storymodengine.common.runtime.SmeChange(NpcTemplates.fileId(id), PackType.SERVER_DATA, ProjectPack.dataFileFor(NpcTemplates.fileId(id))),
        )
        AssetIndex.invalidate()
        history.record(state(), null)
        templateId = id
        base = json
        overrides = JsonObject()
        refresh()
        changed()
        EditorNotifications.success("Шаблон создан", "$id — сохраните NPC (Ctrl+S), чтобы привязать его к шаблону")
    }

    override fun info(): List<Pair<String, String>> {
        val npc = entity()
        return listOfNotNull(
            "UUID" to uuid.toString(),
            "Шаблон" to (templateId?.toString() ?: "не привязан"),
            "Имя в скриптах" to (npc?.scriptName()?.ifEmpty { "—" } ?: "—"),
            "Override-полей" to countLeaves(overrides).toString(),
            npc?.let { "Дом" to it.blockPosition().toShortString() },
        )
    }

    private fun countLeaves(json: JsonObject): Int {
        var count = 0
        for ((_, value) in json.entrySet()) count += if (value.isJsonObject) countLeaves(value.asJsonObject) else 1
        return count
    }

    companion object {
        fun entry(uuid: UUID, name: String): AssetEntry = AssetEntry(
            ResourceLocation("storymodengine", "npc_instance/$uuid"),
            AssetKind.NPC_INSTANCE,
            AssetSource.SME,
            "",
            name,
            "npc_instances",
        )

        fun open(npc: NpcEntity) {
            EditorDocuments.openEditor(entry(npc.uuid, npc.name.string))
        }
    }
}
