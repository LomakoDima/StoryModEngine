package com.dimalab.storymodengine.common.movement;

import com.dimalab.storymodengine.api.network.ClientboundPacket;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.network.context.PacketContext;

@Packet
public record MantlePacket(int entityId, int type, float yaw, int ticks, double edgeX, double top, double edgeZ)
        implements ClientboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        com.dimalab.storymodengine.client.model.locomotion.MantleClient.remote(entityId, type, yaw, ticks, edgeX, top, edgeZ);
    }
}
