package com.oliver.oikos;

import com.oliver.oikos.PanelDoorBlock.Mount;
import com.oliver.oikos.PanelDoorBlock.Fit;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.BlockGetter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static com.oliver.oikos.BookshelfDoorBlock.OPEN;
import static com.oliver.oikos.BookshelfDoorBlock.togglePanel;
import static com.oliver.oikos.PanelDoorBlock.FITTED;
import static com.oliver.oikos.PanelDoorBlock.OFFSET;
import static net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;
import static org.junit.jupiter.api.Assertions.*;

class ArchDoorFitTest {
    private static final BlockPos BASE = new BlockPos(-16, 64, 15);

    @BeforeAll static void register() { BookshelfBlockTest.registerFurniture(); }

    private static final class Wall implements BlockGetter, BookshelfDoorBlock.PanelAccess {
        final Map<BlockPos, BlockState> cells = new HashMap<>();
        final Direction front;
        BlockPos denied, unloaded, failed;
        AABB occupant;

        Wall(Direction front, String name, Direction facing, PanelDoorBlock door, int width, int height) {
            this.front = front;
            var frame = (JoineryBlock) Oikos.JOINERY.get(name);
            var support = frame.defaultBlockState().setValue(FACING, facing);
            var leaf = door.defaultBlockState().setValue(FACING, front);
            for (int x = 0; x < width; x++) for (int y = 0; y < height; y++) {
                cells.put(arch(x,y), support);
                cells.put(owner(x,y), PanellingBlock.select(leaf, leaf, y > 0, y+1 < height, y > 1, y+2 < height));
            }
            frame.reflow(this, arch(0,0), support, new HashSet<>(), cells::put);
        }

        Wall() {
            this(Direction.NORTH, "oak_georgian_arch", Direction.NORTH, Oikos.PANEL_DOORS.get(0), 3, 4);
        }

        BlockPos owner(int x, int y) { return BASE.relative(front.getCounterClockWise(), x).above(y); }
        BlockPos arch(int x, int y) { return owner(x,y).relative(front.getOpposite()); }

        void refresh(boolean fitted) {
            var expected = new HashMap<>(cells);
            var fit = !fitted ? Fit.NONE : "georgian".equals(ArchDoorFit.style(state(arch(0,0))))
                    ? Fit.GEORGIAN : Fit.STANDARD;
            expected.replaceAll((pos, state) -> state.getBlock() instanceof PanelDoorBlock
                    ? state.setValue(FITTED, fit) : state);
            ArchDoorFit.refresh(this, BASE);
            assertEquals(expected.keySet(), cells.keySet());
            expected.forEach((pos, state) -> assertSame(state, cells.get(pos), pos::toString));
        }

        public int getMinBuildHeight() { return -64; }
        public int getHeight() { return 384; }
        public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        public FluidState getFluidState(BlockPos pos) { return state(pos).getFluidState(); }
        public BlockState getBlockState(BlockPos pos) { return state(pos); }
        public boolean inBounds(BlockPos pos) { return !isOutsideBuildHeight(pos); }
        public boolean loaded(BlockPos pos) { return !pos.equals(unloaded); }
        public boolean mayModify(BlockPos pos) { return !pos.equals(denied); }
        public boolean occupied(AABB box) { return occupant != null && occupant.intersects(box); }
        public BlockState state(BlockPos pos) {
            assertTrue(inBounds(pos) && loaded(pos), pos::toString);
            return cells.getOrDefault(pos, Blocks.AIR.defaultBlockState());
        }
        public boolean set(BlockPos pos, BlockState state) {
            assertTrue(mayModify(pos) && loaded(pos));
            assertTrue(cells.containsKey(pos) && cells.get(pos).getBlock() instanceof PanelDoorBlock);
            if (pos.equals(failed)) return false;
            cells.put(pos.immutable(), state);
            return true;
        }
    }

    @Test void matchingArchesFitAllDoorStylesAcrossChunkBoundariesAndSwingTogether() {
        int sample = 0;
        for (String style : List.of("georgian", "modern", "gothic")) for (int width = 1; width <= 6; width++) {
            var front = Direction.from2DDataValue(sample % 4);
            var facing = width % 2 == 0 ? front.getOpposite() : front;
            var door = Oikos.PANEL_DOORS.get(sample++ % Oikos.PANEL_DOORS.size());
            int height = width + 1;
            var wall = new Wall(front, "walnut_"+style+"_arch", facing, door, width, height);
            assertEquals(Fit.NONE,door.defaultBlockState().getValue(FITTED));
            wall.refresh(true);
            var last = wall.owner(width-1, height-1);
            assertTrue(togglePanel(wall, last));
            for (int x = 0; x < width; x++) for (int y = 0; y < height; y++) {
                var at = wall.owner(x,y);
                var state = wall.state(at);
                assertTrue(state.getValue(OPEN));
                assertTrue(PanelDoorBlock.fitted(state));
                assertEquals(Mount.CENTRE, state.getValue(OFFSET));
                assertEquals(Mount.ARCH, PanelDoorBlock.mount(state));
                assertEquals(style.equals("georgian") ? 64 : 68, PanelDoorBlock.depth(wall, at, state));
            }
            assertTrue(togglePanel(wall, BASE));
            assertFalse(wall.state(last).getValue(OPEN));
            wall.refresh(true);
        }
    }

    @Test void firstPiecePlacedFromAnAngleFindsTheArchAndRetainsTheOutsideRow() {
        for (Direction front : Direction.Plane.HORIZONTAL) {
            var door = Oikos.PANEL_DOORS.get(0);
            var wall = new Wall(front, "oak_gothic_arch", front.getOpposite(), door, 2, 3);
            wall.cells.entrySet().removeIf(e -> e.getValue().is(door));
            assertInstanceOf(PanelDoorItem.class, door.asItem());
            for (var side : List.of(Direction.UP, front)) {
                var state = door.placement(wall, BASE, side, front.getClockWise());
                assertEquals(front, state.getValue(FACING));
                assertEquals(Fit.NONE,state.getValue(FITTED));
                assertEquals(Mount.CENTRE, PanelDoorBlock.mount(state));
            }
        }
    }

    @Test void gothicTimberArchFitsWithAirBelowTwoInvisibleCentreSections() {
        var door = Oikos.PANEL_DOORS.stream().filter(d -> d.path().equals("oak_gothic_panel_door"))
                .findFirst().orElseThrow();
        var wall = new Wall(Direction.EAST, "oak_gothic_arch", Direction.EAST, door, 3, 4);
        wall.cells.replaceAll((p, s) -> s.is(door) ? s.setValue(OFFSET, Mount.ARCH) : s);
        var middle = wall.owner(1,0);
        wall.cells.remove(wall.arch(1,0));
        var frame = (JoineryBlock) wall.state(wall.arch(0,0)).getBlock();
        frame.reflow(wall, wall.arch(0,0), wall.state(wall.arch(0,0)), new HashSet<>(), wall.cells::put);
        for (int y : List.of(1,2)) {
            var at = wall.arch(1,y);
            assertTrue(wall.state(at).is(frame));
            assertTrue(wall.state(at).getCollisionShape(wall, at).isEmpty());
        }
        ArchDoorFit.refresh(wall, middle);
        assertEquals(Fit.STANDARD, wall.state(middle).getValue(FITTED));
        assertTrue(wall.state(wall.arch(1,0)).isAir());
        assertTrue(togglePanel(wall, middle));
        assertTrue(wall.state(middle).getCollisionShape(wall, middle).isEmpty());
        for (int x = 0; x < 3; x++) for (int y = 0; y < 4; y++) {
            var at = wall.owner(x,y);
            var state = wall.state(at);
            assertEquals(Fit.STANDARD, state.getValue(FITTED));
            assertEquals(Mount.ARCH, state.getValue(OFFSET));
            assertEquals(68, PanelDoorBlock.depth(wall, at, state));
            assertTrue(state.getValue(OPEN));
        }
        assertTrue(togglePanel(wall, wall.owner(2,3)));
        assertFalse(wall.state(middle).getValue(OPEN));
    }

    @Test void timberPassagesAcceptAirButStillRequireTheCurvedShoulders() {
        for (String style : List.of("georgian", "modern", "gothic")) for (int width = 3; width <= 6; width++) {
            var wall = new Wall(Direction.WEST, "walnut_"+style+"_arch", Direction.EAST,
                    Oikos.PANEL_DOORS.get(0), width, 6);
            for (int x = 1; x < width - 1; x++) for (int y = 0; y < 5; y++) {
                var at = wall.arch(x,y);
                if (wall.state(at).getCollisionShape(wall, at).isEmpty()) wall.cells.remove(at);
            }
            var gap = wall.arch(1,0);
            assertTrue(wall.state(gap).isAir());
            wall.refresh(true);
            wall.cells.put(gap, Blocks.STONE.defaultBlockState());
            wall.refresh(false);
            wall.cells.remove(gap);
            wall.refresh(true);
            if (width >= 5 && !style.equals("georgian")) {
                assertNotNull(wall.cells.remove(wall.arch(1,4)));
                wall.refresh(false);
            }
        }
    }

    @Test void removingAndReplacingEitherLayerReversesAndRestoresTheWholeFit() {
        var wall = new Wall();
        wall.refresh(true);
        for (var missing : List.of(wall.arch(0,1), wall.arch(1,3), wall.owner(1,1), wall.owner(2,3))) {
            var removed = wall.cells.remove(missing);
            wall.refresh(false);
            assertEquals(Mount.CENTRE, PanelDoorBlock.mount(wall.state(BASE)));
            wall.cells.put(missing, removed);
            wall.refresh(true);
        }
    }

    @Test void misplacedPiecesHolesAndExtraCellsNeverProduceAPartialFit() {
        for (boolean door : List.of(true,false)) {
            var wall = new Wall();
            var inside = door ? wall.owner(1,1) : wall.arch(1,1);
            var outside = door ? wall.owner(3,1) : wall.arch(3,1);
            wall.cells.put(outside, wall.cells.remove(inside)); // Same count, different footprint.
            wall.refresh(false);
            wall.cells.put(inside, wall.state(outside)); // Complete rectangle plus one extra.
            wall.refresh(false);
            wall.cells.remove(outside);
            wall.refresh(true);
        }
        var wall = new Wall();
        wall.cells.remove(wall.owner(1,1));
        wall.cells.remove(wall.arch(1,1));
        wall.refresh(false); // The door still needs a section in front of every gap.
    }

    @Test void perpendicularArchesAndSurroundsDoNotMountDoors() {
        var door = Oikos.PANEL_DOORS.get(0);
        new Wall(Direction.NORTH, "oak_georgian_arch", Direction.WEST, door, 2, 3).refresh(false);
        new Wall(Direction.NORTH, "oak_georgian_surround", Direction.NORTH, door, 2, 3).refresh(false);
    }

    @Test void explicitMountsStayAtTheChosenDepth() {
        for (var offset : Mount.values()) {
            if (offset == Mount.CENTRE) continue;
            var wall = new Wall();
            wall.cells.replaceAll((pos, state) -> state.getBlock() instanceof PanelDoorBlock
                    ? state.setValue(OFFSET, offset) : state);
            wall.refresh(offset == Mount.ARCH);
            assertEquals(offset, PanelDoorBlock.mount(wall.state(BASE)));
            wall.cells.remove(wall.arch(0,1));
            wall.refresh(false);
            assertEquals(offset, PanelDoorBlock.mount(wall.state(BASE)));
        }
    }

    @Test void inaccessibleOrObstructedPiecesPreventTheWholeMove() {
        var wall = new Wall();
        for (var far : List.of(wall.owner(2,3), wall.arch(2,3))) {
            wall.denied = far;
            wall.refresh(false);
            wall.denied = null;
            wall.unloaded = far;
            wall.refresh(false);
            wall.unloaded = null;
        }
        wall.occupant = AABB.ofSize(Vec3.atCenterOf(wall.owner(2,3)).relative(Direction.SOUTH, .5), .04, .1, .04);
        wall.refresh(false);
        wall.occupant = null;
        wall.failed = wall.owner(2,3);
        wall.refresh(false);
        wall.failed = null;
        wall.refresh(true);
        wall.cells.remove(wall.arch(0,1));
        wall.occupant = AABB.ofSize(Vec3.atCenterOf(wall.owner(2,3)), .04, .1, .04);
        wall.refresh(true); // Do not slide the door back onto a player.
        wall.occupant = null;
        wall.refresh(false);
    }
}
