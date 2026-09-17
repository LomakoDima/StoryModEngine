package com.dimalab.storymodengine.common.trigger;

import com.dimalab.storymodengine.api.event.Event;
import com.dimalab.storymodengine.api.event.EventPriority;
import com.dimalab.storymodengine.common.event.Events;
import com.dimalab.storymodengine.common.flow.FlowManager;
import com.dimalab.storymodengine.common.flow.registry.FlowRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class TriggerSystem {

    private static final Map<ResourceLocation, ResourceLocation> COMPILED_FLOW_IDS = new ConcurrentHashMap<>();

    private TriggerSystem() {
    }

    public static void arm(Trigger trigger) {
        if (trigger.kind() != TriggerKind.EVENT) {
            return;
        }
        armEvent(trigger);
    }

    @SuppressWarnings("unchecked")
    private static void armEvent(Trigger trigger) {
        Events.bus().subscribe((Class<Event>) trigger.eventType(), EventPriority.NORMAL, event -> onEventFired(trigger, event));
    }

    private static void onEventFired(Trigger trigger, Event event) {
        if (!trigger.enabled()) {
            return;
        }
        ServerPlayer player = trigger.playerExtractor() != null ? trigger.playerExtractor().apply(event) : null;
        if (player != null) {
            fireForPlayer(trigger, player);
        } else {
            fireGlobal(trigger);
        }
    }

    public static void fireForPlayer(Trigger trigger, ServerPlayer player) {
        if (!trigger.enabled()) {
            return;
        }
        if (trigger.policy() == TriggerPolicy.ONCE && TriggerFiredTracker.hasFired(trigger, player)) {
            return;
        }
        TriggerFiredTracker.markFired(trigger, player);
        FlowManager.start(compiledFlowId(trigger), player);
    }

    public static void fireGlobal(Trigger trigger) {
        if (!trigger.enabled()) {
            return;
        }
        if (trigger.policy() == TriggerPolicy.ONCE && TriggerFiredTracker.hasFiredGlobal(trigger)) {
            return;
        }
        TriggerFiredTracker.markFiredGlobal(trigger);
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        ResourceLocation flowId = compiledFlowId(trigger);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            FlowManager.start(flowId, player);
        }
    }

    private static ResourceLocation compiledFlowId(Trigger trigger) {
        return COMPILED_FLOW_IDS.computeIfAbsent(trigger.id(), id -> {
            ResourceLocation flowId = new ResourceLocation(id.getNamespace(), id.getPath() + "_trigger_flow");
            FlowRegistry.register(flowId, trigger.flow());
            return flowId;
        });
    }
}
