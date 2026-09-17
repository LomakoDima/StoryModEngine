package com.dimalab.storymodengine.common.trigger;

import com.dimalab.storymodengine.api.event.Event;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.lang.reflect.Method;
import java.util.function.Function;

final class EventPlayerExtractor {

    private EventPlayerExtractor() {
    }

    @SuppressWarnings("unchecked")
    static <E extends Event> Function<Object, ServerPlayer> tryFind(Class<E> eventType) {
        Method accessor;
        try {
            accessor = eventType.getMethod("player");
        } catch (NoSuchMethodException e) {
            return null;
        }
        if (!Player.class.isAssignableFrom(accessor.getReturnType())) {
            return null;
        }
        return event -> {
            try {
                Object result = accessor.invoke(event);
                return result instanceof ServerPlayer serverPlayer ? serverPlayer : null;
            } catch (ReflectiveOperationException e) {
                return null;
            }
        };
    }
}
