package com.dimalab.storymodengine.common.voxel;

import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.List;

final class ShapeRotation {

    private ShapeRotation() {
    }

    static ShapeDefinition rotate(ShapeDefinition base, Direction facing) {
        int turns = quarterTurns(facing);
        if (turns == 0) {
            return base;
        }
        List<ShapeBox> rotated = new ArrayList<>(base.boxes().size());
        for (ShapeBox box : base.boxes()) {
            rotated.add(box.rotatedQuarterTurns(turns));
        }
        return ShapeDefinition.of(rotated);
    }

    static int quarterTurns(Direction facing) {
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
