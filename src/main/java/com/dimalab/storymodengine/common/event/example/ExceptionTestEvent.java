package com.dimalab.storymodengine.common.event.example;

import com.dimalab.storymodengine.api.event.Event;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

public record ExceptionTestEvent(ServerPlayer player, List<String> executionOrder) implements Event {
}
