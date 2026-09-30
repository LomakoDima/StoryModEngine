package com.dimalab.storymodengine.common.cinematic.network;

import com.dimalab.storymodengine.api.network.ClientboundPacket;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.resources.ResourceLocation;

@Packet
public record SyncCutsceneDefinitionPacket(ResourceLocation id, byte[] data, boolean removed)
        implements ClientboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        CutsceneSync.receive(id, data, removed);
    }
}
