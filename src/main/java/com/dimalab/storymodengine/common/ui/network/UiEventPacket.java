package com.dimalab.storymodengine.common.ui.network;

import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import com.dimalab.storymodengine.common.ui.UiSessionManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

@Packet
public record UiEventPacket(int sessionId, CompoundTag payload) implements ServerboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        ServerPlayer sender = context.sender();
        if (sender == null) {
            EngineLog.channel("Ui").warn("UiEventPacket received with no sender — dropping");
            return;
        }
        UiSessionManager.onClientEvent(sender, sessionId, payload);
    }
}
