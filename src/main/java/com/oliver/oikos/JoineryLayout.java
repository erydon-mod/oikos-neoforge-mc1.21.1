package com.oliver.oikos;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.ArrayVoxelShape;
import net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.zip.GZIPInputStream;

/** Generated alongside the meshes. One immutable design per style, shared by
 * all timbers. The server never needs the client renderer to load a shape. */
final class JoineryLayout {
    private record Section(String[] meshes, double[][] collision, double[][] shadow) {}
    private record Design(int limit, Section[] sections, int[] lookup) {}

    private static final Map<String, JoineryLayout> LAYOUTS = load();
    private final Design design;
    private final String key;
    private final AtomicReferenceArray<VoxelShape> shapes;

    private final int[] jambs, reflections;

    private JoineryLayout(Design design, String key) {
        this.key = key;
        boolean arch = key.endsWith("_arch");
        this.design = design;
        shapes = new AtomicReferenceArray<>(design.sections.length * 8 * (arch ? 8 : 1));
        jambs = new int[design.sections.length];
        reflections = new int[design.sections.length];
        if (!arch) return;
        int n = design.limit;
        // A mirror reverses the columns as viewed from the reflected front.
        for (int w = 1; w <= n; w++) for (int h = 1; h <= n; h++) {
            for (int x = 0; x < w; x++) for (int y = 0; y < h; y++)
                reflections[select(w, h, x, y, true)] = select(w, h, w - 1 - x, y, true);
        }
        // An arch's crown curves over the opening. Mount every hinge in its
        // column at the inner edge of the straight jamb, measured at the foot.
        for (int width = 2; width <= n; width++) {
            var base = design.sections[select(width, n, 0, n-1, true)];
            int rim = 0;
            for (double[] box : base.collision) rim = Math.max(rim, (int) Math.ceil(4 * box[3]));
            for (int h = 1; h <= n; h++) for (int y = 0; y < h; y++) {
                jambs[select(width, h, 0, y, true)] = rim;
                jambs[select(width, h, width-1, y, true)] = rim;
            }
        }
    }

    int jamb(int index) { return index < 0 ? 0 : jambs[index]; }
    int reflected(int index) { return reflections[index]; }

    int baseJamb(int width) {
        return jamb(select(width, design.limit, 0, design.limit-1, true));
    }

    private static Map<String, JoineryLayout> load() {
        String path = "/assets/oikos/joinery/sections.json.gz";
        try (var stream = JoineryLayout.class.getResourceAsStream(path)) {
            if (stream == null) throw new IOException("Missing " + path);
            try (var reader = new InputStreamReader(new GZIPInputStream(stream), StandardCharsets.UTF_8)) {
                var type = new TypeToken<Map<String, Design>>() {}.getType();
                Map<String, Design> data = new Gson().fromJson(reader, type);
                var layouts = new java.util.HashMap<String, JoineryLayout>();
                data.forEach((key, value) -> layouts.put(key, new JoineryLayout(value, key)));
                return Map.copyOf(layouts);
            }
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    static JoineryLayout forDesign(String style, String form) {
        return LAYOUTS.get(style + "_" + form);
    }

    boolean emptyOpening(int width, int height, int column, int row) {
        return design.sections[select(width, height, column, row, true)].collision.length == 0;
    }

    int size() { return design.sections.length; }
    String[] meshes(int section) { return design.sections[section].meshes; }

    int select(int width, int height, int x, int y, boolean hearth) {
        // A surround wider than three repeats the middle. The tallest crown
        // takes four rows. Preserve one repeatable body row and the base.
        int n = design.limit;
        if (width > n) {
            x = x == 0 ? 0 : x == width - 1 ? 2 : 1;
            width = n;
        }
        if (height > n) {
            y = y == height - 1 ? n - 1 : Math.min(y, n - 2);
            height = n;
        }
        int slot = (((width - 1) * n + height - 1) * n + x) * n + y;
        return design.lookup[slot * 2 + (hearth ? 0 : 1)];
    }

    VoxelShape shape(int section, Direction front, boolean shadow, int depth) {
        int key = ((8 - depth) * design.sections.length + section) * 8 + front.get2DDataValue() + (shadow ? 4 : 0);
        var shape = shapes.get(key);
        if (shape == null) {
            if (depth == 8) {
                var part = design.sections[section];
                shape = grid(shadow ? part.shadow :
                        InteractionBoxes.section(this.key, section, part.collision), front);
            } else {
                var original = shape(section, front, shadow, 8);
                shape = original instanceof Grid grid ? grid.atDepth(front, depth) : original;
            }
            if (!shapes.compareAndSet(key, null, shape)) return shapes.get(key);
        }
        return shape;
    }

    // The Georgian crests contain hundreds of thin slices. Populate a single
    // occupancy grid directly, as in ERYDON's AlcoveVoxelShapes.
    static VoxelShape grid(double[][] source, Direction front) {
        return grid(source, front, null);
    }

    static VoxelShape grid(double[][] source, Direction front, VoxelShape target) {
        if (source.length == 0) return Shapes.empty();
        double[][] boxes = new double[source.length][];
        int turns = (front.get2DDataValue() - Direction.SOUTH.get2DDataValue()) & 3;
        for (int i = 0; i < source.length; i++) {
            double[] b = source[i];
            for (int t = 0; t < turns; t++) {
                b = new double[]{16-b[5], b[1], b[0], 16-b[2], b[4], b[3]};
            }
            boxes[i] = b;
        }
        double[][] axes = new double[3][];
        for (int axis = 0; axis < 3; axis++) {
            var bounds = new double[boxes.length * 2];
            int n = 0;
            for (double[] b : boxes) {
                bounds[n++] = b[axis] / 16;
                bounds[n++] = b[axis + 3] / 16;
            }
            axes[axis] = Arrays.stream(bounds).sorted().distinct().toArray();
        }
        var cells = new BitSetDiscreteVoxelShape(axes[0].length - 1, axes[1].length - 1, axes[2].length - 1);
        int[] limits = new int[6];
        for (double[] b : boxes) {
            for (int i = 0; i < 6; i++) limits[i] = Arrays.binarySearch(axes[i % 3], b[i] / 16);
            for (int x = limits[0]; x < limits[3]; x++)
                for (int y = limits[1]; y < limits[4]; y++)
                    for (int z = limits[2]; z < limits[5]; z++) cells.fill(x, y, z);
        }
        return target == null ? new Grid(cells, axes) : new SelectionOutline(cells, axes, target);
    }

    private static final class Grid extends ArrayVoxelShape {
        private final BitSetDiscreteVoxelShape cells;
        private final double[][] axes;

        Grid(BitSetDiscreteVoxelShape cells, double[][] axes) {
            super(cells, axes[0], axes[1], axes[2]);
            this.cells = cells;
            this.axes = axes;
        }

        // Only the depth coordinates change. Share the carved section's
        // immutable occupancy grid and its two other axes across all depths.
        Grid atDepth(Direction front, int layers) {
            int axis = front.getAxis() == Direction.Axis.X ? 0 : 2;
            double anchor = front.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 0 : 1;
            double[][] adjusted = axes.clone();
            adjusted[axis] = axes[axis].clone();
            for (int i = 0; i < adjusted[axis].length; i++) {
                adjusted[axis][i] = anchor + (axes[axis][i] - anchor) * layers / 8;
            }
            return new Grid(cells, adjusted);
        }
    }
}
