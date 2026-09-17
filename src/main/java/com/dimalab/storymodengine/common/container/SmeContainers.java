package com.dimalab.storymodengine.common.container;

import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.network.NetworkHooks;

import java.util.function.Predicate;

public final class SmeContainers {

    private static final double NPC_REACH = 8.0D;

    private SmeContainers() {
    }

    public static void openNpcInventory(ServerPlayer player, NpcEntity npc) {
        Container inventory = npc.inventory();
        Component title = npc.getDisplayName();
        ContainerLayout layout = new ContainerLayout(title, inventory.getContainerSize(), 9, npc.getId(), true);
        open(player, layout, inventory, new EquipmentContainer(npc), nearAlive(npc));
    }

    public static void openScript(ServerPlayer player, String name) {
        ContainerDefinition definition = ContainerDefinitionRegistry.get(name);
        if (definition == null) {
            EngineLog.channel("Container").warn("open_container: no container declared under the name '{}'", name);
            return;
        }
        SimpleContainer container = SmeContainersSavedData.get(player.server).container(definition, player.getUUID());
        ContainerLayout layout = new ContainerLayout(Component.literal(definition.title()), definition.size(), 9, -1, false);
        open(player, layout, container, new SimpleContainer(0), p -> true);
    }

    public static void openDemo(ServerPlayer player) {
        SimpleContainer container = new SimpleContainer(36);
        ItemStack[] samples = {
                new ItemStack(Items.DIAMOND, 32), new ItemStack(Items.IRON_INGOT, 64), new ItemStack(Items.IRON_INGOT, 20),
                new ItemStack(Items.BREAD, 7), new ItemStack(Items.DIAMOND_SWORD), new ItemStack(Items.IRON_CHESTPLATE),
                new ItemStack(Items.OAK_LOG, 48), new ItemStack(Items.TORCH, 16), new ItemStack(Items.APPLE, 3),
                new ItemStack(Items.ENDER_PEARL, 12), new ItemStack(Items.GOLDEN_APPLE, 2), new ItemStack(Items.COBBLESTONE, 64),
        };
        for (int i = 0; i < samples.length; i++) {
            container.setItem(i * 3 % 36, samples[i]);
        }
        ContainerLayout layout = new ContainerLayout(Component.literal("Демо-контейнер"), 36, 9, -1, false);
        open(player, layout, container, new SimpleContainer(0), p -> true);
    }

    public static void openTrade(ServerPlayer player, NpcEntity npc, String tradeName) {
        TradeDefinition definition = TradeDefinitionRegistry.get(tradeName);
        if (definition == null) {
            EngineLog.channel("Container").warn("open_trade: no trade declared under the name '{}'", tradeName);
            return;
        }
        ScriptMerchant merchant = ScriptMerchant.of(npc, definition);
        Component title = npc.getDisplayName();
        Predicate<Player> validity = nearAlive(npc);
        NetworkHooks.openScreen(player, new SimpleMenuProvider((containerId, inventory, p) -> {
            merchant.setTradingPlayer(p);
            merchant.attach(containerId);
            return new SmeTradeMenu(containerId, inventory, merchant, title, npc.getId(), validity);
        }, title), buf -> SmeTradeMenu.writeOpenData(buf, npc.getId(), title, merchant.getOffers()));
    }

    private static void open(ServerPlayer player, ContainerLayout layout, Container container, Container equipment, Predicate<Player> validity) {
        NetworkHooks.openScreen(player,
                new SimpleMenuProvider((containerId, inventory, p) -> new SmeContainerMenu(containerId, inventory, layout, container, equipment, validity), layout.title()),
                layout::write);
    }

    private static Predicate<Player> nearAlive(NpcEntity npc) {
        return p -> npc.isAlive() && !npc.isRemoved() && p.distanceToSqr(npc) <= NPC_REACH * NPC_REACH;
    }
}
