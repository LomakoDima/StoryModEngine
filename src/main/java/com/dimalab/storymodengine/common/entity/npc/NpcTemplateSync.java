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

/**
 * Keeps clients' copy of NPC template appearances current, so the UI can show an NPC that is not loaded nearby (see
 * {@code ClientNpcPreviews}). Templates are compiled from scripts on the server only, into {@link NpcDefinitionRegistry}.
 *
 * <p>Sent whole to a player when they join (the same {@code PlayerConnectedEvent} chain {@code FlowJoinBridge} uses), and
 * to everyone again after scripts are recompiled ({@code SmeReloadListener}).
 */
public final class NpcTemplateSync {

    private NpcTemplateSync() {
    }

    @SubscribeEvent
    public static void onPlayerConnected(PlayerConnectedEvent event) {
        Network.sendToPlayer(event.player(), snapshot());
    }

    /** Sends every template to every connected player. A no-op while no server or no player is up — joining covers those. */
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
        return new NpcTemplatesPacket(templates);
    }
}
