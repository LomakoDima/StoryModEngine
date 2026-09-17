package com.dimalab.storymodengine.common.quest;

import com.dimalab.storymodengine.api.quest.QuestState;
import com.dimalab.storymodengine.common.event.Events;
import com.dimalab.storymodengine.common.flow.Flow;
import com.dimalab.storymodengine.common.flow.FlowHandle;
import com.dimalab.storymodengine.common.flow.FlowManager;
import com.dimalab.storymodengine.common.flow.registry.FlowRegistry;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.quest.event.QuestFailedEvent;
import com.dimalab.storymodengine.common.quest.event.QuestStartedEvent;
import com.dimalab.storymodengine.common.quest.persistence.QuestProgressStore;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class QuestSystem {

    private static final Map<ResourceLocation, Flow> COMPILED = new ConcurrentHashMap<>();
    private static final Map<UUID, Map<ResourceLocation, FlowHandle>> ACTIVE = new ConcurrentHashMap<>();

    private QuestSystem() {
    }

    public static QuestHandle start(ServerPlayer player, ResourceLocation questId) {
        QuestDefinition definition = QuestRegistry.get(questId);
        if (definition == null) {
            EngineLog.channel("Quest").warn("start({}): no quest registered under this id", questId);
            return null;
        }
        if (isActive(player, questId)) {
            EngineLog.channel("Quest").warn("start({}): already active for {}", questId, player.getGameProfile().getName());
            return null;
        }
        for (ResourceLocation prerequisite : definition.prerequisites()) {
            if (!QuestProgressStore.isCompleted(player, prerequisite)) {
                EngineLog.channel("Quest").warn("start({}): prerequisite '{}' not completed for {}",
                        questId, prerequisite, player.getGameProfile().getName());
                return null;
            }
        }

        ResourceLocation flowId = compiledFlowId(questId);
        Flow flow = COMPILED.computeIfAbsent(questId, id -> QuestCompiler.compile(definition));
        FlowRegistry.register(flowId, flow);

        QuestProgressStore.startQuest(player, questId);
        Events.post(new QuestStartedEvent(player, questId));

        FlowHandle handle = FlowManager.start(flowId, player);
        if (handle == null) {
            EngineLog.channel("Quest").error("start({}): FlowManager rejected the compiled quest flow", questId);
            return null;
        }
        instancesFor(player).put(questId, handle);
        EngineLog.channel("Quest").info("Quest '{}' started for {}", questId, player.getGameProfile().getName());
        return new QuestHandle(player, questId);
    }

    public static void stop(ServerPlayer player, ResourceLocation questId) {
        FlowHandle handle = instancesFor(player).remove(questId);
        if (handle == null) {
            return;
        }
        handle.cancel();
        QuestProgressStore.setQuestState(player, questId, QuestState.FAILED);
        Events.post(new QuestFailedEvent(player, questId));
        EngineLog.channel("Quest").info("Quest '{}' stopped for {}", questId, player.getGameProfile().getName());
    }

    public static boolean isActive(ServerPlayer player, ResourceLocation questId) {
        FlowHandle handle = instancesFor(player).get(questId);
        return handle != null && handle.isRunning();
    }

    public static boolean isCompleted(ServerPlayer player, ResourceLocation questId) {
        return QuestProgressStore.isCompleted(player, questId);
    }

    public static QuestProgress progress(ServerPlayer player, ResourceLocation questId) {
        return QuestProgressStore.get(player, questId);
    }

    static void notifyCompleted(ServerPlayer player, ResourceLocation questId) {
        instancesFor(player).remove(questId);
    }

    private static Map<ResourceLocation, FlowHandle> instancesFor(ServerPlayer player) {
        return ACTIVE.computeIfAbsent(player.getUUID(), id -> new ConcurrentHashMap<>());
    }

    private static ResourceLocation compiledFlowId(ResourceLocation questId) {
        return new ResourceLocation(questId.getNamespace(), questId.getPath() + "_quest_flow");
    }
}
