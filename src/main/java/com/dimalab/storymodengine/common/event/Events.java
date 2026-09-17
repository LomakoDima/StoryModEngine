package com.dimalab.storymodengine.common.event;

import com.dimalab.storymodengine.api.event.Event;
public final class Events {

    private static final EventBus GLOBAL = new EventBus();

    private Events() {
    }

    public static EventBus bus() {
        return GLOBAL;
    }

    public static void post(Event event) {
        GLOBAL.post(event);
    }

    public static int register(Object target) {
        return GLOBAL.register(target);
    }

    public static void unregister(Object target) {
        GLOBAL.unregister(target);
    }
}
