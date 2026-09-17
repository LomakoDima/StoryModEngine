package com.dimalab.storymodengine.common.concurrent.debug;

import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public final class AsyncSelfTestReport {

    private final Queue<String> failures = new ConcurrentLinkedQueue<>();
    private final AtomicInteger passed = new AtomicInteger();
    private final AtomicInteger remaining;
    private final Runnable onDone;
    private final AtomicBoolean doneFired = new AtomicBoolean(false);

    public AsyncSelfTestReport(int totalChecks, Runnable onDone) {
        this.remaining = new AtomicInteger(totalChecks);
        this.onDone = onDone;
    }

    public void checkTrue(String name, boolean condition) {
        if (condition) {
            passed.incrementAndGet();
        } else {
            failures.add(name);
        }
    }

    public void fail(String name, String reason) {
        failures.add(name + " — " + reason);
    }

    public void finishOne() {
        if (remaining.decrementAndGet() <= 0) {
            fireDone();
        }
    }

    public void forceDone() {
        fireDone();
    }

    private void fireDone() {
        if (doneFired.compareAndSet(false, true)) {
            onDone.run();
        }
    }

    public int passedCount() {
        return passed.get();
    }

    public List<String> failures() {
        return List.copyOf(failures);
    }
}
