package com.dimalab.storymodengine.common.editor.scene;

import com.dimalab.storymodengine.api.network.ClientboundPacket;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.client.editor.history.EditorRequests;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.nbt.CompoundTag;

import java.util.List;
import java.util.UUID;

@Packet
public record EditorSceneReplyPacket(int requestId, List<UUID> uuids, List<Integer> ids, List<CompoundTag> data)
        implements ClientboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        context.enqueue(() -> EditorRequests.complete(requestId, uuids, ids, data));
    }
}
