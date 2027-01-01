package com.oliver.oikos;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.oliver.oikos.SofaBlock.Section.*;
import static com.oliver.oikos.SofaBlock.SILK;
import static net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;
import static org.junit.jupiter.api.Assertions.*;

class SofaBlockTest {
    private static final BlockPos START = new BlockPos(15, 64, -16);

    @BeforeAll static void init() { BookshelfBlockTest.registerFurniture(); }

    private static final class Room implements BlockGetter, BookshelfDoorBlock.PanelAccess {
        final Map<BlockPos, BlockState> seats = new HashMap<>();
        BlockState empty = Blocks.AIR.defaultBlockState();
        BlockPos protectedPos, unloaded, reject;
        int reads;
        public int getMinBuildHeight() { return -64; }
        public int getHeight() { return 384; }
        public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        public BlockState getBlockState(BlockPos pos) {
            if (++reads > 1000) throw new AssertionError("unbounded neighbour search");
            return seats.getOrDefault(pos, empty);
        }
        public boolean inBounds(BlockPos pos) { return !isOutsideBuildHeight(pos); }
        public boolean loaded(BlockPos pos) { return !pos.equals(unloaded); }
        public BlockState state(BlockPos pos) { return getBlockState(pos); }
        public boolean mayModify(BlockPos pos) { return !pos.equals(protectedPos); }
        public boolean occupied(AABB closing) { return false; }
        public boolean set(BlockPos pos, BlockState state) {
            if (pos.equals(reject)) return false;
            seats.put(pos, state);
            return true;
        }
    }

    @Test void allFinishesExpandFromEitherEndAndSplitWithoutStoringJoinFlags() {
        Set<String> variants = new HashSet<>();
        for (var sofa : Oikos.SOFAS) {
            assertEquals(sofa.path(), BuiltInRegistries.BLOCK.getKey(sofa).getPath());
            variants.add(sofa.path());
            assertEquals(28, sofa.getStateDefinition().getPossibleStates().size());
            assertEquals(SilkColour.forStyle(sofa.style()), sofa.defaultBlockState().getValue(SILK));
            for (var facing : Direction.Plane.HORIZONTAL) {
                var room = new Room();
                var right = facing.getCounterClockWise();
                var one = START.relative(right);
                var two = START.relative(right, 2);
                var three = START.relative(right, 3);
                var first = sofa.placement(room, one, facing, null);
                assertEquals(facing, first.getValue(FACING));
                var dyed = first.setValue(SILK, SilkColour.DUCK_EGG);
                room.set(one, dyed);
                assertEquals(SINGLE, SofaBlock.section(room, one, dyed));
                assertEquals(List.of(SILK, FACING), List.copyOf(DebugStickProperties.visible(
                        sofa.getStateDefinition().getProperties(), dyed, room, one)));
                // Add the left seat from the floor, then the right seat by clicking a sofa end.
                assertSame(dyed, sofa.placement(room, START, right, Direction.DOWN));
                room.set(START, dyed);
                assertEquals(PAIR_LEFT, SofaBlock.section(room, START, dyed));
                assertEquals(PAIR_RIGHT, SofaBlock.section(room, one, dyed));
                assertSame(dyed, sofa.placement(room, two, facing.getOpposite(), right.getOpposite()));
                room.set(two, dyed);
                assertEquals(LEFT, SofaBlock.section(room, START, dyed));
                assertEquals(MIDDLE, SofaBlock.section(room, one, dyed));
                assertEquals(RIGHT, SofaBlock.section(room, two, dyed));
                room.set(three, dyed);
                assertEquals(MIDDLE, SofaBlock.section(room, two, dyed));
                assertEquals(RIGHT, SofaBlock.section(room, three, dyed));
                var middle = dyed.getShape(room, one).bounds();
                assertEquals(1, right.getAxis() == Direction.Axis.X ? middle.getXsize() : middle.getZsize());
                room.seats.remove(two);
                assertEquals(PAIR_LEFT, SofaBlock.section(room, START, dyed));
                assertEquals(PAIR_RIGHT, SofaBlock.section(room, one, dyed));
                assertEquals(SINGLE, SofaBlock.section(room, three, dyed));
                assertEquals(facing.getClockWise(), dyed.rotate(Rotation.CLOCKWISE_90).getValue(FACING));
                assertSame(dyed, dyed.mirror(Mirror.LEFT_RIGHT).mirror(Mirror.LEFT_RIGHT));
            }
        }
        for (String wood : List.of("oak", "walnut", "ebony"))
            for (String style : List.of("modern", "georgian", "gothic"))
                assertTrue(variants.contains(wood + "_" + style + "_sofa"));
    }

    @Test void onlyMatchingSectionsJoinAndAnExplicitEndWinsOnPlacement() {
        for (var sofa : Oikos.SOFAS) {
            var room = new Room();
            var first = sofa.defaultBlockState();
            room.set(START, first);
            room.set(START.north(), first);
            room.set(START.south(), first);
            for (var other : Oikos.SOFAS) if (other != sofa) {
                room.set(START.east(), other.defaultBlockState());
                assertEquals(SINGLE, SofaBlock.section(room, START, first));
                assertSame(first, sofa.placement(room, START, Direction.NORTH, Direction.EAST));
            }
            for (var other : List.of(first.cycle(SILK), first.setValue(FACING, Direction.SOUTH),
                    first.setValue(FACING, Direction.WEST))) {
                room.set(START.east(), other);
                assertEquals(SINGLE, SofaBlock.section(room, START, first));
            }
            var clicked = first.cycle(SILK).setValue(FACING, Direction.SOUTH);
            room.set(START.east(), clicked);
            room.set(START.west(), first);
            assertSame(clicked, sofa.placement(room, START, Direction.NORTH, Direction.EAST));
            assertSame(first, sofa.placement(room, START, Direction.NORTH, Direction.DOWN));
        }
    }

    @Test void editsFollowTheWholeMatchingRunAndRollBackIfAnySeatFails() {
        var room = new Room();
        var original = Oikos.SOFAS.get(0).defaultBlockState();
        var target = original.setValue(SILK, SilkColour.WHITE);
        for (int i = -5; i <= 6; i++) room.set(START.east(i), original);
        room.set(START.north(), original);
        room.set(START.east(7), original.setValue(SILK, SilkColour.IVORY));
        var before = Map.copyOf(room.seats);
        room.protectedPos = START.west(4);
        assertFalse(FurnitureCluster.edit(room, START, target));
        room.protectedPos = null;
        room.unloaded = START.east(5);
        assertFalse(FurnitureCluster.edit(room, START, target));
        room.unloaded = null;
        room.reject = START.west(5);
        assertFalse(FurnitureCluster.edit(room, START, target));
        assertEquals(before, room.seats);
        room.reject = null;
        assertTrue(FurnitureCluster.edit(room, START, target));
        for (int i = -5; i <= 6; i++) assertSame(target, room.state(START.east(i)));
        assertTrue(FurnitureCluster.edit(room, START, target.setValue(FACING, Direction.EAST)));
        for (int i = -5; i <= 6; i++) assertSame(target.setValue(FACING, Direction.SOUTH), room.state(START.east(i)));
        assertSame(original, room.state(START.north()));
        assertEquals(SilkColour.IVORY, room.state(START.east(7)).getValue(SILK));
    }

    @Test void uniformMapPreviewAndVeryLongRunsHaveConstantNeighbourCost() {
        var room = new Room();
        var state = Oikos.SOFAS.get(0).defaultBlockState();
        room.empty = state;
        assertEquals(MIDDLE, SofaBlock.section(room, START, state));
        assertEquals(2, room.reads);
        room.set(START.west(), Blocks.AIR.defaultBlockState());
        room.reads = 0;
        assertEquals(RIGHT, SofaBlock.section(room, START, state));
        assertEquals(3, room.reads);
        assertEquals(SINGLE, SofaBlock.section(null, null, state));
    }
}
