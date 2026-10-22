package com.dimalab.storymodengine.common.movement;

import com.dimalab.storymodengine.api.network.ClientboundPacket;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.network.context.PacketContext;

@Packet
public record MantleRejectPacket(int entityId) implements ClientboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        com.dimalab.storymodengine.client.model.locomotion.MantleClient.reject(entityId);
    }
}
