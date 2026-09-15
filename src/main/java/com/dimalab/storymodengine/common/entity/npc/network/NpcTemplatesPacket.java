package com.dimalab.storymodengine.common.entity.npc.network;

import com.dimalab.storymodengine.api.network.ClientboundPacket;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.client.entity.ClientNpcTemplates;
import com.dimalab.storymodengine.common.network.context.PacketContext;

import java.util.List;

/**
 * Every NPC template's appearance, sent whole — on join, and again whenever scripts are recompiled — so the client can
 * show an NPC that is not loaded nearby (see {@code ClientNpcPreviews}). Same "full snapshot, not a delta" choice as
 * {@code ShopOpenPacket}.
 */
@Packet
public record NpcTemplatesPacket(List<NpcTemplateSnapshot> templates) implements ClientboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        ClientNpcTemplates.replaceAll(templates);
    }
}
