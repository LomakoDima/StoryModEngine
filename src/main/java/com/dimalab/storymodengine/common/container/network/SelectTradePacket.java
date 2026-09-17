package com.dimalab.storymodengine.common.container.network;

import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.container.SmeTradeMenu;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.server.level.ServerPlayer;

@Packet
public record SelectTradePacket(int containerId, int index) implements ServerboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        ServerPlayer sender = context.sender();
        if (sender == null || sender.containerMenu.containerId != containerId || !(sender.containerMenu instanceof SmeTradeMenu menu)) {
            return;
        }
        if (!menu.stillValid(sender)) {
            return;
        }
        menu.setSelectionHint(index);
        menu.tryMoveItems(index);
    }
}
