package com.dimalab.storymodengine.common.concurrent.executor;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;

public interface ExecutorFactory {

    ExecutorService createCpu();

    ExecutorService createIo();

    ScheduledExecutorService createScheduled();

    String describe();
}
