package com.dimalab.storymodengine.common.ui.network;

import com.dimalab.storymodengine.api.network.ClientboundPacket;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.client.ui.ClientUiPlayer;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.nbt.CompoundTag;

import java.util.List;

@Packet
public record PatchUiDataPacket(int sessionId, CompoundTag patch, List<String> removed)
        implements ClientboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        ClientUiPlayer.onPatch(this);
    }
}
