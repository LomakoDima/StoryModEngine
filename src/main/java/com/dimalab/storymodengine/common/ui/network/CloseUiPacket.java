package com.dimalab.storymodengine.common.ui.network;

import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.client.ui.ClientUiPlayer;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import com.dimalab.storymodengine.common.ui.UiSessionManager;
import net.minecraft.server.level.ServerPlayer;

@Packet
public record CloseUiPacket(int sessionId) implements PacketHandler {

    @Override
    public void handle(PacketContext context) {
        if (context.isClient()) {
            ClientUiPlayer.onClosedByServer(sessionId);
            return;
        }
        ServerPlayer sender = context.sender();
        if (sender == null) {
            EngineLog.channel("Ui").warn("CloseUiPacket received with no sender — dropping");
            return;
        }
        UiSessionManager.onClientClosed(sender, sessionId);
    }
}
