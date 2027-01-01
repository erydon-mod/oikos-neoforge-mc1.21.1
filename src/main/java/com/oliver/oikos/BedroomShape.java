package com.oliver.oikos;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;

/** Clip the furniture's 64ths-of-a-block coordinates to a cell, then turn it from +Z. */
final class BedroomShape {
    private final Direction front;
    private final int left, bottom, back;
    private VoxelShape shape = Shapes.empty();

    BedroomShape(Direction front, int centreX, int bottom, int centreZ) {
        this.front = front;
        this.left = centreX - 32;
        this.bottom = bottom;
        this.back = centreZ - 32;
    }

    void box(double x, double y, double z, double x2, double y2, double z2) {
        x = Math.max(0, x - left) / 64;
        y = Math.max(0, y - bottom) / 64;
        z = Math.max(0, z - back) / 64;
        x2 = Math.min(64, x2 - left) / 64;
        y2 = Math.min(64, y2 - bottom) / 64;
        z2 = Math.min(64, z2 - back) / 64;
        if (x >= x2 || y >= y2 || z >= z2) return;
        var box = switch (front) {
            case SOUTH -> Shapes.box(x, y, z, x2, y2, z2);
            case WEST -> Shapes.box(1 - z2, y, x, 1 - z, y2, x2);
            case NORTH -> Shapes.box(1 - x2, y, 1 - z2, 1 - x, y2, 1 - z);
            case EAST -> Shapes.box(z, y, 1 - x2, z2, y2, 1 - x);
            default -> throw new IllegalArgumentException("Furniture faces horizontally");
        };
        shape = Shapes.or(shape, box);
    }

    VoxelShape build() {
        return shape;
    }
}
