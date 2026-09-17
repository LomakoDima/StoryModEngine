package com.dimalab.storymodengine.common.quest.event;

import com.dimalab.storymodengine.api.event.Event;
import com.dimalab.storymodengine.api.quest.ObjectiveState;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

public record QuestObjectiveProgressedEvent(
        ServerPlayer player,
        ResourceLocation questId,
        String objectiveId,
        int progress,
        int required,
        ObjectiveState state
) implements Event {
}
