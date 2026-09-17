package com.dimalab.storymodengine.common.ui;

import net.minecraft.server.level.ServerPlayer;

@FunctionalInterface
public interface UiSessionHandler {

    void onOpen(ServerPlayer player, UiSession session);
}
