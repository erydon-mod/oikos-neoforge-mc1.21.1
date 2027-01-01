package com.oliver.oikos.client;

import com.oliver.oikos.LightFixture;
import com.oliver.oikos.Oikos;
import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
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

import static com.oliver.oikos.SpiralStairBlock.CAP;
import static com.oliver.oikos.SpiralStairBlock.FACING;
import static com.oliver.oikos.client.PictureLightingTest.shadowMax;
import static com.oliver.oikos.client.PictureLightingTest.shadowMin;
import static org.junit.jupiter.api.Assertions.*;

class SpiralShadowsTest {
    @BeforeAll
    static void prepare() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (!BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(ResourceLocation.fromNamespaceAndPath("oikos", "furniture"))) new Oikos().onInitialize();
    }

    @Test
    void allWoodsShareTheSameCompactFlightsAndSolidLandings() {
        var stair = Oikos.SPIRALS.values().iterator().next();
        for (var state : stair.getStateDefinition().getPossibleStates()) {
            var boxes = SpiralShadows.boxes(state);
            assertTrue(boxes.size() <= 66, "Use the original plates before voxel subdivision");
            for (var other : Oikos.SPIRALS.values()) {
                assertSame(boxes, SpiralShadows.boxes(other.defaultBlockState()
                        .setValue(FACING, state.getValue(FACING)).setValue(CAP, state.getValue(CAP))));
            }
        }
    }

    @Test
    void packedShadowsLeaveAirAboveEveryTreadAndUnderTheLanding() {
        var stair = Oikos.SPIRALS.values().iterator().next();
        var scene = new RailingSectionsTest.Scene();
        var beam = new AABB(-2, -1, -2, 3, 2, 3);
        for (var state : stair.getStateDefinition().getPossibleStates()) {
            scene.cells.put(BlockPos.ZERO, state);
            var boxes = packed(scene, beam);
            var facing = state.getValue(FACING);
            // A vertical ray from above must see each quarter step in turn.
            assertEquals(.25, firstHit(boxes, facing, .5, 1.75));
            assertEquals(.50, firstHit(boxes, facing, .05, 1.75));
            assertEquals(.75, firstHit(boxes, facing, -.5, 1.40));
            assertEquals(1, firstHit(boxes, facing, -.70, 1.10));
            assertEquals(1, firstHit(boxes, facing, .5, .5));
            var above = rotate(facing, 0, 1.5, -.5);
            var below = rotate(facing, 0, -.5, -.5);
            assertEquals(state.getValue(CAP), hits(boxes, above, below));
            // The short collision plate alone would fail this side-on ray.
            for (double y : new double[]{.70, .85}) {
                var from = rotate(facing, -1.5, y, -.5);
                var to = rotate(facing, 1.5, y, -.5);
                assertEquals(state.getValue(CAP) && y > .75, hits(boxes, from, to));
            }
        }
    }

    @Test
    void aTreadCanReachIntoLightFromOutsideTheBeam() {
        var scene = new RailingSectionsTest.Scene();
        var stair = Oikos.SPIRALS.values().iterator().next();
        scene.cells.put(BlockPos.ZERO, stair.defaultBlockState().setValue(FACING, Direction.WEST));
        var boxes = packed(scene, new AABB(.35, -.1, 1.5, .65, 1, 1.9));
        assertEquals(.25, firstHit(boxes, Direction.WEST, .5, 1.75));
    }

    private static Vec3 rotate(Direction facing, double x, double y, double z) {
        var p = new Vec3(x, y, z);
        for (var side = Direction.WEST; side != facing; side = side.getClockWise()) {
            p = new Vec3(1 - p.z, y, p.x);
        }
        return p;
    }

    private static double firstHit(List<AABB> boxes, Direction facing, double x, double z) {
        var from = rotate(facing, x, 1.5, z);
        var to = rotate(facing, x, -.5, z);
        return boxes.stream().flatMap(b -> b.clip(from, to).stream())
                .mapToDouble(point -> point.y).max().orElseThrow();
    }

    private static boolean hits(List<AABB> boxes, Vec3 from, Vec3 to) {
        return boxes.stream().anyMatch(b -> b.clip(from, to).isPresent());
    }

    // Read back the inline group and every overflow group used by the shader.
    private static List<AABB> packed(RailingSectionsTest.Scene scene, AABB beam) {
        var shadows = PictureLighting.shadows(scene, Vec3.ZERO, Direction.NORTH,
                LightFixture.GEORGIAN_TABLE, beam, .5);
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
        return boxes;
    }
}
