package com.dimalab.storymodengine.common.cinematic.network;

import com.dimalab.storymodengine.client.cinematic.ClientTitleCardPlayer;
import com.dimalab.storymodengine.common.cinematic.titlecard.TitleCard;
import com.dimalab.storymodengine.api.network.ClientboundPacket;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.network.context.PacketContext;

@Packet
public record PlayTitleCardPacket(TitleCard titleCard) implements ClientboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        ClientTitleCardPlayer.play(titleCard);
    }
}
