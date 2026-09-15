package com.dimalab.storymodengine.common.ui.network;

import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.client.ui.ClientUiPlayer;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import com.dimalab.storymodengine.common.ui.UiSessionManager;
import net.minecraft.server.level.ServerPlayer;

/**
 * Travels in either direction — implements neither {@code ServerboundPacket} nor {@code
 * ClientboundPacket}, so {@code PacketDirection.of} resolves it to {@code BIDIRECTIONAL} and Forge
 * performs no direction check; {@link #handle} branches on {@link PacketContext#isClient()}/{@link
 * PacketContext#isServer()} instead, exactly per that interface's own documented contract for a
 * packet declaring neither marker.
 *
 * <p>Server → client: the server closed the session (e.g. {@code UiSession#close()} ran) — the
 * client dismisses the screen if it's still open. Client → server: the player closed the screen
 * themselves (pressed Escape, or another screen replaced it) — the server drops its {@code
 * UiSession} bookkeeping so it isn't leaked.
 */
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
