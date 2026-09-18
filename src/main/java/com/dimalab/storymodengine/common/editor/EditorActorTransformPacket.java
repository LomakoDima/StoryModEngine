package com.dimalab.storymodengine.common.editor;

import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.actor.SmeActorEntity;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.server.level.ServerPlayer;

@Packet
public record EditorActorTransformPacket(int entityId, double x, double y, double z, float yaw, float pitch)
        implements ServerboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        ServerPlayer sender = context.sender();
        context.enqueue(() -> apply(sender));
    }

    private void apply(ServerPlayer sender) {
        if (!EditorPermissions.allowed(sender, "move an actor") || !Float.isFinite(yaw) || !Float.isFinite(pitch)) {
            return;
        }
        if (!(sender.level().getEntity(entityId) instanceof SmeActorEntity actor)) {
            return;
        }
        if (!EditorPermissions.inRange(sender, actor.getX(), actor.getY(), actor.getZ()) || !EditorPermissions.inRange(sender, x, y, z)) {
            return;
        }
        actor.moveTo(x, y, z, yaw, Math.max(-90f, Math.min(90f, pitch)));
    }
}
