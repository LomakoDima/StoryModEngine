package com.dimalab.storymodengine.client.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import com.dimalab.storymodengine.api.ui.annotation.UiScreen
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Button
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.ContextMenuArea
import com.dimalab.storymodengine.client.ui.Grid
import com.dimalab.storymodengine.client.ui.Item
import com.dimalab.storymodengine.client.ui.LazyColumn
import com.dimalab.storymodengine.client.ui.LocalUiDrag
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.SortableColumn
import com.dimalab.storymodengine.client.ui.Tabs
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiDragOffer
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiMenu
import com.dimalab.storymodengine.client.ui.UiScreenDefinition
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.dragOver
import com.dimalab.storymodengine.client.ui.dragSource
import com.dimalab.storymodengine.client.ui.dropTarget
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.items
import com.dimalab.storymodengine.client.ui.menu
import com.dimalab.storymodengine.client.ui.opacity
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.rememberLazyListState
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import kotlin.math.min

@UiScreen("interaction_test")
fun defineInteractionTest(): UiScreenDefinition = UiScreenDefinition(
    id = "interaction_test",
    closeOnEscape = true,
    content = {
        val colors = LocalUiTheme.current.colors
        var tab by remember { mutableStateOf(0) }
        var status by remember { mutableStateOf("—") }

        Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
            Column(
                modifier = Modifier
                    .align(UiAlign.CENTER, UiAlign.CENTER)
                    .size(UiLength.Px(380f), UiLength.Px(250f))
                    .padding(10f)
                    .gap(8f)
                    .background(0xF01B2028.toInt())
                    .border(1f, 0xFF5A6474.toInt(), radius = 8f)
                    .foreground(colors.text),
            ) {
                Tabs(listOf("Инвентарь", "Сортировка", "Меню", "10 000 строк"), tab, { tab = it })
                when (tab) {
                    0 -> InventoryTab { status = it }
                    1 -> SortTab { status = it }
                    2 -> MenuTab { status = it }
                    else -> LazyTab()
                }
                Text("Последнее: $status", modifier = Modifier.foreground(colors.textMuted).fontSize(8f))
            }
        }
    },
)

private class SlotDrag(val slots: SnapshotStateList<ItemStack>, val index: Int, val amount: Int)

@Composable
private fun InventoryTab(report: (String) -> Unit) {
    val chest = remember { mutableStateListOf<ItemStack>().apply { addAll(sampleChest()) } }
    val bag = remember { mutableStateListOf<ItemStack>().apply { repeat(27) { add(ItemStack.EMPTY) } } }
    Text(
        "ЛКМ — весь стак, ПКМ — половина, Ctrl+ЛКМ — один. Esc или другая кнопка отменяют. ПКМ щелчком — меню слота.",
        modifier = Modifier.fontSize(8f).foreground(LocalUiTheme.current.colors.textMuted),
    )
    Row(modifier = Modifier.gap(12f)) {
        SlotGrid(chest, report)
        SlotGrid(bag, report)
    }
}

@Composable
private fun SlotGrid(slots: SnapshotStateList<ItemStack>, report: (String) -> Unit) {
    Grid(columns = 9, modifier = Modifier.gap(1f)) {
        for (index in slots.indices) {
            Slot(slots, index, report)
        }
    }
}

@Composable
private fun Slot(slots: SnapshotStateList<ItemStack>, index: Int, report: (String) -> Unit) {
    val colors = LocalUiTheme.current.colors
    val dragging = LocalUiDrag.current?.session?.payload as? SlotDrag
    val stack = slots[index]
    val taken = if (dragging != null && dragging.slots === slots && dragging.index == index) dragging.amount else 0

    ContextMenuArea(menu = { slotMenu(slots, index, report) }) {
        Box(
            modifier = Modifier
                .size(UiLength.Px(18f), UiLength.Px(18f))
                .padding(1f)
                .background(0xFF2B303A.toInt())
                .borderRadius(2f)
                .hovered { background(0xFF3A414E.toInt()) }
                .dragOver { background(withAlpha(colors.accent, 0x70)).border(1f, colors.accent, 2f) }
                .dragSource(onDragEnd = { end -> if (!end.dropped) report("перетаскивание отменено") }) { start ->
                    if (stack.isEmpty) {
                        null
                    } else {
                        val amount = when {
                            start.button == 1 -> (stack.count + 1) / 2
                            start.isControl -> 1
                            else -> stack.count
                        }
                        val preview = stack.copyWithCount(amount)
                        UiDragOffer(SlotDrag(slots, index, amount)) {
                            Item(preview, tooltip = false, modifier = Modifier.size(UiLength.Px(16f), UiLength.Px(16f)))
                        }
                    }
                }
                .dropTarget(
                    accepts = { it is SlotDrag },
                    onDrop = { payload, _ -> drop(payload as SlotDrag, slots, index, report) },
                ),
        ) {
            if (!stack.isEmpty && stack.count > taken) {
                Item(
                    stack.copyWithCount(stack.count - taken),
                    modifier = Modifier.size(UiLength.Px(16f), UiLength.Px(16f)).opacity(if (taken > 0) 0.5f else 1f),
                )
            }
        }
    }
}

private fun drop(drag: SlotDrag, target: SnapshotStateList<ItemStack>, to: Int, report: (String) -> Unit): Boolean {
    if (drag.slots === target && drag.index == to) {
        return false
    }
    val source = drag.slots[drag.index]
    if (source.isEmpty) {
        return false
    }
    val destination = target[to]
    val name = source.hoverName.string
    when {
        destination.isEmpty -> {
            target[to] = source.copyWithCount(drag.amount)
            drag.slots[drag.index] = remaining(source, drag.amount)
            report("положено: ${drag.amount} × $name")
        }
        ItemStack.isSameItemSameTags(destination, source) -> {
            val moved = min(destination.maxStackSize - destination.count, drag.amount)
            if (moved <= 0) {
                report("стак полон")
                return false
            }
            target[to] = destination.copyWithCount(destination.count + moved)
            drag.slots[drag.index] = remaining(source, moved)
            report("объединено: $moved × $name")
        }
        drag.amount == source.count -> {
            target[to] = source
            drag.slots[drag.index] = destination
            report("поменяны местами")
        }
        else -> {
            report("часть стака нельзя положить на другой предмет")
            return false
        }
    }
    return true
}

private fun remaining(stack: ItemStack, taken: Int): ItemStack =
    if (stack.count - taken <= 0) ItemStack.EMPTY else stack.copyWithCount(stack.count - taken)

private fun slotMenu(slots: SnapshotStateList<ItemStack>, index: Int, report: (String) -> Unit): UiMenu {
    val stack = slots[index]
    return menu {
        item(if (stack.isEmpty) "Пустой слот" else stack.hoverName.string, icon = stack.takeUnless { it.isEmpty }, enabled = false) {}
        separator()
        item("Разделить поровну", enabled = stack.count > 1) {
            val empty = slots.indexOfFirst { it.isEmpty }
            if (empty < 0) {
                report("нет свободного слота")
            } else {
                val half = stack.count / 2
                slots[empty] = stack.copyWithCount(half)
                slots[index] = stack.copyWithCount(stack.count - half)
                report("разделено")
            }
        }
        item("Выбросить", shortcut = "Q", enabled = !stack.isEmpty) {
            slots[index] = ItemStack.EMPTY
            report("выброшено")
        }
        item("Отсортировать") {
            val sorted = slots.filter { !it.isEmpty }.sortedBy { it.hoverName.string }
            for (i in slots.indices) slots[i] = sorted.getOrElse(i) { ItemStack.EMPTY }
            report("отсортировано")
        }
    }
}

private fun sampleChest(): List<ItemStack> {
    val items = listOf(
        ItemStack(Items.DIAMOND, 12), ItemStack(Items.IRON_INGOT, 64), ItemStack(Items.IRON_INGOT, 20),
        ItemStack(Items.BREAD, 7), ItemStack(Items.OAK_LOG, 32), ItemStack(Items.TORCH, 48),
        ItemStack(Items.IRON_SWORD), ItemStack(Items.SHIELD), ItemStack(Items.EMERALD, 30),
        ItemStack(Items.ARROW, 64), ItemStack(Items.GOLDEN_APPLE, 3), ItemStack(Items.COBBLESTONE, 64),
    )
    return List(27) { items.getOrElse(it) { ItemStack.EMPTY } }
}

private class Quest(val id: Int, val title: String)

@Composable
private fun SortTab(report: (String) -> Unit) {
    val colors = LocalUiTheme.current.colors
    val quests = remember {
        mutableStateListOf<Quest>().apply {
            val titles = listOf(
                "Поговорить со стражем", "Найти потерянный меч", "Собрать 10 яблок", "Отнести письмо кузнецу",
                "Разведать пещеру", "Победить разбойников", "Вернуться в деревню", "Купить компас",
            )
            for (i in 0 until 30) add(Quest(i, "${i + 1}. ${titles[i % titles.size]}"))
        }
    }
    Text(
        "Тащите строку ЛКМ. У верхнего или нижнего края список прокручивается сам.",
        modifier = Modifier.fontSize(8f).foreground(colors.textMuted),
    )
    Box(
        modifier = Modifier
            .size(UiLength.Px(240f), UiLength.Px(150f))
            .scrollable()
            .padding(4f, 4f, 8f, 4f)
            .background(0x40000000)
            .borderRadius(4f),
    ) {
        SortableColumn(
            items = quests,
            key = { it.id },
            onMove = { from, to ->
                val quest = quests.removeAt(from)
                quests.add(to, quest)
                report("«${quest.title}» → позиция ${to + 1}")
            },
            modifier = Modifier.width(UiLength.Px(224f)),
        ) { quest ->
            Row(
                modifier = Modifier
                    .width(UiLength.Percent(100f))
                    .padding(6f, 3f)
                    .gap(6f)
                    .alignItems(UiAlign.START, UiAlign.CENTER)
                    .background(colors.surfaceRaised)
                    .borderRadius(3f)
                    .hovered { background(colors.surfaceHover) },
            ) {
                Column(modifier = Modifier.gap(1f)) {
                    repeat(3) { Box(modifier = Modifier.size(UiLength.Px(6f), UiLength.Px(1f)).background(colors.textMuted)) }
                }
                Text(quest.title)
            }
        }
    }
}

@Composable
private fun MenuTab(report: (String) -> Unit) {
    val colors = LocalUiTheme.current.colors
    var grid by remember { mutableStateOf(true) }
    var snap by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf("Список") }

    ContextMenuArea(
        menu = {
            menu {
                item("Копировать", icon = ItemStack(Items.PAPER), shortcut = "Ctrl+C") { report("копировать") }
                item("Вставить", icon = ItemStack(Items.BOOK), shortcut = "Ctrl+V") { report("вставить") }
                item("Удалить", icon = ItemStack(Items.LAVA_BUCKET), shortcut = "Del", enabled = false) { report("удалить?!") }
                separator()
                check("Показывать сетку", grid) { grid = it; report("сетка: $it") }
                check("Привязка", snap) { snap = it; report("привязка: $it") }
                separator()
                radio("Список", view == "Список") { view = "Список"; report("вид: список") }
                radio("Плитка", view == "Плитка") { view = "Плитка"; report("вид: плитка") }
                separator()
                submenu("Создать", icon = ItemStack(Items.CRAFTING_TABLE)) {
                    item("Квест") { report("создать квест") }
                    item("Диалог") { report("создать диалог") }
                    submenu("NPC") {
                        item("Страж", icon = ItemStack(Items.IRON_SWORD)) { report("создать стража") }
                        item("Торговец", icon = ItemStack(Items.EMERALD)) { report("создать торговца") }
                    }
                }
                submenu("Экспорт") {
                    item("JSON") { report("экспорт JSON") }
                    item(".sme", shortcut = "Ctrl+E") { report("экспорт .sme") }
                }
            }
        },
        modifier = Modifier
            .size(UiLength.Px(360f), UiLength.Px(150f))
            .background(0x40000000)
            .border(1f, colors.border, 4f),
    ) {
        Column(modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).gap(4f).alignItems(UiAlign.CENTER, UiAlign.START)) {
            Text("Правый щелчок здесь", modifier = Modifier.fontStyle(bold = true))
            Text("Сетка: $grid · Привязка: $snap · Вид: $view", modifier = Modifier.foreground(colors.textMuted).fontSize(8f))
            Text("Стрелки, Enter, Esc, →/← для подменю, буква — к пункту. Shift оставляет меню открытым.", modifier = Modifier.foreground(colors.textMuted).fontSize(8f))
            Button("Кнопка внутри тоже открывает меню", { report("кнопка") })
        }
    }
}

@Composable
private fun LazyTab() {
    val colors = LocalUiTheme.current.colors
    val state = rememberLazyListState()
    val rows = remember { List(10_000) { it } }
    Row(modifier = Modifier.gap(6f).alignItems(UiAlign.START, UiAlign.CENTER)) {
        Button("К 1", { state.scrollToIndex(0) })
        Button("К 5000", { state.scrollToIndex(4999) })
        Button("К 10 000", { state.scrollToIndex(9999) })
        Text("первая видимая: ${state.firstVisibleIndex + 1} · в композиции: ${state.composedCount}", modifier = Modifier.foreground(colors.textMuted).fontSize(8f))
    }
    LazyColumn(
        state = state,
        gap = 1f,
        modifier = Modifier.size(UiLength.Px(360f), UiLength.Px(140f)).padding(2f, 2f, 8f, 2f).background(0x40000000).borderRadius(4f),
    ) {
        items(rows, key = { it }) { index ->
            LazyRowContent(index)
        }
    }
}

@Composable
private fun LazyRowContent(index: Int) {
    val colors = LocalUiTheme.current.colors
    Column(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(6f, 2f)
            .background(if (index % 2 == 0) withAlpha(colors.surfaceRaised, 0xC0) else withAlpha(colors.surface, 0xC0))
            .hovered { background(colors.surfaceHover) },
    ) {
        Text("Строка ${index + 1}")
        if (index % 7 == 0) {
            Text("каждая седьмая строка выше — в две строки", modifier = Modifier.foreground(colors.textMuted).fontSize(8f))
        }
    }
}
