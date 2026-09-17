package com.dimalab.storymodengine.common.flow.example;

import com.dimalab.storymodengine.api.event.Event;
import net.minecraft.server.level.ServerPlayer;

public record FlowDemoSignalEvent(ServerPlayer player) implements Event {
}
