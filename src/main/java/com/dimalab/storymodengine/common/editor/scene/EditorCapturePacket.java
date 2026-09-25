package com.dimalab.storymodengine.common.editor.scene;

import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.editor.EditorPermissions;
import com.dimalab.storymodengine.common.network.Network;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Packet
public record EditorCapturePacket(int requestId, int storeId, List<UUID> uuids, boolean returnData) implements ServerboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        ServerPlayer sender = context.sender();
        context.enqueue(() -> apply(sender));
    }

    private void apply(ServerPlayer sender) {
        if (!EditorPermissions.allowed(sender, "copy entities")) {
            return;
        }
        List<CompoundTag> tags = new ArrayList<>();
        List<UUID> done = new ArrayList<>();
        for (Entity entity : EditorDeletePacket.collect(sender, uuids)) {
            CompoundTag tag = EditorSceneStore.snapshot(entity);
            if (tag == null) {
                continue;
            }
            tags.add(tag);
            done.add(entity.getUUID());
        }
        EditorSceneStore.put(sender, storeId, tags);
        Network.sendToPlayer(sender, new EditorSceneReplyPacket(requestId, done, List.of(), returnData ? tags : List.of()));
    }
}
