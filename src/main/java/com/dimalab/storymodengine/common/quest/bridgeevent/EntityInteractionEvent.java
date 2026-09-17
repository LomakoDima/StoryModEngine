package com.dimalab.storymodengine.common.quest.bridgeevent;

import com.dimalab.storymodengine.api.event.Event;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

public record EntityInteractionEvent(ServerPlayer player, ResourceLocation entityTypeId) implements Event {
}
