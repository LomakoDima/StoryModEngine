package com.dimalab.storymodengine.common.ui;

import com.dimalab.storymodengine.api.scripting.annotation.StoryCommand;
import net.minecraft.server.level.ServerPlayer;

/**
 * The entire {@code .sme}-facing surface of the UI framework — plain {@code @StoryCommand}s, not
 * dedicated statements, exactly mirroring {@code shop.ShopStoryCommands#openShop}: opening a screen or showing a HUD
 * overlay needs no AST-level special form beyond a name.
 */
public final class UiStoryCommands {

    private UiStoryCommands() {
    }

    @StoryCommand("open_ui")
    public static void openUi(ServerPlayer player, String screenId) {
        UiSessionManager.open(player, screenId);
    }

    /** Shows a {@code @UiHud} overlay over the player's game; it stays until {@code hide_hud}. */
    @StoryCommand("show_hud")
    public static void showHud(ServerPlayer player, String hudId) {
        UiSessionManager.openHud(player, hudId);
    }

    @StoryCommand("hide_hud")
    public static void hideHud(ServerPlayer player, String hudId) {
        UiSessionManager.hideHud(player, hudId);
    }
}
