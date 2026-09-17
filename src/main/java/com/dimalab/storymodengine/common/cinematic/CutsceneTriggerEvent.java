package com.dimalab.storymodengine.common.cinematic;

import com.dimalab.storymodengine.api.event.Event;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

public record CutsceneTriggerEvent(Player player, ResourceLocation cutsceneId, ResourceLocation triggerId) implements Event {
}
