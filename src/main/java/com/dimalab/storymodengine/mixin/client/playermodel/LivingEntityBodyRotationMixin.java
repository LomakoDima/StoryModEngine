package com.dimalab.storymodengine.mixin.client.playermodel;

import com.dimalab.storymodengine.client.model.locomotion.BodyRotation;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class LivingEntityBodyRotationMixin {

    @Inject(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;tickHeadTurn(FF)F", shift = At.Shift.AFTER))
    private void storymodengine$locomotionBodyYaw(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.level().isClientSide) {
            BodyRotation.tick(self);
        }
    }
}
