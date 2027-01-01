package com.oliver.oikos;

import com.oliver.oikos.BathroomBlock.Access;
import com.oliver.oikos.BathroomBlock.Change;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.dimension.DimensionType;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import static com.oliver.oikos.BathroomBlock.*;
import static net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;

/** One tray and its head cost one item. Each extra layer owns a separate item. */
record ShowerColumn(BlockPos bottom, int height) {
    private static boolean matches(BlockState reference, BlockState other) {
        return other != null && other.is(reference.getBlock()) && other.getValue(FACING) == reference.getValue(FACING);
    }

    private static boolean supportedBy(BlockState state, BlockState below) {
        // A tray (both flags false) or an insert (both true) can support the next layer.
        return matches(state, below) && below.getValue(SECONDARY) == below.getValue(MIDDLE);
    }

    static BlockState neighbour(BlockState state, Direction side, BlockState adjacent) {
        if (!state.getValue(SECONDARY) && side == state.getValue(FACING).getOpposite()) {
            // Carry the floor's rear opening upwards even when the next column
            // is shorter. Rendering only needs the immediate neighbours.
            return state.setValue(OPEN_BACK, matches(state, adjacent) && !adjacent.getValue(SECONDARY));
        }
        if (side == Direction.DOWN && state.getValue(SECONDARY)) {
            if (!supportedBy(state, adjacent)) return Blocks.AIR.defaultBlockState();
            return state.setValue(OPEN_BACK, adjacent.getValue(OPEN_BACK)).setValue(ON, adjacent.getValue(ON));
        }
        if (side == Direction.UP && (!state.getValue(SECONDARY) || state.getValue(MIDDLE))) {
            if (matches(state, adjacent) && adjacent.getValue(SECONDARY)) return state.setValue(ON, adjacent.getValue(ON));
            // A broken extension exposes the previous head. Losing the
            // original upper half instead breaks the corresponding tray.
            return state.getValue(MIDDLE) ? state.setValue(MIDDLE, false) : Blocks.AIR.defaultBlockState();
        }
        return state;
    }

    // These walks only run on placement and use, never from shape or mesh queries.
    static BlockPos floor(Access world, BlockPos pos, BlockState state) {
        if (world.state(pos) != state) return null;
        for (int i = 0; i < DimensionType.MAX_Y; i++) {
            if (!state.getValue(SECONDARY)) return state.getValue(MIDDLE) ? null : pos;
            pos = pos.below();
            var below = world.state(pos);
            if (!supportedBy(state, below)) return null;
            state = below;
        }
        return null;
    }

    static BlockPos top(Access world, BlockPos pos, BlockState state) {
        for (int i = 0; i < DimensionType.MAX_Y; i++) {
            if (state.getValue(SECONDARY) && !state.getValue(MIDDLE)) return pos;
            pos = pos.above();
            var above = world.state(pos);
            if (!matches(state, above) || !above.getValue(SECONDARY)) return null;
            state = above;
        }
        return null;
    }

    static List<Change> add(Access world, BlockPos pos, BlockState state) {
        var below = world.state(pos.below());
        if (below != null && below.is(state.getBlock()) && below.getValue(SECONDARY) && !below.getValue(MIDDLE)) {
            return extend(world, pos, below);
        }
        if (state.getValue(SECONDARY) || state.getValue(MIDDLE) || state.getValue(EXTENSION)) return null;
        // A tray placed on the floor next to a matching run inherits its facing.
        // A clicked side or the player's aim breaks ties at opposing runs.
        Direction facing = null;
        for (var side : Direction.Plane.HORIZONTAL) {
            var next = world.state(pos.relative(side));
            if (next == null) return null;
            if (!next.is(state.getBlock()) || next.getValue(SECONDARY)) continue;
            if (facing != null && next.getValue(FACING) != facing) {
                facing = null;
                break;
            }
            facing = next.getValue(FACING);
        }
        if (facing != null) state = state.setValue(FACING, facing);
        return plan(world, pos, state, true);
    }

    private static List<Change> extend(Access world, BlockPos pos, BlockState cap) {
        var below = pos.below();
        var tray = floor(world, below, cap);
        var before = world.state(pos);
        if (tray == null || before == null || !before.canBeReplaced() || !world.mayModify(pos)
                || !world.mayModify(below)) return null;
        var rear = world.state(tray.relative(cap.getValue(FACING).getOpposite()));
        if (rear == null) return null;
        boolean open = matches(cap, rear) && !rear.getValue(SECONDARY);
        var head = cap.setValue(EXTENSION, true).setValue(OPEN_BACK, open);
        var middle = cap.setValue(MIDDLE, true).setValue(OPEN_BACK, open);
        if (!world.clear(pos, head) || !world.clear(below, middle)) return null;
        var changes = new ArrayList<Change>();
        changes.add(new Change(pos, before, head));
        changes.add(new Change(below, cap, middle));
        // Old saves can predate the rear opening flag. Reconcile the old
        // column as part of this placement, preserving all its item flags.
        for (var p = tray; p.getY() < below.getY(); p = p.above()) {
            var layer = world.state(p);
            if (layer.getValue(OPEN_BACK) == open) continue;
            if (!world.mayModify(p)) return null;
            changes.add(new Change(p, layer, layer.setValue(OPEN_BACK, open)));
        }
        return changes;
    }

    static List<Change> water(Access world, BlockPos pos, BlockState state) {
        return plan(world, pos, state, false);
    }

    private static List<Change> plan(Access world, BlockPos pos, BlockState state, boolean adding) {
        var origin = adding ? pos : floor(world, pos, state);
        if (origin == null) return null;
        var columns = new ArrayList<ShowerColumn>();
        var seen = new HashSet<BlockPos>();
        var pending = new ArrayDeque<BlockPos>();
        pending.add(origin);
        seen.add(origin);
        boolean wet = false;

        // The connected floors share water. Each column keeps its own height.
        while (!pending.isEmpty()) {
            var at = pending.removeFirst();
            if (adding && at.equals(origin)) {
                columns.add(new ShowerColumn(at, 0));
            } else {
                var tray = world.state(at);
                if (!matches(state, tray) || tray.getValue(SECONDARY) || tray.getValue(MIDDLE)) return null;
                var head = top(world, at, tray);
                if (head == null) return null;
                columns.add(new ShowerColumn(at, head.getY() - at.getY() + 1));
                wet |= tray.getValue(ON);
            }
            for (var side : Direction.Plane.HORIZONTAL) {
                var next = at.relative(side);
                if (!seen.add(next)) continue;
                var adjacent = world.state(next);
                if (adjacent == null) return null;
                if (matches(state, adjacent) && !adjacent.getValue(SECONDARY)) {
                    pending.addLast(next);
                } else {
                    var above = world.state(next.above());
                    if (above == null || matches(state, above) && above.getValue(SECONDARY)) return null;
                }
            }
        }

        var changes = new ArrayList<Change>();
        for (var column : columns) {
            var back = column.bottom.relative(state.getValue(FACING).getOpposite());
            var adjacent = world.state(back);
            boolean open = adding && back.equals(origin) || matches(state, adjacent) && !adjacent.getValue(SECONDARY);
            var base = state.setValue(ON, adding ? wet : !state.getValue(ON)).setValue(OPEN_BACK, open);
            if (!column.append(world, changes, base)) return null;
        }
        return changes;
    }

    private boolean append(Access world, List<Change> changes, BlockState base) {
        for (int layer = 0; layer < Math.max(2, height); layer++) {
            var at = bottom.above(layer);
            var before = world.state(at);
            if (before == null) return false;
            var after = height == 0 ? base.setValue(SECONDARY, layer == 1)
                    : before.setValue(ON, base.getValue(ON)).setValue(OPEN_BACK, base.getValue(OPEN_BACK));
            if (height > 0 && before == after) continue;
            if (!world.mayModify(at)) return false;
            if (height == 0 && (!before.canBeReplaced() || !world.clear(at, after))) return false;
            changes.add(new Change(at, before, after));
        }
        return true;
    }

    // Vanilla strips SKIP_DROPS from subsequent neighbour updates. Remove all
    // unsupported pieces together before those updates can drop paid inserts.
    static void creativeBreak(Access world, BlockPos pos, BlockState state) {
        var end = top(world, pos, state);
        if (end == null) return;
        var changes = new ArrayList<Change>();
        var air = Blocks.AIR.defaultBlockState();
        if (state.getValue(SECONDARY)) {
            var below = world.state(pos.below());
            if (supportedBy(state, below)) {
                var next = below.getValue(MIDDLE) ? below.setValue(MIDDLE, false) : air;
                changes.add(new Change(pos.below(), below, next));
            }
        }
        for (var p = pos; p.getY() <= end.getY(); p = p.above()) {
            changes.add(new Change(p, world.state(p), air));
        }
        commit(world, changes);
    }

    // Stage the entire edit before notifying neighbours. Otherwise a head
    // converted into a middle without a new head above would detach.
    static boolean commit(Access world, List<Change> changes) {
        int written = 0;
        for (var change : changes) {
            if (world.state(change.pos()) != change.before() || !world.stage(change.pos(), change.after())) break;
            written++;
        }
        if (written != changes.size() || changes.stream().anyMatch(c -> world.state(c.pos()) != c.after())) {
            for (int i = written - 1; i >= 0; i--) {
                var c = changes.get(i);
                if (world.state(c.pos()) == c.after()) world.stage(c.pos(), c.before());
            }
            return false;
        }
        for (var c : changes) world.publish(c.pos(), c.before());
        return true;
    }
}
