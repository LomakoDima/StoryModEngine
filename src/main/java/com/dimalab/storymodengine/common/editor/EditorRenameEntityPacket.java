package com.dimalab.storymodengine.common.editor;

import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.actor.ActorIndex;
import com.dimalab.storymodengine.common.actor.SmeActorEntity;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

@Packet
public record EditorRenameEntityPacket(int entityId, String name) implements ServerboundPacket, PacketHandler {

    private static final int MAX_LENGTH = 64;

    @Override
    public void handle(PacketContext context) {
        ServerPlayer sender = context.sender();
        context.enqueue(() -> apply(sender));
    }

    private void apply(ServerPlayer sender) {
        if (!EditorPermissions.allowed(sender, "rename an entity")) {
            return;
        }
        Entity entity = sender.level().getEntity(entityId);
        if (entity == null || entity instanceof Player || !EditorPermissions.inRange(sender, entity.getX(), entity.getY(), entity.getZ())) {
            return;
        }
        String trimmed = name.strip();
        if (trimmed.length() > MAX_LENGTH) {
            trimmed = trimmed.substring(0, MAX_LENGTH);
        }
        if (entity instanceof SmeActorEntity actor) {
            String cleaned = trimmed.replaceAll("[^\\p{L}\\p{N}_.\\-]", "_");
            if (cleaned.isEmpty()) {
                return;
            }
            actor.setActorName(ActorIndex.get(sender.getServer()).uniqueName(cleaned, actor.getUUID()));
            return;
        }
        if (trimmed.isEmpty()) {
            entity.setCustomName(null);
        } else {
            entity.setCustomName(Component.literal(trimmed));
        }
    }
}
