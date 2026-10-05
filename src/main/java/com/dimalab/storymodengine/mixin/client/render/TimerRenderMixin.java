package com.dimalab.storymodengine.mixin.client.render;

import com.dimalab.storymodengine.client.render.RenderClock;
import net.minecraft.client.Timer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Timer.class)
public abstract class TimerRenderMixin {

    @Shadow
    public float partialTick;

    @Shadow
    public float tickDelta;

    @Shadow
    private long lastMs;

    @Inject(method = "advanceTime", at = @At("HEAD"), cancellable = true)
    private void sme$virtualTime(long millis, CallbackInfoReturnable<Integer> cir) {
        if (!RenderClock.getActive()) {
            return;
        }
        this.lastMs = millis;
        if (RenderClock.consumeReset()) {
            this.partialTick = 0f;
        }
        this.tickDelta = RenderClock.nextDelta();
        this.partialTick += this.tickDelta;
        int ticks = (int) this.partialTick;
        this.partialTick -= ticks;
        cir.setReturnValue(ticks);
    }
}
