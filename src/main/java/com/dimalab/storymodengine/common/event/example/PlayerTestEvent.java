package com.dimalab.storymodengine.common.event.example;

import com.dimalab.storymodengine.api.event.Event;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

public class PlayerTestEvent implements Event {

    private final ServerPlayer player;
    private final List<String> executionOrder;

    public PlayerTestEvent(ServerPlayer player, List<String> executionOrder) {
        this.player = player;
        this.executionOrder = executionOrder;
    }

    public ServerPlayer player() {
        return player;
    }

    public List<String> executionOrder() {
        return executionOrder;
    }
}
