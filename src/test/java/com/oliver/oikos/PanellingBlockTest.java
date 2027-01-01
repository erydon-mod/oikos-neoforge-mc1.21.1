package com.oliver.oikos;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.oliver.oikos.PanellingBlock.*;
import static com.oliver.oikos.PanellingBlock.Part.*;
import static org.junit.jupiter.api.Assertions.*;

class PanellingBlockTest {
    private static final BlockPos BASE = new BlockPos(12, 78, -3);

    @BeforeAll
    static void register() {
        BookshelfBlockTest.registerFurniture();
    }

    private static PanellingBlock panel(String wood, String style) {
        var id = ResourceLocation.fromNamespaceAndPath("oikos", wood + "_" + style + "_panelling");
        return assertInstanceOf(PanellingBlock.class, BuiltInRegistries.BLOCK.get(id));
    }

    @Test
    void selectionAndCollisionGrowFromTheBackWallInEighths() {
        assertEquals(9, Oikos.PANELLING.size());
        for (String wood : List.of("walnut", "oak", "ebony")) {
            for (String style : List.of("modern", "gothic", "georgian")) {
                var panel = panel(wood, style);
                assertTrue(Oikos.PANELLING.contains(panel));
                assertEquals(wood, panel.wood());
                assertEquals(style, panel.style());
                assertSame(panel, assertInstanceOf(BlockItem.class, panel.asItem()).getBlock());
                boolean carved = !style.equals("modern");
                assertEquals(carved, inlay(panel.defaultBlockState()));
                assertEquals(1, panel.defaultBlockState().getValue(LAYERS).intValue());
                assertEquals((carved ? 2 : 1) * 4 * 8 * 2 * 29, panel.getStateDefinition().getPossibleStates().size());
                for (var state : panel.getStateDefinition().getPossibleStates()) {
                    if (!singleWall(state)) continue;
                    var front = state.getValue(FACING);
                    double depth = state.getValue(LAYERS) / 8.0;
                    var expected = List.of(switch (front) {
                        case NORTH -> new AABB(0, 0, 1 - depth, 1, 1, 1);
                        case SOUTH -> new AABB(0, 0, 0, 1, 1, depth);
                        case WEST -> new AABB(1 - depth, 0, 0, 1, 1, 1);
                        case EAST -> new AABB(0, 0, 0, depth, 1, 1);
                        default -> throw new AssertionError(front);
                    });
                    assertEquals(expected, state.getShape(EmptyBlockGetter.INSTANCE, BASE).toAabbs());
                    assertEquals(expected, state.getCollisionShape(EmptyBlockGetter.INSTANCE, BASE).toAabbs());
                    assertFalse(state.hasBlockEntity());
                    assertEquals(carved, state.hasProperty(INLAY));
                    for (var rotation : Rotation.values()) {
                        assertSame(state.setValue(FACING, rotation.rotate(front)), state.rotate(rotation));
                    }
                    for (var mirror : Mirror.values()) {
                        assertSame(state.setValue(FACING, mirror.mirror(front)), state.mirror(mirror));
                    }
                }
            }
        }
    }

    @Test
    void touchingBoundariesSelectTheSupportAndPostHitsChooseTheClickedSide() {
        var panel = panel("oak", "georgian");
        var wall = new Wall();
        for (var side : Direction.values()) {
            var hit = Vec3.atCenterOf(BASE).relative(side, -.5);
            var corner = Vec3.atLowerCornerOf(BASE).add(side.getStepX() < 0 ? 1 : 0,
                    side.getStepY() < 0 ? 1 : 0, side.getStepZ() < 0 ? 1 : 0);
            for (var boundary : List.of(hit, corner, hit.relative(side, .0001))) {
                var face = requestedFace(BASE, side, boundary);
                assertEquals(side.getOpposite(), face);
                var placed = panel.placement(wall, BASE, face, Direction.NORTH, ItemStack.EMPTY);
                assertEquals(bit(face), faceMask(placed));
                assertEquals(1, placed.getValue(LAYERS));
                assertSame(SINGLE, storedPart(placed));
            }
            var post = Vec3.atCenterOf(BASE).relative(side, side.getAxis().isVertical() ? .5 : .125);
            assertEquals(side, requestedFace(BASE, side, post));
        }
    }

    @Test
    void centreTargetSelectsAllSixFacesWithoutObstructingTheGap() {
        var panel = panel("oak", "gothic");
        var stack = new ItemStack(panel);
        var building = new EntityCollisionContext(false, 0, stack, fluid -> false, null) {};
        var other = new EntityCollisionContext(false, 0, new ItemStack(panel("oak", "modern")), fluid -> false, null) {};
        var centre = Vec3.atCenterOf(BASE);
        for (var side : Direction.values()) {
            var wall = side.getAxis() == Direction.Axis.Z ? Direction.WEST : Direction.NORTH;
            var state = withFaces(panel.defaultBlockState(), bit(wall));
            var eye = centre.relative(side, 1.5);
            var target = state.getShape(EmptyBlockGetter.INSTANCE, BASE, building);
            var hit = target.clip(eye, centre, BASE);
            assertNotNull(hit);
            assertEquals(side, hit.getDirection());
            var face = requestedFace(BASE, hit.getDirection(), hit.getLocation());
            assertEquals(bit(side) | bit(wall), faceMask(edit(state, face, stack, true, false)));
            assertNull(state.getShape(EmptyBlockGetter.INSTANCE, BASE, other).clip(eye, centre, BASE));
            assertNull(state.getCollisionShape(EmptyBlockGetter.INSTANCE, BASE, building).clip(eye, centre, BASE));
        }
    }

    @Test
    void allFaceMasksRotateMirrorAndCollideOnlyWithTheOccupiedEighths() {
        var panel = panel("oak", "gothic");
        for (int mask = 1; mask <= 63; mask++) for (int depth = 1; depth <= 8; depth++) {
            var state = withFaces(panel.defaultBlockState().setValue(LAYERS, depth), mask);
            assertEquals(mask, faceMask(state));
            var shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BASE);
            assertSame(shape, state.getShape(EmptyBlockGetter.INSTANCE, BASE));
            for (var turn : Rotation.values()) {
                int expected = 0;
                for (var side : Direction.values()) if ((mask & bit(side)) != 0) expected |= bit(turn.rotate(side));
                assertEquals(expected, faceMask(state.rotate(turn)));
            }
            for (var mirror : Mirror.values()) {
                int expected = 0;
                for (var side : Direction.values()) if ((mask & bit(side)) != 0) expected |= bit(mirror.mirror(side));
                assertEquals(expected, faceMask(state.mirror(mirror)));
                assertSame(state, state.mirror(mirror).mirror(mirror));
            }
            var boxes = shape.toAabbs();
            for (int x=0; x<8; x++) for (int y=0; y<8; y++) for (int z=0; z<8; z++) {
                boolean inside = covers(state,Direction.WEST) && x < depth || covers(state,Direction.EAST) && x >= 8-depth
                        || covers(state,Direction.DOWN) && y < depth || covers(state,Direction.UP) && y >= 8-depth
                        || covers(state,Direction.NORTH) && z < depth || covers(state,Direction.SOUTH) && z >= 8-depth;
                boolean solid = false;
                for (var box : boxes) solid |= box.contains((x+.5)/8, (y+.5)/8, (z+.5)/8);
                assertEquals(inside,solid);
            }
        }
    }

    @Test
    void matchingClicksAddMissingFacesAndOnlyDirectSneakThickens() {
        var panel = panel("oak", "georgian");
        var stack = new ItemStack(panel);
        var otherWood = new ItemStack(panel("walnut", "georgian"));
        var otherStyle = new ItemStack(panel("oak", "gothic"));
        for (int mask = 1; mask <= 63; mask++) for (int depth = 1; depth <= 8; depth++) {
            var state = withFaces(panel.defaultBlockState().setValue(LAYERS, depth).setValue(INLAY, false).setValue(WATERLOGGED,true), mask);
            for (var side : Direction.values()) {
                assertNull(edit(state,side,stack,false,true));
                assertNull(edit(state,side,otherWood,true,true));
                assertNull(edit(state,side,otherStyle,true,false));
                var thick = edit(state,side,stack,true,true);
                if (depth == 8) assertNull(thick);
                else assertSame(state.setValue(LAYERS,depth+1),thick);
                var next = edit(state,side,stack,true,false);
                if (covers(state,side)) assertNull(next);
                else {
                    assertEquals(mask | bit(side), faceMask(next));
                    assertEquals(depth, next.getValue(LAYERS));
                    assertTrue(next.getValue(WATERLOGGED));
                    assertFalse(inlay(next));
                    assertSame(next, edit(state,side,stack,false,false));
                }
            }
        }
    }

    @Test
    void copiedCornersApplyOnlyToFreshCellsAndWaterComesFromTheDestination() {
        var panel = panel("oak","gothic");
        var wall = new Wall();
        var corner = withFaces(panel.defaultBlockState().setValue(INLAY,false).setValue(LAYERS,3), 1|8);
        var copy = copyPanel(corner);
        wall.blocks.put(BASE, Blocks.WATER.defaultBlockState());
        var placed = panel.placement(wall, BASE, Direction.EAST, Direction.NORTH, copy);
        assertEquals(faceMask(corner), faceMask(placed));
        assertTrue(placed.getValue(WATERLOGGED));
        // This fixture registers Oikos after vanilla has populated its state caches.
        placed.initCache();
        assertFalse(placed.getFluidState().isEmpty());
        assertEquals(3, placed.getValue(LAYERS));
        assertFalse(inlay(placed));
        var target = panel.defaultBlockState();
        assertSame(target.setValue(LAYERS,2), edit(target,Direction.EAST,copy,true,true));
        var extra = edit(target,Direction.EAST,copy,true,false);
        assertEquals(2|4, faceMask(extra));
        assertEquals(1, extra.getValue(LAYERS));
        assertTrue(inlay(extra));
    }

    @Test
    void wallsInTheSameCornerHaveIndependentHeightsAndRespectCaps() {
        var wall = new Wall();
        var single = panel("oak","gothic").defaultBlockState();
        var corner = withFaces(single, 2|4);
        wall.blocks.put(BASE, corner);
        wall.blocks.put(BASE.above(), single);
        wall.blocks.put(BASE.above(2), single.setValue(INLAY,false));
        assertEquals(DADO,profile(wall,BASE,corner,Direction.SOUTH));
        assertEquals(SINGLE,profile(wall,BASE,corner,Direction.EAST));
        assertEquals(MIDDLE,profile(wall,BASE.above(),single,Direction.SOUTH));
        assertEquals(CROWN,profile(wall,BASE.above(2),single,Direction.SOUTH));
        assertFalse(inlay(wall,BASE.above(),single,Direction.SOUTH));
        var cap = withFaces(corner,2|4|16);
        assertEquals(SINGLE,profile(wall,BASE,cap,Direction.SOUTH));
        assertEquals(SINGLE,profile(wall,BASE,cap,Direction.UP));
    }

    @Test
    void thickeningAnInteriorPanelSplitsTheRunUntilItsNeighboursCatchUp() {
        var panel = panel("oak", "georgian");
        var wall = new Wall();
        wall.blocks.put(BASE, panel.defaultBlockState().setValue(INLAY, false));
        for (int y = 1; y < 5; ++y) wall.place(y, panel, true);
        wall.expect(31);
        var stack = new ItemStack(panel);
        for (int y : List.of(2, 1, 3, 0, 4)) {
            var next = edit(wall.at(y), Direction.NORTH, stack, true, true);
            assertNotNull(next);
            wall.blocks.put(BASE.above(y), join(next, wall.at(y - 1), wall.at(y + 1)));
            wall.update(BASE.above(y), true);
            if (y == 2) {
                assertEquals(BOTTOM, storedPart(wall.at(0)));
                assertEquals(TOP, storedPart(wall.at(1)));
                assertEquals(SINGLE, storedPart(wall.at(2)));
                assertEquals(BOTTOM, storedPart(wall.at(3)));
                assertEquals(TOP, storedPart(wall.at(4)));
            }
        }
        wall.expect(31);
        for (int y = 0; y < 5; ++y) {
            assertEquals(2, wall.at(y).getValue(LAYERS).intValue());
            assertFalse(inlay(wall.at(y)));
        }
    }

    @Test
    void everyInsertionAndRemovalInASevenCellRunConvergesInEitherUpdateOrder() {
        var panel = panel("oak", "modern");
        for (boolean upwards : List.of(true, false)) {
            for (int mask = 0; mask < 128; mask++) {
                var wall = new Wall();
                for (int i = 0; i < 7; ++i) {
                    int y = upwards ? i : 6 - i;
                    if ((mask & (1 << y)) != 0) wall.place(y, panel, upwards);
                }
                wall.expect(mask);
                for (int y = 0; y < 7; ++y) {
                    boolean filled = (mask & (1 << y)) != 0;
                    if (filled) wall.remove(y, upwards);
                    else wall.place(y, panel, upwards);
                    wall.expect(mask ^ (1 << y));
                    if (filled) wall.place(y, panel, upwards);
                    else wall.remove(y, upwards);
                    wall.expect(mask);
                }
            }
        }
    }

    @Test
    void woodStyleFacingAndThicknessAllBreakTheVerticalRun() {
        var panel = panel("oak", "georgian");
        var state = panel.defaultBlockState();
        for (var other : List.of(panel("walnut", "georgian").defaultBlockState(),
                panel("oak", "gothic").defaultBlockState(), state.setValue(FACING, Direction.SOUTH), state.setValue(LAYERS, 2))) {
            assertSame(state, join(state, other, other));
            var wall = new Wall();
            wall.blocks.put(BASE.above(), withPart(other, TOP));
            assertNull(partner(wall, BASE, withPart(state, BOTTOM)));
        }
    }

    @Test
    void oppositeAnchorsJoinOnlyAtFullDepthAndOnTheSameAxis() {
        var panel = panel("oak", "georgian");
        for (var front : Direction.Plane.HORIZONTAL) {
            for (int depth = 1; depth <= 8; depth++) {
                var lower = panel.defaultBlockState().setValue(FACING, front).setValue(LAYERS, depth);
                var upper = lower.setValue(FACING, front.getOpposite()).setValue(INLAY, false);
                assertEquals(depth == 8, matches(lower, upper));
                assertFalse(matches(lower, upper.setValue(FACING, front.getClockWise())));
                var wall = new Wall();
                wall.blocks.put(BASE, lower);
                wall.blocks.put(BASE.above(), join(upper, lower, wall.at(2)));
                wall.update(BASE.above(), false);
                assertEquals(depth == 8 ? BOTTOM : SINGLE, storedPart(wall.at(0)));
                assertEquals(depth == 8 ? TOP : SINGLE, storedPart(wall.at(1)));
                assertEquals(depth == 8 ? BASE.above() : null, partner(wall, BASE, wall.at(0)));
                assertEquals(depth != 8, inlay(wall.at(0)));
                // Turning a full panel across the run should split the arch again.
                var turned = wall.at(1).setValue(FACING, front.getClockWise());
                wall.blocks.put(BASE.above(), join(turned, wall.at(0), wall.at(2)));
                wall.update(BASE.above(), false);
                assertEquals(SINGLE, storedPart(wall.at(0)));
                assertEquals(SINGLE, storedPart(wall.at(1)));
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"georgian", "gothic"})
    void onlyTheTwoPartsOfThisArchShareInlay(String style) {
        var panel = panel("walnut", style);
        var wall = new Wall();
        wall.blocks.put(BASE, panel.defaultBlockState().setValue(INLAY, false));
        wall.blocks.put(BASE.east(), panel.defaultBlockState());
        assertNull(partner(wall, BASE, wall.at(0)));
        for (int height = 2; height <= 6; height++) {
            wall.place(height - 1, panel, true);
            int foot = height - 2, head = height - 1;
            assertEquals(BASE.above(head), partner(wall, BASE.above(foot), wall.at(foot)));
            assertEquals(BASE.above(foot), partner(wall, BASE.above(head), wall.at(head)));
            for (int y = 0; y < foot; ++y) assertNull(partner(wall, BASE.above(y), wall.at(y)));
            assertFalse(inlay(wall.at(foot)));
            assertFalse(inlay(wall.at(head)));
        }
        // Inserting a new foot under an existing single also retains its inlay.
        var other = new Wall();
        other.blocks.put(BASE.above(), panel.defaultBlockState().setValue(INLAY, false));
        other.place(0, panel, false);
        assertFalse(inlay(other.at(0)));
        assertFalse(inlay(other.at(1)));
    }

    @Test
    void carvedFacesToggleWithOtherItemsButKeepTheMatchingPanelForLayering() {
        var empty = ItemStack.EMPTY;
        var stick = new ItemStack(Items.DEBUG_STICK);
        for (var panel : Oikos.PANELLING) {
            for (var state : panel.getStateDefinition().getPossibleStates()) {
                for (var face : Direction.values()) {
                    var part = storedPart(state);
                    boolean target = state.hasProperty(INLAY) && (covers(state, face) || covers(state, face.getOpposite()))
                            && (panel.style().equals("gothic") || part != DADO && part != EXTRA);
                    assertEquals(target, canToggle(state, face, true, empty, empty));
                    assertEquals(target, canToggle(state, face, false, empty, empty));
                    assertEquals(target, canToggle(state, face, false, new ItemStack(Items.STONE), empty));
                    assertFalse(canToggle(state, face, false, new ItemStack(panel), empty));
                    assertFalse(canToggle(state, face, false, new ItemStack(Items.WATER_BUCKET), empty));
                    assertFalse(canToggle(state, face, true, new ItemStack(Items.STONE), empty));
                    assertFalse(canToggle(state, face, true, stick, empty));
                    assertFalse(canToggle(state, face, true, empty, stick));
                }
            }
        }
    }

    private static final class Wall implements BlockGetter {
        private final Map<BlockPos, BlockState> blocks = new HashMap<>();

        BlockState at(int y) {
            return getBlockState(BASE.above(y));
        }

        void place(int y, PanellingBlock panel, boolean upwards) {
            var pos = BASE.above(y);
            blocks.put(pos, panel.placement(this, pos, Direction.SOUTH, Direction.SOUTH, ItemStack.EMPTY));
            update(pos, upwards);
        }

        void remove(int y, boolean upwards) {
            var pos = BASE.above(y);
            blocks.remove(pos);
            update(pos, upwards);
        }

        // Only changed neighbours can propagate another update. A full sweep
        // would mask stale parts left behind after a split or insertion.
        private void update(BlockPos pos, boolean upwards) {
            var queue = new ArrayDeque<BlockPos>();
            queue.add(pos);
            int updates = 0;
            while (!queue.isEmpty()) {
                assertTrue(++updates < 32, "Panel updates did not converge");
                var changed = queue.remove();
                var first = upwards ? Direction.UP : Direction.DOWN;
                for (var side : List.of(first, first.getOpposite())) {
                    var p = changed.relative(side);
                    var old = getBlockState(p);
                    if (!(old.getBlock() instanceof PanellingBlock)) continue;
                    var next = join(old, getBlockState(p.below()), getBlockState(p.above()));
                    if (old != next) {
                        blocks.put(p, next);
                        queue.add(p);
                    }
                }
            }
        }

        void expect(int mask) {
            for (int y = 0; y < 7; ++y) {
                if ((mask & (1 << y)) == 0) {
                    assertTrue(at(y).isAir());
                    continue;
                }
                int bottom = y, top = y;
                while (bottom > 0 && (mask & (1 << (bottom - 1))) != 0) bottom--;
                while ((mask & (1 << (top + 1))) != 0) top++;
                Part expected;
                if (top == bottom) expected = SINGLE;
                else if (top == bottom + 1) expected = y == bottom ? BOTTOM : TOP;
                else if (y == bottom) expected = DADO;
                else if (y == top) expected = CROWN;
                else expected = y == top - 1 ? MIDDLE : EXTRA;
                assertEquals(expected, storedPart(at(y)));
            }
        }

        public int getMinBuildHeight() { return -64; }
        public int getHeight() { return 384; }
        public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        public BlockState getBlockState(BlockPos pos) { return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState()); }
    }
}
