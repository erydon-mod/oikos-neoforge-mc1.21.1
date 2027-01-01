package com.oliver.oikos;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.HashSet;

import static net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;

/** Joined pieces with one editable setting. Respect the exact footprint used by
 * the renderer, and discover every affected block before changing any of them. */
final class FurnitureCluster {
    private FurnitureCluster() {}

    static boolean edit(BookshelfDoorBlock.PanelAccess world, BlockPos seed, BlockState next) {
        if (!world.inBounds(seed) || !world.loaded(seed)) return false;
        var start = world.state(seed);
        if (!next.is(start.getBlock())) return false;
        boolean table = start.getBlock() instanceof TableBlock;
        boolean mirror = start.getBlock() instanceof MirrorBlock;
        boolean sofa = start.getBlock() instanceof SofaBlock;
        if (!table && !mirror && !sofa && !(start.getBlock() instanceof BedsideBlock)
                && !(start.getBlock() instanceof DressingTableBlock)) return false;
        var right = table ? Direction.EAST : start.getValue(FACING).getCounterClockWise();
        Direction[] axes = table ? new Direction[]{Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST}
                : mirror ? new Direction[]{right,right.getOpposite(),Direction.UP,Direction.DOWN}
                : new Direction[]{right,right.getOpposite()};
        var visited = new HashSet<BlockPos>();
        var cells = new ArrayList<BlockPos>();
        int plane = mirror ? inset(world, seed, start) : 0;
        if (plane < 0) return false;
        cells.add(seed.immutable());
        visited.add(seed);
        boolean wide = false;
        for (int i = 0; i < cells.size(); i++) {
            var pos = cells.get(i);
            if (!world.mayModify(pos)) return false;
            for (var direction : axes) {
                var at = pos.relative(direction);
                if (!visited.add(at) || !world.inBounds(at)) continue;
                if (!world.loaded(at)) return false;
                if (world.state(at) != start) continue;
                if (mirror) {
                    int depth = inset(world, at, start);
                    if (depth < 0) return false;
                    if (plane != depth) continue;
                }
                wide |= direction.getAxis().isHorizontal();
                cells.add(at);
            }
        }
        // A facing edit reverses a wide run in place. A dye edit keeps its orientation.
        var target = !table && wide && start.getValue(FACING) != next.getValue(FACING) ? next.setValue(FACING, start.getValue(FACING).getOpposite()) : next;
        for (int i = 0; i < cells.size(); i++) {
            var at = cells.get(i);
            if (world.loaded(at) && world.state(at) == start && world.set(at, target)) continue;
            for (int j = i-1; j >= 0; j--) {
                var previous = cells.get(j);
                if (world.loaded(previous) && world.state(previous) == target) world.set(previous, start);
            }
            return false;
        }
        return true;
    }

    private static int inset(BookshelfDoorBlock.PanelAccess world, BlockPos pos, BlockState state) {
        var front = state.getValue(FACING);
        var behind = pos.relative(front.getOpposite());
        if (!world.loaded(behind)) return -1;
        return PanellingBlock.insetEighths(world.state(behind), front);
    }
}
