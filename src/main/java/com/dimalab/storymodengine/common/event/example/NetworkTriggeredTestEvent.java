package com.dimalab.storymodengine.common.event.example;

import com.dimalab.storymodengine.api.event.Event;
import net.minecraft.server.level.ServerPlayer;
import org.joml.Vector3f;

public record NetworkTriggeredTestEvent(ServerPlayer player, Vector3f position) implements Event {
}
