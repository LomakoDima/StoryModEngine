package com.dimalab.storymodengine.api.concurrent;

public final class TaskTimeoutException extends RuntimeException {

    public TaskTimeoutException(String message) {
        super(message);
    }
}
