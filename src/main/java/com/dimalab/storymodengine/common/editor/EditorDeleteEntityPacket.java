package com.dimalab.storymodengine.common.editor;

import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

@Packet
public record EditorDeleteEntityPacket(int entityId) implements ServerboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        ServerPlayer sender = context.sender();
        context.enqueue(() -> delete(sender));
    }

    private void delete(ServerPlayer sender) {
        if (!EditorPermissions.allowed(sender, "delete an entity")) {
            return;
        }
        Entity entity = sender.level().getEntity(entityId);
        if (entity == null || entity instanceof Player || !EditorPermissions.inRange(sender, entity.getX(), entity.getY(), entity.getZ())) {
            return;
        }
        EngineLog.channel("Editor").info("{} deleted {}", sender.getGameProfile().getName(), entity.getDisplayName().getString());
        entity.discard();
    }
}
