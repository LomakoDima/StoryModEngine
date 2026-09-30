package com.dimalab.storymodengine.mixin.client;

import com.mojang.blaze3d.shaders.BlendMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(BlendMode.class)
public interface BlendModeAccessor {

    @Accessor("lastApplied")
    static BlendMode sme$getLastApplied() {
        throw new AssertionError();
    }

    @Accessor("lastApplied")
    static void sme$setLastApplied(BlendMode mode) {
        throw new AssertionError();
    }
}
