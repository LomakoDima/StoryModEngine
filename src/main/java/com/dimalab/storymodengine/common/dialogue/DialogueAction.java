package com.dimalab.storymodengine.common.dialogue;

import com.dimalab.storymodengine.api.dialogue.DialogueCommand;
public record DialogueAction(DialogueCommand command) implements DialogueEntry {
}
