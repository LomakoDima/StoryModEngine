package com.dimalab.storymodengine.common.quest.bridgeevent;

import com.dimalab.storymodengine.api.event.Event;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

public record ItemCollectedEvent(ServerPlayer player, ResourceLocation itemId, int count) implements Event {
}
