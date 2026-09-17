package com.dimalab.storymodengine.common.container;

import com.dimalab.storymodengine.api.scripting.annotation.StoryCommand;
import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import com.dimalab.storymodengine.common.entity.npc.NpcLookup;
import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

public final class ContainerStoryCommands {

    private ContainerStoryCommands() {
    }

    @StoryCommand("open_npc_inventory")
    public static void openNpcInventory(ServerPlayer player, String npcName) {
        NpcEntity npc = npc(player, npcName, "open_npc_inventory");
        if (npc != null) {
            SmeContainers.openNpcInventory(player, npc);
        }
    }

    @StoryCommand("open_container")
    public static void openContainer(ServerPlayer player, String name) {
        SmeContainers.openScript(player, name);
    }

    @StoryCommand("open_trade")
    public static void openTrade(ServerPlayer player, String npcName, String tradeName) {
        NpcEntity npc = npc(player, npcName, "open_trade");
        if (npc != null) {
            SmeContainers.openTrade(player, npc, tradeName);
        }
    }

    @StoryCommand("npc_give_item")
    public static void npcGiveItem(ServerPlayer player, String npcName, String itemId, int count) {
        NpcEntity npc = npc(player, npcName, "npc_give_item");
        Item item = item(itemId, "npc_give_item");
        if (npc == null || item == null) {
            return;
        }
        if (npc.inventory().getContainerSize() == 0) {
            EngineLog.channel("Container").warn("npc_give_item: '{}' has no inventory (declare 'inventory N' in its npc block)", npcName);
            return;
        }
        give(npc.inventory(), item, count, stack -> npc.spawnAtLocation(stack));
    }

    @StoryCommand("npc_take_item")
    public static void npcTakeItem(ServerPlayer player, String npcName, String itemId, int count) {
        NpcEntity npc = npc(player, npcName, "npc_take_item");
        Item item = item(itemId, "npc_take_item");
        if (npc != null && item != null) {
            npc.inventory().removeItemType(item, count);
        }
    }

    @StoryCommand("npc_clear_inventory")
    public static void npcClearInventory(ServerPlayer player, String npcName) {
        NpcEntity npc = npc(player, npcName, "npc_clear_inventory");
        if (npc != null) {
            npc.inventory().clearContent();
        }
    }

    @StoryCommand("npc_restock")
    public static void npcRestock(ServerPlayer player, String npcName) {
        NpcEntity npc = npc(player, npcName, "npc_restock");
        if (npc != null) {
            npc.clearTradeUses();
        }
    }

    @StoryCommand("container_give")
    public static void containerGive(ServerPlayer player, String name, String itemId, int count) {
        Container container = scriptContainer(player, name, "container_give");
        Item item = item(itemId, "container_give");
        if (container != null && item != null) {
            give(container, item, count, stack -> EngineLog.channel("Container")
                    .warn("container_give: '{}' is full — {} × {} not added", name, stack.getCount(), itemId));
        }
    }

    @StoryCommand("container_clear")
    public static void containerClear(ServerPlayer player, String name) {
        Container container = scriptContainer(player, name, "container_clear");
        if (container != null) {
            container.clearContent();
            container.setChanged();
        }
    }

    private static void give(Container container, Item item, int count, java.util.function.Consumer<ItemStack> overflow) {
        int left = Math.max(0, count);
        int maxStack = new ItemStack(item).getMaxStackSize();
        while (left > 0) {
            int amount = Math.min(left, maxStack);
            left -= amount;
            ItemStack rest = container instanceof SimpleContainer simple
                    ? simple.addItem(new ItemStack(item, amount))
                    : new ItemStack(item, amount);
            if (!rest.isEmpty()) {
                overflow.accept(rest);
            }
        }
    }

    private static Container scriptContainer(ServerPlayer player, String name, String command) {
        ContainerDefinition definition = ContainerDefinitionRegistry.get(name);
        if (definition == null) {
            EngineLog.channel("Container").warn("{}: no container declared under the name '{}'", command, name);
            return null;
        }
        return SmeContainersSavedData.get(player.server).container(definition, player.getUUID());
    }

    private static NpcEntity npc(ServerPlayer player, String name, String command) {
        NpcEntity npc = NpcLookup.resolve(player.serverLevel(), name);
        if (npc == null) {
            EngineLog.channel("Container").warn("{}: no live npc named '{}' in this level", command, name);
        }
        return npc;
    }

    private static Item item(String itemId, String command) {
        ResourceLocation id = ResourceLocation.tryParse(itemId.contains(":") ? itemId : "minecraft:" + itemId);
        if (id == null || !ForgeRegistries.ITEMS.containsKey(id)) {
            EngineLog.channel("Container").warn("{}: unknown item '{}'", command, itemId);
            return null;
        }
        return ForgeRegistries.ITEMS.getValue(id);
    }
}
