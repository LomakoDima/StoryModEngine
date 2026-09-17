package com.dimalab.storymodengine.common.trigger.example;

import com.dimalab.storymodengine.api.trigger.annotation.AutoTrigger;
import com.dimalab.storymodengine.common.event.bridge.PlayerConnectedEvent;
import com.dimalab.storymodengine.common.flow.Flow;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.trigger.Trigger;
import net.minecraft.core.BlockPos;

public final class TriggerExamples {

    @AutoTrigger
    public static final Trigger SPAWN_AREA_ENTRY = Trigger.location("spawn_area_entry")
            .radius(new BlockPos(100, 64, 200), 5)
            .whenEntered()
            .once()
            .run(Flow.action(ctx -> EngineLog.channel("Trigger").success(
                    "{} entered the spawn area trigger zone", ctx.player().getGameProfile().getName()).toChat(ctx.player())));

    @AutoTrigger
    public static final Trigger NIGHTFALL = Trigger.time("nightfall")
            .at(13000)
            .once()
            .run(Flow.action(ctx -> EngineLog.channel("Trigger").info("Night has fallen.").toChat(ctx.player())));

    @AutoTrigger
    public static final Trigger WELCOME_BACK = Trigger.event("welcome_back")
            .on(PlayerConnectedEvent.class)
            .repeat()
            .run(Flow.action(ctx -> EngineLog.channel("Trigger").info(
                    "Welcome back, {}!", ctx.player().getGameProfile().getName()).toChat(ctx.player())));

    private TriggerExamples() {
    }
}
