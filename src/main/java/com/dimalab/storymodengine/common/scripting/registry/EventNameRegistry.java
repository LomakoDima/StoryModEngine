package com.dimalab.storymodengine.common.scripting.registry;

import com.dimalab.storymodengine.api.event.Event;
import com.dimalab.storymodengine.common.event.bridge.PlayerConnectedEvent;
import com.dimalab.storymodengine.common.event.bridge.PlayerDisconnectedEvent;
import com.dimalab.storymodengine.common.quest.bridgeevent.EntityKilledEvent;
import com.dimalab.storymodengine.common.quest.event.QuestCompletedEvent;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

public final class EventNameRegistry {

    private static final Map<String, Class<? extends Event>> TYPES = new ConcurrentHashMap<>();
    private static final Map<String, Function<Event, ServerPlayer>> EXTRACTORS = new ConcurrentHashMap<>();

    static {
        register("player.join", PlayerConnectedEvent.class, e -> ((PlayerConnectedEvent) e).player());
        register("player.leave", PlayerDisconnectedEvent.class, e -> ((PlayerDisconnectedEvent) e).player());
        register("entity.kill", EntityKilledEvent.class, e -> ((EntityKilledEvent) e).killer());
        register("quest.completed", QuestCompletedEvent.class, e -> ((QuestCompletedEvent) e).player());
    }

    private EventNameRegistry() {
    }

    public static <E extends Event> void register(String name, Class<E> type, Function<E, ServerPlayer> playerExtractor) {
        TYPES.put(name, type);
        @SuppressWarnings("unchecked")
        Function<Event, ServerPlayer> erased = (Function<Event, ServerPlayer>) (Function<?, ServerPlayer>) playerExtractor;
        EXTRACTORS.put(name, erased);
    }

    public static java.util.Set<String> names() {
        return java.util.Set.copyOf(TYPES.keySet());
    }

    public static boolean isKnown(String name) {
        return TYPES.containsKey(name);
    }

    public static Class<? extends Event> classFor(String name) {
        return TYPES.get(name);
    }

    public static Function<Event, ServerPlayer> playerExtractorFor(String name) {
        return EXTRACTORS.get(name);
    }
}
