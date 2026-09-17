package com.dimalab.storymodengine.common.scripting.compiler;

import com.dimalab.storymodengine.common.quest.Quest;
import com.dimalab.storymodengine.common.quest.QuestDefinition;
import com.dimalab.storymodengine.common.scripting.ast.ObjectiveNode;
import com.dimalab.storymodengine.common.scripting.ast.QuestDeclNode;
import com.dimalab.storymodengine.common.scripting.ast.RewardNode;
import com.dimalab.storymodengine.common.scripting.registry.ScriptingRegistryFacade;

public final class SmeQuestCompiler {

    private SmeQuestCompiler() {
    }

    public static QuestDefinition compile(QuestDeclNode node) {
        QuestDefinition.Builder builder = Quest.define(ScriptingRegistryFacade.storyId(node.id()));
        if (node.title() != null) {
            builder.title(node.title());
        }
        if (node.description() != null) {
            builder.description(node.description());
        }
        for (String prereq : node.prerequisites()) {
            builder.prerequisite(ScriptingRegistryFacade.storyId(prereq));
        }
        for (ObjectiveNode obj : node.objectives()) {
            builder.objective(ObjectiveDispatch.compile(obj));
        }
        for (RewardNode reward : node.rewards()) {
            builder.reward(RewardDispatch.compile(reward));
        }
        return builder.build();
    }
}
