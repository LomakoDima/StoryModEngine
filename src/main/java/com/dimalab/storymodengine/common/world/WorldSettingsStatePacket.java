package com.dimalab.storymodengine.common.world;

import com.dimalab.storymodengine.api.network.ClientboundPacket;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.client.editor.world.WorldSettingsClient;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.nbt.CompoundTag;

@Packet
public record WorldSettingsStatePacket(CompoundTag state, String message) implements ClientboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        context.enqueue(() -> WorldSettingsClient.onState(state, message));
    }
}
