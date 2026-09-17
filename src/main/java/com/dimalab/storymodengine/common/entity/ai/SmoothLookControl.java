package com.dimalab.storymodengine.common.entity.ai;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.LookControl;

public class SmoothLookControl extends LookControl {

    private static final float MAX_HEAD_PITCH_DEGREES = 70.0F;

    public SmoothLookControl(Mob mob) {
        super(mob);
    }

    @Override
    protected boolean resetXRotOnTick() {
        return false;
    }

    @Override
    public void tick() {
        if (this.resetXRotOnTick()) {
            this.mob.setXRot(0.0F);
        }
        if (this.lookAtCooldown > 0) {
            --this.lookAtCooldown;
            this.getYRotD().ifPresent(target -> this.mob.yHeadRot = this.rotateTowards(this.mob.yHeadRot, target, this.yMaxRotSpeed));
            this.getXRotD().ifPresent(target -> {
                float pitch = this.rotateTowards(this.mob.getXRot(), target, this.xMaxRotAngle);
                this.mob.setXRot(Mth.clamp(pitch, -MAX_HEAD_PITCH_DEGREES, MAX_HEAD_PITCH_DEGREES));
            });
        } else {
            this.mob.yHeadRot = this.rotateTowards(this.mob.yHeadRot, this.mob.yBodyRot, 10.0F);
        }
        this.clampHeadRotationToBody();
    }
}
