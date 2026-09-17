package com.dimalab.storymodengine.common.dialogue;

import com.dimalab.storymodengine.api.flow.Evaluator;

public record DialogueConditionEntry(Evaluator<Boolean> condition) implements DialogueEntry {
}
