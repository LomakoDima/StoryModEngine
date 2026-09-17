package com.dimalab.storymodengine.common.event.example;

import com.dimalab.storymodengine.common.event.Events;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import org.joml.Vector3f;

@Packet
public record EventTestPacket(Vector3f position) implements ServerboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        Events.post(new NetworkTriggeredTestEvent(context.sender(), position));
    }
}
