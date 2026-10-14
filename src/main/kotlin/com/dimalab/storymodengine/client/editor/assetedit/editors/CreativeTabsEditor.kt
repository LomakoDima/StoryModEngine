package com.dimalab.storymodengine.client.editor.assetedit.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.dimalab.storymodengine.client.creative.CreativeTabContents
import com.dimalab.storymodengine.client.creative.CreativeTabDefinition
import com.dimalab.storymodengine.client.editor.assetedit.AssetEditorParts
import com.dimalab.storymodengine.client.editor.assetedit.BigToolButton
import com.dimalab.storymodengine.client.editor.assetedit.CommitTextField
import com.dimalab.storymodengine.client.editor.assetedit.DetailsSection
import com.dimalab.storymodengine.client.editor.assetedit.EmptyHint
import com.dimalab.storymodengine.client.editor.assetedit.HeaderLabel
import com.dimalab.storymodengine.client.editor.assetedit.ToolbarButton
import com.dimalab.storymodengine.client.editor.assetedit.ToolbarDivider
import com.dimalab.storymodengine.client.editor.assetedit.docs.CreativeSlotZone
import com.dimalab.storymodengine.client.editor.assetedit.docs.CreativeTabsDocument
import com.dimalab.storymodengine.client.editor.assetedit.recipe.ItemDrag
import com.dimalab.storymodengine.client.editor.ui.EditorNotifications
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.ContextMenuArea
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.Image
import com.dimalab.storymodengine.client.ui.Item
import com.dimalab.storymodengine.client.ui.LazyColumn
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.SegmentedControl
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiDragOffer
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.centerItems
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.dragOver
import com.dimalab.storymodengine.client.ui.dragSource
import com.dimalab.storymodengine.client.ui.dropTarget
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.menu
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.opacity
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.shrink
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.item.ItemStack

class CreativeTabDrag(val id: ResourceLocation)

class CreativeSlotDrag(val tab: ResourceLocation, val zone: CreativeSlotZone, val index: Int)

private const val SLOT = 22f
private const val COLUMNS = 9

private sealed interface ContentRow {
    class Label(val text: String, val hint: String? = null) : ContentRow
    class Editable(val zone: CreativeSlotZone, val start: Int, val entries: List<CreativeTabDefinition.Entry>, val trailing: Boolean) : ContentRow
    class Preview(val stacks: List<ItemStack>) : ContentRow
    class Note(val text: String) : ContentRow
}

@Composable
fun rememberCreativeTabsParts(document: CreativeTabsDocument): AssetEditorParts {
    if (document.error != null) return AssetEditorParts(viewport = { EmptyHint(document.error ?: "") })
    document.revision
    val selected = document.selectedTab
    return AssetEditorParts(
        actions = {
            BigToolButton("add", "Вкладка", "Создать свою вкладку после выбранной") { document.createTab() }
            BigToolButton("duplicate", "Копия", "Дублировать выбранную вкладку SME", enabled = selected != null && document.isCustom(selected)) {
                selected?.let { document.duplicate(it) }
            }
            BigToolButton("delete", "Удалить", "Удалить вкладку из «SME Project». Вкладки модов и ванили можно только скрыть",
                enabled = selected != null && document.canDelete(selected)) {
                selected?.let { document.delete(it) }
            }
            ToolbarDivider()
            BigToolButton("game_view", "Креатив", "Открыть инвентарь креатива (редактор закроется)") { openCreative(document) }
        },
        header = {
            HeaderLabel("Перетаскивайте вкладки слева, предметы — из палитры снизу или из браузера контента")
            Box(modifier = Modifier.grow(1f))
            HeaderLabel("применяется по Ctrl+S, без перезапуска")
        },
        left = { TabList(document) },
        leftTitle = "Вкладки",
        viewport = { TabContents(document) },
        bottom = { ItemPalette { id -> document.addToSelected(id) } },
        bottomTitle = "Предметы",
        details = { RulesDetails(document) },
    )
}

private fun openCreative(document: CreativeTabsDocument) {
    val minecraft = Minecraft.getInstance()
    val player = minecraft.player ?: return
    if (minecraft.gameMode?.hasInfiniteItems() != true) {
        EditorNotifications.warning("Не творческий режим", "Креатив открывается только в творческом режиме")
        return
    }
    if (document.dirty) EditorNotifications.warning("Не сохранено", "Несохранённые изменения появятся после Ctrl+S")
    minecraft.setScreen(CreativeModeInventoryScreen(player, player.connection.enabledFeatures(), minecraft.options.operatorItemsTab().get()))
}

@Composable
private fun TabList(document: CreativeTabsDocument) {
    val colors = LocalUiTheme.current.colors
    document.revision
    val order = document.order
    val hidden = document.hidden
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(2f).gap(1f).scrollable()) {
        var visibleIndex = 0
        for (id in order) {
            val isHidden = id in hidden
            if (!isHidden) {
                if (visibleIndex % 10 == 0) {
                    Text(
                        "Страница ${visibleIndex / 10 + 1}",
                        modifier = Modifier.padding(4f, if (visibleIndex == 0) 1f else 6f, 4f, 1f).textStyle(UiTextRole.CAPTION, colors.textMuted),
                    )
                }
                visibleIndex++
            }
            TabRow(document, id, isHidden)
        }
    }
}

@Composable
private fun TabRow(document: CreativeTabsDocument, id: ResourceLocation, isHidden: Boolean) {
    val colors = LocalUiTheme.current.colors
    val selected = document.selectedTab == id
    val custom = document.isCustom(id)
    val title = document.titleOf(id)
    ContextMenuArea(menu = {
        menu {
            item("Дублировать", image = "duplicate", enabled = custom) { document.duplicate(id) }
            item("Удалить", image = "delete", enabled = document.canDelete(id)) { document.delete(id) }
            check("Скрыта", isHidden) { value -> document.setHidden(id, value) }
            separator()
            item("Копировать ID", image = "copy") { Minecraft.getInstance().keyboardHandler.clipboard = id.toString() }
        }
    }, modifier = Modifier.width(UiLength.Percent(100f))) {
        Row(
            modifier = Modifier
                .width(UiLength.Percent(100f))
                .padding(4f, 2f)
                .gap(4f)
                .alignItems(UiAlign.START, UiAlign.CENTER)
                .borderRadius(3f)
                .background(if (selected) withAlpha(colors.accent, 0x60) else 0)
                .cursor(UiCursorShape.POINTER)
                .hovered { background(if (selected) withAlpha(colors.accent, 0x80) else colors.surfaceHover) }
                .dragOver { background(withAlpha(colors.accent, 0x50)) }
                .onClick { document.select(id) }
                .dragSource { start ->
                    if (start.button != 0) return@dragSource null
                    UiDragOffer(CreativeTabDrag(id)) {
                        Box(modifier = Modifier.padding(5f, 3f).borderRadius(3f).background(0xE0202630.toInt()).border(1f, colors.accent, 3f)) {
                            Text(title, modifier = Modifier.textWrap(false))
                        }
                    }
                }
                .dropTarget(
                    accepts = { payload -> payload is CreativeTabDrag && payload.id != id },
                    onDrop = { payload, event ->
                        val drag = payload as? CreativeTabDrag ?: return@dropTarget false
                        document.move(drag.id, id, event.height > 0f && event.localY > event.height / 2f)
                        true
                    },
                ),
        ) {
            ToolbarButton(if (isHidden) "eye_off" else "eye", null, if (isHidden) "Показать в креативе" else "Скрыть из креатива") {
                document.setHidden(id, !isHidden)
            }
            TabIcon(document, id, 14f)
            Text(
                title,
                modifier = Modifier.grow(1f).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS)
                    .foreground(if (isHidden) colors.textMuted else colors.text),
            )
            Text(
                if (custom) "SME" else id.namespace,
                modifier = Modifier.shrink(false).textWrap(false).textStyle(UiTextRole.CAPTION, if (custom) colors.accent else colors.textMuted),
            )
        }
    }
}

@Composable
private fun TabIcon(document: CreativeTabsDocument, id: ResourceLocation, size: Float) {
    val texture = document.iconTextureOf(id)
    if (texture != null) {
        Image(texture.toString(), modifier = Modifier.size(UiLength.Px(size), UiLength.Px(size)))
    } else {
        Item(document.iconOf(id), tooltip = false, decorations = false, modifier = Modifier.size(UiLength.Px(size), UiLength.Px(size)))
    }
}

@Composable
private fun TabContents(document: CreativeTabsDocument) {
    val id = document.selectedTab
    if (id == null) {
        EmptyHint("Выберите вкладку слева или создайте новую")
        return
    }
    val colors = LocalUiTheme.current.colors
    val revision = document.revision
    val rows = remember(document, id, revision) { buildRows(document, id) }
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(8f).gap(6f)) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(6f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            TabIcon(document, id, 20f)
            Column(modifier = Modifier.grow(1f).gap(1f)) {
                Text(document.titleOf(id), modifier = Modifier.textWrap(false).fontStyle(bold = true))
                Text(
                    "$id · " + (if (document.isCustom(id)) "вкладка SME" else "чужая вкладка: можно скрыть, переставить и дополнить"),
                    modifier = Modifier.textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS).textStyle(UiTextRole.CAPTION, colors.textMuted),
                )
            }
        }
        LazyColumn(gap = 2f, modifier = Modifier.width(UiLength.Percent(100f)).grow(1f)) {
            items(rows.size) { index ->
                when (val row = rows[index]) {
                    is ContentRow.Label -> SectionLabel(row.text, row.hint)
                    is ContentRow.Editable -> EditableRow(document, id, row)
                    is ContentRow.Preview -> PreviewRow(row.stacks)
                    is ContentRow.Note -> Text(row.text, modifier = Modifier.padding(2f).textStyle(UiTextRole.CAPTION, colors.textMuted))
                }
            }
        }
    }
}

private fun buildRows(document: CreativeTabsDocument, id: ResourceLocation): List<ContentRow> {
    val rows = ArrayList<ContentRow>()
    val minecraft = Minecraft.getInstance()
    val features = minecraft.player?.connection?.enabledFeatures()
    val holders = minecraft.level?.registryAccess()
    val definition = document.definitions[id]
    if (definition != null) {
        rows += ContentRow.Label("Вручную", "перетащите предметы сюда; ПКМ по слоту — убрать, перетаскивание — порядок")
        rows += editableRows(CreativeSlotZone.MANUAL, definition.items())
        definition.rules().forEach { rule ->
            val stacks = CreativeTabContents.rule(rule, features, holders)
            rows += ContentRow.Label("По правилу: ${ruleTitle(rule)}", "${stacks.size} шт. · правила настраиваются в «Деталях»")
            if (stacks.isEmpty()) rows += ContentRow.Note("Правило ничего не нашло")
            rows += stacks.chunked(COLUMNS).map { ContentRow.Preview(it) }
        }
        if (definition.items().isEmpty() && definition.rules().isEmpty()) {
            rows += ContentRow.Note("Пустая вкладка не показывается в креативе")
        }
    } else {
        val additions = document.entriesOf(id, CreativeSlotZone.ADDITIONS)
        rows += ContentRow.Label("Добавлено проектом", "встанут в конец вкладки")
        rows += editableRows(CreativeSlotZone.ADDITIONS, additions)
        val own = document.tab(id)?.displayItems?.toList().orEmpty()
        val additionIds = additions.map { it.id() }.toSet()
        val base = own.filter { stack -> net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.item)?.toString() !in additionIds }
        rows += ContentRow.Label("Предметы вкладки", "${base.size} шт. · только просмотр")
        if (base.isEmpty()) rows += ContentRow.Note("Содержимое появится, когда вы будете в мире")
        rows += base.chunked(COLUMNS).map { ContentRow.Preview(it) }
    }
    return rows
}

private fun editableRows(zone: CreativeSlotZone, entries: List<CreativeTabDefinition.Entry>): List<ContentRow> {
    val rows = ArrayList<ContentRow>()
    val chunks = entries.chunked(COLUMNS)
    chunks.forEachIndexed { index, chunk ->
        rows += ContentRow.Editable(zone, index * COLUMNS, chunk, trailing = index == chunks.lastIndex && chunk.size < COLUMNS)
    }
    if (chunks.isEmpty() || chunks.last().size == COLUMNS) rows += ContentRow.Editable(zone, entries.size, emptyList(), trailing = true)
    return rows
}

private fun ruleTitle(rule: CreativeTabDefinition.Rule): String = when (rule.type()) {
    CreativeTabDefinition.RULE_PROJECT_ITEMS -> "все предметы проекта"
    CreativeTabDefinition.RULE_NAMESPACE -> "все предметы ${rule.value().ifBlank { "?" }}"
    CreativeTabDefinition.RULE_TAG -> "тег #${rule.value().removePrefix("#").ifBlank { "?" }}"
    else -> rule.type()
}

@Composable
private fun SectionLabel(text: String, hint: String?) {
    val colors = LocalUiTheme.current.colors
    Row(modifier = Modifier.width(UiLength.Percent(100f)).padding(0f, 6f, 0f, 1f).gap(6f).alignItems(UiAlign.START, UiAlign.END)) {
        Text(text, modifier = Modifier.textWrap(false).fontStyle(bold = true).textStyle(UiTextRole.BODY, colors.text))
        if (hint != null) Text(hint, modifier = Modifier.textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS).textStyle(UiTextRole.CAPTION, colors.textMuted))
    }
}

@Composable
private fun EditableRow(document: CreativeTabsDocument, tab: ResourceLocation, row: ContentRow.Editable) {
    Row(modifier = Modifier.gap(1f)) {
        row.entries.forEachIndexed { offset, entry -> EditableSlot(document, tab, row.zone, row.start + offset, entry) }
        if (row.trailing) EditableSlot(document, tab, row.zone, row.start + row.entries.size, null)
    }
}

@Composable
private fun EditableSlot(document: CreativeTabsDocument, tab: ResourceLocation, zone: CreativeSlotZone, index: Int, entry: CreativeTabDefinition.Entry?) {
    val colors = LocalUiTheme.current.colors
    val selected = entry != null && document.selectedZone == zone && document.selectedSlot == index
    val stack = remember(entry) { entry?.toStack() }
    Box(
        modifier = Modifier
            .size(UiLength.Px(SLOT), UiLength.Px(SLOT))
            .centerItems()
            .borderRadius(2f)
            .background(if (selected) withAlpha(colors.accent, 0x70) else 0xFF2A2F38.toInt())
            .border(1f, if (entry == null) withAlpha(colors.accent, 0x60) else withAlpha(colors.border, 0x90), 2f)
            .cursor(UiCursorShape.POINTER)
            .hovered { background(withAlpha(colors.accent, 0x40)) }
            .dragOver { background(withAlpha(colors.accent, 0x90)) }
            .onClick { event ->
                if (entry == null) return@onClick
                if (event.button == 1) document.removeItem(tab, zone, index) else document.selectSlot(zone, index)
            }
            .then(
                if (entry != null) {
                    Modifier.dragSource { start ->
                        if (start.button != 0) return@dragSource null
                        UiDragOffer(CreativeSlotDrag(tab, zone, index)) {
                            Box(modifier = Modifier.padding(3f).borderRadius(3f).background(0xE0202630.toInt())) {
                                if (stack != null) Item(stack, tooltip = false, decorations = false)
                            }
                        }
                    }
                } else {
                    Modifier
                },
            )
            .dropTarget(
                accepts = { payload -> payload is ItemDrag || (payload is CreativeSlotDrag && payload.tab == tab && payload.zone == zone) },
                onDrop = { payload, _ ->
                    when (payload) {
                        is ItemDrag -> document.insertItem(tab, zone, payload.id, index)
                        is CreativeSlotDrag -> document.moveItem(tab, zone, payload.index, index)
                    }
                    true
                },
            ),
    ) {
        when {
            entry == null -> Icon("add", 8f, withAlpha(colors.textMuted, 0x90))
            stack == null -> Icon("warning", 9f, colors.warning)
            else -> Item(stack, tooltip = true, decorations = false, modifier = Modifier.size(UiLength.Px(SLOT - 4f), UiLength.Px(SLOT - 4f)))
        }
    }
}

@Composable
private fun PreviewRow(stacks: List<ItemStack>) {
    Row(modifier = Modifier.gap(1f).opacity(0.75f)) {
        for (stack in stacks) {
            Box(
                modifier = Modifier
                    .size(UiLength.Px(SLOT), UiLength.Px(SLOT))
                    .centerItems()
                    .borderRadius(2f)
                    .background(0xFF22262D.toInt()),
            ) {
                Item(stack, tooltip = true, decorations = false, modifier = Modifier.size(UiLength.Px(SLOT - 4f), UiLength.Px(SLOT - 4f)))
            }
        }
    }
}

private val RULE_TYPES = CreativeTabDefinition.RULE_TYPES
private val RULE_LABELS = listOf("Проект", "Namespace", "Тег")

@Composable
private fun RulesDetails(document: CreativeTabsDocument) {
    document.revision
    val id = document.selectedTab ?: return
    val definition = document.definitions[id] ?: return
    val colors = LocalUiTheme.current.colors
    DetailsSection("Правила") {
        Text(
            "Предметы по правилам встают после ручного списка",
            modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.textMuted),
        )
        definition.rules().forEachIndexed { index, rule ->
            Column(
                modifier = Modifier.width(UiLength.Percent(100f)).padding(4f).gap(3f).borderRadius(3f).background(withAlpha(0xFF000000.toInt(), 0x30)),
            ) {
                Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                    SegmentedControl(RULE_LABELS, RULE_TYPES.indexOf(rule.type()).coerceAtLeast(0), { selected ->
                        val type = RULE_TYPES[selected]
                        val value = when (type) {
                            CreativeTabDefinition.RULE_NAMESPACE -> rule.value().ifBlank { document.namespace }
                            CreativeTabDefinition.RULE_TAG -> rule.value().ifBlank { "minecraft:swords" }
                            else -> ""
                        }
                        document.setRules(id, definition.rules().toMutableList().also { it[index] = CreativeTabDefinition.Rule(type, value) })
                    }, segmentWidth = 58f)
                    Box(modifier = Modifier.grow(1f))
                    ToolbarButton("delete", null, "Убрать правило") {
                        document.setRules(id, definition.rules().toMutableList().also { it.removeAt(index) })
                    }
                }
                if (rule.type() != CreativeTabDefinition.RULE_PROJECT_ITEMS) {
                    CommitTextField(rule.value(), true) { value ->
                        document.setRules(id, definition.rules().toMutableList().also { it[index] = CreativeTabDefinition.Rule(rule.type(), value.trim()) })
                    }
                    Text(
                        if (rule.type() == CreativeTabDefinition.RULE_TAG) "id тега предметов, например minecraft:logs" else "namespace мода, например minecraft",
                        modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted),
                    )
                }
            }
        }
        ToolbarButton("add", "Добавить правило", "Добавить правило наполнения") {
            val type = if (definition.rules().none { it.type() == CreativeTabDefinition.RULE_PROJECT_ITEMS }) CreativeTabDefinition.RULE_PROJECT_ITEMS else CreativeTabDefinition.RULE_NAMESPACE
            document.setRules(id, definition.rules() + CreativeTabDefinition.Rule(type, if (type == CreativeTabDefinition.RULE_NAMESPACE) document.namespace else ""))
        }
    }
}
