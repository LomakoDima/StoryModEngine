package com.dimalab.storymodengine.common.container;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.function.Predicate;

public class SmeContainerMenu extends AbstractContainerMenu {

    private final ContainerLayout layout;
    private final Container container;
    private final Predicate<Player> validity;

    private final int equipmentStart;
    private final int inventoryStart;
    private final int hotbarStart;
    private final int end;

    public SmeContainerMenu(int containerId, Inventory inventory, ContainerLayout layout, Container container,
                            Container equipment, Predicate<Player> validity) {
        super(SmeMenus.CONTAINER.get(), containerId);
        this.layout = layout;
        this.container = container;
        this.validity = validity;
        container.startOpen(inventory.player);

        for (int i = 0; i < layout.size(); i++) {
            addSlot(new Slot(container, i, 0, 0));
        }
        equipmentStart = slots.size();
        if (layout.equipment()) {
            for (int i = 0; i < EquipmentContainer.ORDER.length; i++) {
                addSlot(new NpcEquipmentSlot(equipment, i));
            }
        }
        inventoryStart = slots.size();
        for (int i = 0; i < 27; i++) {
            addSlot(new Slot(inventory, 9 + i, 0, 0));
        }
        hotbarStart = slots.size();
        for (int i = 0; i < 9; i++) {
            addSlot(new Slot(inventory, i, 0, 0));
        }
        end = slots.size();
    }

    public static SmeContainerMenu fromNetwork(int containerId, Inventory inventory, FriendlyByteBuf buf) {
        ContainerLayout layout = ContainerLayout.read(buf);
        Container equipment = new SimpleContainer(EquipmentContainer.ORDER.length);
        if (layout.npcEntityId() >= 0) {
            Entity entity = inventory.player.level().getEntity(layout.npcEntityId());
            if (entity instanceof LivingEntity living) {
                equipment = new EquipmentContainer(living);
            }
        }
        return new SmeContainerMenu(containerId, inventory, layout, new SimpleContainer(layout.size()), equipment, player -> true);
    }

    public ContainerLayout layout() {
        return layout;
    }

    public int containerSize() {
        return layout.size();
    }

    public int equipmentStart() {
        return equipmentStart;
    }

    public int inventoryStart() {
        return inventoryStart;
    }

    public int hotbarStart() {
        return hotbarStart;
    }

    @Override
    public boolean stillValid(Player player) {
        return validity.test(player);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        container.stopOpen(player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < inventoryStart) {
            if (!moveItemStackTo(stack, inventoryStart, end, true)) {
                return ItemStack.EMPTY;
            }
        } else {
            if (layout.equipment()) {
                EquipmentSlot target = Mob.getEquipmentSlotForItem(stack);
                if (target.isArmor()) {
                    int armour = equipmentStart + indexOf(target);
                    moveItemStackTo(stack, armour, armour + 1, false);
                }
            }
            if (!stack.isEmpty() && layout.size() > 0) {
                moveItemStackTo(stack, 0, layout.size(), false);
            }
            if (stack.getCount() == original.getCount()) {
                if (index < hotbarStart) {
                    moveItemStackTo(stack, hotbarStart, end, false);
                } else {
                    moveItemStackTo(stack, inventoryStart, hotbarStart, false);
                }
            }
            if (stack.getCount() == original.getCount()) {
                return ItemStack.EMPTY;
            }
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        slot.onTake(player, stack);
        return original;
    }

    private static int indexOf(EquipmentSlot slot) {
        for (int i = 0; i < EquipmentContainer.ORDER.length; i++) {
            if (EquipmentContainer.ORDER[i] == slot) {
                return i;
            }
        }
        return 0;
    }
}
