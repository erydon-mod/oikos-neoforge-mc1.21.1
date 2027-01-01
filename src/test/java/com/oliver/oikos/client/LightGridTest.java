package com.oliver.oikos.client;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LightGridTest {
    private static final BlockPos CORNER = new BlockPos(29_000_003, -64, -29_000_007);

    private static PictureLighting.Lamp lamp(int i, AABB localBounds) {
        Vec3 origin = Vec3.atLowerCornerOf(CORNER).add(1.0625, 20.375, 79.96875);
        Matrix4f data = new Matrix4f(101, 102, 103, i + .25f,
                4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15);
        return new PictureLighting.Lamp(BlockPos.containing(origin), origin, data,
                new Vector4f(-1, -2, -3, -4), localBounds.move(CORNER), new Vector4f(16, 17, 18, 19), new float[0]);
    }

    private static int header(int x, int y, int z) {
        return (x + 32 * y + 1024 * z) * 4;
    }

    @Test
    void noCountCapOrLostPrecisionWhenOverlappingLightsCrossTextureRows() {
        var grid = new LightGrid();
        for (int count : new int[]{64, 259, 1025}) {
            var lamps = new ArrayList<PictureLighting.Lamp>();
            for (int i = 0; i < count; i++) lamps.add(lamp(i, new AABB(0, 19, 78, 3, 21, 82)));
            grid.pack(lamps, CORNER);
            FloatBuffer pixels = grid.pixels();
            assertTrue(pixels.isDirect());
            assertEquals(ByteOrder.nativeOrder(), pixels.order());
            assertEquals(1024, LightGrid.WIDTH);
            assertEquals(4 * 1024 * grid.height(), pixels.remaining());
            assertTrue(grid.height() > 32);

            // Four cells share the records, even when a list spans multiple rows.
            int address = -1;
            for (int x = 0; x < 2; x++) for (int y = 7; y <= 8; y++) {
                int h = header(x, y, 31);
                int list = (int) pixels.get(h) * 4;
                assertTrue(list >= 4 * 32 * 32 * 32);
                assertEquals(count, pixels.get(h + 1));
                assertEquals(0, pixels.get(h + 2));
                assertEquals(0, pixels.get(h + 3));
                if (address < 0) address = (int) pixels.get(list);
                for (int i = 0; i < count; i++) {
                    int lamp = (int) pixels.get(list + i);
                    assertEquals(address + i * 6, lamp);
                    int offset = lamp * 4;
                    assertEquals(1.0625f, pixels.get(offset));
                    assertEquals(20.375f, pixels.get(offset + 1));
                    assertEquals(79.96875f, pixels.get(offset + 2));
                    assertEquals(i + .25f, pixels.get(offset + 3));
                    for (int j = 0; j < 4; j++) assertEquals(-1 - j, pixels.get(offset + 4 + j));
                    for (int j = 4; j < 20; j++) assertEquals(j, pixels.get(offset + 4 + j));
                }
                for (int i = count; i % 4 != 0; i++) assertEquals(0, pixels.get(list + i));
            }
            assertEquals(0, pixels.get(header(2, 7, 31) + 1));
            assertEquals(0, pixels.get(header(0, 7, 30) + 1));
        }
    }

    @Test
    void clippedBoundsUseTheSameMarginOnAllSixFacesAndSkipDisjointLights() {
        var grid = new LightGrid();
        var bounds = List.of(new AABB(-1, -2, -3, .1, .2, .3),
                new AABB(2.506, 5.006, 7.506, 4.994, 7.494, 9.994),
                new AABB(2.52, 5.02, 7.52, 4.98, 7.48, 9.98),
                new AABB(80.02, 0, 0, 82, 2, 2),
                new AABB(79.4, 79.1, 79.95, 81, 83, 85));
        var lamps = new ArrayList<PictureLighting.Lamp>();
        for (int i = 0; i < bounds.size(); i++) lamps.add(lamp(i, bounds.get(i)));
        grid.pack(lamps, CORNER);
        var pixels = grid.pixels();
        for (int z = 0; z < 32; z++) for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            int h = header(x, y, z);
            int list = (int) pixels.get(h) * 4;
            var cell = new AABB(x*2.5, y*2.5, z*2.5, (x+1)*2.5, (y+1)*2.5, (z+1)*2.5).inflate(.01);
            int expected = 0;
            for (int i = 0; i < bounds.size(); i++) {
                if (!cell.intersects(bounds.get(i))) continue;
                int address = (int) pixels.get(list + expected++);
                assertEquals(i + .25f, pixels.get(4 * address + 3));
            }
            assertEquals(expected, pixels.get(h + 1));
            if (expected == 0) assertEquals(0, list);
        }
    }

    @Test
    void extraShadowBoxesNeverOverwriteTheNextLampOrTheCellIndex() {
        var grid = new LightGrid();
        var a = lamp(1, new AABB(0, 0, 0, 1, 1, 1));
        var b = lamp(3, a.bounds().move(-CORNER.getX(), -CORNER.getY(), -CORNER.getZ()));
        float[] tail = new float[24];
        for (int n = 0; n < tail.length; n++) tail[n] = 70 + n;
        var crowded = new PictureLighting.Lamp(a.pos(), a.origin(), a.data(), a.cone(), a.bounds(), a.optics(), tail);
        grid.pack(List.of(crowded, b), CORNER);
        var pixels = grid.pixels();
        int list = (int) pixels.get(0)*4;
        int address = (int) pixels.get(list);
        assertEquals(2, pixels.get(1));
        assertEquals(1.25f + 32, pixels.get(4*address + 3));
        for (int n = 0; n < tail.length; n++) assertEquals(tail[n], pixels.get(4*address + 24 + n));
        int next = (int) pixels.get(list + 1);
        assertEquals(address + 12, next);
        assertEquals(3.25f, pixels.get(4*next + 3));
        assertEquals((next + 6)*4, list);
    }

    @Test
    void repackingReusesStorageAndClearsOldHeadersAndPadding() {
        var grid = new LightGrid();
        var a = lamp(5, new AABB(1, 1, 1, 5, 5, 5));
        var b = lamp(9, new AABB(74, 71, 1, 74.5, 72, 2));
        grid.pack(List.of(a, a, a, a, b), CORNER);
        var pixels = grid.pixels();
        grid.pack(List.of(b), CORNER);
        assertSame(pixels, grid.pixels());
        assertEquals(0, pixels.get(header(0, 0, 0) + 1));
        int h = header(29, 28, 0);
        assertEquals(1, pixels.get(h + 1));
        int list = (int) pixels.get(h) * 4;
        for (int i = 1; i < 4; i++) assertEquals(0, pixels.get(list + i));

        grid.pack(List.of(), CORNER);
        assertSame(pixels, grid.pixels());
        assertEquals(32, grid.height());
        assertEquals(4 * 32 * 32 * 32, pixels.limit());
        for (int i = 0; i < pixels.limit(); i++) assertEquals(0, pixels.get(i));
        grid.pack(List.of(a), CORNER);
        assertSame(pixels, grid.pixels());
        assertEquals(1, pixels.get(header(0, 0, 0) + 1));
    }
}
