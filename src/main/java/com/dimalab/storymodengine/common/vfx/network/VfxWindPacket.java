package com.dimalab.storymodengine.common.vfx.network;

import com.dimalab.storymodengine.api.network.ClientboundPacket;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.client.vfx.VfxWind;
import com.dimalab.storymodengine.common.network.context.PacketContext;

@Packet
public record VfxWindPacket(float angle, float strength, float gust) implements ClientboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        context.enqueue(() -> VfxWind.set(angle, strength, gust));
    }
}
