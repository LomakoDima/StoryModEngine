package com.dimalab.storymodengine.client.ui.container

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Entity
import com.dimalab.storymodengine.client.ui.Item
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiEntityRotation
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.opacity
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.common.container.SmeContainerMenu
import com.dimalab.storymodengine.common.container.SmeTradeMenu
import com.dimalab.storymodengine.common.container.TradeDefinition
import com.dimalab.storymodengine.common.container.network.SelectTradePacket
import com.dimalab.storymodengine.common.network.Network
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.trading.MerchantOffer

@Composable
fun ContainerMenuScreen(menu: SmeContainerMenu) {
    val theme = LocalUiTheme.current
    val layout = menu.layout()
    Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
        ContainerPanel(Modifier.align(UiAlign.CENTER, UiAlign.CENTER)) {
            Text(layout.title().string, modifier = Modifier.fontStyle(bold = true).textWrap(false))
            if (layout.equipment() || layout.size() > 0) {
                Row(modifier = Modifier.gap(6f).alignItems(UiAlign.START, UiAlign.START)) {
                    if (layout.equipment()) {
                        Box(
                            modifier = Modifier
                                .size(UiLength.Px(PORTRAIT_WIDTH), UiLength.Px(PORTRAIT_HEIGHT))
                                .background(withAlpha(0xFF000000.toInt(), 0x50))
                                .borderRadius(theme.radius),
                        ) {
                            if (layout.npcEntityId() >= 0) {
                                Entity(
                                    layout.npcEntityId(),
                                    rotation = UiEntityRotation.FollowMouse,
                                    modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(3f),
                                )
                            }
                        }
                        EquipmentColumn(menu.equipmentStart())
                    }
                    if (layout.size() > 0) {
                        Column(modifier = Modifier.gap(2f)) {
                            if (layout.equipment()) {
                                Text("Инвентарь", modifier = Modifier.foreground(theme.colors.textMuted).textWrap(false))
                            }
                            SlotGrid(0, layout.size(), layout.columns())
                        }
                    }
                }
            }
            Text("Ваш инвентарь", modifier = Modifier.foreground(theme.colors.textMuted).textWrap(false))
            PlayerInventory(menu.inventoryStart())
        }
    }
}

@Composable
fun TradeMenuScreen(menu: SmeTradeMenu) {
    val theme = LocalUiTheme.current
    val controller = LocalUiMenu.current ?: return
    remember(controller) {
        controller.watch = { menu.offers.map { it.uses } }
    }
    @Suppress("UNUSED_VARIABLE")
    val revision = controller.revision
    var selected by remember { mutableStateOf(-1) }
    val offers = menu.offers

    Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
        ContainerPanel(Modifier.align(UiAlign.CENTER, UiAlign.CENTER)) {
            Text(menu.title().string, modifier = Modifier.fontStyle(bold = true).textWrap(false))
            Row(modifier = Modifier.gap(8f).alignItems(UiAlign.START, UiAlign.START)) {
                Column(
                    modifier = Modifier
                        .size(UiLength.Px(OFFER_LIST_WIDTH), UiLength.Px(OFFER_LIST_HEIGHT))
                        .scrollable()
                        .padding(2f, 2f, 6f, 2f)
                        .gap(2f)
                        .background(withAlpha(0xFF000000.toInt(), 0x40))
                        .borderRadius(theme.radius),
                ) {
                    if (offers.isEmpty()) {
                        Text("Нечего предложить", modifier = Modifier.foreground(theme.colors.textMuted).padding(4f))
                    }
                    for ((index, offer) in offers.withIndex()) {
                        OfferRow(offer, selected = index == selected) {
                            selected = index
                            menu.setSelectionHint(index)
                            menu.tryMoveItems(index)
                            Network.sendToServer(SelectTradePacket(menu.containerId, index))
                        }
                    }
                }
                Column(modifier = Modifier.gap(5f)) {
                    Row(modifier = Modifier.gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                        ContainerSlot(SmeTradeMenu.PAYMENT_A)
                        ContainerSlot(SmeTradeMenu.PAYMENT_B)
                        Text("→", modifier = Modifier.foreground(theme.colors.textMuted).padding(4f, 0f))
                        ContainerSlot(SmeTradeMenu.RESULT, modifier = Modifier.border(1f, theme.colors.accent, 2f))
                        val offer = offers.getOrNull(selected)
                        if (offer != null) {
                            Text(
                                usesText(offer),
                                modifier = Modifier.foreground(if (offer.isOutOfStock) theme.colors.danger else theme.colors.textMuted).textWrap(false).padding(4f, 0f),
                            )
                        }
                    }
                    Text("Ваш инвентарь", modifier = Modifier.foreground(theme.colors.textMuted).textWrap(false))
                    PlayerInventory(SmeTradeMenu.INVENTORY_START)
                }
            }
        }
    }
}

@Composable
private fun OfferRow(offer: MerchantOffer, selected: Boolean, onSelect: () -> Unit) {
    val theme = LocalUiTheme.current
    val base = if (selected) withAlpha(theme.colors.accent, 0x55) else 0x00000000
    Row(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(3f, 2f)
            .gap(3f)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .background(base)
            .borderRadius(theme.radius)
            .hovered { background(if (selected) withAlpha(theme.colors.accent, 0x70) else theme.colors.surfaceHover) }
            .cursor(UiCursorShape.POINTER)
            .opacity(if (offer.isOutOfStock) 0.45f else 1f)
            .onClick { onSelect() },
    ) {
        OfferItem(offer.costA)
        if (!offer.costB.isEmpty) {
            Text("+", modifier = Modifier.foreground(theme.colors.textMuted))
            OfferItem(offer.costB)
        }
        Text("→", modifier = Modifier.foreground(theme.colors.textMuted).padding(2f, 0f))
        OfferItem(offer.result)
    }
}

@Composable
private fun OfferItem(stack: ItemStack) {
    Item(stack, modifier = Modifier.size(UiLength.Px(16f), UiLength.Px(16f)))
}

private fun usesText(offer: MerchantOffer): String = when {
    offer.isOutOfStock -> "Закончилось"
    offer.maxUses == TradeDefinition.Offer.UNLIMITED -> "Без ограничений"
    else -> "Осталось: ${offer.maxUses - offer.uses}"
}

private const val PORTRAIT_WIDTH = 48f
private const val PORTRAIT_HEIGHT = 108f
private const val OFFER_LIST_WIDTH = 110f
private const val OFFER_LIST_HEIGHT = 136f
