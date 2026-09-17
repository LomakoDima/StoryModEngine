package com.dimalab.storymodengine.common.concurrent.executor;

import com.dimalab.storymodengine.api.concurrent.ExecutorKind;

import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class PlatformThreadExecutorFactory implements ExecutorFactory {

    @Override
    public ThreadPoolExecutor createCpu() {
        int threads = Math.max(2, Runtime.getRuntime().availableProcessors() - 1);
        return new ThreadPoolExecutor(threads, threads, 0L, TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(), new AsyncThreadFactory(ExecutorKind.CPU));
    }

    @Override
    public ThreadPoolExecutor createIo() {
        return new ThreadPoolExecutor(0, 64, 60L, TimeUnit.SECONDS,
                new SynchronousQueue<>(), new AsyncThreadFactory(ExecutorKind.IO));
    }

    @Override
    public ScheduledExecutorService createScheduled() {
        return Executors.newScheduledThreadPool(1, new AsyncThreadFactory(ExecutorKind.SCHEDULED));
    }

    @Override
    public String describe() {
        return "platform threads";
    }
}
