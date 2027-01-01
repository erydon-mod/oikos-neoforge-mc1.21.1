package com.oliver.oikos.client;

import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Arrays;

/**
 * Per-light shadow lists for crowded rooms. Split the 16-block cube into
 * one-block cells for wall candles and two-block cells otherwise. The
 * aperture-relative index is reused as the camera moves. The fragment
 * still tests the exact packed boxes, including gaps in tilted blinds.
 */
record ShadowIndex(float[] table, Coverage coverage, float[] clear) {
    // A blocker around the aperture can appear in every cell. Stop at
    // 512 KiB for one index and keep the original list in that case.
    private static final int MAX_FLOATS = 128 * 1024;
    // Cover float subtraction and the shader's 0.00001 minimum ray component.
    private static final double MARGIN = .001;

    static ShadowIndex build(Matrix4f data, Vector4f cone, Vector4f optics, float[] extra) {
        // Small lists are already cheap and have no per-cell indirection.
        if (extra.length < 5 * 12 || extra.length >= MAX_FLOATS) return null;
        // Enclose every possible start of the shadow ray, including both
        // rails of a pendant, the nearest aperture and the weighted flame.
        boolean candle = cone.w < 0;
        float tag = (data.m03() + 16 * (extra.length / 12)) % 16;
        boolean pair = candle && tag < 9;
        int side = pair ? 16 : 8, headers = 2 * side * side * side;
        double width = 16d / side;
        double arm = candle ? cone.x : optics.x + (optics.y == 0 ? Math.abs(optics.w) : 0);
        double shift = !candle && optics.y > 0 ? Math.abs(optics.w) : 0;
        if (arm >= 2 || shift >= 2) return null;
        int count = 4 + extra.length / 3;
        float[] boxes = new float[12 + extra.length];
        for (int i = 0; i < 12; i++) boxes[i] = data.get(1 + i / 4, i % 4);
        System.arraycopy(extra, 0, boxes, 12, extra.length);
        while (count > 0 && boxes[lane(count - 1)] == 0) count--;

        // For each axis, find the interval of ray parameters t in [0,1]
        // for which a ray from the aperture to this cell can touch the box.
        // An intersection requires the three intervals to overlap.
        float[] start = new float[3 * side * count], end = new float[start.length];
        for (int axis = 0; axis < 3; axis++) {
            double radius = Math.max(MARGIN, axis == 1 ? shift : arm);
            if (pair) {
                // The pair slides only sideways. The maximum offset
                // 2r²s/(s²+r²+softness) occurs at s = sqrt(r²+softness).
                boolean sideways = axis == (((int) tag & 1) == 0 ? 2 : 0);
                radius = sideways ? arm * arm / Math.sqrt(arm * arm + cone.z) : MARGIN;
            }
            if (radius >= width) return null;
            for (int i = 0; i < count; i++) {
                int code = (int) Math.abs(boxes[lane(i) + axis * 4]) - 1;
                double low = low(code) - MARGIN;
                double high = high(code) + MARGIN;
                for (int cell = 0; cell < side; cell++) {
                    // Reflect negative coordinates so the cell always lies
                    // on the positive half axis. At t the swept interval is
                    // [-r + (near + r)t, r + (far - r)t].
                    boolean negative = cell < side / 2;
                    double near = negative ? 8 - width * (cell + 1) : width * cell - 8;
                    int at = (axis * side + cell) * count + i;
                    start[at] = (float) Math.max(0, ((negative ? -high : low) - radius) / (near + width - radius));
                    end[at] = (float) Math.min(1, ((negative ? -low : high) + radius) / (near + radius));
                }
            }
        }

        // Each header is a texel offset from the table and a batch count.
        // Pack only nonempty lists, with zeroes in the final unused lanes.
        float[] index = new float[Math.min(MAX_FLOATS, headers + boxes.length * 4)];
        int cursor = headers;
        // All X cells in a row share their Y and Z intervals. Build
        // that short list once in the original blocker order.
        int[] row = new int[count];
        float[] rowStart = new float[count], rowEnd = new float[count];
        int rowSize = 0;
        for (int cell = 0; cell < headers / 2; cell++) {
            int x = (cell % side) * count;
            if (x == 0) {
                int y = (side + cell / side % side) * count;
                int z = (2 * side + cell / side / side) * count;
                rowSize = 0;
                for (int i = 0; i < count; i++) {
                    float enter = Math.max(start[y+i], start[z+i]);
                    float leave = Math.min(end[y+i], end[z+i]);
                    if (enter > leave) continue;
                    row[rowSize] = i;
                    rowStart[rowSize] = enter;
                    rowEnd[rowSize++] = leave;
                }
            }
            // A wall pair's sphere and mounting plane exclude most of
            // the fine cells. The fragment rejects these before lookup.
            if (pair && unreachable(cell, tag, cone.y)) continue;
            int first = cursor, included = 0;
            for (int j = 0; j < rowSize; j++) {
                int i = row[j];
                if (start[x+i] > rowEnd[j] || end[x+i] < rowStart[j] || start[x+i] > end[x+i]) continue;
                if ((included & 3) == 0) {
                    cursor += 12;
                    if (cursor > MAX_FLOATS) return null;
                    if (cursor > index.length) index = Arrays.copyOf(index, Math.min(MAX_FLOATS, index.length * 2));
                }
                int from = lane(i), to = first + lane(included++);
                index[to] = boxes[from];
                index[to + 4] = boxes[from + 4];
                index[to + 8] = boxes[from + 8];
            }
            index[cell * 2] = first / 4;
            index[cell * 2 + 1] = (cursor - first) / 12;
        }
        var coverage = !candle && cone.y < 0 ? Coverage.build(boxes, count, tag, arm, shift) : null;
        return new ShadowIndex(Arrays.copyOf(index, cursor), coverage,
                candle ? clearRegion(boxes, count, tag, arm) : null);
    }

    private static boolean unreachable(int cell, float tag, double reach) {
        int x = (cell & 15) - 8, y = ((cell >> 4) & 15) - 8, z = (cell >> 8) - 8;
        int front = switch (((int) tag - 1) & 3) {
            case 0 -> z + 1;
            case 1 -> -x;
            case 2 -> -z;
            default -> x + 1;
        };
        if (front < -2 * (tag % 1) - .002) return true;
        int dx = Math.max(x, -x - 1), dy = Math.max(y, -y - 1), dz = Math.max(z, -z - 1);
        return dx * dx + dy * dy + dz * dz > (reach + MARGIN) * (reach + MARGIN);
    }

    // Enclose the whole candle aperture and trim one face of the free
    // region for every blocker. Every remaining point has a clear segment
    // to every flame. Elsewhere the fragment still traces the full list.
    static float[] clearRegion(float[] boxes, int count, float tag, double arm) {
        double[] extent = {8, 8, 8, 8, 8, 8}; // -X, -Y, -Z, +X, +Y, +Z
        boolean wall = tag < 9;
        int depthAxis = ((int) tag & 1) * 2;
        if (wall) {
            // A wall pair shifts sideways only. Start at its wall limit.
            int back = switch (((int) tag - 1) & 3) {
                case 0 -> 2;
                case 1 -> 3;
                case 2 -> 5;
                default -> 0;
            };
            extent[back] = 2 * (tag % 1) + .002;
        }
        blocker: for (int i = 0; i < count; i++) {
            int best = -1;
            double bestCost = Double.POSITIVE_INFINITY, limit = 0;
            for (int face = 0; face < 6; face++) {
                int axis = face % 3;
                int code = (int) Math.abs(boxes[lane(i) + axis * 4]) - 1;
                double distance = face < 3 ? -high(code) : low(code);
                double radius = axis == 1 || (wall && axis == depthAxis) ? 0 : arm;
                if (distance <= radius + .002) continue;
                // A single quantisation step stays inside the fragment's
                // .0043 near-face tolerance, including round-off.
                double edge = distance + 1d / 256;
                if (edge >= extent[face]) continue blocker;
                double loss = (extent[face] - edge) / (extent[face] + extent[(face + 3) % 6]);
                if (loss < bestCost) {
                    bestCost = loss;
                    best = face;
                    limit = edge;
                }
            }
            // A blocker overlaps the aperture. Inverted X disables the shortcut.
            if (best < 0) return new float[]{1, 0, 0, 0, -1, 0, 0, 0};
            extent[best] = limit;
        }
        return new float[]{(float) -extent[0], (float) -extent[1], (float) -extent[2], 0,
                (float) extent[3], (float) extent[4], (float) extent[5], 0};
    }

    // A horizontal slice inside a solid box, projected from the entire
    // aperture. Shrink the slice by more than GLSL's contact tolerance so
    // neither a near-face touch nor a grazing ray can prove a cell hidden.
    private static final double CLEARANCE = .008;
    record Floor(double drop, double minX, double maxX, double minZ, double maxZ) {}

    record Coverage(double minX, double maxX, double minZ, double maxZ, double arm, double shift, Floor[] floors) {
        static Coverage build(float[] boxes, int count, float tag, double arm, double shift) {
            // Use the shader's circular cutoff and packed wall limit, not
            // a collision shape. The cell may straddle the back of a wall.
            double x0 = -3.501, x1 = 3.501, z0 = -3.501, z1 = 3.501;
            if (tag < 9) {
                double depth = 2 * (tag % 1) + .002;
                switch (((int) tag - 1) & 3) {
                    case 0 -> z0 = -depth;
                    case 1 -> x1 = depth;
                    case 2 -> z1 = depth;
                    case 3 -> x0 = -depth;
                }
            }
            var floors = new ArrayList<Floor>();
            for (int i = 0; i < count; i++) {
                int at = lane(i);
                if (boxes[at] <= 0) continue; // Never turn tilted blinds into a solid plane.
                int x = (int) boxes[at] - 1, y = (int) boxes[at + 4] - 1, z = (int) boxes[at + 8] - 1;
                double drop = -high(y) + CLEARANCE;
                if (drop <= shift + CLEARANCE || -low(y) <= drop + CLEARANCE) continue;
                double left = low(x) + CLEARANCE, right = high(x) - CLEARANCE;
                double back = low(z) + CLEARANCE, front = high(z) - CLEARANCE;
                if (left >= -arm || right <= arm || back >= -arm || front <= arm) continue;
                double scale = 1 / (drop + shift);
                floors.add(new Floor(drop, (left + arm) * scale, (right - arm) * scale,
                        (back + arm) * scale, (front - arm) * scale));
            }
            return new Coverage(x0, x1, z0, z1, arm, shift, floors.toArray(Floor[]::new));
        }

        boolean covered(double x, double top, double z, double size) {
            double x0 = Math.max(minX, x - MARGIN), x1 = Math.min(maxX, x + size + MARGIN);
            double z0 = Math.max(minZ, z - MARGIN), z1 = Math.min(maxZ, z + size + MARGIN);
            if (x0 > x1 || z0 > z1) return true;
            double dx = Math.max(0, Math.max(x0, -x1)), dz = Math.max(0, Math.max(z0, -z1));
            if (dx * dx + dz * dz > 3.501 * 3.501) return true;
            // The highest possible receiver and source give the latest
            // crossing of the floor. Earlier crossings lie inside it too.
            double nearest = -top - MARGIN;
            for (var floor : floors) {
                if (nearest <= floor.drop) continue;
                double d = nearest + shift;
                if (x0 > floor.minX * d - arm && x1 < floor.maxX * d + arm
                        && z0 > floor.minZ * d - arm && z1 < floor.maxZ * d + arm) return true;
            }
            return false;
        }
    }

    private static double low(int code) { return (code >> 12) / 256.0 - 8; }
    private static double high(int code) { return ((code & 4095) + 1) / 256.0 - 8; }

    private static int lane(int i) {
        return 12 * (i / 4) + i % 4;
    }
}
