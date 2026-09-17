package com.dimalab.storymodengine.common.logging;

import com.dimalab.storymodengine.api.logging.LogLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.helpers.MessageFormatter;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

public final class EngineLogger {

    private static final Map<String, EngineLogger> CHANNELS = new ConcurrentHashMap<>();
    private static final List<Consumer<EngineLogRecord>> SINKS = new CopyOnWriteArrayList<>();

    private final String name;
    private final Logger backing;
    private volatile LogLevel minimumLevel;
    private volatile ChatTemplate chatTemplate = ChatTemplate.DEFAULT;

    private EngineLogger(String name) {
        this.name = name;
        this.backing = LoggerFactory.getLogger(name);
        this.minimumLevel = LoggingConfig.defaultLevel();
    }

    public static void addSink(Consumer<EngineLogRecord> sink) {
        SINKS.add(sink);
    }

    public static void removeSink(Consumer<EngineLogRecord> sink) {
        SINKS.remove(sink);
    }

    public static EngineLogger of(String name) {
        return CHANNELS.computeIfAbsent(name, EngineLogger::new);
    }

    public String name() {
        return name;
    }

    public void setMinimumLevel(LogLevel level) {
        this.minimumLevel = level;
    }

    public LogLevel minimumLevel() {
        return minimumLevel;
    }

    public void setChatTemplate(ChatTemplate template) {
        this.chatTemplate = template;
    }

    public ChatTemplate chatTemplate() {
        return chatTemplate;
    }

    public LogEntry trace(String message, Object... args) {
        return log(LogLevel.TRACE, message, args);
    }

    public LogEntry debug(String message, Object... args) {
        return log(LogLevel.DEBUG, message, args);
    }

    public LogEntry info(String message, Object... args) {
        return log(LogLevel.INFO, message, args);
    }

    public LogEntry success(String message, Object... args) {
        return log(LogLevel.SUCCESS, message, args);
    }

    public LogEntry warn(String message, Object... args) {
        return log(LogLevel.WARNING, message, args);
    }

    public LogEntry error(String message, Object... args) {
        return log(LogLevel.ERROR, message, args);
    }

    public LogEntry error(String message, Throwable cause) {
        if (!accepts(LogLevel.ERROR)) {
            return LogEntry.noop();
        }
        backing.error(message, cause);
        return new LogEntry(LogLevel.ERROR, renderChat(LogLevel.ERROR, message));
    }

    public LogEntry trace(Component message) {
        return log(LogLevel.TRACE, message);
    }

    public LogEntry debug(Component message) {
        return log(LogLevel.DEBUG, message);
    }

    public LogEntry info(Component message) {
        return log(LogLevel.INFO, message);
    }

    public LogEntry success(Component message) {
        return log(LogLevel.SUCCESS, message);
    }

    public LogEntry warn(Component message) {
        return log(LogLevel.WARNING, message);
    }

    public LogEntry error(Component message) {
        return log(LogLevel.ERROR, message);
    }

    public LogEntry log(LogLevel level, String message, Object... args) {
        if (!accepts(level)) {
            return LogEntry.noop();
        }
        String formatted = args.length == 0 ? message : MessageFormatter.arrayFormat(message, args).getMessage();
        writeConsole(level, formatted);
        return new LogEntry(level, renderChat(level, formatted));
    }

    public LogEntry log(LogLevel level, Component message) {
        if (!accepts(level)) {
            return LogEntry.noop();
        }
        writeConsole(level, message.getString());
        return new LogEntry(level, renderChat(level, message));
    }

    private boolean accepts(LogLevel level) {
        return level.severity() >= minimumLevel.severity();
    }

    private void writeConsole(LogLevel level, String formatted) {
        if (!SINKS.isEmpty()) {
            EngineLogRecord record = new EngineLogRecord(System.currentTimeMillis(), level, name, formatted, Thread.currentThread().getName());
            for (Consumer<EngineLogRecord> sink : SINKS) {
                try {
                    sink.accept(record);
                } catch (RuntimeException ignored) {
                }
            }
        }
        switch (level) {
            case TRACE -> backing.trace(formatted);
            case DEBUG -> backing.debug(formatted);
            case INFO -> backing.info(formatted);
            case SUCCESS -> backing.info("[SUCCESS] {}", formatted);
            case WARNING -> backing.warn(formatted);
            case ERROR -> backing.error(formatted);
        }
    }

    private MutableComponent renderChat(LogLevel level, String text) {
        return renderChat(level, Component.literal(text));
    }

    private MutableComponent renderChat(LogLevel level, Component message) {
        return chatTemplate.render(name, level, message);
    }
}
