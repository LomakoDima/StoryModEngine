package com.dimalab.storymodengine.common.concurrent;

import com.dimalab.storymodengine.common.concurrent.integration.AsyncLifecycle;
import com.dimalab.storymodengine.common.concurrent.integration.ConcurrencyTickBridge;

public final class ConcurrencyBootstrap {

    private ConcurrencyBootstrap() {
    }

    public static void init() {
        AsyncLifecycle.registerOnce();
        ConcurrencyTickBridge.registerOnce();
    }
}
