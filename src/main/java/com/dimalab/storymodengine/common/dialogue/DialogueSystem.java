package com.dimalab.storymodengine.common.dialogue;

import com.dimalab.storymodengine.common.dialogue.event.DialogueCancelledEvent;
import com.dimalab.storymodengine.common.dialogue.event.DialogueChoiceSelectedEvent;
import com.dimalab.storymodengine.common.dialogue.event.DialogueCompletedEvent;
import com.dimalab.storymodengine.common.dialogue.event.DialogueLineCompletedEvent;
import com.dimalab.storymodengine.common.dialogue.event.DialogueStartedEvent;
import com.dimalab.storymodengine.common.dialogue.network.DialogueStepPacket;
import com.dimalab.storymodengine.common.dialogue.network.StopDialoguePacket;
import com.dimalab.storymodengine.common.event.Events;
import com.dimalab.storymodengine.common.flow.Flow;
import com.dimalab.storymodengine.common.flow.FlowHandle;
import com.dimalab.storymodengine.common.flow.FlowManager;
import com.dimalab.storymodengine.common.flow.registry.FlowRegistry;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.network.Network;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class DialogueSystem {

    private static final Map<ResourceLocation, Flow> COMPILED = new ConcurrentHashMap<>();
    private static final Map<UUID, DialogueInstance> ACTIVE = new ConcurrentHashMap<>();

    private DialogueSystem() {
    }

    public static DialogueHandle start(ServerPlayer player, DialogueDefinition definition) {
        stop(player);

        Flow flow = COMPILED.computeIfAbsent(definition.id(), id -> DialogueRunner.compile(definition));
        ResourceLocation flowId = compiledFlowId(definition.id());
        FlowRegistry.register(flowId, flow);

        DialogueInstance instance = new DialogueInstance(player, definition.id(), definition);
        ACTIVE.put(player.getUUID(), instance);
        Events.post(new DialogueStartedEvent(player, definition.id()));

        FlowHandle handle = FlowManager.start(flowId, player);
        instance.attachHandle(handle);
        if (handle == null) {
            EngineLog.channel("Dialogue").error("Failed to start dialogue {} — see console", definition.id()).toChat(player);
            ACTIVE.remove(player.getUUID(), instance);
        }
        return new DialogueHandle(instance);
    }

    public static DialogueHandle getActive(ServerPlayer player) {
        DialogueInstance instance = activeInstance(player);
        return instance == null ? null : new DialogueHandle(instance);
    }

    public static boolean selectChoice(ServerPlayer player, ResourceLocation dialogueId, String transitionId) {
        DialogueInstance instance = activeInstance(player);
        if (instance == null || !instance.dialogueId().equals(dialogueId)) {
            EngineLog.channel("Dialogue").warn("selectChoice: no active dialogue {} for {}", dialogueId, player.getGameProfile().getName());
            return false;
        }
        if (instance.findChoice(transitionId) == null) {
            EngineLog.channel("Dialogue").warn(
                    "selectChoice: '{}' is not currently offered for {} — rejected", transitionId, player.getGameProfile().getName());
            return false;
        }

        boolean wasLine = instance.state() == DialogueState.WAITING_FOR_INPUT;
        String nodeId = instance.currentNodeId();
        int entryIndex = instance.currentEntryIndex();
        instance.markPlaying();

        boolean selected = instance.flowHandle().selectChoice(transitionId);
        if (!selected) {
            return false;
        }
        if (wasLine) {
            Events.post(new DialogueLineCompletedEvent(player, dialogueId, nodeId, entryIndex));
        } else {
            Events.post(new DialogueChoiceSelectedEvent(player, dialogueId, transitionId));
        }
        return true;
    }

    public static void stop(ServerPlayer player) {
        DialogueInstance instance = activeInstance(player);
        if (instance == null) {
            return;
        }
        if (instance.flowHandle() != null) {
            instance.flowHandle().cancel();
        }
        instance.markCancelled();
    }

    static DialogueInstance activeInstance(ServerPlayer player) {
        return player == null ? null : ACTIVE.get(player.getUUID());
    }

    static void notifyStep(DialogueInstance instance) {
        List<String> choiceIds = instance.currentChoices().stream().map(DialogueChoice::id).toList();
        List<String> choiceTexts = instance.currentChoices().stream().map(choice -> choice.text() == null ? "" : choice.text()).toList();
        java.util.Optional<String> lineText = java.util.Optional.ofNullable(instance.currentLine()).map(DialogueLine::text);
        Network.sendToPlayer(instance.player(), new DialogueStepPacket(
                instance.dialogueId(), instance.currentNodeId(), instance.currentEntryIndex(), choiceIds, lineText, choiceTexts));
    }

    static void notifyFinished(DialogueInstance instance, boolean cancelled) {
        ACTIVE.remove(instance.player().getUUID(), instance);
        if (cancelled) {
            Events.post(new DialogueCancelledEvent(instance.player(), instance.dialogueId()));
        } else {
            Events.post(new DialogueCompletedEvent(instance.player(), instance.dialogueId()));
        }
        Network.sendToPlayer(instance.player(), new StopDialoguePacket());
    }

    private static ResourceLocation compiledFlowId(ResourceLocation dialogueId) {
        return new ResourceLocation(dialogueId.getNamespace(), dialogueId.getPath() + "_flow");
    }
}
