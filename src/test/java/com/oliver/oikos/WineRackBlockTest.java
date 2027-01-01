package com.oliver.oikos;

import com.oliver.oikos.client.DoorTargeting;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.BlockGetter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.oliver.oikos.WineRackBlock.*;
import static org.junit.jupiter.api.Assertions.*;

class WineRackBlockTest {
    private static final BlockPos START = new BlockPos(15, 62, -16);

    @BeforeAll static void register() { BookshelfBlockTest.registerFurniture(); }

    private static final class Wall implements BlockGetter, BookshelfDoorBlock.PanelAccess {
        final Map<BlockPos, BlockState> cells = new HashMap<>();
        BlockPos denied, unloaded, refused, replaced;
        AABB occupant;
        int writes;

        public int getMinBuildHeight() { return -64; }
        public int getHeight() { return 384; }
        public BlockEntity getBlockEntity(BlockPos pos) { throw new AssertionError(); }
        public FluidState getFluidState(BlockPos pos) { throw new AssertionError(); }
        public BlockState getBlockState(BlockPos pos) { return state(pos); }
        public boolean inBounds(BlockPos pos) { return !isOutsideBuildHeight(pos); }
        public boolean loaded(BlockPos pos) { return !pos.equals(unloaded); }
        public boolean mayModify(BlockPos pos) { return !pos.equals(denied); }
        public boolean occupied(AABB box) { return occupant != null && occupant.intersects(box); }
        public BlockState state(BlockPos pos) {
            assertTrue(inBounds(pos) && loaded(pos));
            return cells.getOrDefault(pos, Blocks.AIR.defaultBlockState());
        }
        public boolean set(BlockPos pos, BlockState state) {
            assertTrue(loaded(pos) && mayModify(pos));
            if (pos.equals(refused)) {
                if (replaced != null) cells.put(replaced, Blocks.STONE.defaultBlockState());
                return false;
            }
            assertNotSame(state(pos), state);
            writes++;
            cells.put(pos.immutable(), state);
            return true;
        }
    }

    @Test void glazingAndLightingAreIndependentAtEveryFacing() {
        assertSame(BlockStateProperties.OPEN, OPEN);
        assertSame(BlockStateProperties.LIT, LIT);
        assertFalse(matches(null, null));
        for (var rack : Oikos.WINE_RACKS.values()) {
            assertFalse(rack.defaultBlockState().getValue(OPEN));
            assertFalse(rack.defaultBlockState().getValue(LIT));
            assertEquals(16, rack.getStateDefinition().getPossibleStates().size());
            for (var state : rack.getStateDefinition().getPossibleStates()) {
                assertFalse(matches(null, state));
                assertFalse(matches(state, null));
                assertTrue(matches(state, state.cycle(OPEN)));
                assertTrue(matches(state, state.cycle(LIT)));
                assertEquals(state.getValue(LIT) ? 12 : 0, state.getLightEmission());
                assertEquals(state.getLightEmission(), state.cycle(OPEN).getLightEmission());
                assertTrue(SwitchLights.candidate(state));
                assertTrue(state.getOcclusionShape(null, START).isEmpty());
                assertTrue(state.propagatesSkylightDown(null, START));
                assertEquals(0, state.getLightBlock(null, START));
                for (var side : Direction.values()) assertTrue(state.getFaceOcclusionShape(null, START, side).isEmpty());
                var box = state.getCollisionShape(null, START).bounds();
                assertEquals(.5, box.getXsize() * box.getYsize() * box.getZsize());
                assertEquals(box, state.cycle(OPEN).getCollisionShape(null, START).bounds());
                assertEquals(box, state.setValue(OPEN,false).getShape(null, START).bounds());
                for (var mirror : Mirror.values()) assertEquals(state.getValue(OPEN), state.mirror(mirror).getValue(OPEN));
                for (var turn : Rotation.values()) assertEquals(state.getValue(OPEN), state.rotate(turn).getValue(OPEN));
            }
        }
    }

    @Test void ordinaryClicksToggleWithEitherHandFullButPreservePlacementAndDebugging() {
        var tool = new ItemStack(Items.IRON_AXE);
        var torch = new ItemStack(Items.TORCH);
        var stick = new ItemStack(Items.DEBUG_STICK);
        var other = new ItemStack(Oikos.WINE_RACKS.get("walnut_wine_rack"));
        for (var state : Oikos.WINE_RACKS.get("oak_wine_rack").getStateDefinition().getPossibleStates()) {
            var rack = new ItemStack(state.getBlock());
            var front = state.getValue(FACING);
            for (var face : Direction.values()) {
                boolean glazed = face.getAxis() == front.getAxis();
                var point = Vec3.atCenterOf(START).relative(front, -.25).relative(face, glazed ? .25 : .5);
                var hit = new BlockHitResult(point,face,START,false);
                for (var main : List.of(ItemStack.EMPTY, tool, torch, stick, rack, other, Items.BUCKET.getDefaultInstance())) {
                    for (var off : List.of(ItemStack.EMPTY, tool, torch, stick, rack, other)) {
                        boolean toggle = main != stick && off != stick && !main.is(Items.BUCKET)
                                && (glazed || main != rack && off != rack);
                        assertEquals(toggle, interaction(state, hit, InteractionHand.MAIN_HAND, false, main, off));
                        assertFalse(interaction(state, hit, InteractionHand.OFF_HAND, false, main, off));
                        assertFalse(interaction(state, hit, InteractionHand.MAIN_HAND, true, main, off));
                    }
                }
            }
        }
    }

    @Test void allFourOpenLeavesAreSelectableWithoutExtendingTheCollisionBox() {
        var rack = Oikos.WINE_RACKS.get("oak_wine_rack");
        for (var front : Direction.Plane.HORIZONTAL) for (var side : List.of(front.getClockWise(), front.getCounterClockWise())) {
            var state = rack.defaultBlockState().setValue(FACING,front).setValue(OPEN,true);
            var wall = new Wall();
            wall.cells.put(START,state);
            for (var joined : List.of(false,true)) {
                if (joined) wall.cells.put(START.relative(side),state);
                var outline = state.getShape(wall, START);
                assertSame(outline, state.getShape(wall, START));
                for (var rear : List.of(false,true)) {
                    // Look across the open rack at the side of the glass, never through the case.
                    var eye = Vec3.atCenterOf(START).relative(front, rear ? -.75 : .25);
                    var end = eye.relative(side, .7);
                    var vanilla = rear ? BlockHitResult.miss(end, side, BlockPos.containing(end))
                            : outline.clip(eye, end, START);
                    assertNotNull(vanilla);
                    var hit = DoorTargeting.pick(wall, eye, vanilla, null);
                    assertEquals(HitResult.Type.BLOCK, hit.getType());
                    assertEquals(START, hit.getBlockPos());
                    assertEquals(side.getOpposite(), hit.getDirection());
                    assertEquals((31-(joined ? .75 : 2.4))/64, eye.distanceTo(hit.getLocation()), .000001);
                    assertSame(hit, DoorTargeting.interactionHit(wall, hit));
                    assertTrue(interaction(state, hit, InteractionHand.MAIN_HAND, false, new ItemStack(rack), ItemStack.EMPTY));
                    assertNull(state.getCollisionShape(wall, START).clip(eye, end, START));
                }
            }
        }
    }

    @Test void extendingAnOpenLitRunInheritsBothSettingsOnlyInItsOwnPlane() {
        for (var rack : Oikos.WINE_RACKS.values()) for (var front : Direction.Plane.HORIZONTAL) {
            var closed = rack.defaultBlockState().setValue(FACING, front);
            var open = closed.setValue(OPEN, true).setValue(LIT, true);
            for (var side : Direction.values()) {
                var wall = new Wall();
                var support = START.relative(side.getOpposite());
                wall.cells.put(support, open);
                boolean inPlane = side.getAxis() != front.getAxis();
                assertSame(inPlane ? open : closed, rack.placement(wall, START, side, front));
                if (inPlane) assertSame(open, rack.placement(wall, START, side, front.getOpposite()));
                // Placing against a wall still finds the matching run beside it.
                assertSame(inPlane ? open : closed, rack.placement(wall, START, front, front));
                wall.cells.put(support, open.setValue(FACING, front.getOpposite()));
                assertSame(closed, rack.placement(wall, START, front, front));
                for (var other : Oikos.WINE_RACKS.values()) if (rack != other) {
                    wall.cells.put(support, other.defaultBlockState().setValue(FACING,front).setValue(OPEN,true).setValue(LIT,true));
                    assertSame(closed, rack.placement(wall, START, side, front));
                }
            }
        }
    }

    @Test void aDebugEditOnlySynchronisesTheChosenControl() {
        var rack = Oikos.WINE_RACKS.get("oak_wine_rack");
        var wall = new Wall();
        var base = rack.defaultBlockState();
        var light = base.setValue(LIT, true);
        var open = base.setValue(OPEN, true);
        wall.cells.put(START, base);
        wall.cells.put(START.above(), open);
        wall.cells.put(START.east(), light);
        var properties = rack.getStateDefinition().getProperties();
        assertTrue(DebugStickProperties.visible(properties, base, wall, START).contains(LIT));
        assertTrue(rack.edit(wall, START, light));
        assertSame(light, wall.state(START));
        assertSame(light.setValue(OPEN, true), wall.state(START.above()));
        assertSame(light, wall.state(START.east()));
        assertEquals(2, wall.writes);
        wall.cells.put(START.east(), base);
        assertTrue(rack.edit(wall, START, light.setValue(OPEN, true)));
        assertSame(open, wall.state(START.east()));
        assertSame(open.setValue(LIT, true), wall.state(START));
        assertTrue(rack.edit(wall, START, open));
        for (var state : wall.cells.values()) assertSame(open, state);
    }

    @Test void irregularClustersCrossChunkEdgesButStopAtOppositeFacingsOtherWoodsAndAir() {
        var oak = Oikos.WINE_RACKS.get("oak_wine_rack");
        for (var front : Direction.Plane.HORIZONTAL) {
            var side = front.getClockWise();
            var wall = new Wall();
            var closed = oak.defaultBlockState().setValue(FACING, front);
            var open = closed.setValue(OPEN, true);
            var corner = START.above(2).relative(side);
            var run = List.of(START, START.above(), START.above(2), corner, corner.relative(side), corner.relative(side).below());
            for (var pos : run) wall.cells.put(pos, closed);
            wall.cells.put(corner, open);
            var untouched = Map.of(
                    START.relative(side), closed.setValue(FACING, front.getOpposite()),
                    START.relative(front), closed, START.relative(front.getOpposite()), closed,
                    START.above(3), Oikos.WINE_RACKS.get("ebony_wine_rack").defaultBlockState().setValue(FACING, front),
                    START.below().relative(side.getOpposite()), closed);
            wall.cells.putAll(untouched);
            assertTrue(oak.edit(wall, START, open));
            assertEquals(run.size() - 1, wall.writes);
            for (var pos : run) assertSame(open, wall.state(pos));
            assertTrue(oak.edit(wall, corner, closed));
            for (var pos : run) assertSame(closed, wall.state(pos));
            untouched.forEach((pos, state) -> assertSame(state, wall.state(pos)));
        }
    }

    @Test void debugStickTurnsColumnsAndFlipsWiderRunsWithoutChangingGlazing() {
        var rack = Oikos.WINE_RACKS.get("walnut_wine_rack");
        var base = rack.defaultBlockState();
        var wall = new Wall();
        wall.cells.put(START, base);
        wall.cells.put(START.above(), base.setValue(OPEN, true));
        var east = base.setValue(FACING, Direction.EAST);
        wall.occupant = new AABB(START.above());
        assertFalse(rack.edit(wall, START, east));
        assertEquals(0, wall.writes);
        wall.occupant = null;
        assertTrue(rack.edit(wall, START, east));
        assertSame(east.setValue(OPEN, true), wall.state(START.above()));
        wall.cells.put(START.north(), east);
        assertTrue(rack.edit(wall, START, base));
        var west = base.setValue(FACING, Direction.WEST);
        assertSame(west, wall.state(START));
        assertSame(west, wall.state(START.north()));
        assertSame(west.setValue(OPEN, true), wall.state(START.above()));
    }

    @Test void unavailableEdgesOrDeniedCellsAbortAndFailedWritesUndoOnlyOurChanges() {
        var rack = Oikos.WINE_RACKS.get("ebony_wine_rack");
        var closed = rack.defaultBlockState();
        var open = closed.setValue(OPEN, true);
        var wall = new Wall();
        for (int i = 0; i < 4; i++) wall.cells.put(START.east(i), closed);
        var initial = Map.copyOf(wall.cells);
        wall.unloaded = START.east(4);
        assertFalse(rack.edit(wall, START, open));
        wall.unloaded = null;
        wall.denied = START.east(3);
        assertFalse(rack.edit(wall, START, open));
        assertEquals(0, wall.writes);
        wall.denied = null;
        wall.refused = START.east(3);
        assertFalse(rack.edit(wall, START, open));
        assertEquals(initial, wall.cells);
        wall.replaced = START.east();
        assertFalse(rack.edit(wall, START, open));
        assertSame(Blocks.STONE, wall.state(wall.replaced).getBlock());
        assertSame(closed, wall.state(START));
        assertSame(closed, wall.state(START.east(2)));
    }
}
