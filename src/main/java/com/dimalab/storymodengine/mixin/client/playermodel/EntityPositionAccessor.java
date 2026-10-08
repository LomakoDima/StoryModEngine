package com.dimalab.storymodengine.mixin.client.playermodel;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Entity.class)
public interface EntityPositionAccessor {

    @Accessor("position")
    Vec3 storymodengine$getPosition();

    @Accessor("position")
    void storymodengine$setPosition(Vec3 position);
}
