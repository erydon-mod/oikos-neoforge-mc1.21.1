package com.oliver.oikos.client;

import com.oliver.oikos.BathroomBlock;
import com.oliver.oikos.LightFixture;
import com.oliver.oikos.Oikos;
import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.oliver.oikos.BathroomBlock.*;
import static com.oliver.oikos.client.PictureLightingTest.shadowMax;
import static com.oliver.oikos.client.PictureLightingTest.shadowMin;
import static org.junit.jupiter.api.Assertions.*;

class BathroomShadowsTest {
    @BeforeAll
    static void prepare() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (!BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(ResourceLocation.fromNamespaceAndPath("oikos", "furniture"))) new Oikos().onInitialize();
        assertFalse(Oikos.BATHROOMS.isEmpty());
    }

    @Test
    void showersTransmitThroughTheSidesAndOpenJoinsButKeepTheRearAndTrayOpaque() {
        for (var block : Oikos.BATHROOMS) {
            if (block.fixture() != Fixture.SHOWER) continue;
            for (var facing : Direction.Plane.HORIZONTAL) {
                var state = block.defaultBlockState().setValue(FACING, facing).setValue(ON, true);
                var single = packed(state, false, 0);
                assertFalse(single.blocked(-16, 36, 28, 80, 36, 28), "glass");
                assertFalse(single.blocked(13, 90, -16, 13, 90, 60.5), "visible rear face");
                assertTrue(single.blocked(13, 90, -16, 13, 90, 65), "rear wall");
                assertFalse(single.blocked(15, 154, 20, 15, 3.65, 20), "tray surface");
                assertTrue(single.blocked(15, 154, 20, 15, -1, 20), "tray underside");
                assertTrue(single.blocked(32, 154, 30, 32, 106, 30), "shower head");
                var deep = packed(state, true, 0);
                assertFalse(deep.blocked(13, 90, -16, 13, 90, 124.5), "no internal wet wall");
                assertTrue(deep.blocked(13, 90, -16, 13, 90, 129), "outer wet wall");
            }
        }
    }

    @Test
    void theLightReachesTheBowlButCannotContinueThroughItsFloorOrClosedLid() {
        for (var block : Oikos.BATHROOMS) for (var facing : Direction.Plane.HORIZONTAL) {
            var state = block.defaultBlockState().setValue(FACING, facing).setValue(ON, true);
            switch (block.fixture()) {
                case SINK -> {
                    for (boolean large : new boolean[]{false, true}) for (boolean pedestal : new boolean[]{false, true}) {
                        for (var offset : Offset.values()) {
                            var sink = state.setValue(LARGE, large).setValue(PEDESTAL, pedestal).setValue(OFFSET, offset);
                            var light = packed(sink, false, 0);
                            int height = pedestal ? COUNTER_DROP : 0;
                            int x = 32 + offsetUnits(sink);
                            light.checkBowl(x - 6, height + 5, 36);
                            if (large) light.checkBowl(x + 27, height + 5, 36);
                            assertEquals(pedestal, light.blocked(x - 2, 35, -10, x - 2, 35, 64));
                        }
                    }
                }
                case BATH -> packed(state, false, 0).checkBowl(32, 11, 52);
                case BIDET -> packed(state, false, 0).checkBowl(32, 38, 28);
                case TOILET -> {
                    packed(state, false, 0).checkBowl(32, 38, 25);
                    assertTrue(packed(state.setValue(ON, false), false, 0).blocked(32, 120, 25, 32, 44, 25));
                    // The beam misses the entire owning block but still crosses the raised cistern.
                    assertTrue(packed(state, false, 1.15).blocked(32, 113, 52, 32, 76, 52));
                }
                case SHOWER -> { }
            }
        }
    }

    private record Light(Direction facing, List<AABB> boxes) {
        void checkBowl(int x, int y, int z) {
            assertFalse(blocked(x, 120, z, x, y, z), "hollow vessel");
            assertTrue(blocked(x, 120, z, x, y - 4, z), "solid bottom");
        }

        boolean blocked(double x, double y, double z, double endX, double endY, double endZ) {
            Vec3 start = point(x, y, z), end = point(endX, endY, endZ);
            return boxes.stream().anyMatch(box -> box.clip(start, end).isPresent());
        }

        private Vec3 point(double x, double y, double z) {
            var point = new Vec3(1 - x / 64, y / 64, z / 64);
            for (var side = Direction.NORTH; side != facing; side = side.getClockWise()) {
                point = new Vec3(1 - point.z, point.y, point.x);
            }
            return point;
        }
    }

    // Decode the same inline and overflow intervals that the lamp shader traces.
    private static Light packed(BlockState state, boolean deep, double bottom) {
        var scene = new RailingSectionsTest.Scene();
        Direction facing = state.getValue(FACING);
        for (int row = 0; row <= (deep ? 1 : 0); row++) {
            var pos = BlockPos.ZERO.relative(facing.getOpposite(), row);
            scene.cells.put(pos, state);
            if (isPaired(state)) scene.cells.put(pos.relative(partnerSide(state)), state.setValue(SECONDARY, true));
        }
        var shadows = PictureLighting.shadows(scene, Vec3.ZERO, Direction.NORTH,
                LightFixture.GEORGIAN_TABLE, new AABB(-2, bottom, -2, 3, 3, 3), .5);
        var boxes = new ArrayList<AABB>();
        for (int group = -1; group < shadows.extra().length / 12; group++) {
            for (int i = 0; i < 4; i++) {
                int lane = 12 * group + i;
                float x = group < 0 ? shadows.data().get(1, i) : shadows.extra()[lane];
                if (x == 0) continue;
                float y = group < 0 ? shadows.data().get(2, i) : shadows.extra()[lane + 4];
                float z = group < 0 ? shadows.data().get(3, i) : shadows.extra()[lane + 8];
                boxes.add(new AABB(shadowMin(x), shadowMin(y), shadowMin(z),
                        shadowMax(x), shadowMax(y), shadowMax(z)));
            }
        }
        return new Light(facing, boxes);
    }
}
