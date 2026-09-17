package com.dimalab.storymodengine.common.multiblock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.Rotation;

public enum PatternRotation {

    NORTH(Rotation.NONE),
    EAST(Rotation.CLOCKWISE_90),
    SOUTH(Rotation.CLOCKWISE_180),
    WEST(Rotation.COUNTERCLOCKWISE_90);

    private final Vec3i xAxis;
    private final Vec3i zAxis;

    PatternRotation(Rotation vanillaRotation) {
        this.xAxis = vanillaRotation.rotate(Direction.EAST).getNormal();
        this.zAxis = vanillaRotation.rotate(Direction.SOUTH).getNormal();
    }

    public BlockPos toWorldPos(BlockPos origin, int dx, int dy, int dz) {
        int worldDx = xAxis.getX() * dx + zAxis.getX() * dz;
        int worldDz = xAxis.getZ() * dx + zAxis.getZ() * dz;
        return origin.offset(worldDx, dy, worldDz);
    }
}
