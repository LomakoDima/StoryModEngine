package com.dimalab.storymodengine.common.vfx.network;

import com.dimalab.storymodengine.api.network.ClientboundPacket;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.client.vfx.VfxEngine;
import com.dimalab.storymodengine.common.network.context.PacketContext;

import java.util.Map;

@Packet
public record VfxPlayPacket(int netId, String effect, double x, double y, double z, int entityId,
                            float offsetX, float offsetY, float offsetZ, boolean followYaw,
                            long seed, Map<String, Double> params, String bone,
                            int targetEntityId, String targetBone, boolean hasTargetPoint,
                            double targetX, double targetY, double targetZ) implements ClientboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        context.enqueue(() -> VfxEngine.onNetPlay(netId, effect, x, y, z, entityId, offsetX, offsetY, offsetZ, followYaw, seed, params,
                bone, targetEntityId, targetBone, hasTargetPoint, targetX, targetY, targetZ));
    }
}
