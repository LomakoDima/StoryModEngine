package com.dimalab.storymodengine.common.quest.objective;

import com.dimalab.storymodengine.common.dialogue.DialogueDefinition;
import com.dimalab.storymodengine.common.dialogue.DialogueSystem;
import com.dimalab.storymodengine.common.dialogue.event.DialogueCompletedEvent;
import com.dimalab.storymodengine.common.dialogue.registry.DialogueRegistry;
import com.dimalab.storymodengine.common.flow.Flow;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.api.quest.ObjectiveState;
import com.dimalab.storymodengine.common.quest.persistence.QuestProgressStore;
import net.minecraft.resources.ResourceLocation;

final class DialogueObjective implements Objective {

    private final String id;
    private final ResourceLocation dialogueId;

    DialogueObjective(ResourceLocation dialogueId) {
        this.id = "dialogue_" + ObjectiveSupport.sanitize(dialogueId);
        this.dialogueId = dialogueId;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String description() {
        return "Dialogue: " + dialogueId;
    }

    @Override
    public Flow compile(ResourceLocation questId) {
        return Flow.sequence(
                Flow.action(ctx -> QuestProgressStore.setObjectiveState(ctx.player(), questId, id, ObjectiveState.ACTIVE)),
                Flow.action(ctx -> {
                    DialogueDefinition definition = DialogueRegistry.get(dialogueId);
                    if (definition == null) {
                        EngineLog.channel("Quest").error("Objective.dialogue({}): no dialogue registered under this id", dialogueId);
                        return;
                    }
                    DialogueSystem.start(ctx.player(), definition);
                }),
                Flow.waitForEvent(DialogueCompletedEvent.class, (ctx, event) ->
                        event.player().equals(ctx.player()) && event.dialogueId().equals(dialogueId)),
                Flow.action(ctx -> QuestProgressStore.completeObjective(ctx.player(), questId, id, requiredCount()))
        );
    }
}
