package com.dimalab.storymodengine.common.cinematic;

import com.dimalab.storymodengine.api.event.Event;
import net.minecraft.server.level.ServerPlayer;

public record TitleCardCompletedEvent(ServerPlayer player) implements Event {
}
