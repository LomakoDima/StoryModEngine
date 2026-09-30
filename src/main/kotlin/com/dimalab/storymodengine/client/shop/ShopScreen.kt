package com.dimalab.storymodengine.client.shop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.api.ui.annotation.UiScreen
import com.dimalab.storymodengine.client.ui.AnimatedVisibility
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Button
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Dialog
import com.dimalab.storymodengine.client.ui.Grid
import com.dimalab.storymodengine.client.ui.Item
import com.dimalab.storymodengine.client.ui.LocalUiData
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.NumberField
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Tabs
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TextField
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiButtonVariant
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiScreenDefinition
import com.dimalab.storymodengine.client.ui.UiTheme
import com.dimalab.storymodengine.client.ui.UiTransitionSpec
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.elevation
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.transitions
import com.dimalab.storymodengine.client.ui.transition
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import kotlinx.coroutines.isActive
import net.minecraft.nbt.CompoundTag
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.item.ItemStack
import net.minecraftforge.registries.ForgeRegistries
import java.util.Locale

@UiScreen(SHOP_SCREEN_ID)
fun defineShopScreen(): UiScreenDefinition = UiScreenDefinition(
    id = SHOP_SCREEN_ID,
    closeOnEscape = true,
    content = {
        val theme = LocalUiTheme.current
        val colors = theme.colors
        val data = LocalUiData.current

        val title = data.getString("title")
        val currency = data.getString("currency")
        val balance = data.getInt("balance")
        val entryTags = data.getList("entries")
        val items = remember(entryTags) { entryTags.mapIndexed(::decodeEntry) }
        val currencyStack = remember(currency) { stackFor(currency) }

        val categories = remember(items) { tabsFor(items) }
        var tab by remember { mutableStateOf(0) }
        var search by remember { mutableStateOf("") }
        var selectedIndex by remember { mutableStateOf(0) }
        var quantity by remember { mutableStateOf(1.0) }
        var confirmOpen by remember { mutableStateOf(false) }

        val activeTab = tab.coerceIn(0, (categories.size - 1).coerceAtLeast(0))
        val query = search.trim().lowercase(Locale.ROOT)
        val visible = items.filter { item ->
            val inTab = activeTab == 0 || categories.isEmpty() || tabOf(item) == categories[activeTab]
            inTab && (query.isEmpty() || item.name.lowercase(Locale.ROOT).contains(query) || item.itemId.contains(query))
        }
        val selected = items.getOrNull(selectedIndex)
        val units = quantity.toInt().coerceAtLeast(1)
        val total = (selected?.price ?: 0) * units
        val affordable = selected != null && balance >= total

        val result = data.getCompound("result")
        val serial = result?.getInt("serial") ?: 0
        var bannerVisible by remember { mutableStateOf(false) }
        var flashColor by remember { mutableStateOf<Int?>(null) }
        LaunchedEffect(serial) {
            if (serial == 0 || result == null) {
                return@LaunchedEffect
            }
            bannerVisible = true
            flashColor = resultColor(result.getString("kind"), theme)
            val start = withFrameNanos { it }
            while (isActive) {
                val elapsed = withFrameNanos { it } - start
                if (elapsed >= FLASH_NANOS) {
                    flashColor = null
                }
                if (elapsed >= BANNER_NANOS) {
                    break
                }
            }
            bannerVisible = false
        }

        fun select(item: ShopItem) {
            if (item.index != selectedIndex) {
                selectedIndex = item.index
                quantity = 1.0
            }
        }

        Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
            Column(
                modifier = Modifier
                    .align(UiAlign.CENTER, UiAlign.CENTER)
                    .padding(10f)
                    .gap(7f)
                    .background(withAlpha(colors.surface, 0xF2))
                    .border(1f, colors.border, theme.radius * 2f)
                    .then(theme.elevation(3))
                    .foreground(colors.text),
            ) {
                Row(modifier = Modifier.width(UiLength.Px(CONTENT_WIDTH)).gap(8f).alignItems(UiAlign.SPACE_BETWEEN, UiAlign.CENTER)) {
                    Text(title, modifier = Modifier.fontStyle(bold = true).textWrap(false))
                    TextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = "Поиск…",
                        maxLength = 32,
                        modifier = Modifier.width(UiLength.Px(120f)),
                    )
                }
                if (categories.isNotEmpty()) {
                    Tabs(tabs = categories, selected = activeTab, onSelect = { tab = it })
                }

                Row(modifier = Modifier.gap(10f)) {
                    Box(
                        modifier = Modifier
                            .size(UiLength.Px(GRID_WIDTH), UiLength.Px(GRID_HEIGHT))
                            .scrollable()
                            .padding(4f, 4f, 8f, 4f)
                            .background(withAlpha(0xFF000000.toInt(), 0x40))
                            .borderRadius(theme.radius),
                    ) {
                        if (visible.isEmpty()) {
                            Text(
                                "Ничего не найдено",
                                modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).foreground(colors.textMuted).textWrap(false),
                            )
                        } else {
                            Grid(columns = GRID_COLUMNS, modifier = Modifier.gap(SLOT_GAP)) {
                                for (item in visible) {
                                    Slot(
                                        item = item,
                                        currency = currencyStack,
                                        selected = item.index == selectedIndex,
                                        affordable = balance >= item.price,
                                        theme = theme,
                                        onClick = { clickCount ->
                                            select(item)
                                            if (clickCount == 2 && balance >= item.price * quantity.toInt().coerceAtLeast(1)) {
                                                confirmOpen = true
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .size(UiLength.Px(DETAIL_WIDTH), UiLength.Px(GRID_HEIGHT))
                            .padding(8f)
                            .gap(6f)
                            .background(colors.surfaceRaised)
                            .borderRadius(theme.radius),
                    ) {
                        if (selected == null) {
                            Text("Выберите товар", modifier = Modifier.foreground(colors.textMuted))
                        } else {
                            Row(modifier = Modifier.gap(6f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                                Item(selected.stack, modifier = Modifier.size(UiLength.Px(32f), UiLength.Px(32f)))
                                Column(modifier = Modifier.gap(2f).width(UiLength.Px(DETAIL_WIDTH - 16f - 38f))) {
                                    Text(selected.name, modifier = Modifier.fontStyle(bold = true))
                                    Text("За покупку: ${selected.count} шт.", modifier = Modifier.foreground(colors.textMuted).fontSize(8f))
                                }
                            }
                            PriceRow("Цена", selected.price, currencyStack, colors.text)
                            Row(modifier = Modifier.width(UiLength.Percent(100f)).alignItems(UiAlign.SPACE_BETWEEN, UiAlign.CENTER)) {
                                Text("Количество", modifier = Modifier.textWrap(false))
                                NumberField(value = quantity, onValueChange = { quantity = it }, min = 1.0, max = MAX_UNITS.toDouble(), steppers = true)
                            }
                            PriceRow("Итого", total, currencyStack, if (affordable) colors.text else colors.danger)
                            if (!affordable) {
                                Text("Недостаточно средств", modifier = Modifier.foreground(colors.danger).fontSize(8f))
                            }
                            Box(modifier = Modifier.grow())
                            Button(
                                "Купить",
                                onClick = { confirmOpen = true },
                                enabled = affordable,
                                variant = UiButtonVariant.PRIMARY,
                                modifier = Modifier.width(UiLength.Percent(100f)).alignItems(UiAlign.CENTER, UiAlign.CENTER),
                            )
                        }
                    }
                }

                Row(modifier = Modifier.width(UiLength.Px(CONTENT_WIDTH)).gap(8f).alignItems(UiAlign.SPACE_BETWEEN, UiAlign.CENTER)) {
                    Row(
                        modifier = Modifier
                            .gap(3f)
                            .alignItems(UiAlign.START, UiAlign.CENTER)
                            .foreground(flashColor ?: colors.text)
                            .transition(UiTransitionSpec("color", FLASH_FADE_MILLIS)),
                    ) {
                        Text("Баланс:", modifier = Modifier.textWrap(false))
                        Text(balance.toString(), modifier = Modifier.fontStyle(bold = true).textWrap(false))
                        Item(currencyStack, modifier = Modifier.size(UiLength.Px(12f), UiLength.Px(12f)))
                    }
                    AnimatedVisibility(visible = bannerVisible && result != null, slideY = 4f) {
                        if (result != null) {
                            Banner(result, theme)
                        }
                    }
                }
            }
        }

        val confirming = selected
        Dialog(
            open = confirmOpen && confirming != null,
            onDismiss = { confirmOpen = false },
            onConfirm = {
                confirmOpen = false
                if (confirming != null) {
                    sendEvent {
                        putString("action", "buy")
                        putInt("entry", confirming.index)
                        putInt("quantity", units)
                    }
                }
            },
            title = "Подтвердите покупку",
            confirmText = "Купить",
        ) {
            if (confirming != null) {
                Row(modifier = Modifier.gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                    Item(confirming.stack, tooltip = false, modifier = Modifier.size(UiLength.Px(16f), UiLength.Px(16f)))
                    Text("${confirming.count * units} × ${confirming.name}", modifier = Modifier.foreground(colors.text))
                }
                PriceRow("Цена", total, currencyStack, colors.text)
            }
        }
    },
)

private class ShopItem(
    val index: Int,
    val itemId: String,
    val stack: ItemStack,
    val name: String,
    val price: Int,
    val count: Int,
    val category: String?,
)

@Composable
private fun Slot(
    item: ShopItem,
    currency: ItemStack,
    selected: Boolean,
    affordable: Boolean,
    theme: UiTheme,
    onClick: (Int) -> Unit,
) {
    val colors = theme.colors
    Column(
        modifier = Modifier
            .size(UiLength.Px(SLOT_WIDTH), UiLength.Px(SLOT_HEIGHT))
            .padding(3f)
            .gap(2f)
            .alignItems(UiAlign.CENTER, UiAlign.START)
            .background(if (selected) withAlpha(colors.accent, 0x55) else colors.surfaceRaised)
            .border(1f, if (selected) colors.accent else withAlpha(colors.border, 0), theme.radius)
            .cursor(UiCursorShape.POINTER)
            .then(theme.transitions("background", "border"))
            .hovered { if (selected) this else background(colors.surfaceHover).border(1f, colors.borderHover, theme.radius) }
            .onClick { onClick(it.clickCount) },
    ) {
        Item(item.stack, modifier = Modifier.size(UiLength.Px(18f), UiLength.Px(18f)))
        Row(modifier = Modifier.gap(1f).alignItems(UiAlign.CENTER, UiAlign.CENTER)) {
            Text(
                item.price.toString(),
                modifier = Modifier.fontSize(8f).textWrap(false).foreground(if (affordable) colors.text else colors.danger),
            )
            Item(currency, tooltip = false, modifier = Modifier.size(UiLength.Px(8f), UiLength.Px(8f)))
        }
    }
}

@Composable
private fun PriceRow(label: String, amount: Int, currency: ItemStack, color: Int) {
    Row(modifier = Modifier.width(UiLength.Percent(100f)).alignItems(UiAlign.SPACE_BETWEEN, UiAlign.CENTER)) {
        Text(label, modifier = Modifier.textWrap(false))
        Row(modifier = Modifier.gap(2f).alignItems(UiAlign.START, UiAlign.CENTER).foreground(color)) {
            Text(amount.toString(), modifier = Modifier.fontStyle(bold = true).textWrap(false))
            Item(currency, tooltip = false, modifier = Modifier.size(UiLength.Px(10f), UiLength.Px(10f)))
        }
    }
}

@Composable
private fun Banner(result: CompoundTag, theme: UiTheme) {
    val kind = result.getString("kind")
    val color = resultColor(kind, theme)
    val message = when (kind) {
        "bought" -> "Куплено: ${result.getInt("count")} × ${stackFor(result.getString("item")).hoverName.string}"
        "dropped" -> "Инвентарь полон — часть выброшена на землю"
        "insufficient" -> "Недостаточно средств"
        else -> "Товар недоступен"
    }
    Box(
        modifier = Modifier
            .padding(6f, 2f)
            .background(withAlpha(color, 0x30))
            .border(1f, withAlpha(color, 0xC0), theme.radius)
            .foreground(color),
    ) {
        Text(message, modifier = Modifier.fontSize(8f).textWrap(false))
    }
}

private fun resultColor(kind: String, theme: UiTheme): Int = when (kind) {
    "bought" -> SUCCESS
    "dropped" -> WARNING
    else -> theme.colors.danger
}

private fun decodeEntry(index: Int, tag: CompoundTag): ShopItem {
    val itemId = tag.getString("item")
    val stack = stackFor(itemId)
    return ShopItem(
        index = index,
        itemId = itemId,
        stack = stack,
        name = if (stack.isEmpty) itemId else stack.hoverName.string,
        price = tag.getInt("price"),
        count = tag.getInt("count").coerceAtLeast(1),
        category = if (tag.contains("category")) tag.getString("category") else null,
    )
}

private fun tabsFor(items: List<ShopItem>): List<String> {
    val named = items.mapNotNull { it.category }.distinct()
    if (named.isEmpty()) {
        return emptyList()
    }
    return buildList {
        add(ALL_TAB)
        addAll(named)
        if (items.any { it.category == null }) {
            add(OTHER_TAB)
        }
    }
}

private fun tabOf(item: ShopItem): String = item.category ?: OTHER_TAB

private fun stackFor(rawId: String): ItemStack {
    val id = ResourceLocation.tryParse(if (rawId.contains(":")) rawId else "minecraft:$rawId") ?: return ItemStack.EMPTY
    if (!ForgeRegistries.ITEMS.containsKey(id)) {
        return ItemStack.EMPTY
    }
    return ItemStack(ForgeRegistries.ITEMS.getValue(id) ?: return ItemStack.EMPTY)
}

private const val SHOP_SCREEN_ID = "storymodengine:shop"
private const val ALL_TAB = "Все"
private const val OTHER_TAB = "Прочее"

private const val GRID_COLUMNS = 6
private const val SLOT_WIDTH = 34f
private const val SLOT_HEIGHT = 36f
private const val SLOT_GAP = 3f
private const val GRID_WIDTH = GRID_COLUMNS * SLOT_WIDTH + (GRID_COLUMNS - 1) * SLOT_GAP + 12f
private const val GRID_HEIGHT = 168f
private const val DETAIL_WIDTH = 150f
private const val CONTENT_WIDTH = GRID_WIDTH + 10f + DETAIL_WIDTH
private const val MAX_UNITS = 64

private const val SUCCESS = 0xFF5CC46A.toInt()
private const val WARNING = 0xFFE0A33A.toInt()
private const val FLASH_FADE_MILLIS = 400L
private const val FLASH_NANOS = 700_000_000L
private const val BANNER_NANOS = 2_500_000_000L
