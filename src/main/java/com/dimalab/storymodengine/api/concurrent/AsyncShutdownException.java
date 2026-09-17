package com.dimalab.storymodengine.api.concurrent;

public final class AsyncShutdownException extends RuntimeException {

    public AsyncShutdownException(String message) {
        super(message);
    }
}
