package com.dimalab.storymodengine.common.voxel;

public record ShapeBox(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {

    private static final double MODEL_UNIT = 16.0;

    public static ShapeBox fromModelUnits(double fromX, double fromY, double fromZ, double toX, double toY, double toZ) {
        return new ShapeBox(fromX / MODEL_UNIT, fromY / MODEL_UNIT, fromZ / MODEL_UNIT,
                toX / MODEL_UNIT, toY / MODEL_UNIT, toZ / MODEL_UNIT);
    }

    ShapeBox rotatedQuarterTurns(int turns) {
        int steps = ((turns % 4) + 4) % 4;
        double x1 = minX, z1 = minZ, x2 = maxX, z2 = maxZ;
        for (int i = 0; i < steps; i++) {
            double nx1 = 1 - z1, nz1 = x1;
            double nx2 = 1 - z2, nz2 = x2;
            x1 = nx1;
            z1 = nz1;
            x2 = nx2;
            z2 = nz2;
        }
        return new ShapeBox(Math.min(x1, x2), minY, Math.min(z1, z2), Math.max(x1, x2), maxY, Math.max(z1, z2));
    }
}
