package com.dimalab.storymodengine.common.logging;

import com.dimalab.storymodengine.api.logging.LogLevel;
public final class LoggingConfig {

    private static volatile boolean chatEnabled = true;
    private static volatile LogLevel defaultLevel = LogLevel.INFO;

    private LoggingConfig() {
    }

    public static void setChatEnabled(boolean enabled) {
        chatEnabled = enabled;
    }

    public static boolean isChatEnabled() {
        return chatEnabled;
    }

    public static void setDefaultLevel(LogLevel level) {
        defaultLevel = level;
    }

    public static LogLevel defaultLevel() {
        return defaultLevel;
    }
}
