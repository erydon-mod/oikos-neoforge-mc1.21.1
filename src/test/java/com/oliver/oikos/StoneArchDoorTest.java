package com.oliver.oikos;

import com.oliver.oikos.PanelDoorBlock.Fit;
import com.oliver.oikos.PanelDoorBlock.Mount;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.oliver.oikos.BookshelfDoorBlock.OPEN;
import static com.oliver.oikos.BookshelfDoorBlock.togglePanel;
import static com.oliver.oikos.PanelDoorBlock.FITTED;
import static com.oliver.oikos.PanelDoorBlock.OFFSET;
import static com.oliver.oikos.PanellingBlock.Part.*;
import static com.oliver.oikos.StoneArchDoorTest.Section.*;
import static net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;
import static org.junit.jupiter.api.Assertions.*;

class StoneArchDoorTest {
    // The south-facing Georgian opening has a full head but no block at all
    // between the jambs. Start the rescan on one of those air-backed panels.
    private static final BlockPos BASE = new BlockPos(15, 66, 15);
    private static final BlockPos CENTRE = BASE.east().above();
    enum Section implements StringRepresentable {
        TRIPLE_TOP_L, TOP_LARGE, TRIPLE_TOP_R, TRIPLE_COLUMN_SHAFT_L, TRIPLE_COLUMN_SHAFT_R,
        TRIPLE_COLUMN_BASE_L, TRIPLE_COLUMN_BASE_R,
        WIDE_H2_Y0_L0, WIDE_H2_Y0_L1, WIDE_H2_Y0_L2, WIDE_H2_Y0_R2, WIDE_H2_Y0_R1, WIDE_H2_Y0_R0,
        WIDE_H2_Y1_L0, WIDE_H2_Y1_L1, WIDE_H2_Y1_L2, WIDE_H2_Y1_R2, WIDE_H2_Y1_R1, WIDE_H2_Y1_R0,
        WIDE_COLUMN_SHAFT_L, WIDE_COLUMN_SHAFT_R, WIDE_COLUMN_BASE_L, WIDE_COLUMN_BASE_R;
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }
    private static final IntegerProperty WIDTH = IntegerProperty.create("width", 1, 6);
    private static final EnumProperty<Section> ARR = EnumProperty.create("arr", Section.class);
    private static BlockState stone, door;

    static void registerFixtures() {
        var arch = new FurnitureBlock(BlockBehaviour.Properties.of()) {
            @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
                builder.add(FACING, WIDTH, ARR);
            }
        };
        stone = Registry.register(BuiltInRegistries.BLOCK, ResourceLocation.fromNamespaceAndPath("erydon", "oikos_test_brectite_arch_georgian"),
                arch).defaultBlockState().setValue(FACING, Direction.SOUTH);
        door = Oikos.PANEL_DOORS.stream().filter(d -> d.path().equals("oak_gothic_panel_door"))
                .findFirst().orElseThrow().defaultBlockState().setValue(FACING, Direction.SOUTH);
    }

    private static final class Wall implements BlockGetter, BookshelfDoorBlock.PanelAccess {
        final Map<BlockPos, BlockState> cells = new HashMap<>();
        AABB occupant;

        Wall(int width, Mount offset) {
            Section[][] rows = width == 3 ? new Section[][]{
                    {TRIPLE_COLUMN_BASE_L, null, TRIPLE_COLUMN_BASE_R},
                    {TRIPLE_COLUMN_SHAFT_L, null, TRIPLE_COLUMN_SHAFT_R},
                    {TRIPLE_COLUMN_SHAFT_L, null, TRIPLE_COLUMN_SHAFT_R},
                    {TRIPLE_TOP_L, TOP_LARGE, TRIPLE_TOP_R}
            } : new Section[][]{
                    {WIDE_COLUMN_BASE_L, null, null, null, null, WIDE_COLUMN_BASE_R},
                    {WIDE_COLUMN_SHAFT_L, null, null, null, null, WIDE_COLUMN_SHAFT_R},
                    {WIDE_H2_Y1_L0, WIDE_H2_Y1_L1, WIDE_H2_Y1_L2, WIDE_H2_Y1_R2, WIDE_H2_Y1_R1, WIDE_H2_Y1_R0},
                    {WIDE_H2_Y0_L0, WIDE_H2_Y0_L1, WIDE_H2_Y0_L2, WIDE_H2_Y0_R2, WIDE_H2_Y0_R1, WIDE_H2_Y0_R0}
            };
            var parts = List.of(DADO, EXTRA, MIDDLE, CROWN);
            for (int y = 0; y < rows.length; y++) for (int x = 0; x < width; x++) {
                var at = BASE.east(x).above(y);
                cells.put(at, door.setValue(OFFSET, offset).setValue(PanellingBlock.PART, parts.get(y)));
                if (rows[y][x] != null) cells.put(at.north(), stone.setValue(WIDTH, width).setValue(ARR, rows[y][x]));
            }
        }

        void expectFit(Fit fit) {
            var expected = new HashMap<>(cells);
            expected.replaceAll((p, s) -> s.is(door.getBlock()) ? s.setValue(FITTED, fit) : s);
            ArchDoorFit.refresh(this, CENTRE);
            assertEquals(expected, cells);
        }

        public int getMinBuildHeight() { return -64; }
        public int getHeight() { return 384; }
        public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        public FluidState getFluidState(BlockPos pos) { return state(pos).getFluidState(); }
        public BlockState getBlockState(BlockPos pos) { return state(pos); }
        public BlockState state(BlockPos pos) { return cells.getOrDefault(pos, Blocks.AIR.defaultBlockState()); }
        public boolean inBounds(BlockPos pos) { return !isOutsideBuildHeight(pos); }
        public boolean loaded(BlockPos pos) { return true; }
        public boolean mayModify(BlockPos pos) { return true; }
        public boolean occupied(AABB box) { return occupant != null && occupant.intersects(box); }
        public boolean set(BlockPos pos, BlockState state) {
            assertTrue(state(pos).is(door.getBlock()));
            cells.put(pos.immutable(), state);
            return true;
        }
    }

    @Test void stoneHeadsResolveToTheCorrectSideAndCourseFromEitherFace() {
        var wall = new Wall(6, Mount.CENTRE);
        for (int x = 0; x < 6; x++) for (int row = 0; row < 2; row++) {
            var backing = BASE.east(x).above(3-row).north();
            assertEquals(new ArchCrown("georgian",6,2,x,row), ArchCrown.at(wall,backing,Direction.SOUTH,0));
            assertEquals(new ArchCrown("georgian",6,2,5-x,row), ArchCrown.at(wall,backing,Direction.NORTH,0));
        }
        assertNull(ArchCrown.at(wall, BASE.north(), Direction.SOUTH, 0));
    }

    @Test void airBehindTheCentreDoesNotStepTheGothicLeafBackFromTheGeorgianCrown() {
        for (var offset : List.of(Mount.ARCH, Mount.CENTRE)) {
            var wall = new Wall(3, offset);
            // Only the corrected depth reaches this side of the boundary.
            var player = new AABB(.4, 0, .02, .6, 1, .05).move(CENTRE);
            wall.occupant = player;
            wall.expectFit(Fit.NONE);
            wall.occupant = null;
            wall.expectFit(Fit.GEORGIAN);
            for (int y = 0; y < 4; y++) for (int x = 0; x < 3; x++) {
                var at = BASE.east(x).above(y);
                var state = wall.state(at);
                assertEquals(64, PanelDoorBlock.depth(wall, at, state));
                assertEquals(4 / 64d, state.getCollisionShape(wall, at).bounds().maxZ);
            }
            assertTrue(togglePanel(wall, CENTRE));
            assertTrue(wall.state(CENTRE).getCollisionShape(wall, CENTRE).isEmpty());
            assertTrue(wall.state(BASE).getValue(OPEN));
            wall.occupant = player;
            assertFalse(togglePanel(wall, BASE));
            assertTrue(wall.state(CENTRE).getValue(OPEN));
            wall.occupant = null;
            assertTrue(togglePanel(wall, BASE));
            assertFalse(wall.state(CENTRE).getValue(OPEN));
        }
    }

    @Test void onlyThePassageCanBeEmptyAndTheDoorMustSpanTheEntireArch() {
        for (int width : List.of(3, 6)) {
            var wall = new Wall(width, Mount.ARCH);
            wall.expectFit(Fit.GEORGIAN);
            var jamb = BASE.north().above();
            var head = CENTRE.north().above(2);
            for (var at : List.of(jamb, head, BASE.east())) {
                var part = wall.cells.remove(at);
                wall.expectFit(Fit.NONE);
                wall.cells.put(at, part);
                wall.expectFit(Fit.GEORGIAN);
            }
            wall.cells.put(CENTRE.north(), Blocks.STONE.defaultBlockState());
            wall.expectFit(Fit.NONE);
            wall.cells.remove(CENTRE.north());
            wall.cells.put(jamb, wall.state(jamb).setValue(WIDTH, width - 1));
            wall.expectFit(Fit.NONE);
        }
    }
}
