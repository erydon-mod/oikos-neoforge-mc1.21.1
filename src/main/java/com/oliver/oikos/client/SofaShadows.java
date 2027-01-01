package com.oliver.oikos.client;

import com.oliver.oikos.SofaBlock;
import com.oliver.oikos.SofaBlock.Section;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Lamp blockers fitted inside the upholstered surfaces in tools/sofas (64 units per block). */
final class SofaShadows {
    // Include the Gothic crest in both the beam scan and change notifications.
    static final double OVERHANG = 37 / 64d;

    private record Shape(String style, Section section, Direction front, boolean diffuseAbove) {}
    private static final Map<Shape, List<AABB>> CACHE = new HashMap<>();
    private final List<AABB> cores = new ArrayList<>();
    private final Direction front;
    private final boolean left, right;

    static List<AABB> boxes(BlockState state, Section section, boolean diffuseAbove) {
        String style = ((SofaBlock) state.getBlock()).style();
        var key = new Shape(style, section, state.getValue(SofaBlock.FACING), diffuseAbove && style.equals("gothic"));
        return CACHE.computeIfAbsent(key, shape -> List.copyOf(new SofaShadows(shape).cores));
    }

    // Section resolution looks up to two places along the run. A recolour
    // can split it, and an unchanged end can lose its half of the crest.
    static AABB affected(BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof SofaBlock sofa)) return null;
        boolean acrossX = state.getValue(SofaBlock.FACING).getAxis() == Direction.Axis.Z;
        double rise = switch (sofa.style()) {
            case "gothic" -> OVERHANG;
            case "modern" -> 2 / 64d;
            default -> 0;
        };
        return new AABB(pos).inflate(acrossX ? 2 : 0, 0, acrossX ? 0 : 2).expandTowards(0, rise, 0);
    }

    private SofaShadows(Shape shape) {
        front = shape.front;
        Section part = shape.section;
        left = part == Section.SINGLE || part == Section.LEFT || part == Section.PAIR_LEFT;
        right = part == Section.SINGLE || part == Section.RIGHT || part == Section.PAIR_RIGHT;
        switch (shape.style) {
            case "modern" -> modern(part);
            case "georgian" -> georgian(part);
            case "gothic" -> gothic(part, shape.diffuseAbove);
            default -> throw new IllegalArgumentException(shape.style);
        }
    }

    private void modern(Section part) {
        // The bench has deep button wells. The deck and rear rail continue
        // through every join, but the two pads have an open seam.
        int arm = part == Section.SINGLE ? 8 : 10;
        span(2, 14, 4, 20, 59);
        span(arm + 3, 21, 6, 28, 48);
        span(2, 20, 57.5, 48, 60);
        if (part == Section.MIDDLE) {
            box(0, 36, 48, 30, 64.5, 51);
            box(34, 36, 48, 64, 64.5, 51);
        } else {
            int pad = arm + 2;
            int gap = part == Section.PAIR_LEFT || part == Section.PAIR_RIGHT ? 2 : 0;
            box(left ? pad : gap, 36, 48, right ? 64 - pad : 64 - gap, 64.5, 51);
        }
        for (int side = 0; side < 2; side++) {
            if (side == 0 ? !left : !right) continue;
            end(side, 2, 20, 4, arm - 2, 51, 59);
            // The small splayed feet move outwards towards the floor.
            end(side, 8, 1, 9.75, 9, 14, 11);
            end(side, 8, 1, 51, 9, 14, 52.25);
        }
    }

    private void georgian(Section part) {
        span(7, 10, 5, 16.5, 44);
        // The cushion edges end just short of the join. The rail below
        // remains continuous while the piping catches the light.
        box(left ? 21 : 3, 18, 6, right ? 43 : 61, 27.5, 40);
        span(14, 12, 50.5, 54, 51.5);
        for (int side = 0; side < 2; side++) {
            if (side == 0 ? !left : !right) continue;
            end(side, 8.75, 14, 5, 14, 54, 43);
            end(side, 3, 41, 6, 15, 50, 43);
            end(side, 9, 1, 8, 13, 10, 12);
            end(side, 13, 1, 46.5, 17, 12, 50.5);
        }
        if (part == Section.MIDDLE) {
            box(30, 1, 8, 34, 10, 12);
            box(30, 1, 46.5, 34, 10, 50.5);
        }
    }

    private void gothic(Section part, boolean diffuseAbove) {
        span(8, 17.5, 8, 22.5, 56);
        span(17, 24, 6, 32, 42);
        span(8, 24, 55, 75, 57.5);
        span(8, 28, 52, 60, 55);
        // Follow the top rail into the raised centre of the upholstered back.
        // A diffuser above the open scrollwork is visible on both sides of
        // its narrow leaf. A single hard ray through that 1/64 stem would
        // project an isolated opaque bar onto the seat. Keep it for small
        // sources and side lighting, with the base seated in the rail.
        boolean pair = part == Section.PAIR_LEFT || part == Section.PAIR_RIGHT;
        if (pair || part == Section.SINGLE || part == Section.MIDDLE) {
            double centre = pair ? (left ? 64 : 0) : 32;
            double half = part == Section.SINGLE ? 5 : 11;
            box(Math.max(0, centre - half), 74, 54, Math.min(64, centre + half), 80, 56.5);
            if (!diffuseAbove)
                box(Math.max(0, centre - .5), 80, 54, Math.min(64, centre + .5), 97.5, 55);
        }
        for (int side = 0; side < 2; side++) {
            boolean arm = side == 0 ? left : right;
            if (arm) {
                end(side, 7.5, 24, 6, 12, 48, 46);
                end(side, 4.5, 41, 7, 14, 48, 44);
            }
            // A single post is split between neighbouring cells.
            double a = arm ? 8.75 : 0, b = arm ? 11.25 : 1.25;
            end(side, a, 1, 5.75, b, 18, 8.25);
            end(side, a, 1, 51.75, b, 18, 54.25);
        }
    }

    private void span(double margin, double y0, double z0, double y1, double z1) {
        box(left ? margin : 0, y0, z0, right ? 64 - margin : 64, y1, z1);
    }

    private void end(int side, double a, double y0, double z0, double b, double y1, double z1) {
        box(side == 0 ? a : 64 - b, y0, z0, side == 0 ? b : 64 - a, y1, z1);
    }

    // FurnitureMeshes reflects X, then rotates the entire section.
    private void box(double a, double bottom, double near, double b, double top, double far) {
        double x0 = 1 - b / 64, x1 = 1 - a / 64;
        double y0 = bottom / 64, y1 = top / 64, z0 = near / 64, z1 = far / 64;
        cores.add(switch (front) {
            case NORTH -> new AABB(x0, y0, z0, x1, y1, z1);
            case EAST -> new AABB(1 - z1, y0, x0, 1 - z0, y1, x1);
            case SOUTH -> new AABB(1 - x1, y0, 1 - z1, 1 - x0, y1, 1 - z0);
            case WEST -> new AABB(z0, y0, 1 - x1, z1, y1, 1 - x0);
            default -> throw new IllegalArgumentException("Sofas face horizontally");
        });
    }
}
