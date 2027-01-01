package com.oliver.oikos.client;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class ShadowIndexTest {
    @Test
    void everyRayKeepsTheBlockerItCrossesIncludingTiltedBlindsAndBoundaryCells() {
        for (int mode = 0; mode < 3; mode++) {
            // Candle wheel, twin pendant rails and a translucent diffuser.
            var cone = new Vector4f(.9975f, 8, .7f, mode == 0 ? -1 : 1);
            var optics = switch (mode) {
                case 0 -> new Vector4f(.25f);
                case 1 -> new Vector4f(.65f, 0, 0, .1875f);
                default -> new Vector4f(0, 2.3f, .85f, -.125f);
            };
            var data = new Matrix4f().zero().m03(9.5f);
            int size = 253;
            float[] tail = new float[((size-1) / 4) * 12];
            int[] cells = new int[size];
            float[][] boxes = new float[size][3];
            var random = new Random(179);
            for (int i = 0; i < size; i++) {
                double t = random.nextDouble();
                for (int axis = 0; axis < 3; axis++) {
                    double receiver = switch (i % 8) {
                        case 0 -> random.nextInt(9) * 2 - 8;
                        case 1 -> random.nextBoolean() ? -8 : 8;
                        default -> random.nextDouble() * 16 - 8;
                    };
                    cells[i] |= Math.min(7, (int) ((receiver + 8) * .5)) << (3 * axis);
                    double reach = axis == 1 ? (mode == 2 ? .125 : 0)
                            : mode == 0 ? cone.x : mode == 1 ? .8375 : 0;
                    double start = random.nextBoolean() ? reach : -reach;
                    double hit = start + t * (receiver - start);
                    float value = PictureLighting.pack(Math.max(-8, hit - .004), Math.min(8, hit + .004));
                    if (axis == 0 && i % 4 == 2) value = -value;
                    boxes[i][axis] = value;
                    if (i < 4) data.set(axis + 1, i, value);
                    else tail[(i / 4 - 1) * 12 + axis * 4 + i % 4] = value;
                }
            }
            float[] index = ShadowIndex.build(data, cone, optics, tail).table();
            assertNotNull(index);
            for (int i = 0; i < size; i++) {
                assertTrue(contains(index, cells[i], boxes[i]), "Lost blocker " + i + " in aperture mode " + mode);
            }
        }
    }

    @Test
    void wallCandleIndexFollowsTheActualSidewaysShiftThroughAllFourOrientations() {
        var random = new Random(5873);
        for (int facing = 0; facing < 4; facing++) {
            int fx = facing == 1 ? -1 : facing == 3 ? 1 : 0;
            int fz = facing == 0 ? 1 : facing == 2 ? -1 : 0;
            for (float arm : new float[]{11f / 64, 22f / 64}) {
                var cone = new Vector4f(arm, 8, .21f, -.7f);
                var data = new Matrix4f().zero().m03(5.25f + facing);
                int n = 96;
                float[] tail = new float[(n / 4 - 1) * 12];
                int[] cells = new int[n];
                float[][] boxes = new float[n][3];
                for (int i = 0; i < n; i++) {
                    // Include an exact cell edge, points barely inside the
                    // mounting wall, and the largest possible side shift.
                    double side = i == 0 ? Math.sqrt(arm * arm + cone.z) : random.nextInt(11) - 5;
                    double depth = i == 0 ? 0 : i % 7 == 0 ? -.5009 : random.nextDouble() * 4;
                    double dy = i == 0 ? 0 : random.nextDouble() * 8 - 4;
                    double shift = 2 * arm * arm * side / (depth * depth + side * side + dy * dy + arm * arm + cone.z);
                    double[] point = {fx * depth + fz * side, dy, fz * depth - fx * side};
                    double[] source = {fz * shift, 0, -fx * shift};
                    double t = .02 + random.nextDouble() * .85;
                    for (int axis = 0; axis < 3; axis++) {
                        int tile = 8 + (int) Math.floor(point[axis]);
                        cells[i] |= tile << (4 * axis);
                        double hit = source[axis] + (point[axis] - source[axis]) * t;
                        float packed = PictureLighting.pack(hit - .004, hit + .004);
                        if (axis == 0 && i % 3 == 2) packed = -packed;
                        boxes[i][axis] = packed;
                        if (i < 4) data.set(axis + 1, i, packed);
                        else tail[(i / 4 - 1) * 12 + 4 * axis + i % 4] = packed;
                    }
                }
                var index = ShadowIndex.build(data, cone, new Vector4f(.25f), tail);
                assertNotNull(index);
                for (int i = 0; i < n; i++) assertTrue(contains(index.table(), cells[i], boxes[i]));
            }
        }
    }

    private static boolean contains(float[] table, int cell, float[] expected) {
        int start = (int) table[cell * 2] * 4;
        int count = (int) table[cell * 2 + 1];
        for (int batch = 0; batch < count; batch++) for (int lane = 0; lane < 4; lane++) {
            int p = start + batch * 12 + lane;
            if (table[p] == expected[0] && table[p + 4] == expected[1] && table[p + 8] == expected[2]) return true;
        }
        return false;
    }

    @Test
    void aSolidDeckCanHideTheFloorBelowButNotAnOpeningOrTheReceivingFace() {
        float width = PictureLighting.pack(-3.5, 3.5);
        float drop = PictureLighting.pack(-2, -1);
        float[] solid = {width, 0, 0, 0, drop, 0, 0, 0, width, 0, 0, 0};
        var full = ShadowIndex.Coverage.build(solid, 1, 9, .65, .1);
        assertTrue(full.covered(-1, -1.5, -1, 2.5));
        assertFalse(full.covered(-1, -1, -1, 2.5), "Keep contact lighting on top of the deck");
        assertFalse(full.covered(-1, -.25, -1, 2.5), "A cell straddling the deck still receives light");
        assertTrue(full.covered(3, 0, 3, 2.5), "Beyond the shader's horizontal cutoff");
        solid[0] = -width;
        assertFalse(ShadowIndex.Coverage.build(solid, 1, 9, 0, 0).covered(-1, -1.5, -1, 2.5),
                "Tilted blinds have gaps");
        solid[0] = PictureLighting.pack(-1, 1);
        var narrow = ShadowIndex.Coverage.build(solid, 1, 9, .65, .1);
        assertFalse(narrow.covered(-1, -1.5, -1, 2.5), "The ray from an outer bulb could miss");
        assertTrue(narrow.covered(-1, -6, -1, 2.5), "Far enough away the entire beam passes through the deck");
    }

    @Test
    void candleShortcutStopsAtEveryWallFloorAndBlindAndKeepsContactLight() {
        float[] boxes = new float[24];
        for (int i = 0; i < 6; i++) {
            int lane = 12 * (i / 4) + i % 4;
            for (int axis = 0; axis < 3; axis++) {
                float value = axis != i % 3 ? PictureLighting.pack(-5, 5)
                        : i < 3 ? PictureLighting.pack(-3, -2) : PictureLighting.pack(2, 3);
                boxes[lane + 4 * axis] = i == 5 && axis == 0 ? -value : value;
            }
        }
        var clear = ShadowIndex.clearRegion(boxes, 6, 9, .5);
        for (int axis = 0; axis < 3; axis++) {
            assertTrue(clear[axis] <= -2 && clear[axis] > -2.0043);
            assertTrue(clear[4 + axis] >= 2 && clear[4 + axis] < 2.0043);
        }
        // A wheel can shift toward a nearby panel, so an overlap
        // disables this shortcut. A wall pair shifts sideways only.
        boxes[0] = PictureLighting.pack(-.3, -.2);
        var wheel = ShadowIndex.clearRegion(boxes, 6, 9, .5);
        assertTrue(wheel[0] > wheel[4]);
        var pair = ShadowIndex.clearRegion(boxes, 6, 8.25f, .5);
        assertTrue(pair[0] < 0 && pair[0] > -.21);
        assertTrue(pair[4] >= 2);
        var rotated = ShadowIndex.clearRegion(boxes, 6, 5.25f, .5);
        assertTrue(rotated[0] > rotated[4]);
    }

    @Test
    void cameraTranslationReusesShadowListsAndOnlyReanchorsAfterThreeBlocks() {
        var pos = new BlockPos(4936, 68, 3637);
        var origin = Vec3.atLowerCornerOf(pos).add(.3125, .90625, .5);
        var cone = new Vector4f(.34375f, 8, .21f, -.75f);
        var data = new Matrix4f().zero().m03(8.25f);
        float[] tail = new float[12 * 8];
        for (int i = 0; i < 108; i++) {
            float value = PictureLighting.pack(1 + .02 * i, 1.01 + .02 * i);
            if (i < 12) data.set(1 + i / 4, i % 4, value);
            else tail[i - 12] = value;
        }
        var lamp = new PictureLighting.Lamp(pos, origin, data, cone, new AABB(pos).inflate(8), new Vector4f(.25f), tail);
        var table = lamp.index().table();
        var grid = new LightGrid();
        BlockPos anchor = null;
        int uploads = 0;
        for (int i = 0; i <= 192; i++) {
            var eye = Vec3.atLowerCornerOf(pos).add(0, 0, i / 16.0);
            if (!PictureLighting.moved(anchor, eye)) continue;
            anchor = BlockPos.containing(eye);
            var corner = anchor.offset(-40, -40, -40);
            grid.pack(List.of(lamp), corner);
            uploads++;
            assertSame(table, lamp.index().table());
            var pixels = grid.pixels();
            int z = (int) Math.floor((origin.z - corner.getZ()) / 2.5);
            int header = 4 * (16 + 32 * 16 + 1024 * z);
            int direct = 4 * (int) pixels.get(header + 2);
            assertTrue(direct > 0);
            assertEquals((float) (origin.z - corner.getZ()), pixels.get(direct + 2));
            int address = (int) pixels.get(4 * (int) pixels.get(header));
            assertEquals(address + 6, pixels.get(direct + 3));
            assertEquals(cone.y, pixels.get(direct + 4));
            assertEquals(0f, pixels.get(direct + 5));
            for (int k = 0; k < table.length; k++) assertEquals(table[k], pixels.get(4 * (address + 6) + k));
        }
        assertEquals(4, uploads, "Initial upload and three reanchors over twelve blocks");
    }

    @Test
    void aBlockerRepeatedInEveryCellCannotCreateAnUnboundedIndex() {
        // One hundred boxes overlapping the aperture would be repeated
        // 512 times. The full list already fits in 300 floats.
        var data = new Matrix4f().zero().m03(9);
        float value = PictureLighting.pack(-.5, .5);
        for (int i = 0; i < 12; i++) data.set(1 + i / 4, i % 4, value);
        float[] extra = new float[12 * 24];
        java.util.Arrays.fill(extra, value);
        assertNull(ShadowIndex.build(data, new Vector4f(.2f, 8, .2f, -1), new Vector4f(.25f), extra));
    }

    @Test
    void aSmallTextureKeepsEveryPackedBoxAndTheFollowingWineStrip() {
        var pos = new BlockPos(41, 41, 41);
        var origin = Vec3.atLowerCornerOf(pos);
        var bounds = new AABB(pos);
        var data = new Matrix4f().zero().m03(6.25f);
        float[] extra = new float[60];
        for (int i = 0; i < 72; i++) {
            float value = PictureLighting.pack(2 + i / 64d, 4 + i / 64d);
            if (i == 12) value = -value; // Preserve a tilted blind.
            if (i < 12) data.set(1 + i / 4, i % 4, value);
            else extra[i - 12] = value;
        }
        var lamp = new PictureLighting.Lamp(pos, origin, data, new Vector4f(.17f, 8, .2f, -.6f),
                bounds, new Vector4f(.25f), extra);
        var strip = new PictureLighting.Lamp(pos, origin, new Matrix4f().zero().m03(-3),
                new Vector4f(), bounds, new Vector4f(), new float[0]);
        assertNotNull(lamp.index());
        var lamps = List.of(lamp, lamp, lamp, lamp, strip);
        var grid = new LightGrid();
        grid.pack(lamps, BlockPos.ZERO, 33);
        assertEquals(33, grid.height());
        var pixels = grid.pixels();
        int header = 4 * (16 + 32 * 16 + 1024 * 16);
        int list = 4 * (int) pixels.get(header);
        assertEquals(5, pixels.get(header + 1));
        for (int i = 0; i < 4; i++) {
            int at = 4 * (int) pixels.get(list + i);
            assertEquals(6.25f + 5 * 16, pixels.get(at + 3));
            for (int j = 0; j < 12; j++) assertEquals(data.get(1 + j / 4, j % 4), pixels.get(at + 8 + j));
            for (int j = 0; j < extra.length; j++) assertEquals(extra[j], pixels.get(at + 24 + j));
        }
        assertEquals(-3, pixels.get(4 * (int) pixels.get(list + 4) + 3));
        grid.pack(lamps, BlockPos.ZERO, 32);
        assertEquals(0, grid.height(), "Never upload a stale or partial texture");
        grid.pack(lamps, BlockPos.ZERO);
        assertTrue(grid.height() > 33);
        pixels = grid.pixels();
        assertEquals(5, pixels.get(header + 1));
        assertEquals(-86.25f, pixels.get(4 * (int) pixels.get(4 * (int) pixels.get(header)) + 3));
    }

    @Test
    void denseRoomSkipsRemoteBoxesAndKeepsTheNextLampAddressAndFacing() {
        var data = new Matrix4f().zero().m03(5.25f);
        var cone = new Vector4f(.17f, 8, .2f, -.6f);
        var optics = new Vector4f(.25f);
        var pos = new BlockPos(40,40,40);
        var origin = Vec3.atLowerCornerOf(pos);
        var bounds = new AABB(pos).inflate(.2);
        float[] tail = new float[12 * 24];
        for (int i = 0; i < 100; i++) {
            float value = PictureLighting.pack(1 + .03 * i, 1.01 + .03 * i);
            for (int axis = 0; axis < 3; axis++) {
                if (i < 4) data.set(1 + axis, i, value);
                else tail[(i / 4 - 1)*12 + axis*4 + i%4] = value;
            }
        }
        var dense = new PictureLighting.Lamp(pos, origin, data, cone, bounds, optics, tail);
        var sparse = new PictureLighting.Lamp(pos, origin, data, cone, bounds, optics, new float[0]);
        assertNull(sparse.index());
        assertNotNull(dense.index());
        assertEquals(0, dense.index().table()[1], "Opposite corner has no blockers");
        int diagonal = 2 * (12 + 16 * 12 + 256 * 12);
        assertEquals(25, dense.index().table()[diagonal + 1], "Reachable diagonal rays keep every blocker");
        assertEquals(0, dense.index().table()[8191], "The far corner is outside the light sphere");
        var grid = new LightGrid();
        grid.pack(List.of(dense, sparse), BlockPos.ZERO);
        var pixels = grid.pixels();
        int list = 4 * (int) pixels.get(4 * (16 + 32 * 16 + 1024 * 16));
        int first = (int) pixels.get(list), next = (int) pixels.get(list + 1);
        assertEquals(-(5.25f + 16 * 24), pixels.get(first * 4 + 3));
        for (int i = 0; i < 8; i++) assertEquals(dense.index().clear()[i], pixels.get(first * 4 + 8 + i));
        assertEquals(data.m10(), pixels.get(next * 4 + 8), "Sparse lights keep inline boxes");
        assertEquals(first + 6 + dense.index().table().length / 4, next);
        assertEquals(5.25f, pixels.get(next * 4 + 3));
        assertEquals(25, pixels.get(first * 4 + 24 + diagonal + 1));
        int direct = 4 * (int) pixels.get(4 * (16 + 32 * 16 + 1024 * 16) + 2);
        assertTrue(direct > 0);
        assertEquals(first + 6, pixels.get(direct + 3));
        assertEquals(-next, pixels.get(direct + 20 + 3));
        assertEquals(.17f, pixels.get(direct + 7));
    }
}
