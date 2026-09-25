package com.dimalab.storymodengine.common.world;

import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.editor.EditorPermissions;
import com.dimalab.storymodengine.common.network.Network;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.server.level.ServerPlayer;

@Packet
public record WorldSettingsRequestPacket(int unused) implements ServerboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        ServerPlayer sender = context.sender();
        context.enqueue(() -> {
            if (sender != null && sender.hasPermissions(EditorPermissions.LEVEL)) {
                Network.sendToPlayer(sender, new WorldSettingsStatePacket(WorldSettings.snapshot(sender), ""));
            }
        });
    }
}
