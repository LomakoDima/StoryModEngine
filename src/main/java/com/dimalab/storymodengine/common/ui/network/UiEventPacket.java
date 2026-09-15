package com.dimalab.storymodengine.common.ui.network;

import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import com.dimalab.storymodengine.common.ui.UiSessionManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

/**
 * "Something happened in session {@code sessionId}, here's the free-form payload" — a request, not
 * a fact: {@link UiSessionManager#onClientEvent} validates the sender actually owns {@code
 * sessionId} before dispatching anything, the same ownership discipline {@code DialogueChoicePacket}
 * and {@code ShopBuyPacket} already follow for their own server-authoritative actions. {@code
 * payload} has no fixed schema — matched by string-key convention inside each screen's own {@code
 * UiSessionHandler}, the same way {@code DialogueUiKeys}-style constants disambiguate free-form NBT
 * elsewhere in this engine's own HollowEngine-precedent research.
 */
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
