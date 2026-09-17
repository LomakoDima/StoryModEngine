package com.dimalab.storymodengine.common.quest.network;

import com.dimalab.storymodengine.api.network.ClientboundPacket;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import com.dimalab.storymodengine.client.quest.QuestToast;

@Packet
public record QuestToastPacket(String message) implements ClientboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        QuestToast.show(message);
    }
}
