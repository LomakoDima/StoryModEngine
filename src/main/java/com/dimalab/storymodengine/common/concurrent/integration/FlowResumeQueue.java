package com.dimalab.storymodengine.common.concurrent.integration;

import com.dimalab.storymodengine.common.logging.EngineLog;

import java.util.concurrent.ConcurrentLinkedQueue;

public final class FlowResumeQueue {

    private static final ConcurrentLinkedQueue<Runnable> QUEUE = new ConcurrentLinkedQueue<>();

    private FlowResumeQueue() {
    }

    public static void offer(Runnable resume) {
        QUEUE.offer(resume);
    }

    static void drain() {
        Runnable resume;
        while ((resume = QUEUE.poll()) != null) {
            try {
                resume.run();
            } catch (Exception e) {
                EngineLog.channel("Async").error("Flow resume threw", e);
            }
        }
    }

    public static void clear() {
        QUEUE.clear();
    }

    public static int size() {
        return QUEUE.size();
    }
}
