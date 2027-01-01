package com.oliver.oikos;

import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;

import static com.oliver.oikos.SwitchLights.*;
import static com.oliver.oikos.BlindBlock.POSITION;
import static com.oliver.oikos.BlindBlock.Position.*;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.LAYERS;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;
import static org.junit.jupiter.api.Assertions.*;

class SwitchLightsTest {
    private static final BlockPos A = new BlockPos(-24, 20, 14), B = A.east(3), C = B.east(3);
    private static final BooleanProperty FRAME = BooleanProperty.create("frame");
    private static final IntegerProperty OFFSET = IntegerProperty.create("offset_y", 0, 1);
    private static final BooleanProperty BRIGHTNESS = BooleanProperty.create("brightness");
    private static final EnumProperty<Mount> MOUNT = EnumProperty.create("mount", Mount.class);
    private static BlockState lamp, pendant, wall, modern, layer, large, halo, lantern, part, chain;

    private enum Mount implements StringRepresentable {
        PIER, HANGING, WALL;
        public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    // A small stand-in for each foreign block's state contract. No optional mod is
    // required on the test classpath and a vanilla LIT property alone is never enough.
    private static BlockState fixture(String id, Property<?>... keys) {
        var block = new Block(BlockBehaviour.Properties.of()) {
            @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
                builder.add(keys);
            }
        };
        return Registry.register(BuiltInRegistries.BLOCK, ResourceLocation.parse(id), block).defaultBlockState();
    }

    static void registerFixtures() {
        lamp = Oikos.GEORGIAN_PICTURE_LIGHT.defaultBlockState();
        pendant = Oikos.LIGHTS.stream().filter(l -> l instanceof CeilingLightBlock).findFirst().orElseThrow().defaultBlockState();
        wall = fixture("erydon:test_light_wall", LIT, HORIZONTAL_FACING, FRAME).setValue(LIT, true);
        modern = fixture("erydon:test_light_modern", LIT, HORIZONTAL_FACING, FRAME)
                .setValue(HORIZONTAL_FACING, Direction.WEST).setValue(LIT, true);
        layer = fixture("erydon:test_layer_vertical", LAYERS, HORIZONTAL_FACING).setValue(HORIZONTAL_FACING, Direction.WEST);
        large = fixture("erydon:test_light_pendant", LIT, FRAME).setValue(LIT, true);
        halo = fixture("erydon:light_pendant_halo", LIT).setValue(LIT, true);
        lantern = fixture("daedalon:test_lantern", LIT, MOUNT, PictureLightBlock.SIZE, BRIGHTNESS)
                .setValue(LIT, true).setValue(MOUNT, Mount.HANGING).setValue(BRIGHTNESS, false);
        part = fixture("daedalon:lantern_part", OFFSET);
        chain = fixture("daedalon:lantern_chain", PictureLightBlock.SIZE);
    }

    @Test
    void filtersDistinguishStandaloneFittingsFromRackLightsAndBlinds() {
        assertEquals(Family.LANTERNS, family(lantern));
        assertEquals(Family.PENDANTS, family(pendant));
        assertEquals(Family.WALL, family(wall));
        for (var fixture : Oikos.LIGHTS)
            assertTrue(Family.LIGHTS.includes(family(fixture.defaultBlockState())));
        for (var rack : Oikos.WINE_RACKS.values())
            assertEquals(Family.WINE, family(rack.defaultBlockState()));
        assertEquals(Family.BLINDS, family(Oikos.JOINERY.get("oak_blinds").defaultBlockState()));
        for (var type : Family.values()) {
            assertTrue(Family.ALL.includes(type));
            assertEquals(type == Family.WINE, Family.WINE.includes(type));
            assertEquals(type == Family.LANTERNS, Family.LANTERNS.includes(type));
        }
        assertFalse(Family.LIGHTS.includes(Family.BLINDS));
        assertFalse(Family.LIGHTS.includes(Family.WINE));
    }

    @Test
    void allFourSpotlightsAreSelectableTogetherAndKeepTheirFinishWhenSwitched() {
        var world = new Scene();
        int finishes = 0;
        for (var light : Oikos.LIGHTS) {
            if (!light.fixture().spotlight()) continue;
            finishes++;
            assertEquals(2, light.getStateDefinition().getPossibleStates().size());
            for (var state : light.getStateDefinition().getPossibleStates()) {
                world.put(A, state);
                assertEquals(Family.SPOTLIGHTS, family(state));
                assertTrue(candidate(state));
                assertTrue(apply(world, List.of(A), null));
                assertSame(state.cycle(LIT), world.state(A));
            }
        }
        assertEquals(4, finishes);
        assertFalse(Family.SPOTLIGHTS.includes(family(pendant)));
    }

    @Test
    void bedroomSwitchesKeepTheSelectedShadeAndFacing() {
        var world = new Scene();
        for (var light : Oikos.LIGHTS) {
            if (!light.fixture().id.endsWith("_table_lamp")) continue;
            for (var state : light.getStateDefinition().getPossibleStates()) {
                world.put(A, state);
                assertTrue(candidate(state));
                assertTrue(apply(world, List.of(A), null));
                assertSame(state.cycle(LIT), world.state(A));
            }
        }
    }

    @Test
    void overlappingSwitchesReadActualLightsAndRespectManualChanges() {
        var world = new Scene();
        world.put(A, lamp);
        world.put(B, lantern);
        world.put(C, wall);
        var entrance = List.of(A, B);
        var bedside = List.of(C, B);
        assertTrue(apply(world, entrance, null));
        assertFalse(world.state(A).getValue(LIT));
        assertFalse(world.state(B).getValue(LIT));
        assertTrue(apply(world, bedside, null)); // mixed group turns on
        assertSame(lantern, world.state(B)); // dim setting preserved
        assertSame(wall, world.state(C));
        assertFalse(world.state(A).getValue(LIT));
        assertTrue(apply(world, bedside, null));
        world.put(A, lamp); // manual switch
        assertTrue(apply(world, entrance, null));
        assertSame(lamp, world.state(A));
        assertSame(lantern, world.state(B));
        assertFalse(world.state(C).getValue(LIT));
        int writes = world.writes;
        assertTrue(apply(world, entrance, true));
        assertEquals(writes, world.writes);
    }

    @Test
    void pendantAlwaysLinksToCeilingAndFindsTheNewBulb() {
        for (var state : List.of(pendant, large)) {
            var world = new Scene();
            world.put(A, state);
            world.put(A.below(), state);
            assertEquals(A, resolve(world, A.below()).anchor());
            world.put(A.below(2), state);
            assertEquals(A.below(2), resolve(world, A).bottom());
            world.autoPropagate = true;
            assertTrue(apply(world, List.of(A, A.below(), A), null));
            assertEquals(1, world.writes, "owner callback changes the entire fitting");
            assertFalse(world.state(A).getValue(LIT));
            assertFalse(world.state(A.below(2)).getValue(LIT));
        }
    }

    @Test
    void erydonWallStacksStopAtAFrameOrOrientationChange() {
        var world = new Scene();
        world.put(A, wall);
        world.put(A.above(), wall);
        world.put(A.below(), wall.cycle(FRAME));
        world.put(A.above(2), wall.cycle(HORIZONTAL_FACING));
        assertEquals(A, resolve(world, A.above()).anchor());
        assertTrue(apply(world, List.of(A, A.above()), false));
        assertEquals(2, world.writes);
        assertFalse(world.state(A.above()).getValue(LIT));
        assertTrue(world.state(A.above(2)).getValue(LIT));
        assertTrue(world.state(A.below()).getValue(LIT));
    }

    @Test
    void modernMountChecksTheActualWallPlane() {
        var world = new Scene();
        for (int y = 0; y < 4; y++) world.put(A.above(y), modern);
        world.put(A.west(), layer.setValue(LAYERS, 3));
        world.put(A.west().above(), layer.setValue(LAYERS, 3));
        world.put(A.west().above(2), layer.setValue(LAYERS, 4));
        world.put(A.west().above(3), layer.setValue(LAYERS, 4).setValue(HORIZONTAL_FACING, Direction.SOUTH));
        assertEquals(A, resolve(world, A.above()).anchor());
        assertTrue(apply(world, List.of(A.above()), false));
        assertEquals(2, world.writes);
        assertTrue(world.state(A.above(2)).getValue(LIT));
        assertEquals(A.above(3), resolve(world, A.above(3)).anchor());
        world.put(A.west().above(2), layer.setValue(LAYERS, 8));
        world.put(A.west().above(3), layer.setValue(HORIZONTAL_FACING, Direction.EAST));
        assertEquals(A.above(2), resolve(world, A.above(3)).anchor(), "opposite face is flush");
    }

    @Test
    void daedalonResolvesOwnedPartsAndFollowsExtensionsOnlyToAHangingLantern() {
        var world = new Scene();
        world.put(A, chain);
        world.put(A.below(), chain);
        world.put(A.below(2), lantern);
        world.put(A.below(3), part.setValue(OFFSET, 0));
        assertEquals(A.below(2), resolve(world, A.below(3)).anchor());
        assertEquals(A.below(2), resolve(world, A).anchor());
        assertTrue(apply(world, List.of(A, A.below(2), A.below(3)), null));
        assertEquals(1, world.writes);
        assertSame(lantern.setValue(LIT, false), world.state(A.below(2)));
        world.put(A.below(2), lantern.setValue(MOUNT, Mount.PIER));
        assertNull(resolve(world, A));
        assertNull(resolve(world, A.below(3)));
        world.put(A.below(), part.setValue(OFFSET, 1));
        assertNull(resolve(world, A.below()));
        world.put(A.below(2), lantern.setValue(MOUNT, Mount.WALL).setValue(PictureLightBlock.SIZE, PictureLightBlock.Size.LARGE));
        assertEquals(A.below(2), resolve(world, A.below()).anchor());
        assertEquals(A.below(2), resolve(world, A.below(3)).anchor());
    }

    @Test
    void preflightProtectsTheWholeGroupIncludingPartsAndHaloEdges() {
        var world = new Scene();
        world.put(A, lamp);
        for (var state : List.of(large, pendant, wall, modern)) {
            world.put(B, state);
            world.put(B.above(), state);
            world.deny = B.above();
            assertFalse(apply(world, List.of(A, B), null));
        }
        world.put(B.above(), Blocks.AIR.defaultBlockState());
        world.put(B, lantern);
        world.deny = B.below();
        assertFalse(apply(world, List.of(A, B), null));
        world.put(B, large);
        world.deny = B.east();
        assertFalse(apply(world, List.of(A, B), null));
        world.deny = null;
        world.unloaded = B.south(2).east(2);
        assertFalse(apply(world, List.of(A, B), null));
        assertEquals(0, world.writes);
    }

    @Test
    void staleLinksAndHelpersCannotOperateUnrelatedBlocks() {
        var world = new Scene();
        world.put(A, halo);
        world.put(B, Blocks.FURNACE.defaultBlockState());
        assertFalse(candidate(world.state(A)));
        assertFalse(candidate(world.state(B)));
        assertTrue(candidate(lamp));
        assertTrue(candidate(lantern));
        assertTrue(candidate(modern));
        assertFalse(apply(world, List.of(A, B, C), true));
        world.put(C, lamp);
        assertFalse(apply(world, Collections.nCopies(SwitchData.MAX_LIGHTS + 1, C), false));
        assertTrue(apply(world, List.of(A, B, C), false));
        assertEquals(1, world.writes);
        assertFalse(world.state(C).getValue(LIT));
    }

    @Test
    void failedWriteRestoresEarlierChanges() {
        var world = new Scene();
        world.put(A, lamp);
        world.put(B, lamp);
        world.refuse = B;
        assertFalse(apply(world, List.of(A, B), null));
        assertSame(lamp, world.state(A));
        assertSame(lamp, world.state(B));
    }

    @Test
    void wineRackWallsAreOneLightAndStaySeparateAcrossWoodsFacingsAndGaps() {
        for (var rack : Oikos.WINE_RACKS.values()) for (var front : Direction.Plane.HORIZONTAL) {
            var world = new Scene();
            var side = front.getClockWise();
            var top = A.above(2).relative(side);
            var panel = List.of(A, A.above(), A.above(2), top, top.relative(side), top.relative(side).below());
            var dark = rack.defaultBlockState().setValue(HORIZONTAL_FACING, front);
            var other = Oikos.WINE_RACKS.values().stream().filter(block -> block != rack).findFirst().orElseThrow();
            for (var pos : panel) world.put(pos, dark);
            world.put(top, dark.setValue(WineRackBlock.OPEN, true).setValue(LIT, true));
            world.put(A.relative(front), dark);
            world.put(A.below(), dark.cycle(HORIZONTAL_FACING));
            world.put(A.relative(side.getOpposite()), other.defaultBlockState().setValue(HORIZONTAL_FACING, front));
            world.put(top.relative(side, 2).above(), dark);
            for (var pos : panel) {
                var fixture = resolve(world, pos);
                assertEquals(A, fixture.anchor());
                assertEquals(panel.size(), fixture.panel().size());
                assertTrue(fixture.panel().containsAll(panel));
            }
            var before = new HashMap<>(world);
            assertTrue(apply(world, List.of(top, A, A.above()), null));
            assertEquals(panel.size()-1, world.writes);
            before.forEach((p, state) -> assertSame(state.setValue(LIT, panel.contains(p)), world.state(p)));
            assertTrue(apply(world, List.of(A), null));
            before.forEach((p, state) -> assertSame(state.setValue(LIT, false), world.state(p)));
        }
    }

    @Test
    void racksDriveMixedSwitchesAndProtectTheWholeCircuitOnFailure() {
        var world = new Scene();
        var rack = Oikos.WINE_RACKS.get("walnut_wine_rack").defaultBlockState().setValue(WineRackBlock.OPEN, true);
        var blind = Oikos.JOINERY.get("oak_blinds").defaultBlockState();
        var far = A.east().above();
        for (var pos : List.of(A, A.east(), far)) world.put(pos, rack);
        world.put(B, lamp.setValue(LIT, false));
        world.put(C, blind.setValue(POSITION, TILTED));
        var group = List.of(B, C, A);
        var before = new HashMap<>(world);
        world.deny = far;
        assertFalse(apply(world, group, true));
        world.deny = null;
        world.unloaded = far.above();
        assertFalse(apply(world, group, true));
        assertEquals(0, world.writes);
        world.unloaded = null;
        world.refuse = far;
        assertFalse(apply(world, group, true));
        assertEquals(before, world);
        world.refuse = null;
        for (var on : List.of(true, false)) {
            assertTrue(apply(world, group, null));
            for (var pos : List.of(A, A.east(), far)) assertSame(rack.setValue(LIT, on), world.state(pos));
            assertEquals(on, world.state(B).getValue(LIT));
            assertEquals(on ? RAISED : CLOSED, world.state(C).getValue(POSITION));
        }
        // A rack alone is enough to put a linked blind in on/off mode.
        for (var expected : List.of(RAISED, CLOSED)) {
            assertTrue(apply(world, List.of(C, far), null));
            assertEquals(expected, world.state(C).getValue(POSITION));
            assertEquals(expected == RAISED, world.state(A).getValue(LIT));
        }
    }

    @Test
    void blindClustersAreOneLinkAndCycleInAllFourDirections() {
        for (var front : Direction.Plane.HORIZONTAL) {
            var world = new Scene();
            var side = front.getClockWise();
            var right = A.relative(side);
            var edge = right.relative(side).above();
            var panel = List.of(A, A.above(), right, right.above(), edge);
            var blind = Oikos.JOINERY.get("oak_blinds").defaultBlockState().setValue(HORIZONTAL_FACING, front);
            for (var pos : panel) world.put(pos, blind);
            world.put(A.relative(front), blind); // Parallel, one block behind.
            world.put(A.below(), blind.cycle(HORIZONTAL_FACING));
            var other = Oikos.JOINERY.get("walnut_blinds").defaultBlockState().setValue(HORIZONTAL_FACING, front);
            world.put(A.relative(side.getOpposite()), other);
            world.put(edge.relative(side).above(), blind); // Diagonal contact.
            var anchor = resolve(world, A).anchor();
            for (var pos : panel) {
                var fixture = resolve(world, pos);
                assertEquals(anchor, fixture.anchor());
                assertEquals(panel.size(), fixture.panel().size());
            }
            var previous = CLOSED;
            for (var next : List.of(RAISED, TILTED, CLOSED)) {
                assertEquals(next, previous.next());
                // A legacy switch can have a separate link to each column.
                assertTrue(apply(world, List.of(A.above(), right, edge), null));
                for (var pos : panel) assertEquals(next, world.state(pos).getValue(POSITION));
                assertSame(blind, world.state(A.relative(front)));
                assertSame(blind.cycle(HORIZONTAL_FACING), world.state(A.below()));
                assertSame(other, world.state(A.relative(side.getOpposite())));
                assertSame(blind, world.state(edge.relative(side).above()));
                previous = next;
            }
            assertEquals(panel.size() * 3, world.writes);
            // A pasted or individually edited section rejoins its neighbours.
            world.put(edge, blind.setValue(POSITION, RAISED));
            assertTrue(apply(world, List.of(right), false, TILTED));
            for (var pos : panel) assertEquals(TILTED, world.state(pos).getValue(POSITION));
            world.deny = A;
            assertFalse(apply(world, List.of(edge), null));
            world.deny = null;
            world.refuse = A;
            assertFalse(apply(world, List.of(edge), null));
            world.refuse = null;
            world.unloaded = A.relative(side.getOpposite());
            assertFalse(apply(world, List.of(edge), null));
            for (var pos : panel) assertEquals(TILTED, world.state(pos).getValue(POSITION));
        }
    }

    @Test
    void debugFacingPreservesBlindColumnsAndFlipsWidePanelsWithoutSplittingThem() {
        for (var front : Direction.Plane.HORIZONTAL) {
            var world = new Scene();
            var next = front.getCounterClockWise();
            var blind = Oikos.JOINERY.get("walnut_blinds").defaultBlockState().setValue(HORIZONTAL_FACING, front)
                    .setValue(POSITION, TILTED);
            world.put(A, blind);
            world.put(A.above(), blind);
            assertTrue(rotateBlind(world, A, next));
            assertSame(blind.setValue(HORIZONTAL_FACING, next), world.state(A.above()));
            var right = A.relative(front);
            world.put(right, world.state(A));
            world.deny = right;
            assertFalse(rotateBlind(world, A, front));
            world.deny = null;
            world.refuse = right;
            assertFalse(rotateBlind(world, A, front));
            for (var pos : List.of(A, A.above(), right)) assertSame(blind.setValue(HORIZONTAL_FACING, next), world.state(pos));
            world.refuse = null;
            assertTrue(rotateBlind(world, A.above(), front));
            for (var pos : List.of(A, A.above(), right)) {
                assertSame(blind.setValue(HORIZONTAL_FACING, next.getOpposite()), world.state(pos));
                assertEquals(3, resolve(world, pos).panel().size());
            }
        }
    }

    @Test
    void separateBlindsResynchroniseAndLightsDetermineAMixedSwitch() {
        var world = new Scene();
        var blind = Oikos.JOINERY.get("walnut_blinds").defaultBlockState();
        world.put(A, blind.setValue(POSITION, TILTED));
        world.put(B, blind);
        assertTrue(apply(world, List.of(A, B), null));
        for (var pos : List.of(A, B)) assertEquals(RAISED, world.state(pos).getValue(POSITION));
        assertTrue(apply(world, List.of(A, B), null));
        for (var pos : List.of(A, B)) assertEquals(TILTED, world.state(pos).getValue(POSITION));
        world.put(C, lamp.setValue(LIT, true));
        for (var expected : List.of(CLOSED, RAISED, CLOSED)) {
            assertTrue(apply(world, List.of(A, C, B), null));
            assertEquals(expected == RAISED, world.state(C).getValue(LIT));
            for (var pos : List.of(A, B)) assertEquals(expected, world.state(pos).getValue(POSITION));
        }
        assertTrue(apply(world, List.of(A, B), true));
        assertTrue(apply(world, List.of(A, B), false));
        assertEquals(CLOSED, world.state(A).getValue(POSITION));
    }

    @Test
    void blindsUseTheSamePermissionsAndRollbackAsLamps() {
        var world = new Scene();
        var blind = Oikos.JOINERY.get("oak_blinds").defaultBlockState();
        var neighbour = blind.cycle(HORIZONTAL_FACING);
        for (int i = 0; i < 5; i++) world.put(A.above(i), blind);
        world.put(A.above(5), neighbour);
        world.put(B, lamp.setValue(LIT, false));
        assertTrue(candidate(blind));
        assertEquals(A.above(4), resolve(world,A).anchor());
        assertEquals(A, resolve(world,A.above(4)).bottom());
        world.deny = A.above(2);
        assertFalse(apply(world, List.of(B,A.above(4)), true));
        assertEquals(0, world.writes);
        world.deny = null;
        assertTrue(apply(world, List.of(A), false, BlindBlock.Position.TILTED));
        world.refuse = B;
        assertFalse(apply(world, List.of(A,B), true));
        for (int i = 0; i < 5; i++) assertEquals(BlindBlock.Position.TILTED, world.state(A.above(i)).getValue(BlindBlock.POSITION));
        world.refuse = null;
        assertTrue(apply(world, List.of(B,A), null));
        assertTrue(world.state(B).getValue(LIT));
        for (int i = 0; i < 5; i++) assertEquals(BlindBlock.Position.RAISED, world.state(A.above(i)).getValue(BlindBlock.POSITION));
        assertSame(neighbour, world.state(A.above(5)));
        assertTrue(apply(world, List.of(A.above(3),B), null));
        assertFalse(world.state(B).getValue(LIT));
        assertSame(blind, world.state(A));
    }

    private static final class Scene extends HashMap<BlockPos, BlockState> implements Access {
        private int writes;
        private BlockPos deny, unloaded, refuse;
        private boolean autoPropagate;
        public boolean loaded(BlockPos pos) { return !pos.equals(unloaded); }
        public BlockState state(BlockPos pos) { return getOrDefault(pos, Blocks.AIR.defaultBlockState()); }
        public boolean permitted(BlockPos pos) { return loaded(pos) && !pos.equals(deny); }
        public boolean set(BlockPos pos, BlockState state) {
            if (pos.equals(refuse)) return false;
            writes++;
            put(pos, state);
            if (autoPropagate) replaceAll((p, old) -> old.is(state.getBlock()) ? old.setValue(LIT, state.getValue(LIT)) : old);
            return true;
        }
    }
}
