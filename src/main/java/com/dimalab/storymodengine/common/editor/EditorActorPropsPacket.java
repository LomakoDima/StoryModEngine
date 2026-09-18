package com.dimalab.storymodengine.common.editor;

import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.actor.SmeActorEntity;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

@Packet
public record EditorActorPropsPacket(int entityId, CompoundTag props) implements ServerboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        ServerPlayer sender = context.sender();
        context.enqueue(() -> apply(sender));
    }

    private void apply(ServerPlayer sender) {
        if (!EditorPermissions.allowed(sender, "edit an actor")) {
            return;
        }
        if (!(sender.level().getEntity(entityId) instanceof SmeActorEntity actor)) {
            return;
        }
        if (!EditorPermissions.inRange(sender, actor.getX(), actor.getY(), actor.getZ())) {
            return;
        }
        actor.setProps(props);
    }
}
