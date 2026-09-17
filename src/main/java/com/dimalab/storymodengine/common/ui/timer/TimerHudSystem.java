package com.dimalab.storymodengine.common.ui.timer;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.network.Network;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID)
public final class TimerHudSystem {

    private static final Map<UUID, LinkedHashMap<String, TimerSnapshot>> TIMERS = new ConcurrentHashMap<>();

    private TimerHudSystem() {
    }

    public static void startCountdown(ServerPlayer player, String id, double seconds, String title) {
        long end = player.server.overworld().getGameTime() + Math.max(1L, Math.round(seconds * 20.0));
        put(player, new TimerSnapshot(id, title, true, end));
    }

    public static void startStopwatch(ServerPlayer player, String id, String title) {
        put(player, new TimerSnapshot(id, title, false, player.server.overworld().getGameTime()));
    }

    public static void stop(ServerPlayer player, String id) {
        LinkedHashMap<String, TimerSnapshot> timers = TIMERS.get(player.getUUID());
        if (timers != null && timers.remove(id) != null) {
            send(player);
        }
    }

    public static void clear(ServerPlayer player) {
        TIMERS.remove(player.getUUID());
        send(player);
    }

    private static void put(ServerPlayer player, TimerSnapshot timer) {
        TIMERS.computeIfAbsent(player.getUUID(), uuid -> new LinkedHashMap<>()).put(timer.id(), timer);
        send(player);
    }

    private static void send(ServerPlayer player) {
        LinkedHashMap<String, TimerSnapshot> timers = TIMERS.get(player.getUUID());
        Network.sendToPlayer(player, new TimerHudPacket(timers == null ? List.of() : new ArrayList<>(timers.values())));
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            send(player);
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || TIMERS.isEmpty()) {
            return;
        }
        MinecraftServer server = event.getServer();
        long now = server.overworld().getGameTime();
        if (now % 10 != 0) {
            return;
        }
        for (Map.Entry<UUID, LinkedHashMap<String, TimerSnapshot>> entry : TIMERS.entrySet()) {
            boolean changed = false;
            Iterator<TimerSnapshot> iterator = entry.getValue().values().iterator();
            while (iterator.hasNext()) {
                TimerSnapshot timer = iterator.next();
                if (timer.countdown() && timer.gameTick() + 20 <= now) {
                    iterator.remove();
                    changed = true;
                }
            }
            if (changed) {
                ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
                if (player != null) {
                    send(player);
                }
            }
        }
    }
}
