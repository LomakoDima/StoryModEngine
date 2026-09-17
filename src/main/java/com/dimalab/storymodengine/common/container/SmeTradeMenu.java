package com.dimalab.storymodengine.common.container;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.npc.ClientSideMerchant;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MerchantContainer;
import net.minecraft.world.inventory.MerchantResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.function.Predicate;

public class SmeTradeMenu extends AbstractContainerMenu {

    public static final int PAYMENT_A = 0;
    public static final int PAYMENT_B = 1;
    public static final int RESULT = 2;
    public static final int INVENTORY_START = 3;
    public static final int HOTBAR_START = 30;
    public static final int END = 39;

    private final Merchant trader;
    private final MerchantContainer tradeContainer;
    private final Component title;
    private final int npcEntityId;
    private final Predicate<Player> validity;

    public SmeTradeMenu(int containerId, Inventory inventory, Merchant trader, Component title, int npcEntityId, Predicate<Player> validity) {
        super(SmeMenus.TRADE.get(), containerId);
        this.trader = trader;
        this.title = title;
        this.npcEntityId = npcEntityId;
        this.validity = validity;
        this.tradeContainer = new MerchantContainer(trader);
        addSlot(new Slot(tradeContainer, PAYMENT_A, 0, 0));
        addSlot(new Slot(tradeContainer, PAYMENT_B, 0, 0));
        addSlot(new MerchantResultSlot(inventory.player, trader, tradeContainer, RESULT, 0, 0));
        for (int i = 0; i < 27; i++) {
            addSlot(new Slot(inventory, 9 + i, 0, 0));
        }
        for (int i = 0; i < 9; i++) {
            addSlot(new Slot(inventory, i, 0, 0));
        }
    }

    public static void writeOpenData(FriendlyByteBuf buf, int npcEntityId, Component title, MerchantOffers offers) {
        buf.writeVarInt(npcEntityId + 1);
        buf.writeComponent(title);
        offers.writeToStream(buf);
    }

    public static SmeTradeMenu fromNetwork(int containerId, Inventory inventory, FriendlyByteBuf buf) {
        int npcEntityId = buf.readVarInt() - 1;
        Component title = buf.readComponent();
        ClientSideMerchant merchant = new ClientSideMerchant(inventory.player);
        merchant.overrideOffers(MerchantOffers.createFromStream(buf));
        return new SmeTradeMenu(containerId, inventory, merchant, title, npcEntityId, player -> true);
    }

    public Component title() {
        return title;
    }

    public int npcEntityId() {
        return npcEntityId;
    }

    public MerchantOffers getOffers() {
        return trader.getOffers();
    }

    public void overrideOffers(MerchantOffers offers) {
        trader.overrideOffers(offers);
        tradeContainer.updateSellItem();
    }

    @Override
    public void slotsChanged(Container container) {
        tradeContainer.updateSellItem();
        super.slotsChanged(container);
    }

    public void setSelectionHint(int index) {
        tradeContainer.setSelectionHint(index);
    }

    @Override
    public boolean stillValid(Player player) {
        return validity.test(player);
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack original = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot.hasItem()) {
            ItemStack stack = slot.getItem();
            original = stack.copy();
            if (index == RESULT) {
                if (!moveItemStackTo(stack, INVENTORY_START, END, true)) {
                    return ItemStack.EMPTY;
                }
                slot.onQuickCraft(stack, original);
            } else if (index != PAYMENT_A && index != PAYMENT_B) {
                if (index < HOTBAR_START) {
                    if (!moveItemStackTo(stack, HOTBAR_START, END, false)) {
                        return ItemStack.EMPTY;
                    }
                } else if (!moveItemStackTo(stack, INVENTORY_START, HOTBAR_START, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (!moveItemStackTo(stack, INVENTORY_START, END, false)) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
            if (stack.getCount() == original.getCount()) {
                return ItemStack.EMPTY;
            }
            slot.onTake(player, stack);
        }
        return original;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        trader.setTradingPlayer(null);
        if (trader.isClientSide()) {
            return;
        }
        if (!player.isAlive() || player instanceof ServerPlayer serverPlayer && serverPlayer.hasDisconnected()) {
            for (int i = PAYMENT_A; i <= PAYMENT_B; i++) {
                ItemStack stack = tradeContainer.removeItemNoUpdate(i);
                if (!stack.isEmpty()) {
                    player.drop(stack, false);
                }
            }
        } else if (player instanceof ServerPlayer) {
            player.getInventory().placeItemBackInInventory(tradeContainer.removeItemNoUpdate(PAYMENT_A));
            player.getInventory().placeItemBackInInventory(tradeContainer.removeItemNoUpdate(PAYMENT_B));
        }
    }

    public void tryMoveItems(int index) {
        if (index < 0 || index >= getOffers().size()) {
            return;
        }
        for (int i = PAYMENT_A; i <= PAYMENT_B; i++) {
            ItemStack stack = tradeContainer.getItem(i);
            if (!stack.isEmpty()) {
                if (!moveItemStackTo(stack, INVENTORY_START, END, true)) {
                    return;
                }
                tradeContainer.setItem(i, stack);
            }
        }
        if (tradeContainer.getItem(PAYMENT_A).isEmpty() && tradeContainer.getItem(PAYMENT_B).isEmpty()) {
            moveFromInventoryToPaymentSlot(PAYMENT_A, getOffers().get(index).getCostA());
            moveFromInventoryToPaymentSlot(PAYMENT_B, getOffers().get(index).getCostB());
        }
    }

    private void moveFromInventoryToPaymentSlot(int paymentSlot, ItemStack cost) {
        if (cost.isEmpty()) {
            return;
        }
        for (int i = INVENTORY_START; i < END; i++) {
            ItemStack stack = slots.get(i).getItem();
            if (!stack.isEmpty() && ItemStack.isSameItemSameTags(cost, stack)) {
                ItemStack current = tradeContainer.getItem(paymentSlot);
                int already = current.isEmpty() ? 0 : current.getCount();
                int moved = Math.min(cost.getMaxStackSize() - already, stack.getCount());
                ItemStack payment = stack.copy();
                int total = already + moved;
                stack.shrink(moved);
                payment.setCount(total);
                tradeContainer.setItem(paymentSlot, payment);
                if (total >= cost.getMaxStackSize()) {
                    break;
                }
            }
        }
    }
}
