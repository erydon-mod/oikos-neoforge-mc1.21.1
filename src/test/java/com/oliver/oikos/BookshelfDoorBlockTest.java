package com.oliver.oikos;

import com.oliver.oikos.client.DoorTargeting;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.oliver.oikos.BookshelfDoorBlock.*;
import static net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN;
import static org.junit.jupiter.api.Assertions.*;

class BookshelfDoorBlockTest {
    private static final BlockPos ORIGIN = new BlockPos(-16, 64, 15);
    private static BlockState oak, walnut, ordinary;

    @BeforeAll
    static void registeredDoors() {
        BookshelfBlockTest.registerFurniture();
        oak = state("oak_leather_bookshelf_door");
        walnut = state("walnut_leather_bookshelf_door");
        ordinary = state("oak_leather_bookshelf");
    }

    private static BlockState state(String path) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("oikos", path)).defaultBlockState();
    }

    @Test
    void openAndCloseAnIrregularPanelAcrossSignedChunkEdgesWithoutMovingAdjacentShelves() {
        for (Direction front : Direction.Plane.HORIZONTAL) {
            var side = front.getClockWise();
            var closed = oak.setValue(FACING, front);
            var reversed = closed.setValue(FACING, front.getOpposite());
            var wall = new Wall();
            // A hollow rectangle with a projecting cell. Alternate the placement direction.
            for (int x = -2; x <= 2; x++) {
                for (int y = 0; y < 4; y++) {
                    if (Math.abs(x) == 2 || y == 0 || y == 3) {
                        wall.blocks.put(ORIGIN.relative(side, x).above(y), ((x + y) & 1) == 0 ? closed : reversed);
                    }
                }
            }
            BlockPos tip = ORIGIN.relative(side, 3).above(2);
            wall.blocks.put(tip, reversed);
            // Lowest Y wins, then lowest Z or X along that row, even with an overhang.
            var low = front.getAxis() == Direction.Axis.Z ? Direction.WEST : Direction.NORTH;
            var anchor = ORIGIN.relative(low, 2);
            wall.blocks.put(anchor, reversed);
            wall.blocks.put(anchor.above().relative(low), closed);
            var panel = Map.copyOf(wall.blocks);
            wall.blocks.put(ORIGIN.above(), ordinary.setValue(FACING, front));
            wall.blocks.put(ORIGIN.below(), walnut.setValue(FACING, front));
            wall.blocks.put(ORIGIN.above(4), closed.setValue(FACING, side));
            wall.blocks.put(ORIGIN.relative(front), closed);
            wall.blocks.put(ORIGIN.relative(front.getOpposite()), reversed);
            wall.blocks.put(ORIGIN.relative(side, 4).above(3), closed); // Diagonal contact only.
            assertFalse(togglePanel(wall, ORIGIN.above()));
            var swing = reversed.getValue(FACING);
            for (var clicked : List.of(ORIGIN, tip)) {
                var before = Map.copyOf(wall.blocks);
                assertTrue(togglePanel(wall, clicked));
                before.forEach((pos, state) -> {
                    var actual = wall.state(pos);
                    if (panel.containsKey(pos)) {
                        assertSame(state.setValue(OPEN, true).setValue(SWING_BACK, state.getValue(FACING) != swing), actual);
                        assertEquals(swing, openingSide(actual));
                    } else {
                        assertSame(state, actual, pos::toString);
                    }
                });
                assertTrue(togglePanel(wall, anchor));
                before.forEach((pos, state) -> assertSame(panel.containsKey(pos) ? reversed : state, wall.state(pos)));
            }
            assertEquals(4 * panel.size(), wall.writes);
        }
    }

    @Test
    void placementInheritsOnlyMatchingDoorFacingsInDownUpLeftRightOrder() {
        for (Direction front : Direction.Plane.HORIZONTAL) {
            var placed = oak.setValue(FACING, front);
            var reversed = placed.setValue(FACING, front.getOpposite());
            var left = ORIGIN.relative(front.getClockWise());
            var right = ORIGIN.relative(front.getCounterClockWise());
            var wall = new Wall();
            wall.blocks.put(ORIGIN.below(), ordinary.setValue(FACING, front.getOpposite()));
            wall.blocks.put(ORIGIN.above(), walnut.setValue(FACING, front.getOpposite()));
            wall.blocks.put(left, oak.setValue(FACING, front.getClockWise()));
            wall.blocks.put(ORIGIN.relative(front), reversed);
            assertSame(placed, alignPlacement(placed, wall, ORIGIN, Direction.NORTH));

            // Add neighbours in reverse priority. An open door passes on the physical swing side.
            wall.blocks.put(right, reversed.setValue(OPEN, true).setValue(SWING_BACK, true));
            assertSame(placed, alignPlacement(placed, wall, ORIGIN, Direction.NORTH));
            wall.blocks.put(right, reversed.setValue(OPEN, true));
            assertSame(reversed, alignPlacement(placed, wall, ORIGIN, Direction.NORTH));
            wall.blocks.put(left, placed);
            assertSame(placed, alignPlacement(placed, wall, ORIGIN, Direction.NORTH));
            wall.blocks.put(ORIGIN.above(), reversed);
            assertSame(reversed, alignPlacement(placed, wall, ORIGIN, Direction.NORTH));
            wall.blocks.put(ORIGIN.below(), placed);
            assertSame(placed, alignPlacement(placed, wall, ORIGIN, Direction.NORTH));
        }
    }

    @Test
    void topAndUndersidePassUseAndStackOnTheClickedDoorEvenFromTheSide() {
        for (Direction face : List.of(Direction.UP, Direction.DOWN)) {
            for (Direction front : Direction.Plane.HORIZONTAL) {
                for (boolean open : List.of(false, true)) {
                    var wall = new Wall();
                    var door = oak.setValue(FACING, front).setValue(OPEN, open).setValue(SWING_BACK, open);
                    var target = ORIGIN.relative(face);
                    var placed = oak.setValue(FACING, front.getClockWise());
                    wall.blocks.put(ORIGIN, door);
                    wall.blocks.put(target.relative(face), placed);
                    var at = Vec3.atCenterOf(ORIGIN).relative(face, .5).relative(openingSide(door), .48);
                    var hit = new BlockHitResult(at, face, ORIGIN, false);
                    assertEquals(InteractionResult.PASS, door.useWithoutItem(null, null, hit));
                    assertSame(oak.setValue(FACING, openingSide(door)), alignPlacement(placed, wall, target, face));
                    wall.blocks.put(ORIGIN, walnut.setValue(FACING, front));
                    assertSame(placed, alignPlacement(placed, wall, target, face));
                }
            }
        }
    }

    @Test
    void differentBindingsInTheSameWoodKeepIndependentFacingsFramesAndPanels() {
        for (String wood : List.of("walnut", "oak", "ebony")) {
            var leather = state(wood + "_leather_bookshelf_door").setValue(FACING, Direction.NORTH);
            var tawed = state(wood + "_alum_tawed_bookshelf_door").setValue(FACING, Direction.SOUTH);
            var wall = new Wall();
            var beside = ORIGIN.east();
            wall.blocks.put(ORIGIN, leather);
            assertSame(tawed, alignPlacement(tawed, wall, beside, Direction.NORTH));
            wall.blocks.put(beside, tawed);
            assertSame(leather, alignPlacement(leather, wall, ORIGIN, Direction.NORTH));
            assertSame(tawed, alignPlacement(tawed.setValue(FACING, Direction.NORTH), wall, beside.above(), Direction.NORTH));
            assertFalse(samePanel(leather, tawed));

            assertTrue(togglePanel(wall, beside));
            assertSame(leather, wall.state(ORIGIN));
            assertTrue(togglePanel(wall, ORIGIN));
            assertSame(tawed.setValue(OPEN, true), wall.state(beside));
            for (var pos : List.of(ORIGIN, beside)) {
                assertEquals(LEFT | RIGHT | TOP | BOTTOM, frameMask(wall.state(pos), wall, pos));
            }
            assertTrue(togglePanel(wall, beside));
            assertSame(leather.setValue(OPEN, true), wall.state(ORIGIN));
            assertSame(tawed, wall.state(beside));
        }
    }

    @Test
    void mixedOpenStatesFollowWhicheverDoorWasClicked() {
        var wall = new Wall();
        var closed = walnut.setValue(FACING, Direction.EAST);
        var open = walnut.setValue(FACING, Direction.WEST).setValue(OPEN, true);
        assertTrue(samePanel(open, closed));
        assertFalse(samePanel(open, ordinary));
        assertFalse(samePanel(open, oak.setValue(FACING, Direction.EAST)));
        for (boolean opening : List.of(true, false)) {
            wall.blocks.put(ORIGIN, closed);
            wall.blocks.put(ORIGIN.above(), open);
            assertTrue(togglePanel(wall, opening ? ORIGIN : ORIGIN.above()));
            assertSame(closed.setValue(OPEN, opening), wall.state(ORIGIN));
            assertSame(opening ? open.setValue(SWING_BACK, true) : closed, wall.state(ORIGIN.above()));
        }
    }

    @Test
    void largePanelHasNoSmallSizeOrRecursionLimitAndStopsAtWorldHeight() {
        var wall = new Wall();
        var door = oak.setValue(FACING, Direction.NORTH);
        for (int x = -128; x <= 128; x++) {
            for (int y = -64; y <= -32; y++) wall.blocks.put(new BlockPos(x, y, 16), door);
        }
        assertTrue(togglePanel(wall, new BlockPos(128, -64, 16)));
        assertTrue(wall.blocks.values().stream().allMatch(BookshelfDoorBlock::isOpen));
        assertTrue(togglePanel(wall, new BlockPos(-128, -32, 16)));
        assertTrue(wall.blocks.values().stream().allMatch(s -> s == door));
        assertEquals(2 * 257 * 33, wall.writes);
        var highest = new BlockPos(0, 319, 0);
        wall.blocks.put(highest, door);
        assertTrue(togglePanel(wall, highest));
    }

    @Test
    void toggleNeedsLoadedAndPermittedCellsAndCannotCloseOnAnOccupant() {
        var wall = new Wall();
        var door = oak.setValue(FACING, Direction.NORTH);
        var end = ORIGIN.east(4);
        for (int i = 0; i <= 4; i++) wall.blocks.put(ORIGIN.east(i),
                i % 2 == 0 ? door : door.setValue(FACING, Direction.SOUTH));
        var before = Map.copyOf(wall.blocks);
        wall.unloaded = ORIGIN.west();
        assertFalse(togglePanel(wall, end));
        wall.unloaded = null;
        wall.denied = end;
        assertFalse(togglePanel(wall, ORIGIN));
        assertEquals(0, wall.writes);
        assertEquals(before, wall.blocks);

        wall.denied = null;
        wall.occupant = new AABB(end);
        assertTrue(togglePanel(wall, ORIGIN.east()));
        var opened = Map.copyOf(wall.blocks);
        assertTrue(opened.values().stream().allMatch(s -> isOpen(s) && openingSide(s) == Direction.NORTH));
        assertFalse(togglePanel(wall, ORIGIN));
        assertEquals(opened, wall.blocks);
        assertEquals(5, wall.writes);
        wall.occupant = null;
        wall.failWrite = end;
        assertFalse(togglePanel(wall, ORIGIN));
        assertEquals(opened, wall.blocks, "a failed write must roll the other cells back");
        wall.failWrite = null;
        assertTrue(togglePanel(wall, end));
        before.keySet().forEach(pos -> assertSame(door, wall.state(pos)));
        // A failure half-way through opening must also restore any pre-existing mixed swing.
        wall.blocks.put(ORIGIN.east(), door.setValue(FACING, Direction.SOUTH).setValue(OPEN, true));
        var mixed = Map.copyOf(wall.blocks);
        wall.failWrite = end;
        assertFalse(togglePanel(wall, ORIGIN));
        assertEquals(mixed, wall.blocks);
    }

    @Test
    void standingPlayerCanCrossATwoHighOpeningAndCloseItByTheFrameFromEitherSide() {
        for (String name : BookshelfBlockTest.SHELVES) checkPassage(state(name + "_door"));
    }

    private static void checkPassage(BlockState door) {
        for (Direction front : Direction.Plane.HORIZONTAL) {
            var wall = new Wall();
            var closed = door.setValue(FACING, front);
            wall.blocks.put(ORIGIN, closed);
            wall.blocks.put(ORIGIN.above(), closed.setValue(FACING, front.getOpposite()));
            var beside = ORIGIN.relative(front).relative(front.getClockWise());
            wall.blocks.put(beside, Blocks.STONE.defaultBlockState());
            var center = Vec3.atCenterOf(ORIGIN);
            var hit = closed.getShape(wall, ORIGIN).clip(center.relative(front, 1),
                    center.relative(front.getOpposite(), 1), ORIGIN);
            assertNotNull(hit);
            assertEquals(front, hit.getDirection());
            assertTrue(togglePanel(wall, hit.getBlockPos()));

            var lower = wall.state(ORIGIN);
            var upper = wall.state(ORIGIN.above());
            assertEquals(front, openingSide(lower));
            assertEquals(front, openingSide(upper));
            var frame = Shapes.or(lower.getCollisionShape(wall, ORIGIN),
                    upper.getCollisionShape(wall, ORIGIN.above()).move(0, 1, 0));
            // Sweep the full passage in both directions, including close to each jamb.
            double foot = 3 / 64.0, halfWidth = .6f / 2;
            for (double across : new double[]{.5 - .14, .5, .5 + .14}) {
                double min = across - halfWidth, max = across + halfWidth;
                var passage = front.getAxis() == Direction.Axis.Z
                        ? Shapes.box(min, foot, -1, max, foot + 1.8f, 2)
                        : Shapes.box(-1, foot, min, 2, foot + 1.8f, max);
                assertFalse(Shapes.joinIsNotEmpty(frame, passage, BooleanOp.AND));
            }
            // The free jamb stays reachable from either side after the pull swings away.
            var jamb = center.relative(front.getCounterClockWise(), 30.5 / 64.0);
            wall.occupant = new AABB(ORIGIN.relative(front)); // Outside the opening, close to the leaf.
            for (var side : List.of(front.getOpposite(), front)) {
                if (side == front) assertTrue(togglePanel(wall, ORIGIN.above()));
                assertSame(lower, wall.state(ORIGIN));
                assertSame(side == front ? lower : upper, wall.state(ORIGIN.above()));
                var target = wall.state(ORIGIN).getShape(wall, ORIGIN).clip(
                        jamb.relative(side, 1), jamb.relative(side.getOpposite(), 1), ORIGIN);
                assertNotNull(target);
                assertEquals(side, target.getDirection());
                assertTrue(togglePanel(wall, target.getBlockPos()));
                assertSame(closed, wall.state(ORIGIN));
                assertSame(closed, wall.state(ORIGIN.above()));
            }
            assertSame(Blocks.STONE.defaultBlockState(), wall.state(beside));
            assertEquals(8, wall.writes);
        }
    }

    @Test
    void aPlayerCanTurnBothWaysAndCloseTheDoorFromTheRearPassage() {
        for (String name : BookshelfBlockTest.SHELVES) {
            for (Direction front : Direction.Plane.HORIZONTAL) {
                for (int width : List.of(1, 2, 3)) {
                    var wall = new Wall();
                    var door = state(name + "_door").setValue(FACING, front);
                    var along = front.getAxis() == Direction.Axis.Z ? Direction.EAST : Direction.SOUTH;
                    var last = ORIGIN.relative(along, width - 1);
                    for (int col = 0; col < width; col++) {
                        var at = ORIGIN.relative(along, col);
                        wall.blocks.put(at, door);
                        wall.blocks.put(at.above(), door.setValue(FACING, front.getOpposite()));
                    }
                    assertTrue(togglePanel(wall, last.above()));
                    // A player in the middle of the 3/4-block gap has 0.075 blocks of clearance.
                    var feet = Vec3.atBottomCenterOf(last).relative(front, -DoorSwing.DEPTH / 2);
                    var player = AABB.ofSize(feet.add(0, 1.8f / 2, 0), .6f, 1.8f, .6f);
                    assertSidePassage(wall, player, along, width);

                    var opened = Map.copyOf(wall.blocks);
                    wall.occupant = player.move(.08 * front.getStepX(), 0, .08 * front.getStepZ());
                    assertFalse(togglePanel(wall, ORIGIN));
                    assertEquals(opened, wall.blocks);
                    wall.occupant = player;
                    assertTrue(togglePanel(wall, last.above()));
                    wall.blocks.values().forEach(closed -> assertSame(door, closed));
                    assertSidePassage(wall, player, along, width);
                }
            }
        }
    }

    private static void assertSidePassage(Wall wall, AABB player, Direction along, int width) {
        for (var side : List.of(along, along.getOpposite())) {
            var sweep = player.expandTowards(width * side.getStepX(), 0, width * side.getStepZ());
            wall.blocks.forEach((pos, cell) -> {
                var local = sweep.move(-pos.getX(), -pos.getY(), -pos.getZ());
                assertFalse(Shapes.joinIsNotEmpty(cell.getCollisionShape(wall, pos),
                        Shapes.create(local), BooleanOp.AND), cell::toString);
            });
        }
    }

    @Test
    void narrowDoorsHingeOnTheFixedLeftAndWideDoorsKeepBothOuterLeaves() {
        assertEquals(58 / 64.0, DoorSwing.NARROW.width);
        assertEquals(0, DoorSwing.NARROW.cos, 1e-8);
        assertEquals(1, DoorSwing.NARROW.sin, 1e-8);
        assertEquals(.25, DoorSwing.DEPTH);
        for (Direction front : Direction.Plane.HORIZONTAL) {
            var left = front.getClockWise();
            var right = left.getOpposite();
            for (boolean back : List.of(false, true)) {
                var open = oak.setValue(FACING, front).setValue(OPEN, true).setValue(SWING_BACK, back);
                var neighbour = open.setValue(FACING, front.getOpposite()).setValue(SWING_BACK, !back);
                var outward = back ? front.getOpposite() : front;
                var ends = Map.of(LEFT, left, RIGHT, right, TOP, Direction.UP, BOTTOM, Direction.DOWN);
                for (int mask = 0; mask < 16; mask++) {
                    var wall = new Wall();
                    wall.blocks.put(ORIGIN, open);
                    for (var end : ends.entrySet()) {
                        if ((mask & end.getKey()) == 0) wall.blocks.put(ORIGIN.relative(end.getValue()), neighbour);
                    }
                    assertEquals(mask, frameMask(open, wall, ORIGIN));
                    var shape = open.getCollisionShape(wall, ORIGIN);
                    var outline = open.getShape(wall, ORIGIN);
                    var culling = open.getOcclusionShape(wall, ORIGIN);
                    var axis = front.getAxis();
                    var rear = Shapes.create(new AABB(0, 0, 0, 1, 1, 1).contract(
                            outward.getStepX() * DoorSwing.DEPTH, 0, outward.getStepZ() * DoorSwing.DEPTH));
                    for (var geometry : List.of(shape, outline, culling)) {
                        assertFalse(Shapes.joinIsNotEmpty(geometry, rear, BooleanOp.AND));
                    }
                    for (var dimension : Direction.Axis.values()) {
                        assertTrue(culling.min(dimension) >= 0 && culling.max(dimension) <= 1);
                    }
                    assertSame(shape, outline);
                    boolean leaves = (mask & (LEFT | RIGHT)) != 0;
                    for (var geometry : List.of(shape, outline)) {
                        assertEquals(leaves && outward.getAxisDirection() == Direction.AxisDirection.NEGATIVE,
                                geometry.min(axis) < 0);
                        assertEquals(leaves && outward.getAxisDirection() == Direction.AxisDirection.POSITIVE,
                                geometry.max(axis) > 1);
                    }
                    boolean single = (mask & (LEFT | RIGHT)) == (LEFT | RIGHT);
                    var swing = single ? DoorSwing.NARROW : DoorSwing.WIDE;
                    if (single) {
                        double projection = outward.getAxisDirection() == Direction.AxisDirection.POSITIVE
                                ? shape.max(axis) - 1 : -shape.min(axis);
                        assertEquals(58 / 64.0, projection, 1e-8);
                    }
                    for (var jamb : List.of(left, right)) {
                        // A single leaf hinges on the left viewed from the fixed swing side.
                        boolean present = single ? jamb == outward.getClockWise()
                                : (mask & (jamb == left ? LEFT : RIGHT)) != 0;
                        for (double fraction : new double[]{.5, .96}) {
                            double s = swing.width * fraction, t = DoorSwing.DEPTH / 2;
                            double projection = swing.sin * s + swing.cos * t;
                            var point = Vec3.atCenterOf(ORIGIN)
                                    .relative(jamb, .5 - (3 / 64.0 + swing.cos * s - swing.sin * t))
                                    .relative(outward, .5 + projection);
                            var from = point.relative(outward, .01);
                            var to = point.relative(outward.getOpposite(), .01);
                            assertEquals(present, shape.clip(from, to, ORIGIN) != null);
                            assertEquals(present, outline.clip(from, to, ORIGIN) != null);
                            assertNull(culling.clip(from, to, ORIGIN));
                        }
                    }
                }
            }
        }
    }

    @Test
    void aRectangularDoorChecksOneClosingSlabButNeverFillsAHoleInThePanel() {
        for (var front : Direction.Plane.HORIZONTAL) {
            var wall = new Wall();
            var along = front.getClockWise();
            var center = ORIGIN.relative(along).above();
            for (int i = 0; i < 3; i++) {
                for (int y = 0; y < 3; y++) {
                    wall.blocks.put(ORIGIN.relative(along, i).above(y), oak.setValue(FACING, front).setValue(OPEN, true));
                }
            }
            wall.occupant = AABB.ofSize(Vec3.atCenterOf(center).relative(front, .4), .1, .1, .1);
            assertFalse(togglePanel(wall, center.above()));
            assertEquals(1, wall.checks);
            assertEquals(0, wall.writes);
            wall.blocks.remove(center);
            wall.checks = 0;
            assertTrue(togglePanel(wall, center.above()));
            assertEquals(8, wall.checks);
            assertEquals(8, wall.writes);
        }
    }

    @Test
    void targetingReusesEmptyCellsOnlyAlongOneRayAndRetainsInsideHits() {
        for (var front : Direction.Plane.HORIZONTAL) {
            var wall = new Wall();
            var eye = Vec3.atCenterOf(ORIGIN);
            var end = eye.relative(front, 5);
            var miss = pickThroughAir(wall, eye, end, front);
            assertEquals(end, miss.getLocation());
            // First 3x3 ring costs eight, the next four and then three
            // per step. Cell coordinates cross a chunk boundary here.
            // One upward lookup per visited voxel targets low lamps and sloping stair undersides.
            assertTrue(wall.reads <= 24 + 6, () -> "redundant probes: " + wall.reads);
            var open = oak.setValue(FACING, front).setValue(OPEN, true);
            wall.blocks.put(ORIGIN, open);
            // Start inside the projecting single-width door. Both the
            // vanilla shape and the cached representation must agree.
            var from = eye.relative(front, .9).relative(front.getClockWise(), .55);
            var to = from.relative(front, 2);
            var expected = open.getShape(wall, ORIGIN).clip(from, to, ORIGIN);
            assertNotNull(expected);
            assertTrue(expected.isInside());
            var hit = pickThroughAir(wall, from, to, front);
            assertEquals(expected.getLocation(), hit.getLocation());
            assertEquals(expected.getDirection(), hit.getDirection());
            assertEquals(ORIGIN, hit.getBlockPos());
            assertTrue(hit.isInside());
        }
    }

    @Test
    void raysParallelToTheWallPickEitherFaceFromHingeToPullAndUseTheOwningJamb() {
        for (Direction front : Direction.Plane.HORIZONTAL) {
            for (boolean back : List.of(false, true)) {
                var open = oak.setValue(FACING, front).setValue(OPEN, true).setValue(SWING_BACK, back);
                var outward = openingSide(open);
                var left = outward.getClockWise();
                for (int sides : List.of(LEFT, RIGHT, LEFT | RIGHT)) {
                    var wall = new Wall();
                    wall.blocks.put(ORIGIN, open);
                    var jamb = (sides & LEFT) != 0 ? left : left.getOpposite();
                    boolean single = sides == (LEFT | RIGHT);
                    if (!single) wall.blocks.put(ORIGIN.relative(jamb.getOpposite()), open);
                    var swing = single ? DoorSwing.NARROW : DoorSwing.WIDE;
                    for (double fraction : new double[]{.05, .5, .98}) {
                        double s = swing.width * fraction, t = DoorSwing.DEPTH / 2;
                        var point = Vec3.atCenterOf(ORIGIN)
                                .relative(jamb, .5 - (3 / 64.0 + swing.cos * s - swing.sin * t))
                                .relative(outward, .5 + swing.sin * s + swing.cos * t);
                        for (Direction view : List.of(jamb, jamb.getOpposite())) {
                            var eye = point.relative(view, -.48);
                            var hit = pickThroughAir(wall, eye, point.relative(view, .48), view);
                            assertEquals(HitResult.Type.BLOCK, hit.getType());
                            assertEquals(ORIGIN, hit.getBlockPos());
                            assertEquals(view.getOpposite(), hit.getDirection());
                            var exact = open.getShape(wall, ORIGIN).clip(eye, point, ORIGIN);
                            assertNotNull(exact);
                            assertEquals(exact.getLocation(), hit.getLocation());

                            var use = DoorTargeting.interactionHit(wall, hit);
                            assertEquals(ORIGIN, use.getBlockPos());
                            assertEquals(hit.getDirection(), use.getDirection());
                            assertEquals(Vec3.atCenterOf(ORIGIN).relative(outward, .5).relative(jamb, .5 - 1.5 / 64),
                                    use.getLocation());
                            assertSame(use, DoorTargeting.interactionHit(wall, use));
                        }
                    }
                }
            }
        }
    }

    @Test
    void diagonalTipCanBePickedButNeverThroughANearerWall() {
        for (Direction front : Direction.Plane.HORIZONTAL) {
            var wall = new Wall();
            var door = walnut.setValue(FACING, front).setValue(OPEN, true);
            wall.blocks.put(ORIGIN, door);
            var jamb = front.getClockWise();
            var center = Vec3.atCenterOf(ORIGIN);
            // Neither the owner nor the cell directly in front of it is crossed.
            var eye = center.relative(jamb, .60).relative(front, 2.25);
            var end = eye.relative(front, -1.5);
            var tip = pickThroughAir(wall, eye, end, front.getOpposite());
            assertEquals(ORIGIN, tip.getBlockPos());
            assertEquals(front, tip.getDirection());
            assertEquals(1.75 - DoorSwing.NARROW.width, eye.distanceTo(tip.getLocation()), 1e-7);

            var stop = eye.relative(front, -.5);
            var wallHit = new BlockHitResult(stop, front, BlockPos.containing(stop), false);
            assertSame(wallHit, DoorTargeting.pick(wall, eye, wallHit, null));
            assertSame(wallHit, DoorTargeting.interactionHit(wall, wallHit));
            assertEquals(HitResult.Type.MISS, pickThroughAir(wall, eye, stop, front.getOpposite()).getType());

            // From behind, vanilla can test the owner before the obstructing block.
            var stone = ORIGIN.relative(front);
            wall.blocks.put(stone, Blocks.STONE.defaultBlockState());
            var behind = center.relative(jamb, .3);
            var through = center.relative(jamb, .58).relative(front, 1.45);
            var leaf = door.getShape(wall, ORIGIN).clip(behind, through, ORIGIN);
            assertNotNull(leaf);
            var blocked = DoorTargeting.pick(wall, behind, leaf, null);
            assertEquals(stone, blocked.getBlockPos());
            assertEquals(front.getOpposite(), blocked.getDirection());
        }
    }

    private static BlockHitResult pickThroughAir(Wall wall, Vec3 eye, Vec3 end, Direction view) {
        var miss = BlockHitResult.miss(end, view, BlockPos.containing(end));
        return DoorTargeting.pick(wall, eye, miss, null);
    }

    @Test
    void bothSidesOfTheClosedPanelAndEveryOpenFrameMaskHaveMatchingHitAndCollisionShapes() {
        for (Direction front : Direction.Plane.HORIZONTAL) {
            var closed = walnut.setValue(FACING, front);
            var open = closed.setValue(OPEN, true);
            var wall = new Wall();
            wall.blocks.put(ORIGIN, closed);
            var center = Vec3.atCenterOf(ORIGIN);
            assertTrue(Block.isShapeFullBlock(ordinary.getCollisionShape(wall, ORIGIN)));
            assertFalse(closed.isRedstoneConductor(wall, ORIGIN));
            assertFalse(closed.isSuffocating(wall, ORIGIN));
            assertFalse(closed.isViewBlocking(wall, ORIGIN));
            assertTrue(closed.propagatesSkylightDown(wall, ORIGIN));
            assertEquals(0, closed.getLightBlock(wall, ORIGIN));
            var slab = new AABB(0, 0, 0, 1, 1, 1).contract(
                    -front.getStepX() * .75, 0, -front.getStepZ() * .75);
            for (var cell : List.of(closed, closed.setValue(SWING_BACK, true))) {
                assertEquals(front, openingSide(cell));
                assertEquals(List.of(slab), cell.getCollisionShape(wall, ORIGIN).toAabbs());
                assertEquals(List.of(slab), cell.getShape(wall, ORIGIN).toAabbs());
                assertEquals(List.of(slab), cell.getOcclusionShape(wall, ORIGIN).toAabbs());
            }
            checkRays(closed.getShape(wall, ORIGIN), front, center, true);

            var ends = Map.of(LEFT, front.getClockWise(), RIGHT, front.getCounterClockWise(),
                    TOP, Direction.UP, BOTTOM, Direction.DOWN);
            wall.blocks.put(ORIGIN, open);
            assertFalse(open.canOcclude());
            assertFalse(open.canBeReplaced());
            assertFalse(open.canBeReplaced((net.minecraft.world.item.context.BlockPlaceContext) null));
            var stone = ORIGIN.relative(front);
            wall.blocks.put(stone, Blocks.STONE.defaultBlockState());
            for (int mask = 0; mask < 16; mask++) {
                for (var end : ends.entrySet()) {
                    wall.blocks.put(ORIGIN.relative(end.getValue()), (mask & end.getKey()) == 0
                            ? open.setValue(FACING, front.getOpposite()).setValue(SWING_BACK, true) : closed);
                }
                assertEquals(mask, frameMask(open, wall, ORIGIN));
                assertTrue(Block.shouldRenderFace(wall.state(stone), wall, stone, front.getOpposite(), ORIGIN));
                assertFalse(open.isRedstoneConductor(wall, ORIGIN));
                assertEquals(0, open.getLightBlock(wall, ORIGIN));
                var outline = open.getShape(wall, ORIGIN);
                var collision = open.getCollisionShape(wall, ORIGIN);
                var culling = open.getOcclusionShape(wall, ORIGIN);
                assertTrue(culling.isEmpty(), "Open frames never cull a neighbour during lighting");
                for (var shape : List.of(outline, collision)) {
                    assertEquals(mask == 0, shape.isEmpty());
                    checkRays(shape, front, center, false);
                    for (var end : ends.entrySet()) {
                        checkRays(shape, front, center.relative(end.getValue(), 31 / 64.0), (mask & end.getKey()) != 0);
                    }
                }
                // The pull is on the moving leaf. No invisible target stays beside either jamb.
                for (var edge : List.of(ends.get(LEFT), ends.get(RIGHT))) {
                    var oldPull = center.relative(edge, 28 / 64.0).relative(Direction.UP, 22 / 64.0);
                    checkRays(outline, front, oldPull, false);
                    checkRays(collision, front, oldPull, false);
                }
            }
        }
    }

    private static void checkRays(VoxelShape shape, Direction front, Vec3 point, boolean hit) {
        for (var side : List.of(front, front.getOpposite())) {
            // Stay inside the frame, independently of any outward-projecting leaves.
            var result = shape.clip(point.relative(side, .495), point.relative(side.getOpposite(), .495), ORIGIN);
            assertEquals(hit, result != null, () -> side + " at " + point + " in " + shape);
        }
    }

    @Test
    void panelDoorsGrowFromOneBlockAndLeaveOneOrTwoPhysicalLeaves() {
        for (var door : Oikos.PANEL_DOORS) for (var face : Direction.Plane.HORIZONTAL) {
            var right = face.getCounterClockWise();
            for (var mount : PanelDoorBlock.Mount.values()) for (int width : new int[]{1,2,3,6}) {
                var wall = new Wall();
                var initial = door.defaultBlockState().setValue(FACING, face).setValue(PanelDoorBlock.OFFSET, mount);
                assertEquals(15, frameMask(initial, wall, ORIGIN));
                for (int col = 0; col < width; col++) {
                    var base = ORIGIN.relative(right, col);
                    if (col != 0) assertSame(initial, door.placement(wall, base, right, right));
                    wall.blocks.put(base, initial);
                    assertSame(initial, door.placement(wall, base.above(), Direction.UP, right));
                    wall.blocks.put(base.above(), initial.setValue(PanellingBlock.PART, PanellingBlock.Part.TOP));
                }
                var last = ORIGIN.relative(right, width-1);
                var middle = Vec3.atCenterOf(ORIGIN).relative(right, (width-1)/2.0)
                        .relative(face, .5-mount.depth/64.0);
                var player = new AABB(middle.x-.3, ORIGIN.getY(), middle.z-.3,
                        middle.x+.3, ORIGIN.getY()+1.8, middle.z+.3).inflate(
                        Math.abs(face.getStepX())*1.2,0,Math.abs(face.getStepZ())*1.2);
                wall.denied = last.above();
                assertFalse(togglePanel(wall, ORIGIN));
                assertEquals(0, wall.writes);
                wall.denied = null;
                assertTrue(togglePanel(wall, last));
                int leaves = 0;
                for (var cell : wall.blocks.entrySet()) {
                    assertTrue(isOpen(cell.getValue()));
                    var pos = cell.getKey();
                    var shape = cell.getValue().getCollisionShape(wall, pos);
                    for (var box : shape.toAabbs()) assertFalse(box.move(pos).intersects(player));
                    if (pos.getY() != ORIGIN.getY()) continue;
                    if (pos.equals(ORIGIN) || pos.equals(last)) {
                        leaves++;
                        var toward = pos.equals(ORIGIN) ? right.getOpposite() : right;
                        var probe = Vec3.atCenterOf(pos).relative(toward, .375).relative(face, 1-mount.depth/64.0);
                        assertTrue(shape.toAabbs().stream().anyMatch(box -> box.move(pos).contains(probe)));
                    } else assertTrue(shape.isEmpty());
                }
                assertEquals(Math.min(width, 2), leaves);
                wall.occupant = player;
                assertFalse(togglePanel(wall, ORIGIN));
                wall.occupant = null;
                assertTrue(togglePanel(wall, last.above()));
                assertTrue(wall.blocks.values().stream().noneMatch(BookshelfDoorBlock::isOpen));
                var moved = initial.cycle(PanelDoorBlock.OFFSET);
                assertTrue(editPanel(wall, ORIGIN, moved));
                assertTrue(wall.blocks.values().stream().allMatch(s -> s.getValue(PanelDoorBlock.OFFSET) == moved.getValue(PanelDoorBlock.OFFSET)));
                assertEquals(PanellingBlock.Part.TOP,wall.state(last.above()).getValue(PanellingBlock.PART));
            }
        }
    }

    @Test void turningAnAssemblyKeepsItsWidthAndClosesOnlyTheIntendedPassage() {
        var door = Oikos.PANEL_DOORS.get(0).defaultBlockState();
        var wall = new Wall();
        wall.blocks.put(ORIGIN, door);
        wall.blocks.put(ORIGIN.west(), door);
        wall.blocks.put(ORIGIN.east(), door.setValue(PanelDoorBlock.OFFSET,PanelDoorBlock.Mount.FRONT));
        assertTrue(editPanel(wall, ORIGIN, door.setValue(FACING,Direction.EAST)));
        assertEquals(Direction.SOUTH,wall.state(ORIGIN).getValue(FACING));
        assertSame(wall.state(ORIGIN),wall.state(ORIGIN.west()));
        assertEquals(Direction.NORTH,wall.state(ORIGIN.east()).getValue(FACING));
        wall.blocks.clear();
        for (var offset : List.of(PanelDoorBlock.Mount.ARCH, PanelDoorBlock.Mount.REVEAL, PanelDoorBlock.Mount.ARCH_CENTRE)) {
            var inset = door.setValue(PanelDoorBlock.OFFSET,offset);
            wall.blocks.put(ORIGIN,inset);
            assertEquals(offset.depth, PanelDoorBlock.depth(wall, ORIGIN, inset));
            var eye = Vec3.atCenterOf(ORIGIN).relative(Direction.NORTH,2);
            var end = eye.relative(Direction.SOUTH,5);
            var hit = pickThroughAir(wall,eye,end,Direction.SOUTH);
            assertEquals(HitResult.Type.BLOCK, hit.getType());
            assertEquals(ORIGIN,hit.getBlockPos());
            assertEquals(ORIGIN.getZ()+(offset.depth-4)/64.0,hit.getLocation().z,1e-6);
            assertEquals(ORIGIN.getZ()+1,DoorTargeting.interactionHit(wall,hit).getLocation().z,1e-6);
        }
    }

    @Test void changingOffsetJoinsCarvingsAndOpenStateAcrossTheNewSeam() {
        var wall = new Wall();
        var door = Oikos.PANEL_DOORS.get(0).defaultBlockState();
        var other = door.setValue(PanelDoorBlock.OFFSET, PanelDoorBlock.Mount.FRONT).setValue(OPEN, true);
        wall.blocks.put(ORIGIN, door);
        wall.blocks.put(ORIGIN.above(), other);
        wall.blocks.put(ORIGIN.above().east(), other);
        wall.denied = ORIGIN.above().east();
        assertFalse(editPanel(wall, ORIGIN, other.setValue(OPEN, false)));
        assertEquals(0, wall.writes);
        wall.denied = null;
        assertTrue(editPanel(wall, ORIGIN, other.setValue(OPEN, false)));
        assertEquals(PanellingBlock.Part.BOTTOM, wall.state(ORIGIN).getValue(PanellingBlock.PART));
        assertEquals(PanellingBlock.Part.TOP, wall.state(ORIGIN.above()).getValue(PanellingBlock.PART));
        assertEquals(PanellingBlock.Part.SINGLE, wall.state(ORIGIN.above().east()).getValue(PanellingBlock.PART));
        assertTrue(wall.blocks.values().stream().noneMatch(BookshelfDoorBlock::isOpen));
        assertTrue(togglePanel(wall, ORIGIN.above().east()));
        assertTrue(wall.blocks.values().stream().allMatch(BookshelfDoorBlock::isOpen));
    }

    @Test void remountAndClosureCheckTheActualGeorgianTimberPosition() {
        for (var front : Direction.Plane.HORIZONTAL) {
            var wall = new Wall();
            var door = state("oak_modern_panel_door").setValue(FACING, front);
            var flush = door.setValue(PanelDoorBlock.OFFSET, PanelDoorBlock.Mount.ARCH);
            var behind = ORIGIN.relative(front.getOpposite());
            var frame = state("walnut_georgian_arch");
            wall.blocks.put(ORIGIN, door);
            wall.blocks.put(behind, frame.setValue(FACING, front.getClockWise()));
            assertEquals(68, PanelDoorBlock.depth(wall, ORIGIN, flush));
            wall.blocks.put(behind, frame.setValue(FACING, front.getOpposite()));
            assertEquals(64, PanelDoorBlock.depth(wall, ORIGIN, flush));

            // Inside the projecting front half of the leaf, outside the ordinary arch mount.
            var atJamb = AABB.ofSize(Vec3.atCenterOf(ORIGIN).relative(front,-30/64.),.01,.1,.01);
            wall.occupant = atJamb;
            assertFalse(editPanel(wall,ORIGIN,flush));
            assertSame(door, wall.state(ORIGIN));
            wall.occupant = null;
            assertTrue(editPanel(wall,ORIGIN,flush));
            assertTrue(togglePanel(wall,ORIGIN));
            wall.occupant = atJamb;
            assertFalse(togglePanel(wall,ORIGIN));
            // Clear of the rear timber face, still within the ordinary mount.
            var behindJamb = AABB.ofSize(Vec3.atCenterOf(ORIGIN).relative(front,-38/64.),.01,.1,.01);
            wall.occupant = behindJamb;
            assertTrue(togglePanel(wall,ORIGIN));
            assertSame(flush, wall.state(ORIGIN));

            // A missing arch section changes only that leaf's depth, whichever half was clicked.
            var across = front.getClockWise();
            var other = ORIGIN.relative(across);
            wall.blocks.put(other,flush);
            assertTrue(togglePanel(wall,other));
            wall.occupant = atJamb;
            assertFalse(togglePanel(wall,other));
            wall.occupant = behindJamb.move(across.getStepX(),0,across.getStepZ());
            assertFalse(togglePanel(wall,ORIGIN));
            wall.occupant = behindJamb;
            assertTrue(togglePanel(wall,other));
        }
    }

    @Test void archOffsetChecksBothSidesOfTheRevealBeforeMovingTheWholeDoor() {
        for (var offset : List.of(PanelDoorBlock.Mount.ARCH, PanelDoorBlock.Mount.REVEAL, PanelDoorBlock.Mount.ARCH_CENTRE)) {
            var wall = new Wall();
            var door = Oikos.PANEL_DOORS.get(0).defaultBlockState().setValue(FACING, Direction.NORTH);
            var inset = door.setValue(PanelDoorBlock.OFFSET, offset);
            wall.blocks.put(ORIGIN, door);
            wall.blocks.put(ORIGIN.east(), door);
            wall.denied = ORIGIN.east().south();
            assertFalse(editPanel(wall, ORIGIN, inset));
            assertEquals(0, wall.writes);
            wall.denied = null;
            assertTrue(editPanel(wall, ORIGIN, inset));
            wall.unloaded = ORIGIN.south();
            assertFalse(togglePanel(wall, ORIGIN.east()));
            wall.unloaded = null;
            wall.denied = ORIGIN.north();
            assertFalse(editPanel(wall, ORIGIN.east(), inset.setValue(FACING, Direction.EAST)));
            assertEquals(2, wall.writes);
            assertSame(inset, wall.state(ORIGIN));
            assertSame(inset, wall.state(ORIGIN.east()));
        }
    }

    @Test void furnitureEditsStopAtGapsChangesOfDepthAndProtectedPieces() {
        var desk = state("oak_georgian_dressing_table").setValue(FACING,Direction.NORTH);
        var mirror = state("walnut_gothic_mirror").setValue(FACING,Direction.NORTH);
        var table = state("walnut_modern_table");
        for (var original : List.of(desk,mirror,table)) {
            var wall = new Wall();
            var target = original == table ? table.cycle(TableBlock.HEIGHT) : original.setValue(FACING,Direction.EAST);
            var end = ORIGIN.east(3);
            for (int i=0; i<=3; i++) wall.blocks.put(ORIGIN.east(i),original);
            wall.blocks.put(ORIGIN.east(5),original);
            if (original == mirror) {
                wall.blocks.put(ORIGIN.above(),mirror);
                wall.blocks.put(ORIGIN.west(),mirror);
                wall.blocks.put(ORIGIN.west().south(),state("oak_georgian_panelling").setValue(FACING,Direction.NORTH));
            }
            if (original == table) wall.blocks.put(ORIGIN.south(),table);
            wall.denied = end;
            assertFalse(FurnitureCluster.edit(wall,ORIGIN,target));
            assertEquals(0,wall.writes);
            wall.denied = null;
            wall.failWrite = end;
            assertFalse(FurnitureCluster.edit(wall,ORIGIN,target));
            assertSame(original,wall.state(ORIGIN));
            wall.failWrite = null;
            assertTrue(FurnitureCluster.edit(wall,ORIGIN,target));
            assertSame(original,wall.state(ORIGIN.east(5)));
            for (int i=0; i<=3; i++) assertSame(original == table ? target : original.setValue(FACING,Direction.SOUTH),
                    wall.state(ORIGIN.east(i)));
            if (original == mirror) {
                assertSame(mirror,wall.state(ORIGIN.west()));
                assertSame(wall.state(ORIGIN),wall.state(ORIGIN.above()));
            }
            if (original == table) assertSame(target,wall.state(ORIGIN.south()));
        }
    }

    /** In-memory block and permission queries. The production code performs the entire traversal. */
    private static final class Wall implements PanelAccess, BlockGetter {
        final Map<BlockPos, BlockState> blocks = new HashMap<>();
        BlockPos unloaded, denied, failWrite;
        AABB occupant;
        int writes, reads, checks;

        public int getMinBuildHeight() { return -64; }
        public int getHeight() { return 384; }
        public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        public FluidState getFluidState(BlockPos pos) { return state(pos).getFluidState(); }
        public BlockState getBlockState(BlockPos pos) { reads++; return state(pos); }
        public boolean inBounds(BlockPos pos) { return !isOutsideBuildHeight(pos); }
        public boolean loaded(BlockPos pos) { return !pos.equals(unloaded); }
        public boolean mayModify(BlockPos pos) { return !pos.equals(denied); }
        public boolean occupied(AABB closing) {
            checks++;
            return occupant != null && closing.intersects(occupant);
        }

        public BlockState state(BlockPos pos) {
            assertTrue(inBounds(pos) && loaded(pos), pos::toString);
            return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState());
        }

        public boolean set(BlockPos pos, BlockState state) {
            if (pos.equals(failWrite)) return false;
            writes++;
            blocks.put(pos.immutable(), state);
            return true;
        }
    }
}
