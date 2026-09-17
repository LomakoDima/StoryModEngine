package com.dimalab.storymodengine.common.container;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

public record ContainerLayout(Component title, int size, int columns, int npcEntityId, boolean equipment) {

    public void write(FriendlyByteBuf buf) {
        buf.writeComponent(title);
        buf.writeVarInt(size);
        buf.writeVarInt(columns);
        buf.writeVarInt(npcEntityId + 1);
        buf.writeBoolean(equipment);
    }

    public static ContainerLayout read(FriendlyByteBuf buf) {
        return new ContainerLayout(buf.readComponent(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt() - 1, buf.readBoolean());
    }
}
