package com.dimalab.storymodengine.common.event.example;

import net.minecraft.server.level.ServerPlayer;

import java.util.List;

public final class ChildTestEvent extends PlayerTestEvent {

    public ChildTestEvent(ServerPlayer player, List<String> executionOrder) {
        super(player, executionOrder);
    }
}
