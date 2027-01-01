package com.oliver.oikos.client;

import com.oliver.oikos.BathroomBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.oliver.oikos.BathroomBlock.*;

/** Opaque cores in the 64-unit coordinates of tools/bathroom/generate.cjs. */
final class BathroomShadows {
    // Only the client light grid reads these. Cache by local shape, never by world position.
    private record Shape(BlockState state, int joins) {}
    private static final Map<Shape, List<AABB>> CACHE = new HashMap<>();
    private final List<AABB> cores = new ArrayList<>();
    private final Direction facing;

    static List<AABB> boxes(BlockState state, int joins) {
        return CACHE.computeIfAbsent(new Shape(state, joins),
                key -> List.copyOf(new BathroomShadows(key.state, key.joins).cores));
    }

    private BathroomShadows(BlockState state, int joins) {
        facing = state.getValue(FACING);
        boolean second = isPaired(state) && state.getValue(SECONDARY);
        switch (((BathroomBlock) state.getBlock()).fixture()) {
            case SHOWER -> shower(second, state.getValue(MIDDLE), joins);
            case BATH -> bath(second, joins, state.hasProperty(BRONZE));
            case SINK -> sink(state.getValue(LARGE), offsetUnits(state), state.getValue(PEDESTAL));
            case TOILET -> bowl(true, state.getValue(ON));
            case BIDET -> bowl(false, false);
        }
    }

    private void shower(boolean upper, boolean middle, int joins) {
        boolean left = (joins & LEFT) != 0, right = (joins & RIGHT) != 0;
        boolean back = (joins & BACK) != 0;
        // Water and the side panes transmit light. The floor continues across open seams.
        if (!upper) box(left ? 0 : 1, .5, (joins & FRONT) != 0 ? 0 : 1,
                right ? 64 : 63, 3, back ? 64 : 63);
        if (back) return;
        box(left ? 0 : 2, upper ? 0 : 5.5, 61, right ? 64 : 62, upper && !middle ? 63 : 64, 63);
        if (!upper) box(22, 60, 56, 42, 66, 60);
        if (upper) {
            box(31.5, 0, 56.5, 32.5, middle ? 64 : 57, 57.5);
            if (middle) return;
            box(25, 56.5, 24, 39, 57.25, 36);
        }
    }

    private void bath(boolean rear, int joins, boolean rolled) {
        boolean left = (joins & LEFT) != 0, right = (joins & RIGHT) != 0;
        // A rolled bath stands on feet. Keep the space under it open.
        int width = rolled ? 13 : 18, length = rolled ? 24 : 40;
        box(left ? 0 : 32 - width, rolled ? 8 : 1, rear ? 0 : 64 - length,
                right ? 64 : 32 + width, 10, rear ? length : 64);
        int edge = rolled ? 7 : 5;
        int start = rear ? 0 : 52, end = rear ? 12 : 64;
        if (!left) box(edge, 24, start, edge + 1, 29, end);
        if (!right) box(63 - edge, 24, start, 64 - edge, 29, end);
        int lip = rear ? (rolled ? 54 : 57) : (rolled ? 8 : 5);
        box(left ? 0 : 27, 30, lip, right ? 64 : 37, 34, lip + 1);
    }

    private void sink(boolean large, int offset, boolean pedestal) {
        int x = 32 + offset, extra = large ? 20 : 0;
        int y = pedestal ? COUNTER_DROP : 0;
        if (pedestal) box(x - 4, 1, 34, x + 4, y + 3, 42);
        box(x - 13 - extra, y + 3.5, 30, x + 13 + extra, y + 4.5, 46);
        // The oval deck curves in towards the ends even on a wider basin.
        box(x - 10 - extra / 2, y + 11, 53, x + 10 + extra / 2, y + 14, 57);
        box(x - 8 - extra / 2, y + 13, 18, x + 8 + extra / 2, y + 14, 20);
        int edge = 24 + extra;
        box(x - edge - 1, y + 12, 34, x - edge, y + 14, 42);
        box(x + edge, y + 12, 34, x + edge + 1, y + 14, 42);
        box(x - .5, y + 16, 54.5, x + .5, y + 21, 55.5);
    }

    private void bowl(boolean toilet, boolean open) {
        int lift = 23, z = toilet ? 25 : 28;
        box(27, 1, 25, 37, lift + 12, 34);
        box(26, lift + 13, z - 6, 38, lift + 14, z + 6);
        box(17, lift + 21, z - 4, 18, lift + 25, z + 4);
        box(46, lift + 21, z - 4, 47, lift + 25, z + 4);
        if (toilet) {
            box(26, 1, 49, 38, 51, 56);
            box(20, 53, 48, 44, 84, 58);
            if (open) box(22, 58, 42.5, 42, 80, 44);
            else box(22, 53, 13, 42, 54, 37);
        } else {
            box(26, 1, 49, 38, 51, 56);
        }
    }

    // Keep the full overhang and use the same reflection and turns as FurnitureMeshes.
    private void box(double left, double bottom, double front, double right, double top, double back) {
        double x0 = 1 - right / 64, x1 = 1 - left / 64;
        if (x0 >= x1) return;
        double y0 = bottom / 64, y1 = top / 64, z0 = front / 64, z1 = back / 64;
        cores.add(switch (facing) {
            case NORTH -> new AABB(x0, y0, z0, x1, y1, z1);
            case EAST -> new AABB(1 - z1, y0, x0, 1 - z0, y1, x1);
            case SOUTH -> new AABB(1 - x1, y0, 1 - z1, 1 - x0, y1, 1 - z0);
            case WEST -> new AABB(z0, y0, 1 - x1, z1, y1, 1 - x0);
            default -> throw new IllegalArgumentException("Fixtures face horizontally");
        });
    }
}
