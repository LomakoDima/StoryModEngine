package com.dimalab.storymodengine.common.flow;

import com.dimalab.storymodengine.api.flow.FlowRunState;
import com.dimalab.storymodengine.common.capabilities.Capabilities;
import com.dimalab.storymodengine.common.event.Events;
import com.dimalab.storymodengine.common.flow.integration.event.FlowCompletedEvent;
import com.dimalab.storymodengine.common.flow.integration.event.FlowFailedEvent;
import com.dimalab.storymodengine.common.flow.integration.persistence.ModFlowCapabilities;
import com.dimalab.storymodengine.common.flow.integration.persistence.StoryFlowData;
import com.dimalab.storymodengine.common.flow.registry.FlowRegistry;
import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

public final class FlowManager {

    private static final Map<UUID, Map<ResourceLocation, FlowInstance>> ACTIVE = new ConcurrentHashMap<>();

    private FlowManager() {
    }

    public static FlowHandle start(ResourceLocation flowId, ServerPlayer player) {
        return start(flowId, player, Map.of());
    }

    public static FlowHandle start(ResourceLocation flowId, ServerPlayer player, Map<String, Object> variables) {
        Flow flow = FlowRegistry.get(flowId);
        if (flow == null) {
            EngineLog.channel("Flow").warn("start({}) — no Flow registered under this id", flowId);
            return null;
        }
        FlowContext context = new FlowContext(player, flowId);
        variables.forEach(context::put);
        FlowRuntime runtime = FlowRuntime.start(flowId, flow, context);
        FlowInstance instance = new FlowInstance(flowId, runtime, FlowRunState.RUNNING);
        instancesFor(player).put(flowId, instance);
        persist(player, instance);
        return new FlowHandle(instance);
    }

    public static void tick() {
        for (Map<ResourceLocation, FlowInstance> playerFlows : ACTIVE.values()) {
            for (FlowInstance instance : playerFlows.values().toArray(FlowInstance[]::new)) {
                if (instance.runState() != FlowRunState.RUNNING) {
                    continue;
                }
                var before = instance.runtime().state();
                instance.runtime().tick();
                if (instance.runtime().state() != before) {
                    instance.syncFromNodeState();
                    onTransition(instance);
                }
            }
        }
    }

    static void cancel(ServerPlayer player, ResourceLocation flowId) {
        FlowInstance instance = instancesFor(player).get(flowId);
        if (instance == null) {
            return;
        }
        FlowRunState before = instance.runState();
        if (before != FlowRunState.RUNNING && before != FlowRunState.PAUSED) {
            return;
        }
        instance.cancel();
        onTransition(instance);
    }

    public static boolean selectChoice(ServerPlayer player, ResourceLocation flowId, String transitionId) {
        FlowInstance instance = instancesFor(player).get(flowId);
        if (instance == null) {
            EngineLog.channel("Flow").warn("selectChoice: no active flow {} for {}", flowId, player.getGameProfile().getName());
            return false;
        }
        boolean selected = instance.selectChoice(transitionId);
        if (selected) {
            persist(player, instance);
        }
        return selected;
    }

    public static Collection<FlowHandle> getActiveFlows(ServerPlayer player) {
        return instancesFor(player).values().stream().map(FlowHandle::new).collect(Collectors.toList());
    }

    public static void resumeAll(ServerPlayer player) {
        StoryFlowData data = Capabilities.get(player, ModFlowCapabilities.FLOW_DATA);
        if (data == null || data.activeFlows.isEmpty()) {
            return;
        }
        int resumed = 0;
        java.util.List<ResourceLocation> stale = new java.util.ArrayList<>();
        for (FlowState state : data.activeFlows.values()) {
            if (state.runState != FlowRunState.RUNNING && state.runState != FlowRunState.PAUSED) {
                continue;
            }
            Flow flow = FlowRegistry.get(state.flowId);
            if (flow == null) {
                stale.add(state.flowId);
                continue;
            }
            FlowContext context = new FlowContext(player, state.flowId);
            FlowRuntime runtime = FlowRuntime.resume(state.flowId, flow, context, state);
            FlowInstance instance = new FlowInstance(state.flowId, runtime, state.runState);
            instancesFor(player).put(state.flowId, instance);
            resumed++;
        }
        if (!stale.isEmpty()) {
            for (ResourceLocation id : stale) {
                data.activeFlows.remove(id.toString());
            }
            EngineLog.channel("Flow").info("Dropped {} saved flow(s) for {} whose scripts no longer exist: {}", stale.size(), player.getGameProfile().getName(), stale);
        }
        if (resumed > 0) {
            EngineLog.channel("Flow").info("Restored {} flow(s) for {}", resumed, player.getGameProfile().getName());
        }
    }

    private static Map<ResourceLocation, FlowInstance> instancesFor(ServerPlayer player) {
        return ACTIVE.computeIfAbsent(player.getUUID(), id -> new ConcurrentHashMap<>());
    }

    private static void onTransition(FlowInstance instance) {
        ServerPlayer player = instance.runtime().player();
        persist(player, instance);
        switch (instance.runState()) {
            case COMPLETED -> {
                EngineLog.channel("Flow").info("Flow {} completed for {}", instance.flowId(), player.getGameProfile().getName());
                Events.post(new FlowCompletedEvent(player, instance.flowId()));
                instancesFor(player).remove(instance.flowId());
            }
            case FAILED -> {
                EngineLog.channel("Flow").warn("Flow {} failed for {}: {}", instance.flowId(), player.getGameProfile().getName(), instance.runtime().failureDescription());
                Events.post(new FlowFailedEvent(player, instance.flowId()));
                instancesFor(player).remove(instance.flowId());
            }
            case CANCELLED -> {
                EngineLog.channel("Flow").info("Flow {} cancelled for {}", instance.flowId(), player.getGameProfile().getName());
                instancesFor(player).remove(instance.flowId());
            }
            default -> {
            }
        }
    }

    private static void persist(ServerPlayer player, FlowInstance instance) {
        StoryFlowData data = Capabilities.get(player, ModFlowCapabilities.FLOW_DATA);
        if (data == null) {
            return;
        }
        FlowRunState runState = instance.runState();
        if (runState == FlowRunState.COMPLETED || runState == FlowRunState.FAILED || runState == FlowRunState.CANCELLED) {
            data.activeFlows.remove(instance.flowId().toString());
        } else {
            data.activeFlows.put(instance.flowId().toString(), instance.toFlowState());
        }
        Capabilities.markDirty(player, ModFlowCapabilities.FLOW_DATA);
        ModFlowCapabilities.FLOW_DATA.sync(player);
    }
}
