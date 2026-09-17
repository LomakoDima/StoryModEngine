package com.dimalab.storymodengine.common.cinematic.actor;

import com.dimalab.storymodengine.common.cinematic.CutsceneContext;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

@FunctionalInterface
public interface ActorBinding {

    Entity resolve(Level level, CutsceneContext context);

    static ActorBinding named(String key) {
        return (level, context) -> {
            Integer id = context.actorEntityId(key);
            return id == null ? null : level.getEntity(id);
        };
    }
}
