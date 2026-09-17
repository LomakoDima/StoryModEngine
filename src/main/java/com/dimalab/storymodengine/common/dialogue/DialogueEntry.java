package com.dimalab.storymodengine.common.dialogue;

public sealed interface DialogueEntry
        permits DialogueLine, DialogueChoiceGroup, DialogueAction, DialogueConditionEntry, DialogueJump, DialogueEnd {
}
