package com.dimalab.storymodengine.common.concurrent;

import com.dimalab.storymodengine.api.concurrent.ExecutorKind;

import java.util.Map;

public record AsyncStats(
        Map<ExecutorKind, KindStats> byKind,
        int liveTasks,
        int resumeQueueDepth,
        int tickScheduleDepth,
        boolean debugHistoryEnabled,
        int debugHistorySize
) {
    public record KindStats(
            long submitted, long completed, long failed, long cancelled, long rejected,
            int poolSize, int activeCount, int queuedCount
    ) {
    }
}
