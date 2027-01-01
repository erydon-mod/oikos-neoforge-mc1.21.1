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
    static VoxelShape lamp(VoxelShape source, boolean recessed) {
        var boxes = source.toAabbs();
        if (boxes.size() <= 50) return source;
        var b = source.bounds();
        for (int n : new int[]{20, 16, 12, 10, 8, 6, 4, 3, 2, 1}) {
            double[][] axes = {axis(b.minX, b.maxX, n), axis(b.minY, b.maxY, n), axis(b.minZ, b.maxZ, n)};
            if (recessed) {
                // Keep the three steps of the coffer rim as grid boundaries.
                // A coarse cell must never widen a pendant stay into the wood.
                double step = CofferedCeilingBlock.RECESS / 3;
                axes[1] = split(axes[1], b.maxY - step, b.maxY - 2*step, b.maxY - 3*step);
                for (int i : new int[]{0, 2}) {
                    axes[i] = split(axes[i], 1.5/16, 2./16, 2.5/16, 13.5/16, 14./16, 14.5/16);
                }
            }
            var cells = new BitSetDiscreteVoxelShape(axes[0].length - 1, axes[1].length - 1, axes[2].length - 1);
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
        throw new AssertionError("Lamp outline exceeds the box budget");
    }

    private static double[] split(double[] axis, double... planes) {
        return java.util.stream.DoubleStream.concat(Arrays.stream(axis),
                Arrays.stream(planes).filter(v -> v > axis[0] && v < axis[axis.length-1]))
                .sorted().distinct().toArray();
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
