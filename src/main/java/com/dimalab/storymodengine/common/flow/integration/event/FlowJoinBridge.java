package com.dimalab.storymodengine.common.flow.integration.event;

import com.dimalab.storymodengine.api.event.SubscribeEvent;
import com.dimalab.storymodengine.common.event.bridge.PlayerConnectedEvent;
import com.dimalab.storymodengine.common.flow.FlowManager;

public final class FlowJoinBridge {

    private FlowJoinBridge() {
    }

    @SubscribeEvent
    public static void onPlayerConnected(PlayerConnectedEvent event) {
        FlowManager.resumeAll(event.player());
    }
}
