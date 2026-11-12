package com.dimalab.storymodengine.common.dialogue;

import com.dimalab.storymodengine.api.dialogue.DialogueCommand;
import com.dimalab.storymodengine.common.flow.Flow;
import com.dimalab.storymodengine.common.flow.FlowContext;
import com.dimalab.storymodengine.common.flow.Transition;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class DialogueRunner {

    private DialogueRunner() {
    }

    static Flow compile(DialogueDefinition definition) {
        Map<String, Flow> nodeFlows = new HashMap<>();
        for (DialogueNode node : definition.nodes().values()) {
            nodeFlows.put(node.id(), compileEntries(definition, node.id(), node.entries(), 0, nodeFlows));
        }
        return Flow.lazy(() -> nodeFlows.get(definition.startNodeId()));
    }

    private static Flow compileEntries(DialogueDefinition definition, String nodeId, List<DialogueEntry> entries, int index, Map<String, Flow> nodeFlows) {
        if (index >= entries.size()) {
            return terminal(definition);
        }

        DialogueEntry entry = entries.get(index);
        int nextIndex = index + 1;
        Flow continuation = compileEntries(definition, nodeId, entries, nextIndex, nodeFlows);

        if (entry instanceof DialogueLine line) {
            return compileLine(definition, nodeId, index, line, continuation);
        }
        if (entry instanceof DialogueChoiceGroup group) {
            return compileChoiceGroup(definition, nodeId, index, group, continuation, nodeFlows);
        }
        if (entry instanceof DialogueAction action) {
            return Flow.sequence(runCommand(definition, action.command()), continuation);
        }
        if (entry instanceof DialogueConditionEntry conditionEntry) {
            return Flow.sequence(Flow.condition(conditionEntry.condition()), continuation);
        }
        if (entry instanceof DialogueJump jump) {
            return Flow.lazy(() -> nodeFlows.get(jump.targetNodeId()));
        }
        if (entry instanceof DialogueEnd) {
            return terminal(definition);
        }
        throw new IllegalStateException("Unknown DialogueEntry: " + entry.getClass());
    }

    private static Flow compileLine(DialogueDefinition definition, String nodeId, int entryIndex, DialogueLine line, Flow continuation) {
        Flow showLine = Flow.action(ctx -> {
            DialogueInstance instance = DialogueSystem.activeInstance(ctx.player());
            if (instance != null) {
                instance.showLine(nodeId, entryIndex, DialogueText.line(ctx, line));
            }
        });
        Flow waitForContinue = Flow.choice(new Transition("continue", continuation));
        return Flow.sequence(showLine, waitForContinue);
    }

    private static Flow compileChoiceGroup(DialogueDefinition definition, String nodeId, int entryIndex, DialogueChoiceGroup group, Flow fallThrough, Map<String, Flow> nodeFlows) {
        Flow showChoices = Flow.action(ctx -> {
            DialogueInstance instance = DialogueSystem.activeInstance(ctx.player());
            if (instance == null) {
                return;
            }
            List<DialogueChoice> available = new ArrayList<>();
            for (DialogueChoice choice : group.choices()) {
                if (choice.isAvailable(ctx)) {
                    available.add(DialogueText.choice(ctx, choice));
                }
            }
            instance.showChoices(nodeId, entryIndex, available);
        });

        List<Transition> transitions = new ArrayList<>();
        for (DialogueChoice choice : group.choices()) {
            Flow target = choice.targetNodeId() != null
                    ? Flow.lazy(() -> nodeFlows.get(choice.targetNodeId()))
                    : fallThrough;
            Flow afterChoice = choice.command() == null ? target : Flow.sequence(runCommand(definition, choice.command()), target);
            transitions.add(new Transition(choice.id(), afterChoice));
        }

        return Flow.sequence(showChoices, Flow.choice(transitions.toArray(new Transition[0])));
    }

    private static Flow runCommand(DialogueDefinition definition, DialogueCommand command) {
        return Flow.action(ctx -> command.execute(new DialogueContext(ctx, definition.id())));
    }

    private static Flow terminal(DialogueDefinition definition) {
        return Flow.action(ctx -> {
            DialogueInstance instance = DialogueSystem.activeInstance(ctx.player());
            if (instance != null) {
                instance.markCompleted();
            }
        });
    }
}
