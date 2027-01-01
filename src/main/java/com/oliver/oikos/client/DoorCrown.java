package com.oliver.oikos.client;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.oliver.oikos.ArchCrown;
import com.oliver.oikos.PanelDoorBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.BlockGetter;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Cut along the arch once when building the terrain or the moving leaf.
 * Reuse the profile across timbers and instances. No level is kept alive. */
final class DoorCrown {
    private record Plane(float x, float y, float limit) {
        float inside(float[] p) { return limit - x*p[0] - y*p[1]; }

        Plane unit() {
            float length = (float)Math.hypot(x, y);
            return new Plane(x/length, y/length, limit/length);
        }
    }
    private record Manual(VoxelShape shape, Direction front) {}
    private static final ConcurrentHashMap<Manual, Plane[]> MANUAL = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<ArchCrown, Plane[]> FITTED = new ConcurrentHashMap<>();
    private static final Plane[] SOLID = {new Plane(0, 0, -1)};
    private static final Map<String, float[][]> OUTLINES = loadOutlines();

    private static Map<String, float[][]> loadOutlines() {
        String path = "/assets/oikos/joinery/door-crowns.json";
        try (var stream = DoorCrown.class.getResourceAsStream(path)) {
            if (stream == null) throw new IOException("Missing " + path);
            try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return new Gson().fromJson(reader, new TypeToken<Map<String, float[][]>>() {}.getType());
            }
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    static DoorCrown at(BlockGetter world, BlockPos pos, Direction front, int depth, boolean fitted, int mask, String style) {
        if ((!fitted && depth != PanelDoorBlock.GEORGIAN_DEPTH) || world == null || pos == null) return null;
        var at = pos.relative(front.getOpposite());
        if (fitted) {
            var cell = ArchCrown.at(world, at, front, mask);
            if (cell == null) return null;
            var planes = FITTED.computeIfAbsent(cell, DoorCrown::outline);
            // A single course spanning three or more blocks mixes smaller
            // corners with a deep centre stone. Keep the band below its ends.
            int spring = cell.width() >= 3 && cell.rows() == 1 && !cell.style().equals("georgian")
                    ? (cell.style().equals("gothic") ? 39 : 32) : 0;
            return planes.length == 0 ? null : new DoorCrown(planes, spring, switch (style) {
                case "gothic" -> GOTHIC;
                case "georgian" -> GEORGIAN;
                default -> MODERN;
            });
        }
        var here = PanelDoorBlock.archShape(world, at, front);
        if (here.isEmpty()) return null;
        var planes = MANUAL.computeIfAbsent(new Manual(here, front), DoorCrown::manual);
        return planes.length == 0 ? null : new DoorCrown(planes, 0, null);
    }

    // One measured half-outline for the entire opening. Mirror around its
    // centre, then translate the same supporting planes into every course.
    private static Plane[] outline(ArchCrown cell) {
        var line = OUTLINES.get(cell.style() + "_" + cell.width() + "x" + cell.rows());
        var cuts = new ArrayList<Plane>();
        for (int i = 1; i < line.length; i++) {
            float[] a = line[i-1], b = line[i];
            float dx = b[0]-a[0], dy = b[1]-a[1];
            float length = (float)Math.hypot(dx, dy);
            float ny = dx/length;
            for (int side = 0; side < (dy == 0 ? 1 : 2); side++) {
                float nx = side == 0 ? dy/length : -dy/length;
                float x = side == 0 ? a[0]/64 : cell.width()-a[0]/64;
                float y = cell.row()+1-a[1]/64;
                // A fraction of a unit under the reveal hides rounding cracks.
                float limit = nx*(x-cell.column()) + ny*y + .45f/64;
                if (limit <= Math.min(0, nx)) return SOLID;
                // Ignore facets beyond the widest rail, including its bevel.
                if (limit - Math.max(0, nx) - ny <= 10/64f) cuts.add(new Plane(nx, ny, limit));
            }
        }
        return cuts.toArray(Plane[]::new);
    }

    boolean solid() { return planes == SOLID; }

    private static float[] heights(VoxelShape shape, Direction front) {
        float[] h = new float[64];
        Arrays.fill(h, 64);
        int nx = front.getStepX(), nz = front.getStepZ();
        shape.forAllBoxes((x0,y0,z0,x1,y1,z1) -> {
            double a = 32 + 64 * (nz*(x0-.5) - nx*(z0-.5));
            double b = 32 + 64 * (nz*(x1-.5) - nx*(z1-.5));
            int from = Math.max(0, (int)Math.round(Math.min(a,b)));
            int to = Math.min(64, (int)Math.round(Math.max(a,b)));
            for (int i = from; i < to; i++) h[i] = Math.min(h[i], (float)y0 * 64);
        });
        return h;
    }

    // An incomplete, manually offset leaf has no matching span. Keep its
    // original clearance cut against a projecting Georgian block.
    private static Plane[] manual(Manual key) {
        float[] h = heights(key.shape, key.front);
        boolean curved = false;
        int[] hull = new int[64];
        int n = 0;
        for (int i = 0; i < 64; i++) {
            if (h[i] <= 0) continue;
            if (h[i] < 64) curved = true;
            while (n >= 2) {
                int a = hull[n-2], b = hull[n-1];
                if ((h[b]-h[a])*(i-b) > (h[i]-h[b])*(b-a)) break;
                n--;
            }
            hull[n++] = i;
        }
        if (n == 0) return SOLID;
        if (!curved || n < 2) return new Plane[0];
        var cuts = new ArrayList<Plane>();
        if (hull[0] > 0) cuts.add(new Plane(-1, 0, (1-hull[0])/64f));
        if (hull[n-1] < 63) cuts.add(new Plane(1, 0, (hull[n-1]+2)/64f));
        float overlap = 1.5f;
        for (int i = 1; i < n; i++) {
            int a = hull[i-1], b = hull[i];
            float slope = (h[b]-h[a])/(b-a);
            cuts.add(new Plane(-slope, 1, (h[a]+overlap*Math.max(1, Math.abs(slope))-slope*(a+.5f))/64f).unit());
        }
        return cuts.toArray(Plane[]::new);
    }

    // One scratch pair per curved cell. Interpolate depth and UVs as well
    // as position, so carved surfaces meet without stretching their grain.
    private final Plane[] planes;
    float[][] points;
    private float[][] next;

    private final Rail rail;
    private final Plane[] railPlanes;
    private final int spring;

    private DoorCrown(Plane[] planes, int spring, Rail rail) {
        this.rail = rail;
        this.planes = planes;
        this.spring = spring;
        railPlanes = spring == 0 ? planes : Arrays.copyOf(planes, planes.length+1);
        if (spring != 0) railPlanes[planes.length] = new Plane(0, 1, spring/64f);
        points = new float[6+railPlanes.length][5];
        next = new float[points.length][5];
    }

    float leafHeight(float y, boolean grip) {
        if (spring == 0) return y;
        // Preserve the forged grip and lower it onto the resized lock rail.
        float scale = spring == 39 ? .625f : .5f;
        if (grip) return y - 34/64f*(1-scale);
        float lock = 42/64f;
        return y <= lock ? y*scale : 1-(1-y)*(1-lock*scale)/(1-lock);
    }

    int clip(boolean board) {
        // Keep the edge faces across the full thickness when the door swings.
        // Recess the field and stiles behind the last bead so they cannot
        // cover a section of the inlay where it crosses a vertical board.
        float inset = board && rail != null && Math.abs(points[0][2]-points[2][2]) < 4/64f
                ? rail.widths[rail.widths.length-2]/64 : 0;
        int count = 4;
        for (var plane : inset > 0 ? railPlanes : planes) {
            count = clip(count, plane, inset);
            if (count == 0) break;
        }
        return count;
    }

    // Slice the rail by distance from the nearest sloping face. Adjacent
    // strips meet on the angle bisector, including at the point of a Gothic arch.
    interface Strip { void emit(int count, boolean inlay); }
    private record Rail(float[] widths, float[] depths, int inlay) {}
    // Dimensions from the cut edge in 64ths. A broad Gothic fillet, a
    // fine Georgian bead and a square Modern rebate return into the boards.
    private static final float FACE = .0625f;
    private static final Rail GOTHIC = new Rail(
            new float[]{0, 4, 4.8f, 6.3f, 7.1f, 8.2f, 9.6f},
            new float[]{FACE, FACE, .95f, .95f, FACE, FACE, 3.2f}, 3);
    private static final Rail GEORGIAN = new Rail(
            new float[]{0, 3.4f, 4, 4.85f, 5.45f, 6.15f, 6.85f, 7.65f, 8.6f},
            new float[]{FACE, FACE, .85f, .85f, .24f, FACE, .24f, FACE, 3.2f}, 3);
    private static final Rail MODERN = new Rail(
            new float[]{0, 5, 5.25f, 6.5f, 6.75f, 7.6f, 8},
            new float[]{FACE, FACE, 1.3f, 1.3f, FACE, FACE, 3.2f}, -1);

    private void bounds(float left, float right, float bottom) {
        for (int i = 0; i < 4; i++) {
            points[i][0] = i < 2 ? left : right;
            points[i][1] = i == 1 || i == 2 ? 1 : bottom;
            points[i][2] = FACE/64;
        }
    }

    void moulding(float left, float right, Strip emit) {
        if (spring != 0) {
            // Solid timber between the short head rail and the cut edge.
            bounds(left, right, spring/64f);
            int count = clip(false);
            if (count > 0) emit.emit(count, false);
        }
        for (Plane side : railPlanes) {
            bounds(left, right, 0);
            int count = 4;
            for (Plane other : railPlanes) {
                if (other == side) continue;
                var edge = new Plane(other.x-side.x, other.y-side.y, other.limit-side.limit);
                count = clip(count, edge);
                if (count == 0) break;
            }
            if (count == 0) continue;
            // Copy only XY. Subsequent clipping reuses the cell's scratch space.
            float[] xy = new float[count*2];
            for (int i = 0; i < count; i++) {
                xy[2*i] = points[i][0];
                xy[2*i+1] = points[i][1];
            }
            for (int band = 1; band < rail.widths.length; band++) {
                float from = rail.widths[band-1]/64, to = rail.widths[band]/64;
                for (int i = 0; i < count; i++) {
                    points[i][0] = xy[2*i];
                    points[i][1] = xy[2*i+1];
                }
                int n = clip(count, new Plane(side.x, side.y, side.limit-from));
                if (n == 0) continue;
                n = clip(n, new Plane(-side.x, -side.y, to-side.limit));
                if (n == 0) continue;
                for (int i = 0; i < n; i++) {
                    float t = (side.inside(points[i])-from)/(to-from);
                    points[i][2] = (rail.depths[band-1] + t*(rail.depths[band]-rail.depths[band-1]))/64;
                }
                emit.emit(n, band == rail.inlay);
            }
        }
    }

    private int clip(int count, Plane plane) {
        return clip(count, plane, 0);
    }

    private int clip(int count, Plane plane, float inset) {
        int size = 0;
        float[] a = points[count-1];
        float da = plane.inside(a) - inset;
        for (int i = 0; i < count; i++) {
            float[] b = points[i];
            float db = plane.inside(b) - inset;
            if ((da < 0 && db > 0) || (da > 0 && db < 0)) {
                float t = da / (da-db);
                float[] p = next[size++];
                for (int k = 0; k < 5; k++) p[k] = a[k] + t*(b[k]-a[k]);
            }
            if (db >= 0) System.arraycopy(b, 0, next[size++], 0, 5);
            a = b;
            da = db;
        }
        if (size < 3) return 0;
        var old = points;
        points = next;
        next = old;
        return size;
    }
}
