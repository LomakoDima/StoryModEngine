package com.dimalab.storymodengine.common.ui.timer;

import com.dimalab.storymodengine.api.scripting.annotation.StoryCommand;
import net.minecraft.server.level.ServerPlayer;

public final class TimerStoryCommands {

    private TimerStoryCommands() {
    }

    @StoryCommand("hud_countdown")
    public static void hudCountdown(ServerPlayer player, String id, double seconds, String title) {
        TimerHudSystem.startCountdown(player, id, seconds, title);
    }

    @StoryCommand("hud_stopwatch")
    public static void hudStopwatch(ServerPlayer player, String id, String title) {
        TimerHudSystem.startStopwatch(player, id, title);
    }

    @StoryCommand("hud_timer_stop")
    public static void hudTimerStop(ServerPlayer player, String id) {
        TimerHudSystem.stop(player, id);
    }
}
