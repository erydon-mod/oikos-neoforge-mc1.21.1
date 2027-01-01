package com.oliver.oikos;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static com.oliver.oikos.CabinetBlock.*;
import static org.junit.jupiter.api.Assertions.*;

class SynapheiaColumnsTest {
    private static final BlockPos BASE = new BlockPos(-17, -50, 15);

    @BeforeAll
    static void register() {
        BookshelfBlockTest.registerFurniture();
    }

    @Test
    void pastedCabinetsPairAtTheTopAcrossSectionsWithoutMovingDisplays() {
        for (var cabinet : Oikos.CABINETS) {
            var world = new Edits();
            for (int i = 63; i >= 0; i--) {
                var state = cabinet.defaultBlockState().setValue(DISPLAY, i % 10).setValue(OPEN, i % 3 == 0);
                if (state.hasProperty(INLAY)) state = state.setValue(INLAY, i % 2 == 0);
                world.paste(BASE.above(i), state);
            }
            world.finish();
            // A full render-time scan to the foot of each of these 64 cabinets
            // would read at least 1+...+64=2080 cells for each remesh.
            assertEquals(69, world.reads);
            for (int i = 0; i < 64; i++) {
                var s = world.getBlockState(BASE.above(i));
                assertEquals(switch (i) {
                    case 0 -> Part.BASE;
                    case 62 -> Part.MIDDLE;
                    case 63 -> Part.CROWN;
                    default -> Part.EXTRA;
                }, s.getValue(PART));
                assertEquals(i % 10, displayId(s));
                int front = i == 62 ? 63 : i;
                assertEquals(front % 3 == 0, s.getValue(OPEN));
                if (s.hasProperty(INLAY)) assertEquals(front % 2 == 0, inlay(s));
            }
            world.paste(BASE.above(7), Blocks.AIR.defaultBlockState());
            world.finish();
            assertEquals(Part.EXTRA, world.getBlockState(BASE.above(4)).getValue(PART));
            assertEquals(Part.MIDDLE, world.getBlockState(BASE.above(5)).getValue(PART));
            assertEquals(Part.CROWN, world.getBlockState(BASE.above(6)).getValue(PART));
            assertEquals(Part.BASE, world.getBlockState(BASE.above(8)).getValue(PART));
            assertEquals(Part.EXTRA, world.getBlockState(BASE.above(9)).getValue(PART));
            assertTrue(world.getBlockState(BASE.above(5)).getValue(OPEN));
            assertEquals(5, displayId(world.getBlockState(BASE.above(5))));
            assertEquals(6, displayId(world.getBlockState(BASE.above(6))));
            assertEquals(9, displayId(world.getBlockState(BASE.above(9))));

            // Pasting just the missing cell must dissolve the lower pair and
            // preserve the displayed objects, even in its former crown.
            world.paste(BASE.above(7), cabinet.defaultBlockState().setValue(DISPLAY, 7));
            world.finish();
            for (int i = 5; i <= 8; i++) {
                var state = world.getBlockState(BASE.above(i));
                assertEquals(Part.EXTRA, state.getValue(PART));
                assertEquals(i, displayId(state));
            }
            assertEquals(Part.CROWN, world.getBlockState(BASE.above(63)).getValue(PART));
        }
    }

    @Test
    void stalePairsRegroupAcrossTheWorldLimitsAndASectionBoundary() {
        var world = new Edits();
        var cabinet = Oikos.CABINETS.stream().filter(c -> c.style().equals("georgian")).findFirst().orElseThrow();
        var upper = cabinet.defaultBlockState().setValue(PART, Part.UPPER).setValue(DISPLAY, 2)
                .setValue(OPEN, true).setValue(INLAY, false);
        var lower = cabinet.defaultBlockState().setValue(PART, Part.LOWER).setValue(DISPLAY, 3);
        var floor = BASE.atY(-64);
        var ceiling = BASE.atY(319);
        var seam = BASE.atY(-48);
        world.paste(floor, upper);
        world.paste(seam.below(), lower);
        world.paste(seam, upper);
        world.paste(ceiling.below(2), upper);
        world.paste(ceiling.below(), lower);
        world.paste(ceiling, upper);
        world.finish();
        assertTrue(world.reads < 30, "sparse edits must skip the untouched stretch of column");
        assertEquals(Part.SINGLE, world.getBlockState(floor).getValue(PART));
        assertEquals(9, displayId(world.getBlockState(floor)));
        assertEquals(Part.LOWER, world.getBlockState(seam.below()).getValue(PART));
        assertEquals(Part.UPPER, world.getBlockState(seam).getValue(PART));
        assertEquals(Part.BASE, world.getBlockState(ceiling.below(2)).getValue(PART));
        assertEquals(Part.MIDDLE, world.getBlockState(ceiling.below()).getValue(PART));
        assertEquals(Part.CROWN, world.getBlockState(ceiling).getValue(PART));
        assertEquals(9, displayId(world.getBlockState(ceiling.below(2))));
        for (var pos : new BlockPos[]{seam, ceiling}) {
            assertTrue(world.getBlockState(pos.below()).getValue(OPEN));
            assertFalse(inlay(world.getBlockState(pos.below())));
            assertEquals(3, displayId(world.getBlockState(pos.below())));
            assertEquals(9, displayId(world.getBlockState(pos)));
        }
    }

    @Test
    void panelSelectionRespectsCutsDepthAnchorsAndInlayAtWorldLimits() {
        for (var panel : Oikos.PANELLING) {
            var world = new Edits();
            var full = panel.defaultBlockState().setValue(PanellingBlock.LAYERS, 8);
            var thin = full.setValue(PanellingBlock.LAYERS, 1);
            var top = BASE.atY(319);
            var bottom = BASE.atY(-64);
            for (int i = 0; i < 5; i++) {
                world.paste(top.below(i), i == 1 ? full.setValue(FACING, Direction.SOUTH)
                        : i == 0 && full.hasProperty(INLAY) ? full.setValue(INLAY, false) : full);
            }
            world.paste(bottom, thin);
            world.paste(bottom.above(), thin.setValue(FACING, Direction.SOUTH));
            world.paste(bottom.above(2), full);
            world.paste(bottom.above(3), full);
            world.finish();
            assertTrue(world.reads < 25, "sparse edits must skip the untouched stretch of column");
            String[] parts = {"crown", "middle", "extra", "extra", "dado"};
            for (int i = 0; i < 5; i++) {
                assertEquals(parts[i], PanellingBlock.storedPart(world.getBlockState(top.below(i))).getSerializedName());
            }
            assertFalse(PanellingBlock.inlay(world.getBlockState(top.below())));
            assertEquals(PanellingBlock.Part.SINGLE, PanellingBlock.storedPart(world.getBlockState(bottom)));
            assertEquals(PanellingBlock.Part.SINGLE, PanellingBlock.storedPart(world.getBlockState(bottom.above())));
            assertEquals(PanellingBlock.Part.BOTTOM, PanellingBlock.storedPart(world.getBlockState(bottom.above(2))));
            assertEquals(PanellingBlock.Part.TOP, PanellingBlock.storedPart(world.getBlockState(bottom.above(3))));
        }
    }

    @Test void panelDoorsKeepOffsetAndVerticalCarvingsWhenPasted() {
        for (var door : Oikos.PANEL_DOORS) for (var offset : PanelDoorBlock.Mount.values()) {
            var world = new Edits();
            var panel = door.defaultBlockState().setValue(PanelDoorBlock.OFFSET,offset);
            var next = panel.cycle(PanelDoorBlock.OFFSET);
            assertTrue(SynapheiaColumns.grouped(panel));
            for (int i=0;i<3;i++) world.paste(BASE.above(i),panel);
            world.paste(BASE.above(3),next);
            world.finish();
            assertSame(panel.setValue(PanellingBlock.PART,PanellingBlock.Part.DADO),world.getBlockState(BASE));
            assertSame(panel.setValue(PanellingBlock.PART,PanellingBlock.Part.MIDDLE),world.getBlockState(BASE.above()));
            assertSame(panel.setValue(PanellingBlock.PART,PanellingBlock.Part.CROWN),world.getBlockState(BASE.above(2)));
            assertSame(next,world.getBlockState(BASE.above(3)));
        }
    }

    @Test void pastedRailingStackFollowsItsSupportAndRetainsWaterAndPostSpacing() {
        var world = new Edits();
        var support = BASE.below();
        var stair = Blocks.OAK_STAIRS.defaultBlockState();
        world.paste(support, stair);
        for (int y=0; y<32; y++) {
            world.paste(BASE.above(y), Oikos.RAILINGS.get(y % 6).defaultBlockState()
                    .setValue(RailingBlock.WATERLOGGED,y == 1).setValue(RailingBlock.SPACING,RailingBlock.Spacing.EVERY_3));
        }
        world.finish();
        for (int y=0; y<32; y++) {
            var state = world.getBlockState(BASE.above(y));
            assertNotEquals(RailingBlock.Profile.FLAT,state.getValue(RailingBlock.PROFILE));
            assertEquals(y == 1,state.getValue(RailingBlock.WATERLOGGED));
            assertEquals(RailingBlock.Spacing.EVERY_3,state.getValue(RailingBlock.SPACING));
        }
        world.paste(support, Blocks.STONE.defaultBlockState());
        world.finish();
        for (int y=0; y<32; y++) {
            assertEquals(y % 2 == 0 ? RailingBlock.Profile.FLAT : RailingBlock.Profile.FLAT_ODD,
                    world.getBlockState(BASE.above(y)).getValue(RailingBlock.PROFILE));
        }
        assertTrue(world.getBlockState(BASE.above()).getValue(RailingBlock.WATERLOGGED));
    }

    private static final class Edits implements BlockGetter {
        final Map<BlockPos, BlockState> blocks = new HashMap<>();
        SynapheiaColumns columns = new SynapheiaColumns(getMinBuildHeight(), getHeight());
        int reads;

        void paste(BlockPos pos, BlockState state) {
            columns.mark(pos.getX() & 15, pos.getY() - getMinBuildHeight(), pos.getZ() & 15);
            blocks.put(pos, state);
        }

        void finish() {
            reads = 0;
            columns.apply(this, new ChunkPos(BASE), (pos, state) -> assertNotSame(state, blocks.put(pos, state)));
            columns = new SynapheiaColumns(getMinBuildHeight(), getHeight());
        }

        public int getMinBuildHeight() { return -64; }
        public int getHeight() { return 384; }
        public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        public BlockState getBlockState(BlockPos pos) {
            assertTrue(pos.getY() >= getMinBuildHeight() && pos.getY() < getMaxBuildHeight());
            assertEquals(BASE.getX(), pos.getX());
            assertEquals(BASE.getZ(), pos.getZ());
            reads++;
            return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState());
        }
    }
}
