package com.dimalab.storymodengine.common.quest.objective;

import com.dimalab.storymodengine.common.flow.Flow;
import com.dimalab.storymodengine.common.quest.event.QuestCompletedEvent;
import net.minecraft.resources.ResourceLocation;

final class QuestCompletionObjective implements Objective {

    private final String id;
    private final ResourceLocation targetQuestId;

    QuestCompletionObjective(ResourceLocation targetQuestId) {
        this.id = "quest_" + ObjectiveSupport.sanitize(targetQuestId);
        this.targetQuestId = targetQuestId;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String description() {
        return "Complete " + targetQuestId;
    }

    @Override
    public Flow compile(ResourceLocation questId) {
        return ObjectiveSupport.waitFor(questId, this, QuestCompletedEvent.class,
                (player, event) -> event.player().equals(player) && event.questId().equals(targetQuestId));
    }
}
