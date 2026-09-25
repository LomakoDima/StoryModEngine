package com.dimalab.storymodengine.common.editor.scene;

import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.editor.EditorPermissions;
import com.dimalab.storymodengine.common.entity.custom.ModelEntity;
import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

@Packet
public record EditorEntityFieldPacket(UUID uuid, String field, String text, double number)
        implements ServerboundPacket, PacketHandler {

    private static final int MAX_TEXT = 64;

    @Override
    public void handle(PacketContext context) {
        ServerPlayer sender = context.sender();
        context.enqueue(() -> apply(sender));
    }

    private void apply(ServerPlayer sender) {
        if (!EditorPermissions.allowed(sender, "edit an entity field")) {
            return;
        }
        Entity entity = sender.serverLevel().getEntity(uuid);
        if (entity == null || entity instanceof Player) {
            return;
        }
        if (!EditorPermissions.inRange(sender, entity.getX(), entity.getY(), entity.getZ())) {
            return;
        }
        String value = text == null ? "" : text.strip();
        if (value.length() > MAX_TEXT) {
            value = value.substring(0, MAX_TEXT);
        }
        switch (field) {
            case "npc.model" -> {
                if (entity instanceof NpcEntity npc && !value.isEmpty()) {
                    npc.setModelName(value);
                }
            }
            case "npc.skin" -> {
                if (entity instanceof NpcEntity npc) {
                    npc.setSkinOwner(value);
                }
            }
            case "npc.health" -> {
                if (entity instanceof NpcEntity npc && Double.isFinite(number)) {
                    float health = (float) Math.max(0.0, Math.min(number, npc.getMaxHealth()));
                    npc.setHealth(health);
                }
            }
            case "npc.width" -> {
                if (entity instanceof NpcEntity npc && Double.isFinite(number)) {
                    if (number < 0.0) {
                        npc.resetBodyWidth();
                    } else {
                        npc.setBodyWidth((float) Math.min(number, 4.0));
                    }
                }
            }
            case "prop.model" -> {
                if (entity instanceof ModelEntity prop && !value.isEmpty()) {
                    prop.setModelName(value);
                }
            }
            default -> {
            }
        }
    }
}
