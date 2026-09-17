package com.dimalab.storymodengine.common.logging;

import com.dimalab.storymodengine.api.logging.LogLevel;

public record EngineLogRecord(long timeMillis, LogLevel level, String channel, String message, String thread) {
}
