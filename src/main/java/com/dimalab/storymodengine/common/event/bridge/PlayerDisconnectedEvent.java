package com.dimalab.storymodengine.common.event.bridge;

import com.dimalab.storymodengine.api.event.Event;
import net.minecraft.server.level.ServerPlayer;

public record PlayerDisconnectedEvent(ServerPlayer player) implements Event {
}
