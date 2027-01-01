package com.oliver.oikos.client;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import org.lwjgl.BufferUtils;

import java.nio.FloatBuffer;
import java.util.List;

/**
 * One RGBA32F texture: cell headers, lamp records, then groups of four lamp addresses.
 * All shader addresses count texels, while the CPU write cursors count float components.
 * Reused by the client thread whenever the visible lighting changes.
 */
final class LightGrid {
    static final int WIDTH = 1024;
    private static final int SIDE = 32;
    private static final int CELLS = SIDE * SIDE * SIDE;
    private static final double SIZE = 2.5, MARGIN = .01;
    private static final float[] ZERO = new float[WIDTH * 4];

    // During counting each entry holds a lamp count. During writing it points
    // to the next free component in that cell's list.
    private final int[] cursor = new int[CELLS];
    private final int[] touched = new int[CELLS];
    private int used;
    private int height = CELLS / WIDTH;
    private FloatBuffer pixels = BufferUtils.createFloatBuffer(CELLS * 4);

    int height() {
        return height;
    }

    FloatBuffer pixels() {
        return pixels.rewind();
    }

    void pack(List<PictureLighting.Lamp> lamps, BlockPos corner) {
        pack(lamps, corner, Integer.MAX_VALUE);
    }

    void pack(List<PictureLighting.Lamp> lamps, BlockPos corner, int maxRows) {
        // Empty cells stay zero across updates. Only clear headers used last time.
        pixels.clear();
        for (int i = 0; i < used; i++) {
            int cell = touched[i];
            cursor[cell] = 0;
            pixels.put(cell * 4, 0).put(cell * 4 + 1, 0);
        }
        used = 0;

        long indexedSize = CELLS, plainSize = CELLS;
        for (var lamp : lamps) {
            if (!assign(lamp, corner, 0)) continue;
            indexedSize += lamp.texels();
            plainSize += lamp.strip() ? 1 : 6 + lamp.extra().length / 4;
        }
        long references = 0, expanded = 0;
        for (int i = 0; i < used; i++) {
            int count = cursor[touched[i]];
            references += (count + 3L) / 4;
            expanded += count * 5L;
        }
        // RGBA32F addresses remain exact for the first 2^24 texels.
        // Fall back to the complete original lists if indexing would
        // exceed that range or the driver's maximum texture height.
        long capacity = Math.min(1L << 24, (long) WIDTH * maxRows);
        boolean indexed = indexedSize + references <= capacity;
        if (!indexed && plainSize + references > capacity) {
            height = 0;
            return;
        }
        int lists = (int) (indexed ? indexedSize : plainSize);
        int end = lists + (int) references;
        boolean fast = indexed && end + expanded <= capacity;
        int firstPair = end;
        if (fast) end += (int) expanded;
        height = (end + WIDTH - 1) / WIDTH;
        int floats = height * WIDTH * 4;
        if (pixels.capacity() < floats) {
            pixels = BufferUtils.createFloatBuffer(Math.max(floats, pixels.capacity() + pixels.capacity() / 2));
        }
        pixels.limit(floats);
        pixels.put(end * 4, ZERO, 0, floats - end * 4);

        int start = lists;
        for (int i = 0; i < used; i++) {
            int cell = touched[i], count = cursor[cell];
            pixels.put(cell * 4, start).put(cell * 4 + 1, count).put(cell * 4 + 2, 0);
            cursor[cell] = start * 4;
            start += (count + 3) / 4;
            int padding = start * 4 - count - cursor[cell];
            if (padding != 0) pixels.put(start * 4 - padding, ZERO, 0, padding);
        }

        int address = CELLS;
        for (var lamp : lamps) {
            if (!assign(lamp, corner, address)) continue;
            var origin = lamp.origin();
            var index = indexed ? lamp.index() : null;
            int p = address * 4;
            // Negative tags -1..-4 belong to wine strips. Larger negative
            // values select a spatial index, keeping the exact facing tag.
            float tag = lamp.data().m03() + 16 * (lamp.extra().length / 12);
            // Subtract before narrowing to float, even near the world border.
            pixels.put(p, (float) (origin.x - corner.getX()))
                    .put(p + 1, (float) (origin.y - corner.getY()))
                    .put(p + 2, (float) (origin.z - corner.getZ()))
                    .put(p + 3, index != null ? -tag : tag);
            // A rack's one texel gives the strip position and its facing.
            if (lamp.strip()) {
                address++;
                continue;
            }
            // JOML writes column-major. Replace column zero with the cone,
            // leaving the three packed occlusion columns in their own texels.
            lamp.data().get(p + 4, pixels);
            lamp.cone().get(p + 4, pixels);
            // Indexed candles no longer need inline shadow boxes. Reuse
            // two of those texels for the proven clear region.
            if (index != null && index.clear() != null) pixels.put(p + 8, index.clear());
            lamp.optics().get(p + 20, pixels);
            float[] tail = index == null ? lamp.extra() : index.table();
            if (tail.length != 0) pixels.put(p + 24, tail);
            address += 6 + tail.length / 4;
        }
        if (fast) packPairs(firstPair * 4);
    }

    // In a cell containing wall candles, keep short, contiguous records
    // in the original lamp order. Other lamps retain their usual address.
    // This avoids a dependent texture read for each candle on every pixel.
    private void packPairs(int p) {
        for (int i = 0; i < used; i++) {
            int cell = touched[i] * 4, first = p;
            int list = 4 * (int) pixels.get(cell), count = (int) pixels.get(cell + 1);
            for (int j = 0; j < count; j++, p += 20) {
                int address = (int) pixels.get(list + j), a = 4 * address;
                float tag = -pixels.get(a + 3);
                if (tag <= 4 || tag % 16 >= 9 || pixels.get(a + 7) >= 0) {
                    pixels.put(p + 3, -address);
                    continue;
                }
                pixels.put(cell + 2, first / 4);
                int facing = ((int) tag - 1) & 3;
                pixels.put(p, pixels.get(a)).put(p + 1, pixels.get(a + 1))
                        .put(p + 2, pixels.get(a + 2)).put(p + 3, address + 6);
                // Store the throw on the nonzero component of the cardinal direction.
                float reach = pixels.get(a + 5);
                pixels.put(p + 4, facing == 1 ? -reach : facing == 3 ? reach : 0)
                        .put(p + 5, facing == 0 ? reach : facing == 2 ? -reach : 0)
                        .put(p + 6, 2 * (tag % 1)).put(p + 7, pixels.get(a + 4));
                for (int k = 0; k < 8; k++) pixels.put(p + 8 + k, pixels.get(a + 8 + k));
                pixels.put(p + 11, pixels.get(a + 6)).put(p + 15, -pixels.get(a + 7));
                for (int k = 0; k < 4; k++) pixels.put(p + 16 + k, pixels.get(a + 20 + k));
            }
        }
    }

    // The two passes use identical clipped ranges. A zero address counts
    // references; a real lamp address fills the space reserved for them.
    private boolean assign(PictureLighting.Lamp lamp, BlockPos corner, int address) {
        AABB bounds = lamp.bounds();
        int x0 = low(bounds.minX - corner.getX()), x1 = high(bounds.maxX - corner.getX());
        int y0 = low(bounds.minY - corner.getY()), y1 = high(bounds.maxY - corner.getY());
        int z0 = low(bounds.minZ - corner.getZ()), z1 = high(bounds.maxZ - corner.getZ());
        if (x0 > x1 || y0 > y1 || z0 > z1) return false;
        // Find the candle sphere's X interval once per row so empty
        // corners cost no shader reads.
        boolean radial = lamp.cone().w < 0 && lamp.cone().y > 0;
        var cover = lamp.index() == null ? null : lamp.index().coverage();
        double radius = lamp.cone().y + MARGIN;
        double ox = lamp.origin().x - corner.getX();
        double oy = lamp.origin().y - corner.getY();
        double oz = lamp.origin().z - corner.getZ();
        boolean assigned = false;
        for (int z = z0; z <= z1; z++) {
            double dz = radial ? cellDistance(oz, z) : 0;
            for (int y = y0; y <= y1; y++) {
                int row = SIDE * (y + SIDE * z);
                int first = x0, last = x1;
                if (radial) {
                    double dy = cellDistance(oy, y);
                    double width2 = radius * radius - dz * dz - dy * dy;
                    if (width2 <= 0) continue;
                    double width = Math.sqrt(width2);
                    first = Math.max(first, low(ox - width));
                    last = Math.min(last, high(ox + width));
                    if (first > last) continue;
                }
                for (int x = first; x <= last; x++) {
                    // Keep every uncertain cell. Only a solid plane across
                    // every possible ray can hide an entire floor below.
                    if (cover != null && cover.covered(x * SIZE - ox, (y + 1) * SIZE - oy, z * SIZE - oz, SIZE)) continue;
                    assigned = true;
                    int c = row + x;
                    if (address == 0) {
                        if (cursor[c]++ == 0) touched[used++] = c;
                    } else {
                        pixels.put(cursor[c]++, address);
                    }
                }
            }
        }
        return assigned;
    }

    private static double cellDistance(double origin, int cell) {
        return Math.max(0, Math.abs(origin - (cell + .5) * SIZE) - .5 * SIZE);
    }

    private static int low(double coordinate) {
        return Math.max(0, (int) Math.floor((coordinate - MARGIN) / SIZE));
    }

    private static int high(double coordinate) {
        return Math.min(SIDE - 1, (int) Math.floor((coordinate + MARGIN) / SIZE));
    }
}
