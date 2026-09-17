package com.dimalab.storymodengine.common.dialogue;

import com.dimalab.storymodengine.common.dialogue.event.DialogueChoiceOpenedEvent;
import com.dimalab.storymodengine.common.dialogue.event.DialogueLineStartedEvent;
import com.dimalab.storymodengine.common.event.Events;
import com.dimalab.storymodengine.common.flow.FlowHandle;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

public final class DialogueInstance {

    private final ServerPlayer player;
    private final ResourceLocation dialogueId;
    private final DialogueDefinition definition;
    private FlowHandle flowHandle;

    private DialogueState state = DialogueState.NOT_STARTED;
    private String currentNodeId;
    private int currentEntryIndex = -1;
    private DialogueLine currentLine;
    private List<DialogueChoice> currentChoices = List.of();

    DialogueInstance(ServerPlayer player, ResourceLocation dialogueId, DialogueDefinition definition) {
        this.player = player;
        this.dialogueId = dialogueId;
        this.definition = definition;
    }

    void attachHandle(FlowHandle flowHandle) {
        this.flowHandle = flowHandle;
    }

    public ServerPlayer player() {
        return player;
    }

    public ResourceLocation dialogueId() {
        return dialogueId;
    }

    public DialogueDefinition definition() {
        return definition;
    }

    public FlowHandle flowHandle() {
        return flowHandle;
    }

    public DialogueState state() {
        return state;
    }

    public String currentNodeId() {
        return currentNodeId;
    }

    public int currentEntryIndex() {
        return currentEntryIndex;
    }

    public DialogueLine currentLine() {
        return currentLine;
    }

    public List<DialogueChoice> currentChoices() {
        return currentChoices;
    }

    public DialogueChoice findChoice(String transitionId) {
        for (DialogueChoice choice : currentChoices) {
            if (choice.id().equals(transitionId)) {
                return choice;
            }
        }
        return null;
    }

    void showLine(String nodeId, int entryIndex, DialogueLine line) {
        currentNodeId = nodeId;
        currentEntryIndex = entryIndex;
        currentLine = line;
        currentChoices = List.of(new DialogueChoice("continue", "Continue"));
        state = DialogueState.WAITING_FOR_INPUT;
        Events.post(new DialogueLineStartedEvent(player, dialogueId, nodeId, entryIndex));
        DialogueSystem.notifyStep(this);
    }

    void showChoices(String nodeId, int entryIndex, List<DialogueChoice> availableChoices) {
        currentNodeId = nodeId;
        currentEntryIndex = entryIndex;
        currentLine = null;
        currentChoices = availableChoices;
        state = DialogueState.WAITING_FOR_CHOICE;
        Events.post(new DialogueChoiceOpenedEvent(player, dialogueId, nodeId, entryIndex, availableChoices.stream().map(DialogueChoice::id).toList()));
        DialogueSystem.notifyStep(this);
    }

    void markPlaying() {
        state = DialogueState.PLAYING;
    }

    void markCompleted() {
        state = DialogueState.COMPLETED;
        DialogueSystem.notifyFinished(this, false);
    }

    void markCancelled() {
        state = DialogueState.CANCELLED;
        DialogueSystem.notifyFinished(this, true);
    }
}
