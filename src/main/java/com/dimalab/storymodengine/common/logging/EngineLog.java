package com.dimalab.storymodengine.common.logging;

import net.minecraft.network.chat.Component;

public final class EngineLog {

    private static final EngineLogger CHANNEL = EngineLogger.of("StoryModEngine");

    private EngineLog() {
    }

    public static EngineLogger channel() {
        return CHANNEL;
    }

    public static EngineLogger channel(String name) {
        return EngineLogger.of(name);
    }

    public static LogEntry trace(String message, Object... args) {
        return CHANNEL.trace(message, args);
    }

    public static LogEntry debug(String message, Object... args) {
        return CHANNEL.debug(message, args);
    }

    public static LogEntry info(String message, Object... args) {
        return CHANNEL.info(message, args);
    }

    public static LogEntry success(String message, Object... args) {
        return CHANNEL.success(message, args);
    }

    public static LogEntry warn(String message, Object... args) {
        return CHANNEL.warn(message, args);
    }

    public static LogEntry error(String message, Object... args) {
        return CHANNEL.error(message, args);
    }

    public static LogEntry error(String message, Throwable cause) {
        return CHANNEL.error(message, cause);
    }

    public static LogEntry trace(Component message) {
        return CHANNEL.trace(message);
    }

    public static LogEntry debug(Component message) {
        return CHANNEL.debug(message);
    }

    public static LogEntry info(Component message) {
        return CHANNEL.info(message);
    }

    public static LogEntry success(Component message) {
        return CHANNEL.success(message);
    }

    public static LogEntry warn(Component message) {
        return CHANNEL.warn(message);
    }

    public static LogEntry error(Component message) {
        return CHANNEL.error(message);
    }
}
