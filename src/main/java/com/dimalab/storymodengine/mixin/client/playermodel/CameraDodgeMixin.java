package com.dimalab.storymodengine.mixin.client.playermodel;

import com.dimalab.storymodengine.client.playermodel.Dodge;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraDodgeMixin {

    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Shadow
    public abstract Vec3 getPosition();

    @Inject(method = "setup", at = @At("TAIL"))
    private void storymodengine$dodgeDrop(CallbackInfo ci) {
        float drop = Dodge.cameraDrop();
        if (drop > 0f) {
            Vec3 position = getPosition();
            setPosition(position.x, position.y - drop, position.z);
        }
    }
}
