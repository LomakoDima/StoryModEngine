package com.dimalab.storymodengine.common.quest;

import com.dimalab.storymodengine.api.quest.ObjectiveState;
import com.dimalab.storymodengine.api.quest.QuestState;
import java.util.Map;

public record QuestProgress(
        QuestState state,
        Map<String, Integer> objectiveProgress,
        Map<String, ObjectiveState> objectiveStates
) {

    public static QuestProgress started() {
        return new QuestProgress(QuestState.ACTIVE, Map.of(), Map.of());
    }
}
