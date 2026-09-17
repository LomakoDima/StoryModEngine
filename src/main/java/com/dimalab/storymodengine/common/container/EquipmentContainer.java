package com.dimalab.storymodengine.common.container;

import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class EquipmentContainer implements Container {

    public static final EquipmentSlot[] ORDER = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
            EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
    };

    private final LivingEntity entity;

    public EquipmentContainer(LivingEntity entity) {
        this.entity = entity;
    }

    @Override
    public int getContainerSize() {
        return ORDER.length;
    }

    @Override
    public boolean isEmpty() {
        for (EquipmentSlot slot : ORDER) {
            if (!entity.getItemBySlot(slot).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack getItem(int index) {
        return entity.getItemBySlot(ORDER[index]);
    }

    @Override
    public ItemStack removeItem(int index, int count) {
        ItemStack stack = getItem(index);
        if (stack.isEmpty() || count <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack taken = stack.split(count);
        setItem(index, stack.isEmpty() ? ItemStack.EMPTY : stack);
        return taken;
    }

    @Override
    public ItemStack removeItemNoUpdate(int index) {
        ItemStack stack = getItem(index);
        setItem(index, ItemStack.EMPTY);
        return stack;
    }

    @Override
    public void setItem(int index, ItemStack stack) {
        EquipmentSlot slot = ORDER[index];
        entity.setItemSlot(slot, stack);
        if (entity instanceof Mob mob && !stack.isEmpty()) {
            mob.setDropChance(slot, 2.0F);
        }
    }

    @Override
    public void setChanged() {
    }

    @Override
    public boolean stillValid(Player player) {
        return entity.isAlive();
    }

    @Override
    public void clearContent() {
        for (int i = 0; i < ORDER.length; i++) {
            setItem(i, ItemStack.EMPTY);
        }
    }
}
