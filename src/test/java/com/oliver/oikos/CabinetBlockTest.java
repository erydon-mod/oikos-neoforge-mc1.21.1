package com.oliver.oikos;

import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.oliver.oikos.CabinetBlock.*;
import static com.oliver.oikos.CabinetBlock.Part.*;
import static org.junit.jupiter.api.Assertions.*;

class CabinetBlockTest {
    private static final BlockPos ORIGIN = new BlockPos(-4, 79, 6);

    @BeforeAll
    static void register() {
        BookshelfBlockTest.registerFurniture();
    }

    private static CabinetBlock cabinet(String wood, String style) {
        var id = ResourceLocation.fromNamespaceAndPath("oikos", wood + "_" + style + "_cabinet");
        return assertInstanceOf(CabinetBlock.class, BuiltInRegistries.BLOCK.get(id));
    }

    @Test
    void allEightFinishesAreOrdinaryBlocksAndOnlyCarvedDesignsCarryInlay() {
        assertEquals(12, Oikos.CABINETS.size());
        assertFalse(BuiltInRegistries.BLOCK_ENTITY_TYPE.containsKey(ResourceLocation.fromNamespaceAndPath("oikos", "cabinet")));
        for (String wood : List.of("walnut", "oak", "ebony")) {
            for (String style : List.of("modern", "georgian", "gothic", "glazed")) {
                var cabinet = cabinet(wood, style);
                boolean carved = style.equals("georgian") || style.equals("gothic");
                assertEquals(wood, cabinet.wood());
                assertEquals(style, cabinet.style());
                assertSame(cabinet, assertInstanceOf(BlockItem.class, cabinet.asItem()).getBlock());
                assertEquals(7 * 4 * 2 * 10 * (carved ? 2 : 1), cabinet.getStateDefinition().getPossibleStates().size());
                assertEquals(carved, inlay(cabinet.defaultBlockState()));
                assertFalse(cabinet.defaultBlockState().getValue(OPEN));
                for (var state : cabinet.getStateDefinition().getPossibleStates()) {
                    assertEquals(carved, state.hasProperty(INLAY));
                    assertFalse(state.hasBlockEntity());
                    assertFalse(state.hasAnalogOutputSignal());
                    assertEquals(RenderShape.MODEL, state.getRenderShape());
                    for (var rotation : Rotation.values()) {
                        assertSame(state.setValue(FACING, rotation.rotate(state.getValue(FACING))), state.rotate(rotation));
                    }
                    for (var mirror : Mirror.values()) {
                        assertSame(state.setValue(FACING, mirror.mirror(state.getValue(FACING))), state.mirror(mirror));
                    }
                }
            }
        }
    }

    @Test
    void extendingEitherEndInheritsFacingAndKeepsTheExistingDisplay() {
        var cabinet = cabinet("oak", "georgian");
        for (Direction front : Direction.Plane.HORIZONTAL) {
            for (int initial : List.of(0, 1)) {
                var stack = new StackView();
                stack.place(initial, cabinet, front.getOpposite());
                stack.edit(initial, INLAY);
                stack.edit(initial, OPEN);
                stack.set(initial, stack.at(initial).setValue(DISPLAY, 9));
                stack.place(1 - initial, cabinet, front);
                stack.expect(0, LOWER, UPPER);
                assertEquals(front, stack.at(0).getValue(FACING));
                assertEquals(front, stack.at(1).getValue(FACING));
                int top = initial == 0 ? 0 : 9;
                stack.expectFront(0, true, initial == 0 ? 9 : 2, false);
                stack.expectFront(1, true, top, false);

                stack.place(2, cabinet, front);
                stack.expect(0, BASE, MIDDLE, CROWN);
                int crown = initial == 0 ? 1 : 0;
                stack.expectFront(0, true, initial == 0 ? 9 : 2, false);
                stack.expectFront(1, true, top, false);
                stack.expectFront(2, true, crown, false);
                stack.edit(1, OPEN);
                stack.edit(2, INLAY);
                stack.set(0, stack.at(0).setValue(DISPLAY, 3));
                stack.expectFront(0, true, 3, false);
                stack.expectFront(1, false, top, true);
                stack.expectFront(2, false, crown, true);

                stack.set(0, Blocks.AIR.defaultBlockState());
                stack.expect(1, LOWER, UPPER);
                stack.expectFront(1, false, top, true);
                stack.expectFront(2, false, crown, true);
            }
        }
    }

    @Test
    void extendingBelowThePairAddsAnIndependentSingleWithAComplementaryDisplay() {
        var cabinet = cabinet("walnut", "gothic");
        var stack = new StackView();
        stack.place(2, cabinet, Direction.SOUTH);
        stack.place(3, cabinet, Direction.SOUTH);
        stack.edit(3, OPEN);
        stack.edit(2, INLAY);
        stack.place(1, cabinet, Direction.NORTH);
        stack.place(0, cabinet, Direction.NORTH);
        stack.expect(0, BASE, EXTRA, MIDDLE, CROWN);
        stack.expectFront(0, false, 2, true);
        stack.expectFront(1, false, 9, true);
        stack.expectFront(2, true, 0, false);
        stack.expectFront(3, true, 1, false);
    }

    @Test
    void onlyTheTopTwoPairAndRegroupingStopsAtChangesOfFacingStyleOrWood() {
        var cabinet = cabinet("oak", "glazed");
        for (Direction front : Direction.Plane.HORIZONTAL) {
            var stack = new StackView();
            for (int i = 6; i >= 0; --i) {
                stack.place(i, cabinet, i == 6 ? front.getOpposite() : front);
            }
            stack.expect(0, BASE, EXTRA, EXTRA, EXTRA, EXTRA, MIDDLE, CROWN);
            stack.set(0, Blocks.AIR.defaultBlockState());
            stack.expect(1, BASE, EXTRA, EXTRA, EXTRA, MIDDLE, CROWN);
            stack.set(2, Blocks.AIR.defaultBlockState());
            stack.expect(1, SINGLE);
            stack.expect(3, BASE, EXTRA, MIDDLE, CROWN);
            for (var other : List.of(cabinet.defaultBlockState().setValue(FACING, front.getOpposite()),
                    cabinet("oak", "modern").defaultBlockState().setValue(FACING, front),
                    cabinet("walnut", "glazed").defaultBlockState().setValue(FACING, front))) {
                stack.set(2, other);
                stack.expect(1, SINGLE, SINGLE, BASE, EXTRA, MIDDLE, CROWN);
            }
            stack.place(2, cabinet, front);
            stack.expect(1, BASE, EXTRA, EXTRA, EXTRA, MIDDLE, CROWN);
        }
    }

    @Test
    void everyInsertionAndRemovalInSevenCellsConvergesInEitherUpdateOrder() {
        var cabinet = cabinet("oak", "georgian");
        for (boolean upwards : List.of(true, false)) {
            for (int mask = 0; mask < 128; mask++) {
                var stack = new StackView();
                stack.first = upwards ? Direction.UP : Direction.DOWN;
                for (int i = 0; i < 7; ++i) {
                    int y = upwards ? i : 6 - i;
                    if ((mask & (1 << y)) != 0) stack.place(y, cabinet, Direction.SOUTH);
                }
                stack.expectRuns(mask);
                for (int y = 0; y < 7; ++y) {
                    boolean filled = (mask & (1 << y)) != 0;
                    if (filled) stack.set(y, Blocks.AIR.defaultBlockState());
                    else stack.place(y, cabinet, Direction.SOUTH);
                    stack.expectRuns(mask ^ (1 << y));
                    if (filled) stack.place(y, cabinet, Direction.SOUTH);
                    else stack.set(y, Blocks.AIR.defaultBlockState());
                    stack.expectRuns(mask);
                }
            }
        }
    }

    @Test
    void everySingleBelowTheRaisedPairHasIndependentDoorsAndInlay() {
        for (var style : List.of("georgian", "gothic")) {
            var cabinet = cabinet("walnut", style);
            var stack = new StackView();
            for (int i = 0; i < 5; i++) stack.place(i, cabinet, Direction.SOUTH);
            stack.expect(0, BASE, EXTRA, EXTRA, MIDDLE, CROWN);
            for (int y = 0; y < 5; y++) {
                stack.edit(y, OPEN);
                stack.edit(y, INLAY);
                for (int i = 0; i < 5; i++) {
                    boolean changed = i == y || i >= 3 && y >= 3;
                    assertEquals(changed, stack.at(i).getValue(OPEN));
                    assertEquals(!changed, inlay(stack.at(i)));
                }
                stack.edit(y, OPEN);
                stack.edit(y, INLAY);
            }
            // Removing the crown makes the old upper cupboard's bottom its
            // new head. Only the single immediately below it joins that door.
            stack.edit(3, OPEN);
            stack.edit(4, INLAY);
            stack.set(4, Blocks.AIR.defaultBlockState());
            stack.expect(0, BASE, EXTRA, MIDDLE, CROWN);
            for (int i = 0; i < 4; i++) {
                assertEquals(i >= 2, stack.at(i).getValue(OPEN));
                assertEquals(i < 2, inlay(stack.at(i)));
            }
        }
    }

    @Test
    void frontClickOpensWithAnEmptyHandOrItemAndLeavesOtherFacesFree() {
        for (var cabinet : Oikos.CABINETS) {
            for (Direction front : Direction.Plane.HORIZONTAL) {
                var state = cabinet.defaultBlockState().setValue(FACING, front);
                for (Direction face : Direction.values()) {
                    for (var item : List.of(ItemStack.EMPTY, new ItemStack(Items.STICK),
                            new ItemStack(cabinet), new ItemStack(Items.IRON_AXE))) {
                        assertSame(face == front ? OPEN : null, interaction(state, face, false, item, ItemStack.EMPTY));
                    }
                    boolean stars = face.getAxis().isHorizontal() && state.hasProperty(INLAY);
                    assertSame(stars ? INLAY : null, interaction(state, face, true, ItemStack.EMPTY, ItemStack.EMPTY));
                }
            }
        }
    }

    @Test
    void vanillaDebugStickAlwaysPassesThroughAndCanCycleTheTenDisplayValues() {
        var stick = new ItemStack(Items.DEBUG_STICK);
        for (var cabinet : Oikos.CABINETS) {
            for (var state : cabinet.getStateDefinition().getPossibleStates()) {
                for (Direction face : Direction.values()) {
                    for (boolean sneak : List.of(false, true)) {
                        assertNull(interaction(state, face, sneak, stick, ItemStack.EMPTY));
                        assertNull(interaction(state, face, sneak, new ItemStack(Items.BUCKET), ItemStack.EMPTY));
                        assertNull(interaction(state, face, sneak, ItemStack.EMPTY, stick));
                    }
                }
            }
            var visited = new java.util.HashSet<Integer>();
            var state = cabinet.defaultBlockState();
            for (int i = 0; i < 10; i++) {
                assertTrue(visited.add(state.getValue(DISPLAY)));
                state = state.cycle(DISPLAY);
                assertFalse(state.getValue(OPEN));
            }
            assertSame(cabinet.defaultBlockState(), state);
        }
    }

    @Test
    void existingStacksKeepTheirVisibleDisplaysAcrossEveryRoleChange() {
        int[] oldUpper = {1, 2, 9, 4, 5, 3, 7, 8, 6, 0};
        for (var cabinet : Oikos.CABINETS) {
            for (Part from : Part.values()) {
                for (int id = 0; id < 10; id++) {
                    var before = cabinet.defaultBlockState().setValue(PART, from).setValue(DISPLAY, id);
                    int expected = from == UPPER || from == CROWN ? oldUpper[id] : id;
                    assertEquals(expected, displayId(before));
                    for (Part to : Part.values()) {
                        var after = withPart(before, to);
                        assertEquals(to, after.getValue(PART));
                        assertEquals(expected, displayId(after));
                        assertSame(before, withPart(after, from));
                    }
                }
            }
        }
    }

    @Test
    void displaysAreLocalThroughEditingAndRegroupingAStack() {
        var cabinet = cabinet("walnut", "georgian");
        var stack = new StackView();
        for (int y = 0; y < 6; y++) stack.place(y, cabinet, Direction.SOUTH);
        stack.expect(0, BASE, EXTRA, EXTRA, EXTRA, MIDDLE, CROWN);
        int[] ids = {0, 1, 2, 9, 0, 1};
        for (int y = 0; y < 6; y++) {
            var visited = new java.util.HashSet<Integer>();
            for (int i = 0; i < 10; i++) {
                stack.edit(y, DISPLAY);
                assertTrue(visited.add(displayId(stack.at(y))));
                for (int other = 0; other < 6; other++) {
                    if (other != y) assertEquals(ids[other], displayId(stack.at(other)));
                }
            }
            for (int i = 0; i <= y; i++) stack.edit(y, DISPLAY);
            ids[y] = displayId(stack.at(y));
        }
        for (int y = 0; y < 6; y++) {
            stack.edit(y, OPEN);
            stack.edit(y, INLAY);
            for (int other = 0; other < 6; other++) assertEquals(ids[other], displayId(stack.at(other)));
        }
        stack.set(0, Blocks.AIR.defaultBlockState());
        stack.expect(1, BASE, EXTRA, EXTRA, MIDDLE, CROWN);
        for (int y = 1; y < 6; y++) assertEquals(ids[y], displayId(stack.at(y)));
        stack.set(2, Blocks.AIR.defaultBlockState());
        stack.expect(1, SINGLE);
        assertTrue(stack.at(2).isAir());
        stack.expect(3, BASE, MIDDLE, CROWN);
        for (int y : List.of(1, 3, 4, 5)) assertEquals(ids[y], displayId(stack.at(y)));
    }

    @Test
    void onlyIntactMatchingPairsShareEdits() {
        var state = cabinet("oak", "georgian").defaultBlockState();
        for (var bottom : List.of(LOWER, MIDDLE)) {
            var stack = new StackView();
            var head = bottom == LOWER ? UPPER : CROWN;
            var lower = state.setValue(PART, bottom);
            var upper = state.setValue(PART, head);
            stack.blocks.put(ORIGIN, lower);
            assertNull(partner(stack, ORIGIN, lower));
            stack.blocks.put(ORIGIN.above(), upper);
            assertEquals(ORIGIN.above(), partner(stack, ORIGIN, lower));
            assertEquals(ORIGIN, partner(stack, ORIGIN.above(), upper));
            for (var part : List.of(SINGLE, BASE, EXTRA)) {
                assertNull(partner(stack, ORIGIN, state.setValue(PART, part)));
            }
            for (var mismatch : List.of(upper.setValue(FACING, Direction.EAST), upper.setValue(PART, EXTRA),
                    upper.setValue(PART, head == UPPER ? CROWN : UPPER),
                    cabinet("walnut", "georgian").defaultBlockState().setValue(PART, head),
                    cabinet("oak", "modern").defaultBlockState().setValue(PART, head))) {
                stack.blocks.put(ORIGIN.above(), mismatch);
                assertNull(partner(stack, ORIGIN, lower));
            }
        }
    }

    @Test
    void doorRedrawsOnlyPrioritiseAffectedSectionsForOneFrame() {
        try {
            HingeMotion.requestRedraw(ORIGIN);
            HingeMotion.requestRedraw(ORIGIN.east());
            assertTrue(HingeMotion.needsRedraw(SectionPos.of(ORIGIN)));
            assertFalse(HingeMotion.needsRedraw(SectionPos.of(ORIGIN.above())));
            HingeMotion.requestRedraw(ORIGIN.above());
            assertTrue(HingeMotion.needsRedraw(SectionPos.of(ORIGIN.above())));
        } finally {
            HingeMotion.finishRedraws();
        }
        assertFalse(HingeMotion.needsRedraw(SectionPos.of(ORIGIN)));
    }

    @Test
    void openAndCloseTargetsEaseAndReverseAtTheCurrentHingeAngle() {
        long time = 45_000_000L;
        var swing = HingeMotion.begin(time, true, null);
        assertEquals(0f, swing.progress(time, 0));
        assertEquals(.5f, swing.progress(time + 3, .5f), .00001f);
        assertSame(swing, HingeMotion.begin(time + 3, true, swing));
        float early = swing.progress(time + 4, 0);
        assertTrue(early > .5f && early < 1f);
        swing = HingeMotion.begin(time + 4, false, swing);
        assertEquals(early, swing.progress(time + 4, 0));
        float closing = swing.progress(time + 6, 0);
        assertTrue(closing > 0 && closing < early);
        swing = HingeMotion.begin(time + 6, true, swing);
        assertEquals(closing, swing.progress(time + 6, 0));
        assertEquals(1f, swing.progress(time + 11, 0));
        swing = HingeMotion.begin(time + 13, false, swing);
        assertEquals(0f, swing.progress(time + 20, 0));
    }

    private static final class StackView implements BlockGetter {
        final Map<BlockPos, BlockState> blocks = new HashMap<>();
        Direction first = Direction.DOWN;

        BlockState at(int y) {
            return getBlockState(ORIGIN.above(y));
        }

        void place(int y, CabinetBlock cabinet, Direction player) {
            set(y, cabinet.placement(this, ORIGIN.above(y), player));
        }

        void edit(int y, Property<?> property) {
            var state = at(y);
            var changed = state.cycle(property);
            var other = partner(this, ORIGIN.above(y), state);
            if (other != null) blocks.put(other, copyFront(getBlockState(other), changed));
            set(y, changed);
        }

        // Propagate changes only to the neighbours of actually changed blocks,
        // as in the world. A full sweep would hide stale neighbours after a split.
        void set(int y, BlockState state) {
            var queue = new ArrayDeque<BlockPos>();
            blocks.put(ORIGIN.above(y), state);
            queue.add(ORIGIN.above(y));
            int steps = 0;
            while (!queue.isEmpty()) {
                assertTrue(++steps < 64, "Neighbour updates did not converge");
                var changed = queue.remove();
                for (var p : List.of(changed.relative(first), changed.relative(first.getOpposite()))) {
                    var old = getBlockState(p);
                    if (!(old.getBlock() instanceof CabinetBlock)) continue;
                    var next = join(old, getBlockState(p.below()), getBlockState(p.above()));
                    if (next != old) {
                        blocks.put(p, next);
                        queue.add(p);
                    }
                }
            }
        }

        void expectRuns(int mask) {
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
                else if (top == bottom + 1) expected = y == bottom ? LOWER : UPPER;
                else if (y == bottom) expected = BASE;
                else if (y == top) expected = CROWN;
                else expected = y == top - 1 ? MIDDLE : EXTRA;
                assertEquals(expected, at(y).getValue(PART));
            }
        }

        void expectFront(int y, boolean open, int display, boolean stars) {
            assertEquals(open, at(y).getValue(OPEN));
            assertEquals(display, displayId(at(y)));
            assertEquals(stars, inlay(at(y)));
        }

        void expect(int offset, Part... parts) {
            for (int i = 0; i < parts.length; ++i) {
                assertEquals(parts[i], getBlockState(ORIGIN.above(offset + i)).getValue(PART));
            }
        }

        public int getMinBuildHeight() { return -64; }
        public int getHeight() { return 384; }
        public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        public BlockState getBlockState(BlockPos pos) { return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState()); }
    }
}
