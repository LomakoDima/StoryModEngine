package com.dimalab.storymodengine.common.logging;

import com.dimalab.storymodengine.api.logging.LogLevel;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.Collection;

public final class LogEntry {

    private static final LogEntry NOOP = new LogEntry(null, null);

    private final LogLevel level;
    private Component chatComponent;

    LogEntry(LogLevel level, Component chatComponent) {
        this.level = level;
        this.chatComponent = chatComponent;
    }

    static LogEntry noop() {
        return NOOP;
    }

    public LogEntry style(Style style) {
        if (this == NOOP) {
            return this;
        }
        chatComponent = chatComponent.copy().setStyle(style);
        return this;
    }

    public LogEntry color(ChatFormatting color) {
        return style(Style.EMPTY.withColor(color));
    }

    public LogEntry toChat() {
        if (this == NOOP || !LoggingConfig.isChatEnabled()) {
            return this;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return this;
        }
        Component message = chatComponent;
        runOnServerThread(server, () -> server.getPlayerList().broadcastSystemMessage(message, false));
        return this;
    }

    public LogEntry toChat(ServerPlayer player) {
        if (this == NOOP || !LoggingConfig.isChatEnabled() || player == null) {
            return this;
        }
        Component message = chatComponent;
        MinecraftServer server = player.getServer();
        if (server == null) {
            player.sendSystemMessage(message);
        } else {
            runOnServerThread(server, () -> player.sendSystemMessage(message));
        }
        return this;
    }

    public LogEntry toChat(Collection<ServerPlayer> players) {
        if (this == NOOP || !LoggingConfig.isChatEnabled() || players.isEmpty()) {
            return this;
        }
        for (ServerPlayer player : players) {
            toChat(player);
        }
        return this;
    }

    private static void runOnServerThread(MinecraftServer server, Runnable task) {
        if (server.isSameThread()) {
            task.run();
        } else {
            server.execute(task);
        }
    }

    public LogLevel level() {
        return level;
    }
}
