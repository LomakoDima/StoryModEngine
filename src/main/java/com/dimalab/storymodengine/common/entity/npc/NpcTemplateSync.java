package com.dimalab.storymodengine.common.entity.npc;

import com.dimalab.storymodengine.api.event.SubscribeEvent;
import com.dimalab.storymodengine.common.entity.npc.network.NpcTemplateSnapshot;
import com.dimalab.storymodengine.common.entity.npc.network.NpcTemplatesPacket;
import com.dimalab.storymodengine.common.event.bridge.PlayerConnectedEvent;
import com.dimalab.storymodengine.common.network.Network;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.List;

public final class NpcTemplateSync {

    private NpcTemplateSync() {
    }

    @SubscribeEvent
    public static void onPlayerConnected(PlayerConnectedEvent event) {
        Network.sendToPlayer(event.player(), snapshot());
    }

    public static void broadcast() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || server.getPlayerList().getPlayerCount() == 0) {
            return;
        }
        Network.sendToAll(snapshot());
    }

    private static NpcTemplatesPacket snapshot() {
        List<NpcTemplateSnapshot> templates = new ArrayList<>();
        for (NpcDefinition definition : NpcDefinitionRegistry.all().values()) {
            templates.add(new NpcTemplateSnapshot(
                    definition.name(),
                    definition.model() == null ? "" : definition.model(),
                    definition.skin() == null ? "" : definition.skin(),
                    definition.displayName()));
        }
        for (com.dimalab.storymodengine.common.entity.npc.template.NpcTemplate template
                : com.dimalab.storymodengine.common.entity.npc.template.NpcTemplates.all()) {
            if (NpcDefinitionRegistry.get(template.id().toString()) != null) {
                continue;
            }
            templates.add(new NpcTemplateSnapshot(
                    template.id().toString(),
                    template.appearance().model(),
                    template.appearance().skin(),
                    template.appearance().displayName()));
        }
        return new NpcTemplatesPacket(templates);
    }
}
