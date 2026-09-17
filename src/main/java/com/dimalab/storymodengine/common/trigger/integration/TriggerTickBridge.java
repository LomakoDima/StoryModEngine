package com.dimalab.storymodengine.common.trigger.integration;

import com.dimalab.storymodengine.common.trigger.Trigger;
import com.dimalab.storymodengine.common.trigger.TriggerKind;
import com.dimalab.storymodengine.common.trigger.TriggerRegistry;
import com.dimalab.storymodengine.common.trigger.TriggerSystem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

public final class TriggerTickBridge {

    private static final AtomicBoolean REGISTERED = new AtomicBoolean(false);

    private static int counter = 0;

    private static final Map<ResourceLocation, Set<UUID>> insideNow = new ConcurrentHashMap<>();
    private static final Set<ResourceLocation> timeMatchingNow = ConcurrentHashMap.newKeySet();

    private TriggerTickBridge() {
    }

    public static void registerOnce() {
        if (REGISTERED.compareAndSet(false, true)) {
            MinecraftForge.EVENT_BUS.register(TriggerTickBridge.class);
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (++counter % Trigger.TIME_CHECK_WINDOW_TICKS != 0) {
            return;
        }

        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        long dayTime = server.overworld().getDayTime() % 24000;

        for (Trigger trigger : TriggerRegistry.all().values()) {
            if (!trigger.enabled()) {
                continue;
            }
            if (trigger.kind() == TriggerKind.LOCATION) {
                checkLocation(trigger, players);
            } else if (trigger.kind() == TriggerKind.TIME) {
                checkTime(trigger, (int) dayTime);
            }
        }
    }

    private static void checkLocation(Trigger trigger, List<ServerPlayer> players) {
        Set<UUID> wasInside = insideNow.computeIfAbsent(trigger.id(), id -> ConcurrentHashMap.newKeySet());
        for (ServerPlayer player : players) {
            boolean nowInside = trigger.containsPosition(player.position());
            boolean wasInsideBefore = wasInside.contains(player.getUUID());
            if (nowInside && !wasInsideBefore) {
                wasInside.add(player.getUUID());
                if (!trigger.whenExited()) {
                    TriggerSystem.fireForPlayer(trigger, player);
                }
            } else if (!nowInside && wasInsideBefore) {
                wasInside.remove(player.getUUID());
                if (trigger.whenExited()) {
                    TriggerSystem.fireForPlayer(trigger, player);
                }
            }
        }
    }

    private static void checkTime(Trigger trigger, int dayTime) {
        boolean matches = trigger.matchesTime(dayTime);
        boolean wasMatching = timeMatchingNow.contains(trigger.id());
        if (matches && !wasMatching) {
            timeMatchingNow.add(trigger.id());
            TriggerSystem.fireGlobal(trigger);
        } else if (!matches && wasMatching) {
            timeMatchingNow.remove(trigger.id());
        }
    }
}
