package com.dimalab.storymodengine.common.ui.network;

import com.dimalab.storymodengine.api.network.ClientboundPacket;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.client.ui.ClientUiPlayer;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.nbt.CompoundTag;

/**
 * "Open screen {@code screenId} under session {@code sessionId}, seeded with {@code state}" — sent
 * once when {@code UiSessionManager.open} succeeds. Mirrors {@code ShopOpenPacket}'s own
 * "full snapshot, not a delta" choice for the initial open; subsequent state changes travel as
 * {@link PatchUiDataPacket} instead of a second {@code OpenUiScreenPacket}.
 */
@Packet
public record OpenUiScreenPacket(int sessionId, String screenId, CompoundTag state)
        implements ClientboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        ClientUiPlayer.onOpen(this);
    }
}
