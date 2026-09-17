package com.dimalab.storymodengine.common.event.example;

import com.dimalab.storymodengine.api.event.SubscribeEvent;
import com.dimalab.storymodengine.common.logging.EngineLog;

public final class InstanceListenerExample {

    private int timesHeard;

    @SubscribeEvent
    public void onInstanceTest(InstanceTestEvent event) {
        timesHeard++;
        EngineLog.channel("Events").success(
                "Instance listener heard InstanceTestEvent (heard {} time(s) total)", timesHeard).toChat(event.player());
    }
}
