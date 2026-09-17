package com.dimalab.storymodengine.common.container;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

public final class ContainerNbt {

    private ContainerNbt() {
    }

    public static ListTag save(Container container) {
        ListTag list = new ListTag();
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (!stack.isEmpty()) {
                CompoundTag entry = stack.save(new CompoundTag());
                entry.putShort("Slot", (short) slot);
                list.add(entry);
            }
        }
        return list;
    }

    public static void load(Container container, ListTag list, java.util.function.Consumer<ItemStack> overflow) {
        container.clearContent();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            ItemStack stack = ItemStack.of(entry);
            if (stack.isEmpty()) {
                continue;
            }
            int slot = entry.getShort("Slot");
            if (slot >= 0 && slot < container.getContainerSize()) {
                container.setItem(slot, stack);
            } else {
                overflow.accept(stack);
            }
        }
    }

    public static ListTag list(CompoundTag tag, String key) {
        return tag.getList(key, Tag.TAG_COMPOUND);
    }
}
