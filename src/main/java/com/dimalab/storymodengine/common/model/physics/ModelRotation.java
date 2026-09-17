package com.dimalab.storymodengine.common.model.physics;

import net.minecraft.core.Direction;

public final class ModelRotation {

    private ModelRotation() {
    }

    public static float renderYawFor(Direction facing) {
        return -90f * quarterTurnsFromNorth(facing);
    }

    public static int quarterTurnsFromNorth(Direction facing) {
        Direction current = Direction.NORTH;
        for (int turns = 0; turns < 4; turns++) {
            if (current == facing) {
                return turns;
            }
            current = current.getClockWise();
        }
        return 0;
    }
}
