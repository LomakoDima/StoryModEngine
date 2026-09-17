package com.dimalab.storymodengine.api.logging;

import net.minecraft.ChatFormatting;

public enum LogLevel {

    TRACE(0, "TRACE", ChatFormatting.DARK_GRAY),
    DEBUG(1, "DEBUG", ChatFormatting.GRAY),
    INFO(2, "INFO", ChatFormatting.WHITE),
    SUCCESS(2, "SUCCESS", ChatFormatting.GREEN),
    WARNING(3, "WARN", ChatFormatting.YELLOW),
    ERROR(4, "ERROR", ChatFormatting.RED);

    private final int severity;
    private final String label;
    private final ChatFormatting color;

    LogLevel(int severity, String label, ChatFormatting color) {
        this.severity = severity;
        this.label = label;
        this.color = color;
    }

    public int severity() {
        return severity;
    }

    public String label() {
        return label;
    }

    public ChatFormatting color() {
        return color;
    }
}
