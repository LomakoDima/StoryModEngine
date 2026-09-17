package com.dimalab.storymodengine.common.dialogue;

import java.util.List;

public record DialogueNode(String id, List<DialogueEntry> entries) {

    public DialogueNode {
        entries = List.copyOf(entries);
    }
}
