package com.dimalab.storymodengine.common.entity.search;

import com.dimalab.storymodengine.api.scripting.annotation.StoryCommand;
import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.server.level.ServerPlayer;

public final class EntitySearchCommands {

    private EntitySearchCommands() {
    }

    @StoryCommand("find_nearest_entity")
    public static void findNearestEntity(ServerPlayer player, String resultVar, String entityTypeId, double radius) {
        warnIfCalledDirectly("find_nearest_entity");
    }

    @StoryCommand("await_entity")
    public static void awaitEntity(ServerPlayer player, String targetVar, int timeoutTicks) {
        warnIfCalledDirectly("await_entity");
    }

    private static void warnIfCalledDirectly(String command) {
        EngineLog.channel("EntitySearch").warn(
                "{}: only works inside a sequence/trigger run body, not a dialogue action/choice", command);
    }
}
