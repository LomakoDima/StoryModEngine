package com.dimalab.storymodengine.common.vfx.network;

import com.dimalab.storymodengine.api.network.ClientboundPacket;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.client.vfx.VfxEngine;
import com.dimalab.storymodengine.common.network.context.PacketContext;

@Packet
public record VfxStopPacket(int netId, boolean immediate) implements ClientboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        context.enqueue(() -> VfxEngine.onNetStop(netId, immediate));
    }
}
