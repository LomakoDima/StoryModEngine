package com.dimalab.storymodengine.common.ui.network;

import com.dimalab.storymodengine.api.network.ClientboundPacket;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.client.ui.ClientUiPlayer;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.nbt.CompoundTag;

/**
 * "Show HUD overlay {@code hudId} under session {@code sessionId}, seeded with {@code state}" — the HUD counterpart of
 * {@link OpenUiScreenPacket}. Later changes travel as {@link PatchUiDataPacket}, and {@link CloseUiPacket} hides it,
 * exactly as for a screen.
 */
@Packet
public record ShowUiHudPacket(int sessionId, String hudId, CompoundTag state)
        implements ClientboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        ClientUiPlayer.onShowHud(this);
    }
}
