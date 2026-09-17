package com.dimalab.storymodengine.common.cinematic.example;

import com.dimalab.storymodengine.api.event.Event;
import net.minecraft.server.level.ServerPlayer;

public record ShowcaseSignalEvent(ServerPlayer player) implements Event {
}
