package com.dimalab.storymodengine.common.editor.scene;

import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.actor.SmeActorEntity;
import com.dimalab.storymodengine.common.editor.EditorPermissions;
import com.dimalab.storymodengine.common.entity.custom.ModelEntity;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.List;

@Packet
public record EditorTransformBatchPacket(List<EditorTransformEntry> entries) implements ServerboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        ServerPlayer sender = context.sender();
        context.enqueue(() -> apply(sender));
    }

    private void apply(ServerPlayer sender) {
        if (!EditorPermissions.allowed(sender, "move entities")) {
            return;
        }
        ServerLevel level = sender.serverLevel();
        int applied = 0;
        for (EditorTransformEntry entry : entries) {
            if (applied++ >= EditorSceneStore.MAX_ENTITIES) {
                break;
            }
            if (!Float.isFinite(entry.yaw()) || !Float.isFinite(entry.pitch())) {
                continue;
            }
            Entity entity = level.getEntity(entry.uuid());
            if (entity == null || entity instanceof Player) {
                continue;
            }
            if (!EditorPermissions.inRange(sender, entity.getX(), entity.getY(), entity.getZ())
                    || !EditorPermissions.inRange(sender, entry.x(), entry.y(), entry.z())) {
                continue;
            }
            if (entity instanceof ModelEntity prop) {
                prop.moveTo(entry.x(), entry.y(), entry.z(), prop.getYRot(), prop.getXRot());
                if (entry.rotation() != null && Float.isFinite(entry.rotation().w)) {
                    prop.setModelRotation(entry.rotation());
                }
                if (entry.scale() != null && entry.scale().isFinite()) {
                    prop.setModelScale(entry.scale());
                }
            } else if (entity instanceof SmeActorEntity actor) {
                actor.moveTo(entry.x(), entry.y(), entry.z(), entry.yaw(), Math.max(-90f, Math.min(90f, entry.pitch())));
            } else {
                entity.moveTo(entry.x(), entry.y(), entry.z(), entry.yaw(), entity.getXRot());
                if (entity instanceof LivingEntity living) {
                    living.setYHeadRot(entry.yaw());
                    living.setYBodyRot(entry.yaw());
                }
            }
        }
    }
}
