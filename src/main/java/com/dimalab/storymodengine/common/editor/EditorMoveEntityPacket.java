package com.dimalab.storymodengine.common.editor;

import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

@Packet
public record EditorMoveEntityPacket(int entityId, double x, double y, double z, float yaw) implements ServerboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        ServerPlayer sender = context.sender();
        context.enqueue(() -> move(sender));
    }

    private void move(ServerPlayer sender) {
        if (!EditorPermissions.allowed(sender, "move an entity") || !Float.isFinite(yaw)) {
            return;
        }
        Entity entity = sender.level().getEntity(entityId);
        if (entity == null || entity instanceof Player) {
            return;
        }
        if (!EditorPermissions.inRange(sender, entity.getX(), entity.getY(), entity.getZ()) || !EditorPermissions.inRange(sender, x, y, z)) {
            return;
        }
        entity.moveTo(x, y, z, yaw, entity.getXRot());
        if (entity instanceof LivingEntity living) {
            living.setYHeadRot(yaw);
            living.setYBodyRot(yaw);
        }
    }
}
