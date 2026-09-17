package com.dimalab.storymodengine.common.dialogue;

import java.util.List;

public record DialogueChoiceGroup(List<DialogueChoice> choices) implements DialogueEntry {
}
