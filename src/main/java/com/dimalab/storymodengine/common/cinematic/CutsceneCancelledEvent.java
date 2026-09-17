package com.dimalab.storymodengine.common.cinematic;

import com.dimalab.storymodengine.api.event.Event;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

public record CutsceneCancelledEvent(ServerPlayer player, ResourceLocation cutsceneId) implements Event {
}
