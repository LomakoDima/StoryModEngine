package com.dimalab.storymodengine.mixin.client;

import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.concurrent.atomic.AtomicBoolean;

@Mixin(LevelRenderer.class)
public interface LevelRendererAccessor {

    @Accessor("needsFrustumUpdate")
    AtomicBoolean sme$needsFrustumUpdate();
}
