package com.dimalab.storymodengine.common.ui.network;

import com.dimalab.storymodengine.api.network.ClientboundPacket;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.client.ui.ClientUiPlayer;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.nbt.CompoundTag;

import java.util.List;

/**
 * Incremental update to an open session's {@code UiData} — {@code patch} holds every changed key's
 * new value, {@code removed} every key that was cleared. Applied into the client's {@code
 * mutableStateMapOf}-backed {@code UiData}, whose writes automatically recompose any {@code
 * @Composable} reading the affected key — no manual dirty-marking on either side.
 */
@Packet
public record PatchUiDataPacket(int sessionId, CompoundTag patch, List<String> removed)
        implements ClientboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        ClientUiPlayer.onPatch(this);
    }
}
