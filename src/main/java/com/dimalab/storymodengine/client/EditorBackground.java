package com.dimalab.storymodengine.client;

import com.dimalab.storymodengine.common.logging.EngineLog;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public final class EditorBackground {

    private static final AtomicInteger COUNTER = new AtomicInteger(1);

    public static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(
            Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors() / 2)),
            runnable -> {
                Thread thread = new Thread(runnable, "SME-Editor-" + COUNTER.getAndIncrement());
                thread.setDaemon(true);
                thread.setContextClassLoader(EditorBackground.class.getClassLoader());
                thread.setUncaughtExceptionHandler((t, e) -> EngineLog.channel("Editor").error("Uncaught exception on " + t.getName(), e));
                return thread;
            });

    private EditorBackground() {
    }
}
