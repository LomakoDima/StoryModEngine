package com.dimalab.storymodengine.common.entity.ai;

import net.minecraft.util.Mth;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.core.BlockPos;

public class SmoothMoveControl extends MoveControl {

    private static final float TURN_DEAD_ZONE_DEGREES = 2.0F;
    private static final float MAX_BODY_TURN_DEGREES = 60.0F;
    private static final float SHARP_TURN_DEGREES = 75.0F;
    private static final float SHARP_TURN_SPEED_FACTOR = 0.5F;
    private static final float MAX_JUMP_ANGLE_DEGREES = 30.0F;
    private static final float MAX_JUMP_TARGET_AXIS_DISTANCE = 1.25F;

    public SmoothMoveControl(Mob mob) {
        super(mob);
    }

    @Override
    public void tick() {
        if (this.operation != Operation.MOVE_TO) {
            super.tick();
            return;
        }
        this.operation = Operation.WAIT;

        double dx = this.wantedX - this.mob.getX();
        double dy = this.wantedY - this.mob.getY();
        double dz = this.wantedZ - this.mob.getZ();
        double distanceSq = dx * dx + dy * dy + dz * dz;
        if (distanceSq < 2.5000002667774E-7) {
            this.mob.setZza(0.0F);
            return;
        }

        float targetYaw = (float) (Mth.atan2(dz, dx) * (180F / Math.PI)) - 90.0F;
        float delta = Mth.wrapDegrees(targetYaw - this.mob.getYRot());
        if (Math.abs(delta) >= TURN_DEAD_ZONE_DEGREES) {
            this.mob.setYRot(this.rotlerp(this.mob.getYRot(), targetYaw, MAX_BODY_TURN_DEGREES));
        }

        float speed = (float) (this.speedModifier * this.mob.getAttributeValue(Attributes.MOVEMENT_SPEED));
        this.mob.setSpeed(Math.abs(delta) > SHARP_TURN_DEGREES ? speed * SHARP_TURN_SPEED_FACTOR : speed);

        BlockPos pos = this.mob.blockPosition();
        BlockState state = this.mob.level().getBlockState(pos);
        VoxelShape shape = state.getCollisionShape(this.mob.level(), pos);
        boolean blocked = !shape.isEmpty()
                && this.mob.getY() + (double) this.mob.getStepHeight() < shape.max(net.minecraft.core.Direction.Axis.Y) + (double) pos.getY()
                && !state.is(BlockTags.DOORS)
                && !state.is(BlockTags.FENCES);
        float maxAxisDistance = Math.max(MAX_JUMP_TARGET_AXIS_DISTANCE, this.mob.getBbWidth());
        boolean risesAhead = dy > (double) this.mob.getStepHeight()
                && Math.abs(dx) <= (double) maxAxisDistance
                && Math.abs(dz) <= (double) maxAxisDistance;
        if ((risesAhead || blocked) && Math.abs(delta) <= MAX_JUMP_ANGLE_DEGREES) {
            this.mob.getJumpControl().jump();
            this.operation = Operation.JUMPING;
        }
    }
}
