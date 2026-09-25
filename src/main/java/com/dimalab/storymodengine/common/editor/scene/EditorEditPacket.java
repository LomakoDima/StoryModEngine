package com.dimalab.storymodengine.common.editor.scene;

import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.actor.ActorIndex;
import com.dimalab.storymodengine.common.actor.SmeActorEntity;
import com.dimalab.storymodengine.common.editor.EditorPermissions;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

@Packet
public record EditorEditPacket(UUID uuid, boolean rename, String name, CompoundTag props) implements ServerboundPacket, PacketHandler {

    private static final int MAX_LENGTH = 64;

    @Override
    public void handle(PacketContext context) {
        ServerPlayer sender = context.sender();
        context.enqueue(() -> apply(sender));
    }

    private void apply(ServerPlayer sender) {
        if (!EditorPermissions.allowed(sender, "edit an entity")) {
            return;
        }
        Entity entity = sender.serverLevel().getEntity(uuid);
        if (entity == null || entity instanceof Player || !EditorPermissions.inRange(sender, entity.getX(), entity.getY(), entity.getZ())) {
            return;
        }
        if (rename) {
            applyName(sender, entity, name);
        } else if (entity instanceof SmeActorEntity actor && props != null) {
            actor.setProps(props);
        }
    }

    private static void applyName(ServerPlayer sender, Entity entity, String name) {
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
        entity.setCustomName(trimmed.isEmpty() ? null : Component.literal(trimmed));
    }
}
