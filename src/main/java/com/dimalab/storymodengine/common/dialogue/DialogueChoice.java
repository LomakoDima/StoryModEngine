package com.dimalab.storymodengine.common.dialogue;

import com.dimalab.storymodengine.api.dialogue.DialogueCommand;
import com.dimalab.storymodengine.api.flow.Evaluator;

public record DialogueChoice(
        String id,
        String text,
        Evaluator<Boolean> condition,
        String targetNodeId,
        DialogueCommand command
) {

    public DialogueChoice(String id, String text) {
        this(id, text, null, null, null);
    }

    public DialogueChoice withText(String value) {
        if (value == null || value.equals(text)) return this;
        return new DialogueChoice(id, value, condition, targetNodeId, command);
    }

    public boolean isAvailable(com.dimalab.storymodengine.common.flow.FlowContext flowContext) {
        return condition == null || Boolean.TRUE.equals(condition.evaluate(flowContext));
    }
}
