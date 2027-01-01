package com.oliver.oikos.client;

import com.oliver.oikos.LightFixture;
import com.oliver.oikos.Oikos;
import com.oliver.oikos.SofaBlock;
import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.oliver.oikos.client.PictureLightingTest.shadowMax;
import static com.oliver.oikos.client.PictureLightingTest.shadowMin;
import static org.junit.jupiter.api.Assertions.*;

class SofaShadowsTest {
    @BeforeAll static void prepare() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (!BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(ResourceLocation.fromNamespaceAndPath("oikos", "furniture"))) new Oikos().onInitialize();
        assertEquals(9, Oikos.SOFAS.size());
    }

    @Test void clothReceivesLightButTheDeckBackArmsAndFeetStopIt() {
        for (var sofa : Oikos.SOFAS) for (var front : Direction.Plane.HORIZONTAL) {
            var state = sofa.defaultBlockState().setValue(SofaBlock.FACING, front);
            boolean modern = sofa.style().equals("modern");
            boolean gothic = sofa.style().equals("gothic");
            for (int n = 1; n <= 4; n++) for (int i = 0; i < n; i++) {
                var room = new RailingSectionsTest.Scene();
                for (int j = 0; j < n; j++) {
                    room.cells.put(BlockPos.ZERO.relative(front.getCounterClockWise(), j - i), state);
                }
                var light = packed(room, front);
                for (int x : new int[]{27, 32, 37}) {
                    assertFalse(light.blocked(x, 160, 26, x, gothic ? 34 : 29, 26), "above cushion");
                    assertFalse(light.blocked(x, 160, -32, x, 43, 42), "front of backrest");
                    assertTrue(light.blocked(x, 160, 26, x, 0, 26), "through seat");
                    assertTrue(light.blocked(x, 40, 0, x, 40, 70), "through back");
                }
                assertFalse(light.blocked(24, 5, -6, 24, 5, 70), "below seat");
                int foot = modern ? 8 : 10;
                if (i == 0) assertTrue(light.blocked(foot, 5, 0, foot, 5, 26), "front foot");
                if (i < n - 1) {
                    assertTrue(light.blocked(64, 160, 25, 64, 0, 25), "joined deck");
                    assertTrue(light.blocked(64, 40, 0, 64, 40, 70), "joined back");
                }
                int arm = modern ? 4 : 10;
                assertEquals(i == 0, light.blocked(arm, 120, 22, arm, 37, 22), "left arm");
                assertEquals(i == n - 1, light.blocked(64 - arm, 120, 22, 64 - arm, 37, 22), "right arm");
                if (gothic) assertTrue(light.blocked(32, 70, 20, 32, 70, 65), "upper back");
            }
        }
    }

    @Test void aThirdSeatMovesTheCrestAndRemovalRestoresThePair() {
        var state = gothic();
        var room = new RailingSectionsTest.Scene();
        room.cells.put(BlockPos.ZERO, state);
        room.cells.put(BlockPos.ZERO.west(), state);
        var pair = packed(room, Direction.NORTH);
        assertTrue(pair.blocked(64, 91, 45, 64, 91, 65));
        assertFalse(pair.blocked(32, 91, 45, 32, 91, 65));
        room.cells.put(BlockPos.ZERO.west(2), state);
        var longer = packed(room, Direction.NORTH);
        assertFalse(longer.blocked(64, 91, 45, 64, 91, 65));
        assertTrue(longer.blocked(96, 91, 45, 96, 91, 65));
        room.cells.remove(BlockPos.ZERO.west(2));
        assertEquals(pair, packed(room, Direction.NORTH));
    }

    @Test void editsReachTheSecondSeatAndItsCrestEvenWhenTheLampMissesTheEditedCell() {
        var state = gothic();
        var edit = BlockPos.ZERO;
        var before = SofaShadows.affected(edit, state);
        var after = SofaShadows.affected(edit, state.setValue(SofaBlock.FACING, Direction.EAST));
        var target = new AABB(-2, 1.51, 0, -1, 2, 1);
        var lamp = new PictureLighting.Lamp(edit.above(8), Vec3.ZERO, new Matrix4f(), new Vector4f(),
                target, new Vector4f(), new float[0]);
        assertFalse(lamp.affectedBy(edit));
        assertTrue(lamp.affectedBy(edit, before, null));
        assertTrue(lamp.affectedBy(edit, null, before));
        assertTrue(lamp.affectedBy(edit, before, after));
        assertFalse(lamp.affectedBy(edit, after, null));
        assertFalse(before.intersects(target.move(-1, 0, 0)));
        assertFalse(before.intersects(target.move(0, 0, -1)));
        assertFalse(before.intersects(target.move(0, .1, 0)));
    }

    @Test void theLowestSliceOfACandleBeamCanHitTheLeafAboveTheOwnersCell() {
        var room = new RailingSectionsTest.Scene();
        room.cells.put(BlockPos.ZERO, gothic());
        var light = LightFixture.GOTHIC_DESK;
        var origin = new Vec3(.5, 1.51 + light.reach, 54.5 / 64);
        var shadows = PictureLighting.volume(room, origin, Direction.NORTH, light);
        assertTrue(shadows.m10() > 0);
        assertEquals(1.51, origin.y + shadowMin(shadows.m20()), 1d / 256);
        assertEquals(97.5 / 64, origin.y + shadowMax(shadows.m20()), 1d / 256);
        assertEquals(0, shadows.m11(), "air around the crest stays clear");
    }

    @Test void ceilingDiffuserCannotProjectTheOpenCrestAsABarAcrossTheCushion() {
        var room = new RailingSectionsTest.Scene();
        var state = gothic().setValue(SofaBlock.FACING, Direction.SOUTH);
        room.cells.put(BlockPos.ZERO, state);
        room.cells.put(BlockPos.ZERO.east(), state);
        // The emitter is 2.5 blocks across and 1.5 behind the left seat origin.
        // The packed boxes are relative to the emitter, as in the shader.
        var source = new Vec3(2.5, 4.06328125, -1.5);
        var fixture = LightFixture.MODERN_FLUSH;
        var beam = PictureLighting.bounds(source, Direction.SOUTH, fixture);
        var packed = unpack(PictureLighting.shadows(room, source, Direction.SOUTH, fixture, beam, .5),
                Direction.SOUTH);
        for (int y = 81; y <= 97; ++y) {
            var leaf = new Vec3(1, y / 64d, 1 - 54.5 / 64);
            var cushion = source.add(leaf.subtract(source).scale(
                    (source.y - 34.96 / 64) / (source.y - leaf.y)));
            assertTrue(packed.boxes.stream().noneMatch(b -> b.clip(Vec3.ZERO, cushion.subtract(source)).isPresent()),
                    "diffuser remains visible around the leaf at " + y);
        }
        // The carved rail and the back beneath it still stop the same rays.
        var rail = new Vec3(1, 78 / 64d, 1 - 55d / 64);
        assertTrue(packed.boxes.stream().anyMatch(b -> b.clip(Vec3.ZERO, rail.subtract(source)).isPresent()));
        var clearThroughSeat = new Vec3(.55, 0, .7);
        assertTrue(packed.boxes.stream().anyMatch(b -> b.clip(Vec3.ZERO, clearThroughSeat.subtract(source)).isPresent()));
    }

    private static BlockState gothic() {
        return Oikos.SOFAS.stream().filter(sofa -> sofa.style().equals("gothic")).findFirst()
                .orElseThrow().defaultBlockState().setValue(SofaBlock.FACING, Direction.NORTH);
    }

    private record Packed(Direction front, List<AABB> boxes) {
        boolean blocked(int a, int b, int c, int x, int y, int z) {
            var from = point(a, b, c);
            var to = point(x, y, z);
            return boxes.stream().anyMatch(box -> box.clip(from, to).isPresent());
        }

        private Vec3 point(int x, int y, int z) {
            var point = new Vec3(1 - x / 64d, y / 64d, z / 64d);
            for (var side = Direction.NORTH; side != front; side = side.getClockWise())
                point = new Vec3(1 - point.z, point.y, point.x);
            return point;
        }
    }

    // Decode the shader's inline intervals and any additional batches.
    private static Packed packed(RailingSectionsTest.Scene room, Direction front) {
        var s = PictureLighting.shadows(room, Vec3.ZERO, Direction.NORTH,
                LightFixture.GEORGIAN_TABLE, new AABB(-4, 0, -4, 5, 3, 5), .5);
        return unpack(s, front);
    }

    private static Packed unpack(PictureLighting.Shadows s, Direction front) {
        var boxes = new ArrayList<AABB>();
        for (int group = -1; group < s.extra().length / 12; group++) {
            for (int i = 0; i < 4; i++) {
                int lane = group * 12 + i;
                float x = group < 0 ? s.data().get(1, i) : s.extra()[lane];
                if (x == 0) continue;
                float y = group < 0 ? s.data().get(2, i) : s.extra()[lane + 4];
                float z = group < 0 ? s.data().get(3, i) : s.extra()[lane + 8];
                boxes.add(new AABB(shadowMin(x), shadowMin(y), shadowMin(z),
                        shadowMax(x), shadowMax(y), shadowMax(z)));
            }
        }
        return new Packed(front, boxes);
    }
}
