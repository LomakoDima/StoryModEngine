package com.dimalab.storymodengine.client.editor.assetedit.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.editor.assetedit.AssetDocuments
import com.dimalab.storymodengine.client.editor.assetedit.AssetEditorParts
import com.dimalab.storymodengine.client.editor.assetedit.BigToolButton
import com.dimalab.storymodengine.client.editor.assetedit.DetailsSection
import com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments
import com.dimalab.storymodengine.client.editor.assetedit.EmptyHint
import com.dimalab.storymodengine.client.editor.assetedit.HeaderLabel
import com.dimalab.storymodengine.client.editor.assetedit.NumberInput
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.assetedit.ToolbarButton
import com.dimalab.storymodengine.client.editor.assetedit.ToolbarDivider
import com.dimalab.storymodengine.client.editor.assetedit.docs.NpcDocument
import com.dimalab.storymodengine.client.editor.assetedit.docs.NpcInstanceDocument
import com.dimalab.storymodengine.client.editor.assetedit.docs.NpcProperties
import com.dimalab.storymodengine.client.editor.assetedit.docs.NpcTemplateDocument
import com.dimalab.storymodengine.client.editor.assetedit.docs.ScriptDocument
import com.dimalab.storymodengine.client.editor.assetedit.recipe.ItemDrag
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Dropdown
import com.dimalab.storymodengine.client.ui.Entity
import com.dimalab.storymodengine.client.ui.FlowRow
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.Item
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.SegmentedControl
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiEntityRotation
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.centerItems
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.dragOver
import com.dimalab.storymodengine.client.ui.dropTarget
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.api.entity.NpcAnimationMode
import com.dimalab.storymodengine.common.entity.ModEntities
import com.dimalab.storymodengine.common.entity.npc.NpcEntity
import com.dimalab.storymodengine.common.entity.npc.template.NpcTemplate
import com.dimalab.storymodengine.common.entity.npc.template.NpcTemplateApplier
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraftforge.registries.ForgeRegistries
import java.util.Locale

private const val SLOT = 24f
private const val COLUMNS = 9

private class NpcUi {
    var mode by mutableStateOf(0)
    var preview: NpcEntity? = null
    var previewLevel: Any? = null
    var created = System.nanoTime()
}

@Composable
fun rememberNpcParts(document: NpcDocument): AssetEditorParts {
    if (document.error != null) return AssetEditorParts(viewport = { EmptyHint(document.error ?: "") })
    val ui = remember(document) { NpcUi() }
    document.revision
    val template = document as? NpcTemplateDocument
    val instance = document as? NpcInstanceDocument
    return AssetEditorParts(
        actions = {
            if (template != null) {
                BigToolButton("script", "Логика", "Открыть файл логики .sme отдельной вкладкой") {
                    ensureLogicFile(template)
                    EditorDocuments.openEditor(template.scriptEntry())
                }
            }
            if (instance != null) {
                BigToolButton("npc", "Шаблон", "Открыть шаблон этого NPC", enabled = instance.templateId != null) { instance.openTemplate() }
                BigToolButton("upload", "В шаблон", "Перенести изменения этого NPC в шаблон (получат все NPC шаблона)",
                    enabled = instance.templateId != null && instance.overrides().size() > 0) { instance.pushToTemplate() }
                BigToolButton("undo", "Сбросить", "Вернуть все поля к значениям шаблона", enabled = instance.overrides().size() > 0) { instance.resetAll() }
                ToolbarDivider()
                BigToolButton("add", "Новый шаблон", "Создать шаблон из этого NPC и привязать к нему") {
                    val base = instance.entity()?.scriptName()?.takeIf { it.isNotBlank() } ?: "npc_${instance.uuid.toString().take(8)}"
                    instance.createTemplateFromNpc(base.lowercase(Locale.ROOT).map { if (it in 'a'..'z' || it in '0'..'9' || it == '_') it else '_' }.joinToString(""))
                }
            }
        },
        header = {
            if (template != null) SegmentedControl(listOf("Превью", "Логика"), ui.mode, { ui.mode = it }, segmentWidth = 58f)
            Box(modifier = Modifier.grow(1f))
            HeaderLabel(
                when {
                    instance != null && instance.templateId == null -> "NPC без шаблона — выберите шаблон в «Деталях»"
                    instance != null -> "override поверх ${instance.templateId} · применяется по Ctrl+S к этому NPC"
                    else -> "по Ctrl+S обновятся все NPC шаблона, без перезапуска"
                },
            )
        },
        left = { ItemPalette { id -> quickEquip(document, id) } },
        leftTitle = "Предметы",
        viewport = {
            if (template != null && ui.mode == 1) NpcLogic(template) else NpcPreview(document, ui)
        },
        bottom = { ClipStrip(document) },
        bottomTitle = "Анимации модели",
        details = { NpcDetails(document) },
    )
}

private fun quickEquip(document: NpcDocument, id: String) {
    val size = document.effective.inventory().size()
    if (size > 0) {
        val items = inventoryArray(document, size)
        val free = (0 until size).firstOrNull { items[it].asString.isBlank() }
        if (free != null) {
            items.set(free, JsonPrimitive(id))
            document.set("inventory.items", items, null)
            return
        }
    }
    document.set("equipment.mainhand", JsonPrimitive(id), null)
}

private fun ensureLogicFile(document: NpcTemplateDocument) {
    val id = document.logicFileId
    if (ProjectPack.containsData(id) || ScriptDocument.hasDraft(id)) return
    val onServer = Minecraft.getInstance().singleplayerServer?.resourceManager?.getResource(id)?.isPresent == true
    if (onServer) return
    ScriptDocument.putDraft(id, logicTemplate(document))
}

private fun logicTemplate(document: NpcTemplateDocument): String {
    val story = "npc_" + document.templateId.path.replace('/', '_')
    return """
        |story $story {
        |
        |    npc "${document.templateId}" {
        |        onInteract {
        |            play_sound "minecraft:entity.villager.ambient"
        |        }
        |        onShiftInteract {
        |        }
        |    }
        |}
        |""".trimMargin()
}

@Composable
private fun NpcLogic(document: NpcTemplateDocument) {
    val script = remember(document) {
        val id = document.logicFileId
        val had = ProjectPack.containsData(id) || ScriptDocument.hasDraft(id) ||
            Minecraft.getInstance().singleplayerServer?.resourceManager?.getResource(id)?.isPresent == true
        ensureLogicFile(document)
        val doc = AssetDocuments.acquire(document.scriptEntry()) as? ScriptDocument
        doc?.onEdited = { document.markScriptChanged() }
        document.script = doc
        if (!had && doc != null) document.markScriptChanged()
        doc
    }
    DisposableEffect(document) {
        onDispose {
            script?.onEdited = null
            if (document.script === script) document.script = null
            script?.let { AssetDocuments.release(it.entry.key) }
        }
    }
    if (script == null) {
        EmptyHint("Не удалось открыть файл логики")
        return
    }
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
        Text(
            "Логика срабатывает, когда во «Взаимодействии» выбрано «Логика .sme»",
            modifier = Modifier.width(UiLength.Percent(100f)).padding(6f, 3f).textStyle(UiTextRole.CAPTION, LocalUiTheme.current.colors.textMuted),
        )
        Box(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f)) { ScriptCodePane(script) }
    }
}

private fun previewEntity(ui: NpcUi): NpcEntity? {
    val level = Minecraft.getInstance().level ?: return null
    if (ui.preview == null || ui.previewLevel !== level) {
        ui.preview = ModEntities.NPC.get().create(level)
        ui.previewLevel = level
        ui.created = System.nanoTime()
    }
    return ui.preview
}

private fun syncPreview(npc: NpcEntity, template: NpcTemplate) {
    val a = template.appearance()
    npc.setModelName(a.model().ifBlank { "player_model" })
    npc.setSkinOwner(a.skin())
    npc.customName = if (a.displayName().isBlank()) null else Component.literal(a.displayName())
    npc.setNpcScale(a.scale())
    if (a.bodyWidth() > 0f) npc.setBodyWidth(a.bodyWidth()) else npc.resetBodyWidth()
    npc.setAnimation(a.animation())
    npc.setAnimationMode(NpcAnimationMode.valueOf(a.animationMode().uppercase(Locale.ROOT)))
    npc.setGlowingTag(a.glowing())
    for (slot in NpcTemplate.SLOTS) {
        npc.setItemSlot(NpcTemplateApplier.slotOf(slot), template.equipment().slot(slot).toStack())
    }
    npc.setOnGround(true)
}

@Composable
private fun NpcPreview(document: NpcDocument, ui: NpcUi) {
    val colors = LocalUiTheme.current.colors
    val npc = previewEntity(ui)
    if (npc == null) {
        EmptyHint("Превью доступно в мире")
        return
    }
    val template = document.effective
    remember(document.revision, npc) { syncPreview(npc, template) }
    LaunchedEffect(npc) {
        while (true) {
            withFrameNanos { }
            npc.tickCount = ((System.nanoTime() - ui.created) / 50_000_000L).toInt()
        }
    }
    Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).background(0xFF1A1E25.toInt())) {
        Entity(
            npc,
            rotation = UiEntityRotation.Drag(25f, 8f),
            clip = document.previewClip,
            clipMode = NpcAnimationMode.LOOP,
            modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).cursor(UiCursorShape.RESIZE_ALL),
        )
        Column(modifier = Modifier.align(UiAlign.START, UiAlign.START).padding(10f).gap(2f)) {
            Text(template.appearance().displayName().ifBlank { "Без имени" }, modifier = Modifier.textWrap(false).fontStyle(bold = true))
            Text(
                (document.templateId?.toString() ?: "без шаблона") + if (document is NpcInstanceDocument) " · экземпляр" else " · шаблон",
                modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, colors.textMuted),
            )
        }
        Column(
            modifier = Modifier.align(UiAlign.END, UiAlign.START).padding(10f).gap(1f).borderRadius(3f)
                .background(withAlpha(0xFF000000.toInt(), 0x50)),
        ) {
            StatRow("Здоровье", formatShort(template.stats().health().toDouble()))
            StatRow("Режим", NpcProperties.MODE_TITLES[template.behavior().mode()] ?: template.behavior().mode())
            StatRow("ИИ-компонентов", template.behavior().enabledCount().toString())
            StatRow("Размер", "${formatShort(npc.bbWidth.toDouble())} × ${formatShort(npc.bbHeight.toDouble())}")
            StatRow("Экипировка", "${template.equipment().slots().size} / 6")
            StatRow("ПКМ", NpcProperties.ACTION_TITLES[template.interaction().onInteract().type()] ?: "—")
        }
        Text(
            if (document.previewClip != null) "Клип: ${document.previewClip} · клик по нему внизу — стоп" else "Тяните мышью — вращение",
            modifier = Modifier.align(UiAlign.START, UiAlign.END).padding(10f).textWrap(false).textStyle(UiTextRole.CAPTION, colors.textMuted),
        )
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    val colors = LocalUiTheme.current.colors
    Row(modifier = Modifier.width(UiLength.Px(150f)).padding(6f, 1f).gap(6f)) {
        Text(label, modifier = Modifier.grow(1f).textWrap(false).textStyle(UiTextRole.CAPTION, colors.textMuted))
        Text(value, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION))
    }
}

private fun formatShort(value: Double): String =
    if (value == Math.floor(value)) value.toLong().toString() else String.format(Locale.ROOT, "%.2f", value)

@Composable
private fun ClipStrip(document: NpcDocument) {
    val colors = LocalUiTheme.current.colors
    val model = document.effective.appearance().model()
    val clips = remember(model) { NpcProperties.clips(model) }
    if (clips.isEmpty()) {
        Text(
            "У модели «$model» нет своих клипов — работает контроллер (ходьба, стойка, атака)",
            modifier = Modifier.padding(8f).textStyle(UiTextRole.CAPTION, colors.textMuted),
        )
        return
    }
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(6f).gap(4f)) {
        Text(
            "Клик — проиграть в превью · ПКМ — сделать основной анимацией NPC",
            modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted),
        )
        FlowRow(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f)) {
            val main = document.effective.appearance().animation()
            for (clip in clips) {
                val playing = document.previewClip == clip
                Row(
                    modifier = Modifier
                        .padding(7f, 3f)
                        .gap(4f)
                        .alignItems(UiAlign.START, UiAlign.CENTER)
                        .borderRadius(9f)
                        .background(if (playing) withAlpha(colors.accent, 0x90) else 0xFF2A2F38.toInt())
                        .border(1f, if (clip == main) colors.accent else withAlpha(colors.border, 0x60), 9f)
                        .cursor(UiCursorShape.POINTER)
                        .hovered { background(withAlpha(colors.accent, 0x50)) }
                        .onClick { event ->
                            if (event.button == 1) {
                                document.set("appearance.animation", if (clip == main) "" else clip)
                            } else {
                                document.previewClip = if (playing) null else clip
                            }
                        },
                ) {
                    Icon(if (playing) "pause" else "play", 8f, colors.text)
                    Text(clip, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION))
                }
            }
        }
    }
}

@Composable
private fun NpcDetails(document: NpcDocument) {
    document.revision
    EquipmentSection(document)
    InventorySection(document)
    AttributesSection(document)
    PatrolSection(document)
}

@Composable
private fun SectionHeader(document: NpcDocument, path: String, hint: String) {
    val colors = LocalUiTheme.current.colors
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
        Text(hint, modifier = Modifier.grow(1f).textStyle(UiTextRole.CAPTION, colors.textMuted))
        if (document is NpcInstanceDocument && document.isOverridden(path)) {
            Text("override", modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, colors.accent))
            ToolbarButton("undo", null, "Вернуть значение шаблона") { document.reset(path) }
        }
    }
}

@Composable
private fun EquipmentSection(document: NpcDocument) {
    DetailsSection("Экипировка") {
        SectionHeader(document, "equipment", "перетащите предмет из палитры; ПКМ — снять")
        FlowRow(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f)) {
            for (slot in NpcTemplate.SLOTS) {
                Column(modifier = Modifier.gap(1f).alignItems(UiAlign.CENTER, UiAlign.START)) {
                    ItemSlot(
                        stackId = document.effective.equipment().slot(slot).let { if (it.isEmpty) "" else it.id() },
                        onDrop = { id -> document.set("equipment.$slot", JsonPrimitive(id), null) },
                        onClear = { document.set("equipment.$slot", JsonPrimitive(""), null) },
                    )
                    Text(
                        NpcProperties.SLOT_TITLES[slot] ?: slot,
                        modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, LocalUiTheme.current.colors.textMuted),
                    )
                }
            }
        }
    }
}

private fun inventoryArray(document: NpcDocument, size: Int): JsonArray {
    val result = JsonArray()
    val items = document.effective.inventory().items()
    for (index in 0 until size) {
        val stack = items.getOrNull(index)
        result.add(if (stack == null || stack.isEmpty) "" else stack.id())
    }
    return result
}

@Composable
private fun InventorySection(document: NpcDocument) {
    val size = document.effective.inventory().size()
    if (size <= 0) return
    DetailsSection("Инвентарь: стартовые предметы") {
        SectionHeader(document, "inventory.items", "выдаются при появлении NPC; размер — в «Инвентарь» выше")
        val items = document.effective.inventory().items()
        for (rowStart in 0 until size step COLUMNS) {
            Row(modifier = Modifier.gap(1f)) {
                for (index in rowStart until minOf(size, rowStart + COLUMNS)) {
                    val stack = items.getOrNull(index)
                    ItemSlot(
                        stackId = if (stack == null || stack.isEmpty) "" else stack.id(),
                        onDrop = { id ->
                            val array = inventoryArray(document, size)
                            array.set(index, JsonPrimitive(id))
                            document.set("inventory.items", array, null)
                        },
                        onClear = {
                            val array = inventoryArray(document, size)
                            array.set(index, JsonPrimitive(""))
                            document.set("inventory.items", array, null)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ItemSlot(stackId: String, onDrop: (String) -> Unit, onClear: () -> Unit) {
    val colors = LocalUiTheme.current.colors
    Box(
        modifier = Modifier
            .size(UiLength.Px(SLOT), UiLength.Px(SLOT))
            .centerItems()
            .borderRadius(2f)
            .background(0xFF2A2F38.toInt())
            .border(1f, if (stackId.isEmpty()) withAlpha(colors.accent, 0x50) else withAlpha(colors.border, 0x90), 2f)
            .cursor(UiCursorShape.POINTER)
            .hovered { background(withAlpha(colors.accent, 0x40)) }
            .dragOver { background(withAlpha(colors.accent, 0x90)) }
            .onClick { event -> if (event.button == 1 && stackId.isNotEmpty()) onClear() }
            .dropTarget(
                accepts = { payload -> payload is ItemDrag },
                onDrop = { payload, _ ->
                    val drag = payload as? ItemDrag ?: return@dropTarget false
                    onDrop(drag.id)
                    true
                },
            ),
    ) {
        if (stackId.isEmpty()) {
            Icon("add", 8f, withAlpha(colors.textMuted, 0x90))
        } else {
            Item(stackId, tooltip = true, decorations = false, modifier = Modifier.size(UiLength.Px(SLOT - 4f), UiLength.Px(SLOT - 4f)))
        }
    }
}

private val ATTRIBUTE_TITLES = mapOf(
    "minecraft:generic.movement_speed" to "Скорость",
    "minecraft:generic.attack_damage" to "Урон",
    "minecraft:generic.armor" to "Броня",
    "minecraft:generic.armor_toughness" to "Прочность брони",
    "minecraft:generic.knockback_resistance" to "Сопротивление отбросу",
    "minecraft:generic.attack_knockback" to "Отбрасывание",
    "minecraft:generic.follow_range" to "Дальность слежения",
    "minecraft:generic.attack_speed" to "Скорость атаки",
)

private fun attributeTitle(id: String): String = ATTRIBUTE_TITLES[id] ?: id.substringAfter(':').removePrefix("generic.")

@Composable
private fun AttributesSection(document: NpcDocument) {
    val colors = LocalUiTheme.current.colors
    DetailsSection("Атрибуты") {
        SectionHeader(document, "stats.attributes", "базовые значения; здоровье — в «Статах»")
        val attributes = document.effective.stats().attributes()
        for ((id, value) in attributes) {
            Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                Text(attributeTitle(id), modifier = Modifier.width(UiLength.Px(84f)).textStyle(UiTextRole.BODY).textOverflow(UiTextOverflow.ELLIPSIS).foreground(colors.textMuted))
                Box(modifier = Modifier.grow(1f)) {
                    NumberInput(value, 3, document.editable) { next ->
                        document.set("stats.attributes", attributesWith(attributes) { it.addProperty(id, next) }, "attr:$id")
                    }
                }
                ToolbarButton("delete", null, "Убрать атрибут — вернётся значение по умолчанию") {
                    document.set("stats.attributes", attributesWith(attributes) { it.remove(id) }, null)
                }
            }
        }
        val available = remember(attributes.keys) {
            ForgeRegistries.ATTRIBUTES.entries
                .map { it.key.location().toString() }
                .filter { it !in attributes && it != "minecraft:generic.max_health" }
                .sortedBy { (if (it in ATTRIBUTE_TITLES) "0" else "1") + it }
        }
        Dropdown(
            options = available,
            selected = null,
            onSelect = { id ->
                val attribute = ForgeRegistries.ATTRIBUTES.getValue(ResourceLocation(id))
                val default = attribute?.defaultValue ?: 0.0
                document.set("stats.attributes", attributesWith(attributes) { it.addProperty(id, default) }, null)
            },
            label = { "${attributeTitle(it)} ($it)" },
            placeholder = "+ добавить атрибут…",
            enabled = document.editable,
            modifier = Modifier.width(UiLength.Percent(100f)),
        )
    }
}

private fun attributesWith(attributes: Map<String, Double>, edit: (JsonObject) -> Unit): JsonObject {
    val json = JsonObject()
    attributes.forEach { (id, value) -> json.addProperty(id, value) }
    edit(json)
    return json
}

@Composable
private fun PatrolSection(document: NpcDocument) {
    val patrol = document.effective.behavior().patrol()
    if (!patrol.enabled()) return
    val colors = LocalUiTheme.current.colors
    DetailsSection("Патруль: точки") {
        SectionHeader(document, "behavior.patrol.points", "смещения от дома NPC в блоках; ожидание — в тиках (20 = 1 с)")
        val points = patrol.points()
        points.forEachIndexed { index, point ->
            Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(2f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                Text("${index + 1}", modifier = Modifier.width(UiLength.Px(12f)).textStyle(UiTextRole.CAPTION, colors.textMuted))
                for (axis in 0..3) {
                    val value = when (axis) {
                        0 -> point.x()
                        1 -> point.y()
                        2 -> point.z()
                        else -> point.waitTicks().toDouble()
                    }
                    Box(modifier = Modifier.grow(1f)) {
                        NumberInput(value, if (axis == 3) 0 else 1, document.editable, min = if (axis == 3) 0.0 else -256.0, max = if (axis == 3) 12000.0 else 256.0) { next ->
                            document.set("behavior.patrol.points", pointsWith(points) { list ->
                                val p = list[index]
                                list[index] = when (axis) {
                                    0 -> NpcTemplate.PatrolPoint(next, p.y(), p.z(), p.waitTicks())
                                    1 -> NpcTemplate.PatrolPoint(p.x(), next, p.z(), p.waitTicks())
                                    2 -> NpcTemplate.PatrolPoint(p.x(), p.y(), next, p.waitTicks())
                                    else -> NpcTemplate.PatrolPoint(p.x(), p.y(), p.z(), next.toInt())
                                }
                            }, "patrol:$index:$axis")
                        }
                    }
                }
                ToolbarButton("delete", null, "Убрать точку") {
                    document.set("behavior.patrol.points", pointsWith(points) { it.removeAt(index) }, null)
                }
            }
        }
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f)) {
            ToolbarButton("add", "Точка", "Добавить точку в двух блоках от последней") {
                val last = points.lastOrNull()
                document.set("behavior.patrol.points", pointsWith(points) {
                    it += NpcTemplate.PatrolPoint((last?.x() ?: 0.0) + 2.0, last?.y() ?: 0.0, last?.z() ?: 0.0, 0)
                }, null)
            }
            if (document is NpcInstanceDocument) {
                ToolbarButton("target", "Где я стою", "Добавить точку там, где сейчас стоит игрок") {
                    val npc = document.entity() ?: return@ToolbarButton
                    val player = Minecraft.getInstance().player ?: return@ToolbarButton
                    val home = npc.home()
                    document.set("behavior.patrol.points", pointsWith(points) {
                        it += NpcTemplate.PatrolPoint(
                            Math.round((player.x - home.x - 0.5) * 2.0) / 2.0,
                            Math.round(player.y - home.y).toDouble(),
                            Math.round((player.z - home.z - 0.5) * 2.0) / 2.0,
                            0,
                        )
                    }, null)
                }
            }
        }
    }
}

private fun pointsWith(points: List<NpcTemplate.PatrolPoint>, edit: (MutableList<NpcTemplate.PatrolPoint>) -> Unit): JsonArray {
    val list = points.toMutableList()
    edit(list)
    val array = JsonArray()
    for (point in list) {
        array.add(JsonObject().also {
            it.addProperty("x", point.x())
            it.addProperty("y", point.y())
            it.addProperty("z", point.z())
            if (point.waitTicks() > 0) it.addProperty("wait", point.waitTicks())
        })
    }
    return array
}
