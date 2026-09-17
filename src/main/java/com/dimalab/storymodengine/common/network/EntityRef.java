package com.dimalab.storymodengine.common.network;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import java.util.Optional;

public record EntityRef(int id) {

    public static EntityRef of(Entity entity) {
        return new EntityRef(entity.getId());
    }

    public Optional<Entity> resolve(Level level) {
        return Optional.ofNullable(level.getEntity(id));
    }
}
