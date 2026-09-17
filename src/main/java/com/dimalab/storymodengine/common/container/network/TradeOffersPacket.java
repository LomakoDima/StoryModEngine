package com.dimalab.storymodengine.common.container.network;

import com.dimalab.storymodengine.api.network.ClientboundPacket;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.client.container.ClientTradeOffers;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.nbt.CompoundTag;

@Packet
public record TradeOffersPacket(int containerId, CompoundTag offers) implements ClientboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        ClientTradeOffers.apply(containerId, offers);
    }
}
