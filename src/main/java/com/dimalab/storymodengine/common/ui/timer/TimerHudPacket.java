package com.dimalab.storymodengine.common.ui.timer;

import com.dimalab.storymodengine.api.network.ClientboundPacket;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.client.ui.time.ClientHudTimers;
import com.dimalab.storymodengine.common.network.context.PacketContext;

import java.util.List;

@Packet
public record TimerHudPacket(List<TimerSnapshot> timers) implements ClientboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        ClientHudTimers.replaceAll(timers);
    }
}
