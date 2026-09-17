package com.dimalab.storymodengine.common.cinematic;

import com.dimalab.storymodengine.api.event.Event;
import net.minecraft.server.level.ServerPlayer;

public record TitleCardCancelledEvent(ServerPlayer player) implements Event {
}
