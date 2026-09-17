package com.dimalab.storymodengine.common.shop;

import com.dimalab.storymodengine.api.scripting.annotation.StoryCommand;
import net.minecraft.server.level.ServerPlayer;

public final class ShopStoryCommands {

    private ShopStoryCommands() {
    }

    @StoryCommand("open_shop")
    public static void openShop(ServerPlayer player, String shopId) {
        ShopSystem.open(player, shopId);
    }
}
