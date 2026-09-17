package com.dimalab.storymodengine.common.container;

import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class NpcEquipmentSlot extends Slot {

    private final EquipmentSlot equipmentSlot;

    public NpcEquipmentSlot(Container container, int index) {
        super(container, index, 0, 0);
        this.equipmentSlot = EquipmentContainer.ORDER[index];
    }

    public EquipmentSlot equipmentSlot() {
        return equipmentSlot;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return !equipmentSlot.isArmor() || Mob.getEquipmentSlotForItem(stack) == equipmentSlot;
    }

    @Override
    public int getMaxStackSize() {
        return equipmentSlot.isArmor() ? 1 : super.getMaxStackSize();
    }
}
