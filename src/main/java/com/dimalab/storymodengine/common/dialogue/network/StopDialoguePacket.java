package com.dimalab.storymodengine.common.dialogue.network;

import com.dimalab.storymodengine.client.dialogue.ClientDialoguePlayer;
import com.dimalab.storymodengine.api.network.ClientboundPacket;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.network.context.PacketContext;

@Packet
public record StopDialoguePacket() implements ClientboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        ClientDialoguePlayer.onStop();
    }
}
