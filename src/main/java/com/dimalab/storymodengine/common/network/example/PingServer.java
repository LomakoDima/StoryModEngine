package com.dimalab.storymodengine.common.network.example;

import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.network.Network;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.server.level.ServerPlayer;

@Packet
public record PingServer(long clientTimeMillis) implements ServerboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        ServerPlayer sender = context.sender();
        if (sender == null) {
            EngineLog.channel("Network").warn("PingServer received with no sender — dropping");
            return;
        }
        Network.sendToPlayer(sender, new PongClient(clientTimeMillis, System.currentTimeMillis()));
    }
}
