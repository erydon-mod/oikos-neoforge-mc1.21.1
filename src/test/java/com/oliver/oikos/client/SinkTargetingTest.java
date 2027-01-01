package com.oliver.oikos.client;

import com.oliver.oikos.BathroomBlock;
import com.oliver.oikos.Oikos;
import com.oliver.oikos.SinkProjection;
import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.BlockCollisions;
import net.minecraft.world.level.CollisionGetter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static com.oliver.oikos.BathroomBlock.*;
import static org.junit.jupiter.api.Assertions.*;

class SinkTargetingTest {
    private static final BlockPos OWNER = new BlockPos(16, 63, -17);

    @BeforeAll static void register() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (Oikos.BATHROOMS.isEmpty()) new Oikos().onInitialize();
    }

    @AfterEach void reset() { RailingSections.use(null); }

    private static BlockHitResult miss(Vec3 end) {
        return BlockHitResult.miss(end, Direction.SOUTH, BlockPos.containing(end));
    }

    @Test void eitherEndOfTheBasinTargetsItsSingleOwnerAcrossAllStylesAndFacings() {
        var world = new RailingSectionsTest.Scene();
        for (var block : Oikos.BATHROOMS) {
            if (block.fixture() != Fixture.SINK) continue;
            for (var state : block.getStateDefinition().getPossibleStates()) {
                if (!SinkProjection.sideways(state)) continue;
                world.cells.put(OWNER, state);
                var front = state.getValue(FACING);
                int shift = offsetUnits(state);
                for (int side : new int[]{-1, 1}) {
                    int lateral = shift + side * (state.getValue(LARGE) ? 40 : 20);
                    if (Math.abs(lateral) <= 32) continue;
                    Vec3 p = Vec3.atCenterOf(OWNER).add(0, state.getValue(PEDESTAL) ? .4 : -.4, 0)
                            .relative(front.getCounterClockWise(), lateral / 64.0);
                    var hit = DoorTargeting.pick(world, p.relative(front, 2), miss(p.relative(front, -2)), null);
                    assertEquals(HitResult.Type.BLOCK, hit.getType(), state::toString);
                    assertEquals(OWNER, hit.getBlockPos());
                    assertNotEquals(OWNER, BlockPos.containing(hit.getLocation()));
                    var packet = DoorTargeting.interactionHit(world, hit);
                    assertEquals(OWNER, packet.getBlockPos());
                    assertEquals(hit.getDirection(), packet.getDirection());
                    assertTrue(packet.getLocation().distanceToSqr(Vec3.atCenterOf(OWNER)) <= .75);
                    assertSame(packet, DoorTargeting.interactionHit(world, packet));
                }
            }
        }
    }

    @Test void projectingRimCanShareASlabButNeverWinsOverANearerSurfaceOrAnExactTie() {
        var world = new RailingSectionsTest.Scene();
        var sink = sink().setValue(LARGE, true);
        world.cells.put(OWNER, sink);
        var cell = OWNER.west();
        var eye = Vec3.atLowerCornerOf(OWNER).add(-.125, .9, -1);
        var end = eye.add(0, 0, 4);
        world.cells.put(cell, Blocks.OAK_SLAB.defaultBlockState());
        var rim = DoorTargeting.pick(world, eye, miss(end), null);
        assertEquals(OWNER, rim.getBlockPos());
        assertSame(Blocks.OAK_SLAB, world.getBlockState(cell).getBlock());
        var tie = new BlockHitResult(rim.getLocation(), rim.getDirection(), cell, false);
        assertSame(tie, DoorTargeting.pick(world, eye, tie, null));
        var wall = Blocks.STONE.defaultBlockState();
        world.cells.put(cell, wall);
        var face = wall.getShape(world, cell).clip(eye, end, cell);
        assertNotNull(face);
        assertSame(face, DoorTargeting.pick(world, eye, face, null));
        // An owner raycast that found the rim first must still respect the obstruction.
        assertEquals(cell, DoorTargeting.pick(world, eye, rim, null).getBlockPos());
    }

    @Test void shiftedTapsAreSelectableAndSolidAboveTheNeighbourAcrossSectionBoundaries() {
        var world = new RailingSectionsTest.Scene();
        var sink = sink().setValue(OFFSET, BathroomBlock.Offset.RIGHT);
        assertTrue(SinkProjection.diagonal(sink));
        assertFalse(SinkProjection.diagonal(sink.setValue(PEDESTAL, false)));
        world.cells.put(OWNER, sink);
        RailingSections.mark(world, OWNER);
        var eye = Vec3.atLowerCornerOf(OWNER).add(-.1, 1.05, -1);
        var miss = miss(eye.add(0, 0, 4));
        var tap = DoorTargeting.pick(world, eye, miss, null);
        assertEquals(OWNER, tap.getBlockPos());
        assertEquals(OWNER.west().above(), BlockPos.containing(tap.getLocation()));
        var packet = DoorTargeting.interactionHit(world, tap);
        assertEquals(OWNER.getY() + 1, packet.getLocation().y);
        assertEquals(OWNER.getX(), packet.getLocation().x);

        var view = (CollisionGetter) Proxy.newProxyInstance(getClass().getClassLoader(), new Class[]{CollisionGetter.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getChunkForCollisions" -> proxy;
                    case "getBlockState" -> world.getBlockState((BlockPos) args[0]);
                    default -> throw new AssertionError(method);
                });
        var feet = new AABB(-.20, 1.04, .78, -.02, 1.2, .9).move(OWNER);
        var hits = new BlockCollisions<>(view, null, feet, false, (p, shape) -> p.immutable());
        assertTrue(hits.hasNext());
        assertEquals(OWNER, hits.next());
        assertFalse(hits.hasNext());

        world.cells.remove(OWNER);
        assertSame(miss, DoorTargeting.pick(world, eye, miss, null));
    }

    private static BlockState sink() {
        return Oikos.BATHROOMS.stream().filter(b -> b.fixture() == Fixture.SINK)
                .findFirst().orElseThrow().defaultBlockState().setValue(FACING, Direction.NORTH);
    }
}
