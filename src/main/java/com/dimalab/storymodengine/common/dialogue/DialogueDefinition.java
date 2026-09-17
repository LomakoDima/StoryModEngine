package com.dimalab.storymodengine.common.dialogue;

import com.dimalab.storymodengine.api.dialogue.DialogueCommand;
import com.dimalab.storymodengine.api.flow.Evaluator;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class DialogueDefinition {

    private final ResourceLocation id;
    private final String title;
    private final Map<String, DialogueNode> nodes;
    private final String startNodeId;

    private DialogueDefinition(ResourceLocation id, String title, Map<String, DialogueNode> nodes, String startNodeId) {
        this.id = id;
        this.title = title;
        this.nodes = Map.copyOf(nodes);
        this.startNodeId = startNodeId;
    }

    public ResourceLocation id() {
        return id;
    }

    public String title() {
        return title;
    }

    public Map<String, DialogueNode> nodes() {
        return nodes;
    }

    public DialogueNode node(String nodeId) {
        return nodes.get(nodeId);
    }

    public String startNodeId() {
        return startNodeId;
    }

    public static Builder builder(ResourceLocation id) {
        return new Builder(id);
    }

    public static final class Builder {
        private final ResourceLocation id;
        private String title;
        private final Map<String, List<DialogueEntry>> nodeEntries = new LinkedHashMap<>();
        private String startNodeId;
        private String currentNodeId;

        private List<DialogueChoice> pendingGroup;
        private boolean hasPendingChoice;
        private String pendingId;
        private String pendingText;
        private Evaluator<Boolean> pendingCondition;
        private String pendingTarget;
        private DialogueCommand pendingCommand;

        private Builder(ResourceLocation id) {
            this.id = id;
        }

        public Builder title(String title) {
            this.title = title;
            return this;
        }

        public Builder node(String nodeId) {
            closeChoiceGroup();
            currentNodeId = nodeId;
            if (startNodeId == null) {
                startNodeId = nodeId;
            }
            nodeEntries.computeIfAbsent(nodeId, key -> new ArrayList<>());
            return this;
        }

        public Builder line(String speaker, String text) {
            return line(new DialogueLine(speaker, text));
        }

        public Builder line(DialogueLine line) {
            closeChoiceGroup();
            requireNode().add(line);
            return this;
        }

        public Builder choice(String text) {
            return choice(null, text);
        }

        public Builder choice(String id, String text) {
            flushPendingChoice();
            hasPendingChoice = true;
            pendingId = id;
            pendingText = text;
            pendingCondition = null;
            pendingTarget = null;
            pendingCommand = null;
            return this;
        }

        public Builder gotoNode(String targetNodeId) {
            requirePendingChoice("gotoNode");
            pendingTarget = targetNodeId;
            return this;
        }

        public Builder condition(Evaluator<Boolean> condition) {
            requirePendingChoice("condition");
            pendingCondition = condition;
            return this;
        }

        public Builder command(DialogueCommand command) {
            requirePendingChoice("command");
            pendingCommand = command;
            return this;
        }

        public Builder action(DialogueCommand command) {
            closeChoiceGroup();
            requireNode().add(new DialogueAction(command));
            return this;
        }

        public Builder gate(Evaluator<Boolean> condition) {
            closeChoiceGroup();
            requireNode().add(new DialogueConditionEntry(condition));
            return this;
        }

        public Builder jump(String targetNodeId) {
            closeChoiceGroup();
            requireNode().add(new DialogueJump(targetNodeId));
            return this;
        }

        public Builder end() {
            closeChoiceGroup();
            requireNode().add(DialogueEnd.INSTANCE);
            return this;
        }

        public DialogueDefinition build() {
            closeChoiceGroup();
            if (startNodeId == null) {
                throw new IllegalStateException("DialogueDefinition '" + id + "' has no nodes — call .node(id) at least once");
            }
            Map<String, DialogueNode> nodes = new LinkedHashMap<>();
            nodeEntries.forEach((nodeId, entries) -> nodes.put(nodeId, new DialogueNode(nodeId, entries)));
            return new DialogueDefinition(id, title, nodes, startNodeId);
        }

        private List<DialogueEntry> requireNode() {
            if (currentNodeId == null) {
                throw new IllegalStateException("Call .node(id) before adding entries to a DialogueDefinition builder");
            }
            return nodeEntries.get(currentNodeId);
        }

        private void requirePendingChoice(String method) {
            if (!hasPendingChoice) {
                throw new IllegalStateException("." + method + "() must immediately follow .choice(text)");
            }
        }

        private void flushPendingChoice() {
            if (!hasPendingChoice) {
                return;
            }
            if (pendingGroup == null) {
                pendingGroup = new ArrayList<>();
            }
            String choiceId = pendingId != null ? pendingId : "choice_" + (pendingGroup.size() + 1);
            pendingGroup.add(new DialogueChoice(choiceId, pendingText, pendingCondition, pendingTarget, pendingCommand));
            hasPendingChoice = false;
        }

        private void closeChoiceGroup() {
            flushPendingChoice();
            if (pendingGroup != null && !pendingGroup.isEmpty()) {
                requireNode().add(new DialogueChoiceGroup(List.copyOf(pendingGroup)));
            }
            pendingGroup = null;
        }
    }
}
