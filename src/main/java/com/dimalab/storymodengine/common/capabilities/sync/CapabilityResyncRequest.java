package com.dimalab.storymodengine.common.capabilities.sync;

import com.dimalab.storymodengine.common.capabilities.Capabilities;
import com.dimalab.storymodengine.api.capabilities.OwnerKind;
import com.dimalab.storymodengine.common.capabilities.registry.CapabilityDescriptor;
import com.dimalab.storymodengine.common.capabilities.registry.CapabilityRegistry;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

@Packet
public record CapabilityResyncRequest(ResourceLocation dataId) implements ServerboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        ServerPlayer sender = context.sender();
        if (sender == null) {
            return;
        }

        CapabilityDescriptor<?> descriptor = CapabilityRegistry.byId(dataId);
        if (descriptor == null || !descriptor.sync() || descriptor.ownerKind() != OwnerKind.ENTITY) {
            EngineLog.channel("Capabilities").warn(
                    "Rejected resync request for {} from {} — not a syncable Entity capability",
                    dataId, sender.getGameProfile().getName());
            return;
        }

        Capabilities.sync(sender, descriptor.dataType());
    }
}
