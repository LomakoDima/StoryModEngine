package com.dimalab.storymodengine.mixin.client.render;

import com.dimalab.storymodengine.client.render.RenderClock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(IntegratedServer.class)
public abstract class IntegratedServerRenderMixin {

    @Redirect(method = "tickServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;isPaused()Z"))
    private boolean sme$freezeWhileRendering(Minecraft minecraft) {
        return minecraft.isPaused() || RenderClock.getFreezeServer();
    }
}
