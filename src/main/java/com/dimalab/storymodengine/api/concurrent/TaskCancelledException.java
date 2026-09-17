package com.dimalab.storymodengine.api.concurrent;

public final class TaskCancelledException extends RuntimeException {

    public TaskCancelledException() {
        super("Task was cancelled", null, false, false);
    }
}
