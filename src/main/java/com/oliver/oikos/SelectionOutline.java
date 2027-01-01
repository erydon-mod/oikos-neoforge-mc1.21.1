package com.oliver.oikos;

import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.ArrayVoxelShape;
import net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Arrays;

/** Cheap wireframe with the original hit test, including holes in lamps and stairs. */
final class SelectionOutline extends ArrayVoxelShape {
    private final VoxelShape target;
    private final BitSetDiscreteVoxelShape cells;
    private final double[][] axes;

    SelectionOutline(BitSetDiscreteVoxelShape cells, double[][] axes, VoxelShape target) {
        super(cells, axes[0], axes[1], axes[2]);
        this.target = target;
        this.cells = cells;
        this.axes = axes;
    }

    @Override public BlockHitResult clip(Vec3 start, Vec3 end, BlockPos pos) {
        return target.clip(start, end, pos);
    }

    @Override public VoxelShape move(double x, double y, double z) {
        double[][] shifted = {shift(axes[0], x), shift(axes[1], y), shift(axes[2], z)};
        return new SelectionOutline(cells, shifted, target.move(x, y, z));
    }

    private static double[] shift(double[] axis, double amount) {
        return amount == 0 ? axis : Arrays.stream(axis).map(v -> v + amount).toArray();
    }

    // Lamp poses are built once during registration. Adjacent mount positions
    // share the occupancy grid. The original shape remains the click target.
    static VoxelShape lamp(VoxelShape source) {
        var boxes = source.toAabbs();
        if (boxes.size() <= 50) return source;
        var b = source.bounds();
        for (int n : new int[]{20, 16, 12, 10, 8, 6, 4, 3}) {
            var cells = new BitSetDiscreteVoxelShape(n, n, n);
            double[][] axes = {axis(b.minX, b.maxX, n), axis(b.minY, b.maxY, n), axis(b.minZ, b.maxZ, n)};
            for (var box : boxes) {
                int x0 = floor(axes[0], box.minX), x1 = ceil(axes[0], box.maxX);
                int y0 = floor(axes[1], box.minY), y1 = ceil(axes[1], box.maxY);
                int z0 = floor(axes[2], box.minZ), z1 = ceil(axes[2], box.maxZ);
                for (int x = x0; x < x1; x++)
                    for (int y = y0; y < y1; y++)
                        for (int z = z0; z < z1; z++) cells.fill(x, y, z);
            }
            var result = new SelectionOutline(cells, axes, source);
            if (result.toAabbs().size() <= 50) return result;
        }
        throw new AssertionError("A 3 by 3 by 3 grid has at most 27 boxes");
    }

    private static double[] axis(double min, double max, int n) {
        double[] values = new double[n+1];
        for (int i = 0; i < n; i++) values[i] = min + (max-min) * i / n;
        values[n] = max;
        return values;
    }

    private static int floor(double[] axis, double v) {
        int index = Arrays.binarySearch(axis, v);
        return index >= 0 ? index : -index-2;
    }

    private static int ceil(double[] axis, double v) {
        int index = Arrays.binarySearch(axis, v);
        return index >= 0 ? index : -index-1;
    }
}
