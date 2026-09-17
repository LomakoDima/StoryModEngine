package com.dimalab.storymodengine.common.concurrent.executor;

import com.dimalab.storymodengine.api.concurrent.ExecutorKind;
import com.dimalab.storymodengine.common.logging.EngineLog;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class AsyncExecutors {

    public enum State { NOT_STARTED, RUNNING, SHUTTING_DOWN, TERMINATED }

    private static volatile AsyncExecutors current = new AsyncExecutors();

    private volatile State state = State.NOT_STARTED;
    private volatile ExecutorService cpu;
    private volatile ExecutorService io;
    private volatile ScheduledExecutorService scheduled;
    private final MainThreadDispatcher main = new MainThreadDispatcher();

    public static AsyncExecutors current() {
        return current;
    }

    public static void installAsCurrent(AsyncExecutors executors) {
        current = executors;
    }

    public static AsyncExecutors createForTest(ExecutorFactory factory) {
        AsyncExecutors executors = new AsyncExecutors();
        executors.start(factory);
        return executors;
    }

    public void start(ExecutorFactory factory) {
        this.cpu = factory.createCpu();
        this.io = factory.createIo();
        this.scheduled = factory.createScheduled();
        this.state = State.RUNNING;
    }

    public State state() {
        return state;
    }

    public boolean isAccepting() {
        return state == State.RUNNING;
    }

    public ExecutorService executorFor(ExecutorKind kind) {
        return switch (kind) {
            case CPU -> cpu;
            case IO -> io;
            case SCHEDULED -> throw new IllegalArgumentException("SCHEDULED has no ThreadPoolExecutor — use scheduled() instead");
            case MAIN -> throw new IllegalArgumentException("MAIN has no ThreadPoolExecutor — use main() instead");
        };
    }

    public ScheduledExecutorService scheduled() {
        return scheduled;
    }

    public MainThreadDispatcher main() {
        return main;
    }

    public void shutdown() {
        if (state == State.TERMINATED) {
            return;
        }
        state = State.SHUTTING_DOWN;

        scheduled.shutdownNow();

        cpu.shutdown();
        io.shutdown();
        boolean cpuDone = awaitQuiet(cpu, 5);
        boolean ioDone = awaitQuiet(io, 5);
        if (!cpuDone) {
            cpu.shutdownNow();
            cpuDone = awaitQuiet(cpu, 1);
        }
        if (!ioDone) {
            io.shutdownNow();
            ioDone = awaitQuiet(io, 1);
        }

        state = State.TERMINATED;
        if (cpuDone && ioDone) {
            EngineLog.channel("Async").info("Executors stopped cleanly.");
        } else {
            EngineLog.channel("Async").warn(
                    "Executors did not fully terminate within the shutdown window — cpu={} io={} — possible thread leak", cpuDone, ioDone);
        }
    }

    private static boolean awaitQuiet(java.util.concurrent.ExecutorService service, int seconds) {
        try {
            return service.awaitTermination(seconds, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
