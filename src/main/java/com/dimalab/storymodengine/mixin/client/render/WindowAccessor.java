package com.dimalab.storymodengine.mixin.client.render;

import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Window.class)
public interface WindowAccessor {

    @Accessor("framebufferWidth")
    void sme$setFramebufferWidth(int width);

    @Accessor("framebufferHeight")
    void sme$setFramebufferHeight(int height);
}
