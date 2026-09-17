package com.dimalab.storymodengine.common.concurrent;

import com.dimalab.storymodengine.api.concurrent.ExecutorKind;
import com.dimalab.storymodengine.api.concurrent.TaskState;

public record TaskInfo(
        long id,
        String name,
        ExecutorKind kind,
        TaskState state,
        Long parentId,
        long createdAtNanos,
        Long startedAtNanos,
        Long finishedAtNanos,
        String errorSummary
) {
    public long durationMillis() {
        if (startedAtNanos == null) {
            return -1;
        }
        long end = finishedAtNanos != null ? finishedAtNanos : System.nanoTime();
        return (end - startedAtNanos) / 1_000_000;
    }
}
