package com.oliver.oikos.client;

import com.oliver.oikos.BathroomBlock;
import com.oliver.oikos.BathroomBlock.BathTap;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Render slices only contain a narrow border. Index loaded rear rims on the
 * client thread so workers can find the midpoint beyond that border safely. */
final class BathRuns {
    private static final Map<BlockPos, BlockState> rims = new ConcurrentHashMap<>();
    private static final Map<Long, Set<BlockPos>> chunks = new HashMap<>();

    private BathRuns() {}

    static boolean rear(BlockState state) {
        return state.getBlock() instanceof BathroomBlock block
                && block.fixture() == BathroomBlock.Fixture.BATH && state.getValue(BathroomBlock.SECONDARY);
    }

    static BathTap tap(BlockGetter view, BlockPos pos, BlockState state) {
        if (pos == null || state == null) return BathTap.CENTRE;
        if (sameRun(state, rims.get(pos))) return BathTap.locate(rims::get, pos, state, Math.min(rims.size(), 4096));
        return BathTap.at(view, pos, state);
    }

    private static boolean sameRun(BlockState a, BlockState b) {
        return b != null && b.is(a.getBlock()) && a.getValue(BathroomBlock.FACING) == b.getValue(BathroomBlock.FACING);
    }

    static void clear() {
        rims.clear();
        chunks.clear();
    }

    static void unload(long chunk) {
        var positions = chunks.remove(chunk);
        if (positions == null) return;
        for (var pos : positions) redraw(pos, rims.remove(pos));
    }

    static void changed(BlockPos pos, BlockState state) {
        var before = rims.get(pos);
        if (before == null && !rear(state) || rear(state) && sameRun(state, before)) return;
        long key = ChunkPos.asLong(pos);
        if (before != null) {
            rims.remove(pos);
            var positions = chunks.get(key);
            positions.remove(pos);
            if (positions.isEmpty()) chunks.remove(key);
            redraw(pos, before);
        }
        if (rear(state)) {
            rims.put(pos.immutable(), state);
            chunks.computeIfAbsent(key, ignored -> new HashSet<>()).add(pos.immutable());
            redraw(pos, state);
        }
    }

    // Joining or splitting a run can move the fitting into a different section.
    private static void redraw(BlockPos pos, BlockState state) {
        Direction side = state.getValue(BathroomBlock.FACING).getClockWise();
        var renderer = Minecraft.getInstance().levelRenderer;
        renderer.setSectionDirty(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4);
        for (int sign : new int[]{-1, 1}) {
            var p = pos.mutable();
            long previous = ChunkPos.asLong(pos);
            while (sameRun(state, rims.get(p.move(side, sign)))) {
                long chunk = ChunkPos.asLong(p);
                if (chunk != previous) renderer.setSectionDirty(p.getX() >> 4, p.getY() >> 4, p.getZ() >> 4);
                previous = chunk;
            }
        }
    }
}
