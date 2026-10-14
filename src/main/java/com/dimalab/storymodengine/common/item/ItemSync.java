package com.dimalab.storymodengine.common.item;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.network.Network;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID)
public final class ItemSync {

    private ItemSync() {
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !ItemDefinitions.all().isEmpty()) {
            Network.sendToPlayer(player, ItemDefinitionsPacket.of(ItemDefinitions.all()));
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) ItemEvents.forget(player);
    }

    public static void broadcast(ItemDefinition definition) {
        Network.sendToAll(ItemDefinitionsPacket.of(java.util.List.of(definition)));
    }
}
