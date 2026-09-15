package com.dimalab.storymodengine.common.ui;

import com.dimalab.storymodengine.common.logging.EngineLog;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** {@code screenId -> UiSessionHandler}. Same shape as {@code shop.ShopDefinitionRegistry}. */
public final class UiSessionHandlerRegistry {

    private static final Map<String, UiSessionHandler> HANDLERS = new ConcurrentHashMap<>();

    private UiSessionHandlerRegistry() {
    }

    public static void register(String screenId, UiSessionHandler handler) {
        if (HANDLERS.containsKey(screenId)) {
            EngineLog.channel("Ui").warn(
                    "UI session handler for screen '{}' registered more than once — the later registration replaces the earlier one", screenId);
        }
        HANDLERS.put(screenId, handler);
    }

    public static UiSessionHandler get(String screenId) {
        return HANDLERS.get(screenId);
    }
}
