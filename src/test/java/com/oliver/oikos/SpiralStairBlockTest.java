package com.oliver.oikos;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockCollisions;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.oliver.oikos.SpiralStairBlock.*;
import static org.junit.jupiter.api.Assertions.*;

class SpiralStairBlockTest {
    private static final BlockPos P = new BlockPos(16, 64, -17);

    @BeforeAll static void init() {
        BookshelfBlockTest.registerFurniture();
        Oikos.SPIRALS.values().forEach(b -> b.getStateDefinition().getPossibleStates().forEach(BlockState::initCache));
    }

    @Test void placingFromEitherEndFollowsTheQuarterTurnAndOnlyTheHighestPivotKeepsItsLanding() {
        var air = Blocks.AIR.defaultBlockState();
        assertEquals(3, Oikos.SPIRALS.size());
        for (var stair : Oikos.SPIRALS.values()) for (var facing : Direction.Plane.HORIZONTAL) {
            var first = stair.placement(air, air, facing);
            assertEquals(facing, first.getValue(FACING));
            assertTrue(first.getValue(CAP));
            for (var next : Oikos.SPIRALS.values()) {
                var above = next.placement(first, air, facing);
                var below = next.placement(air, first, facing);
                assertEquals(facing.getClockWise(), above.getValue(FACING));
                assertEquals(facing.getCounterClockWise(), below.getValue(FACING));
                assertFalse(below.getValue(CAP));
                var revised = stair.updateShape(first, Direction.UP, above, null, P, P.above());
                assertFalse(revised.getValue(CAP));
                assertSame(first, stair.updateShape(revised, Direction.UP, air, null, P, P.above()));
                assertSame(revised, stair.placement(below, above, facing.getOpposite()));
            }
        }
    }

    @Test void eightSharedShapesKeepEveryTreadAndTheFullTurnOfWalkingClearance() {
        var stair = Oikos.SPIRALS.values().iterator().next();
        var view = EmptyBlockGetter.INSTANCE;
        for (var state : stair.getStateDefinition().getPossibleStates()) {
            var shape = state.getCollisionShape(view, P);
            var outline = state.getShape(view, P);
            assertSame(outline, state.getInteractionShape(view, P));
            assertSame(shape, state.getOcclusionShape(view, P));
            assertEquals(1, shape.max(Direction.Axis.Y));
            assertTrue(state.hasLargeCollisionShape());
            assertEquals(List.of(), DebugStickProperties.visible(stair.getStateDefinition().getProperties(), state, view, P));
            for (var other : Oikos.SPIRALS.values()) {
                var match = other.defaultBlockState().setValue(FACING, state.getValue(FACING)).setValue(CAP, state.getValue(CAP));
                assertSame(shape, match.getCollisionShape(view, P));
                assertSame(outline, match.getShape(view, P));
            }
            for (var mirror : Mirror.values()) assertSame(state, state.mirror(mirror).mirror(mirror));
            for (var turn : Rotation.values()) assertEquals(turn.rotate(state.getValue(FACING)), state.rotate(turn).getValue(FACING));
            if (state.getValue(CAP)) continue;
            for (var box : shape.toAabbs()) assertEquals(0, box.maxY * 4 % 1, 1e-7);
            for (double radius : new double[]{.75, .85, 1, 1.15}) {
                // A player's 0.6 x 1.8 box on a full revolution, crossing
                // section and diagonal boundaries. A second turn is overhead.
                var boxes = new java.util.ArrayList<AABB>();
                var layer = state;
                for (int y = 0; y < 8; y++) {
                    for (var box : layer.getCollisionShape(view, P).toAabbs()) boxes.add(box.move(0, y, 0));
                    layer = layer.rotate(Rotation.CLOCKWISE_90);
                }
                double start = (state.getValue(FACING).get2DDataValue()) * Math.PI / 2;
                double height = .25;
                for (int step = 1; step <= 120; step++) {
                    double angle = start + Math.PI * step / 60;
                    double x = .5 + radius * Math.cos(angle), z = .5 + radius * Math.sin(angle);
                    double floor = -1, overhead = Double.POSITIVE_INFINITY;
                    for (var box : boxes) {
                        if (box.minX >= x+.3 || box.maxX <= x-.3 || box.minZ >= z+.3 || box.maxZ <= z-.3) continue;
                        if (box.maxY <= height+.6) floor = Math.max(floor, box.maxY);
                        else overhead = Math.min(overhead, box.minY);
                    }
                    // The player's front corners can reach a higher tread
                    // briefly. Never leave a gap of more than a tread below.
                    assertTrue(floor >= height - .25 && floor <= height + .5, "Uninterrupted support at " + angle);
                    assertTrue(overhead >= floor + 1.8, "Headroom in the stairwell");
                    height = floor;
                }
                assertTrue(height >= 4.25 && height < 5);
            }
        }
    }

    private CollisionGetter world(Map<BlockPos,BlockState> blocks) {
        return (CollisionGetter) Proxy.newProxyInstance(getClass().getClassLoader(), new Class[]{CollisionGetter.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getChunkForCollisions" -> proxy;
                    case "getBlockState" -> blocks.getOrDefault(args[0], Blocks.AIR.defaultBlockState());
                    default -> throw new AssertionError(method);
                });
    }

    @Test void pastedStairKeepsTheBaseDirectionAndCapsBothRunsAfterACut() {
        var column = new SynapheiaColumns(-64,384);
        var blocks = new HashMap<BlockPos,BlockState>();
        var stairs = List.copyOf(Oikos.SPIRALS.values());
        for (int i=0; i<19; i++) {
            blocks.put(P.above(i),stairs.get(i%3).defaultBlockState().setValue(FACING,Direction.EAST));
            column.mark(P.getX()&15, P.getY()+64+i, P.getZ()&15);
        }
        column.apply(world(blocks),new ChunkPos(P),blocks::put);
        var facing = Direction.EAST;
        for (int i=0; i<19; i++) {
            var state = blocks.get(P.above(i));
            assertSame(stairs.get(i%3),state.getBlock());
            assertEquals(facing,state.getValue(FACING));
            assertEquals(i==18,state.getValue(CAP));
            facing = facing.getClockWise();
        }
        blocks.remove(P.above(16));
        var cut = new SynapheiaColumns(-64,384);
        cut.mark(P.getX()&15,P.getY()+64+16,P.getZ()&15);
        cut.apply(world(blocks),new ChunkPos(P),blocks::put);
        assertTrue(blocks.get(P.above(15)).getValue(CAP));
        assertFalse(blocks.get(P.above(17)).getValue(CAP));
        assertTrue(blocks.get(P.above(18)).getValue(CAP));
    }

    @Test void vanillaCollisionIteratorFindsADiagonalTreadAcrossTwoChunkBoundaries() {
        var stair = Oikos.SPIRALS.values().iterator().next().defaultBlockState().setValue(FACING, Direction.WEST).setValue(CAP, false);
        var world = world(Map.of(P,stair));
        var feet = new AABB(-.65, .92, 1.05, -.05, 2.8, 1.65).move(P);
        var hits = new BlockCollisions<>(world, null, feet, false, (p, shape) -> p.immutable());
        assertTrue(hits.hasNext());
        assertEquals(P, hits.next());
        assertFalse(hits.hasNext());
    }
}
