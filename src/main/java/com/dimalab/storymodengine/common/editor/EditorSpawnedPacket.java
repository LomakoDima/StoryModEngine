package com.dimalab.storymodengine.common.editor;

import com.dimalab.storymodengine.api.network.ClientboundPacket;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.client.editor.viewport.EditorWorldOps;
import com.dimalab.storymodengine.common.network.context.PacketContext;

@Packet
public record EditorSpawnedPacket(int entityId, String model, boolean select) implements ClientboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        context.enqueue(() -> EditorWorldOps.onSpawned(entityId, model, select));
    }
}
