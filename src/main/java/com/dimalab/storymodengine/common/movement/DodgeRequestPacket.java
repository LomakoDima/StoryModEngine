package com.dimalab.storymodengine.common.movement;

import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.network.Network;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Packet
public record DodgeRequestPacket(int direction) implements ServerboundPacket, PacketHandler {

    public static final int DURATION_TICKS = 12;
    public static final int COOLDOWN_TICKS = 18;
    private static final float EXHAUSTION = 0.15f;

    private static final Map<UUID, Long> LAST = new ConcurrentHashMap<>();

    @Override
    public void handle(PacketContext context) {
        ServerPlayer sender = context.sender();
        if (sender == null || direction < 0 || direction > 3 || sender.isSpectator() || sender.isPassenger()) {
            return;
        }
        long now = sender.level().getGameTime();
        Long last = LAST.get(sender.getUUID());
        if (last != null && now - last < DURATION_TICKS + COOLDOWN_TICKS - 2) {
            return;
        }
        LAST.put(sender.getUUID(), now);
        sender.causeFoodExhaustion(EXHAUSTION);
        Network.sendToTracking(sender, new DodgePacket(sender.getId(), direction));
    }
}
