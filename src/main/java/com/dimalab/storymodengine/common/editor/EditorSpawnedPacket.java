package com.dimalab.storymodengine.common.editor;

import com.dimalab.storymodengine.api.network.ClientboundPacket;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.client.editor.viewport.EditorWorldOps;
import com.dimalab.storymodengine.common.network.context.PacketContext;

import java.util.UUID;

@Packet
public record EditorSpawnedPacket(int entityId, UUID uuid, String model, boolean select) implements ClientboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        context.enqueue(() -> EditorWorldOps.onSpawned(entityId, uuid, model, select));
    }
}
