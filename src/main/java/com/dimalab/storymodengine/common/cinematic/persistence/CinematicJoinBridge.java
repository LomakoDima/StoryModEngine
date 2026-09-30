package com.dimalab.storymodengine.common.cinematic.persistence;

import com.dimalab.storymodengine.common.cinematic.CinematicManager;
import com.dimalab.storymodengine.api.event.SubscribeEvent;
import com.dimalab.storymodengine.common.event.bridge.PlayerConnectedEvent;

public final class CinematicJoinBridge {

    private CinematicJoinBridge() {
    }

    @SubscribeEvent
    public static void onPlayerConnected(PlayerConnectedEvent event) {
        com.dimalab.storymodengine.common.cinematic.network.CutsceneSync.sendAll(event.player());
        CinematicManager.resumeAll(event.player());
    }
}
