package com.dimalab.storymodengine.common.ui;

import com.dimalab.storymodengine.api.scripting.annotation.StoryCommand;
import net.minecraft.server.level.ServerPlayer;

public final class UiStoryCommands {

    private UiStoryCommands() {
    }

    @StoryCommand("open_ui")
    public static void openUi(ServerPlayer player, String screenId) {
        UiSessionManager.open(player, screenId);
    }

    @StoryCommand("show_hud")
    public static void showHud(ServerPlayer player, String hudId) {
        UiSessionManager.openHud(player, hudId);
    }

    @StoryCommand("hide_hud")
    public static void hideHud(ServerPlayer player, String hudId) {
        UiSessionManager.hideHud(player, hudId);
    }
}
