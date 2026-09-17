package com.dimalab.storymodengine.common.dialogue.event;

import com.dimalab.storymodengine.api.event.Event;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

public record DialogueChoiceOpenedEvent(ServerPlayer player, ResourceLocation dialogueId, String nodeId, int entryIndex, List<String> choiceIds) implements Event {
}
