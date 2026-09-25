package com.dimalab.storymodengine.common.editor.scene;

import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.editor.EditorPermissions;
import com.dimalab.storymodengine.common.network.Network;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Packet
public record EditorDeletePacket(int requestId, int storeId, List<UUID> uuids) implements ServerboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        ServerPlayer sender = context.sender();
        context.enqueue(() -> apply(sender));
    }

    private void apply(ServerPlayer sender) {
        if (!EditorPermissions.allowed(sender, "delete entities")) {
            return;
        }
        List<Entity> targets = collect(sender, uuids);
        List<CompoundTag> tags = new ArrayList<>();
        List<UUID> done = new ArrayList<>();
        for (Entity entity : targets) {
            CompoundTag tag = EditorSceneStore.snapshot(entity);
            if (tag == null) {
                continue;
            }
            tags.add(tag);
            done.add(entity.getUUID());
        }
        EditorSceneStore.put(sender, storeId, tags);
        for (Entity entity : targets) {
            for (Entity passenger : entity.getIndirectPassengers()) {
                if (!(passenger instanceof Player)) {
                    passenger.discard();
                }
            }
            entity.discard();
        }
        Network.sendToPlayer(sender, new EditorSceneReplyPacket(requestId, done, List.of(), List.of()));
    }

    static List<Entity> collect(ServerPlayer sender, List<UUID> uuids) {
        ServerLevel level = sender.serverLevel();
        Set<UUID> wanted = new HashSet<>(uuids);
        List<Entity> result = new ArrayList<>();
        for (UUID uuid : uuids) {
            if (result.size() >= EditorSceneStore.MAX_ENTITIES) {
                break;
            }
            Entity entity = level.getEntity(uuid);
            if (entity == null || entity instanceof Player || !EditorPermissions.inRange(sender, entity.getX(), entity.getY(), entity.getZ())) {
                continue;
            }
            Entity vehicle = entity.getVehicle();
            if (vehicle != null && wanted.contains(vehicle.getUUID())) {
                continue;
            }
            result.add(entity);
        }
        return result;
    }
}
