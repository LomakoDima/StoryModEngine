package com.dimalab.storymodengine.common.voxel;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

public final class ShapeDefinition {

    public static final ShapeDefinition EMPTY = new ShapeDefinition(List.of());

    private final List<ShapeBox> boxes;
    private final VoxelShape voxelShape;

    private ShapeDefinition(List<ShapeBox> boxes) {
        this.boxes = boxes;
        VoxelShape union = Shapes.empty();
        for (ShapeBox box : boxes) {
            union = Shapes.or(union, Shapes.box(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()));
        }
        this.voxelShape = union;
    }

    static ShapeDefinition of(List<ShapeBox> boxes) {
        return boxes.isEmpty() ? EMPTY : new ShapeDefinition(List.copyOf(boxes));
    }

    public static Builder builder() {
        return new Builder();
    }

    public List<ShapeBox> boxes() {
        return boxes;
    }

    public VoxelShape toVoxelShape() {
        return voxelShape;
    }

    public ShapeDefinition rotated(Direction facing) {
        return ShapeRotation.rotate(this, facing);
    }

    public static final class Builder {
        private final List<ShapeBox> boxes = new ArrayList<>();

        private Builder() {
        }

        public Builder box(double fromX, double fromY, double fromZ, double toX, double toY, double toZ) {
            boxes.add(ShapeBox.fromModelUnits(fromX, fromY, fromZ, toX, toY, toZ));
            return this;
        }

        public ShapeDefinition build() {
            return of(boxes);
        }
    }
}
