package com.oliver.oikos;

import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static com.oliver.oikos.RailingBlock.*;
import static org.junit.jupiter.api.Assertions.*;

class RailingBlockTest {
    private static final BlockPos START = new BlockPos(-16, 64, 15);

    @BeforeAll static void register() { BookshelfBlockTest.registerFurniture(); }

    private static BlockState railing(String metal, String style) {
        return Oikos.RAILINGS.stream().filter(r -> r.metal().equals(metal) && r.style().equals(style))
                .findFirst().orElseThrow().defaultBlockState();
    }

    private static final class Grid implements BlockGetter, BookshelfDoorBlock.PanelAccess {
        final Map<BlockPos, BlockState> cells = new HashMap<>();
        BlockPos unavailable, denied, fail, centre;
        int reads;

        public int getMinBuildHeight() { return -64; }
        public int getHeight() { return 384; }
        public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        public FluidState getFluidState(BlockPos pos) { return state(pos).getFluidState(); }
        public BlockState getBlockState(BlockPos pos) {
            reads++;
            if (centre != null) {
                assertTrue(Math.abs(pos.getX()-centre.getX()) <= 2 && Math.abs(pos.getY()-centre.getY()) <= 2
                        && Math.abs(pos.getZ()-centre.getZ()) <= 2, pos::toString);
            }
            return state(pos);
        }
        public boolean inBounds(BlockPos pos) { return !isOutsideBuildHeight(pos); }
        public boolean loaded(BlockPos pos) { return !pos.equals(unavailable); }
        public boolean mayModify(BlockPos pos) { return !pos.equals(denied); }
        public boolean occupied(AABB closing) { throw new AssertionError(); }
        public BlockState state(BlockPos pos) {
            assertTrue(loaded(pos));
            return cells.getOrDefault(pos, Blocks.AIR.defaultBlockState());
        }
        public boolean set(BlockPos pos, BlockState state) {
            if (pos.equals(fail)) return false;
            cells.put(pos.immutable(), state);
            return true;
        }
        Layout at(BlockPos pos) {
            centre = pos;
            reads = 0;
            var result = layout(this, pos, state(pos));
            assertTrue(reads <= 96);
            centre = null;
            return result;
        }
    }

    @Test void allFinishesShareShapesAndKeepLightingIndependentOfTheWorld() {
        var room = new Grid();
        assertEquals(9, Oikos.RAILINGS.size());
        var metal = railing("iron","modern").getShape(room, START);
        var wood = railing("oak","wall").getShape(room, START);
        assertEquals(11.73734/16, wood.bounds().getXsize(), 1e-6);
        for (var block : Oikos.RAILINGS) {
            var initial = block.defaultBlockState();
            assertEquals(Spacing.EVERY_4, initial.getValue(SPACING));
            assertEquals(Profile.FLAT, initial.getValue(PROFILE));
            assertSame(block.timber() ? wood : metal, initial.getCollisionShape(room, START));
            assertEquals(List.of(SPACING), DebugStickProperties.visible(
                    block.getStateDefinition().getProperties(), initial, room, START));
            assertEquals(336, block.getStateDefinition().getPossibleStates().size());
            room.reads = 0;
            for (var state : block.getStateDefinition().getPossibleStates()) {
                boolean water = state.getValue(WATERLOGGED);
                // As in PolishedWoodTest, the test registry is populated after
                // vanilla bootstraps its fluid cache. Exercise the owning block.
                assertEquals(water, block.getFluidState(state).is(Fluids.WATER));
                assertEquals(!water, state.propagatesSkylightDown(room, START));
                assertEquals(water ? 1 : 0, state.getLightBlock(room, START));
                for (var side : Direction.values()) assertTrue(state.getFaceOcclusionShape(room, START, side).isEmpty());
                for (var mirror : Mirror.values()) assertSame(state, state.mirror(mirror).mirror(mirror));
                var turned = state.rotate(Rotation.CLOCKWISE_90);
                assertSame(state, turned.rotate(Rotation.COUNTERCLOCKWISE_90));
                var front = state.getValue(PROFILE).uphill();
                if (front != null) assertEquals(front.getClockWise(), turned.getValue(PROFILE).uphill());
            }
            assertEquals(0, room.reads);
        }
    }

    @Test void timberWallsJoinAllWoodsAndFollowTheOriginalFlightTransitions() {
        var woods = List.of(railing("oak","wall"), railing("walnut","wall"), railing("ebony","wall"));
        for (int i = 0; i < 16; i++) {
            var room = new Grid();
            var next = START.offset(dx(i),0,dz(i));
            room.set(START, woods.get(i%3));
            room.set(next, woods.get((i+1)%3));
            room.set(next.above(), woods.get((i+2)%3));
            assertEquals(1 << i, room.at(START).arms());
            assertEquals(1 << (i^2), room.at(next).arms());
            assertTrue(editSpacing(room, START, Spacing.NONE));
            assertFalse(room.at(next.above()).pier());
            room.set(next, railing("iron","georgian"));
            assertEquals(0, room.at(START).arms());
        }
        for (int arm = 0; arm < 4; arm++) for (boolean shallow : List.of(true,false)) {
            var room = new Grid();
            var side = Direction.from2DDataValue(arm ^ 2);
            var route = new ArrayList<BlockPos>();
            route.add(START);
            room.set(START, woods.get(0));
            for (int i=0;i<6;i++) {
                var pos = START.relative(side,i+1).above(1+(shallow?i/2:i));
                route.add(pos);
                var profile = Profile.slope(shallow ? i%2 == 0 ? 6 : 2 : 4, side);
                room.set(pos, woods.get(i%3).setValue(PROFILE,profile));
            }
            var end = route.get(6).relative(side);
            room.set(end, woods.get(2));
            route.add(end);
            for(int i=0;i<7;i++) {
                int grade = shallow ? i<5 ? 4 : 0 : i<6 ? 8 : 0;
                var section = room.at(route.get(i));
                assertEquals(grade, section.rise(arm));
                assertEquals(-grade, room.at(route.get(i+1)).rise(arm^2));
                if (shallow && i>=1 && i<5) assertEquals(i%2==1?-2:2, section.base());
                if (shallow && i==6) assertFalse(section.pier());
            }
        }
    }

    @Test void allSixteenDirectionsMeetAtOneMidpointIncludingAcrossChunkBoundaries() {
        for (var style : List.of("modern", "georgian", "gothic")) for (int arm = 0; arm < 16; arm++) {
            var room = new Grid();
            var a = railing("bronze", style);
            var b = railing("iron", style);
            var end = START.offset(dx(arm), 0, dz(arm));
            room.set(START, a);
            room.set(end, b);
            assertEquals(1 << arm, room.at(START).arms());
            assertEquals(1 << (arm ^ 2), room.at(end).arms());
            assertEquals(-dx(arm), dx(arm ^ 2));
            assertEquals(-dz(arm), dz(arm ^ 2));
            var mid = Vec3.atCenterOf(START).lerp(Vec3.atCenterOf(end), .5);
            var seam = new AABB(mid, mid).inflate(.01);
            for (var p : List.of(START, end)) {
                var shape = room.state(p).getCollisionShape(room, p);
                assertTrue(shape.toAabbs().stream().anyMatch(box -> box.move(p).intersects(seam)));
                assertSame(shape, room.state(p).getShape(room, p));
            }
            if (arm < 4) continue;
            var first = START.offset(dx(arm & 3), 0, dz(arm & 3));
            var second = end.offset(-dx(arm & 3), 0, -dz(arm & 3));
            for (var gap : List.of(first, second)) {
                room.set(gap, Blocks.STONE.defaultBlockState());
                assertEquals(0, room.at(START).arms() & (1 << arm));
                assertEquals(0, room.at(end).arms() & (1 << (arm ^ 2)));
                room.set(gap, Blocks.WATER.defaultBlockState());
                assertEquals(1 << arm, room.at(START).arms());
            }
            room.cells.remove(end);
            assertEquals(0, room.at(START).arms());
        }
    }

    @Test void shortLinksWinAndAdjacentMasonryOnlyTerminatesOpenEnds() {
        var room = new Grid();
        var rail = railing("iron", "modern");
        room.set(START, rail);
        room.set(START.north(), rail);
        room.set(START.north().east(), rail);
        room.set(START.north(2).east(), rail);
        assertEquals(1, room.at(START).arms());
        room.set(START.east(), Blocks.STONE.defaultBlockState());
        room.set(START.south(), Blocks.STONE.defaultBlockState());
        assertEquals(5, room.at(START).arms());
        room.set(START.west(), rail);
        assertEquals(9, room.at(START).arms());
        room.set(START.east(), rail);
        assertEquals(11, room.at(START).arms());
        room.set(START.south(), rail);
        assertEquals(15, room.at(START).arms());
        room.set(START.north(), railing("bronze", "gothic"));
        assertEquals(14, room.at(START).arms());
        assertEquals(0, room.at(START.north()).arms());
    }

    @Test void stackedStepsShareOnlyTheMatchingArmsAndStayInsideTheMeshBorder() {
        var room = new Grid();
        var rail = railing("iron", "gothic");
        for (int y = 0; y < 12; y++) {
            room.set(START.above(y), rail);
            room.set(START.east().above(y), railing("bronze", "gothic"));
            if (y < 6) room.set(START.west().above(y), rail);
        }
        assertTrue(room.at(START).bottom());
        assertFalse(room.at(START).top());
        assertTrue(room.at(START.above(11)).top());
        assertEquals(10, room.at(START).above());
        var step = room.at(START.above(5));
        assertEquals(10, step.arms());
        assertEquals(10, step.below());
        assertEquals(2, step.above());
        assertFalse(step.top() || step.bottom());
        room.set(START.above(6), railing("iron", "modern"));
        assertEquals(0, room.at(START.above(5)).above());
        assertFalse(room.at(START.above(5)).top());
    }

    @Test void shallowAndSteepFlightsMeetBothLandingsAndContinueInTallStacks() {
        for (int arm = 0; arm < 4; arm++) for (boolean steep : List.of(false, true)) {
            var room = new Grid();
            var rail = railing("bronze", "georgian");
            var side = Direction.from2DDataValue(arm ^ 2);
            var supports = steep ? List.of("stairs", "stairs", "stairs")
                    : List.of("stairs_shallow_bottom", "stairs_shallow_top", "stairs_shallow_bottom", "stairs_shallow_top");
            var route = new ArrayList<BlockPos>();
            route.add(START);
            room.set(START.below(), Blocks.STONE.defaultBlockState());
            for (int i = 0; i < supports.size(); i++) {
                var pos = START.relative(side, i+1).above(1 + (steep ? i : i/2));
                route.add(pos);
                room.set(pos.below(), Oikos.POLISHED.get("oak_polished_" + supports.get(i))
                        .defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, side));
            }
            var end = route.get(route.size()-1).relative(side);
            route.add(end);
            room.set(end.below(), Blocks.STONE.defaultBlockState());
            for (int level = 0; level < 5; level++) {
                for (var pos : route) room.set(pos.above(level), supported(rail, room.state(pos.above(level).below())));
            }
            for (int level = 0; level < 5; level++) for (int i = 1; i < route.size(); i++) {
                var a = route.get(i-1).above(level);
                var b = route.get(i).above(level);
                var lower = room.at(a);
                var upper = room.at(b);
                int rise = (steep ? 4 : 2) * (i == 1 || i == route.size()-1 ? 1 : 2);
                assertTrue((lower.arms() & 1 << arm) != 0);
                assertTrue((upper.arms() & 1 << (arm ^ 2)) != 0);
                assertEquals(rise, lower.rise(arm));
                assertEquals(-rise, upper.rise(arm ^ 2));
                assertEquals(8*a.getY()+lower.base()+rise, 8*b.getY()+upper.base());
                if (level < 4) assertTrue((lower.above() & 1 << arm) != 0);
            }
        }
    }

    @Test void stackedSlabFlightsChooseReciprocalPartnersOnBothSidesOfEachHalfStep() {
        var rail = railing("iron", "modern");
        var slab = Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.BOTTOM);
        for (int arm = 0; arm < 4; arm++) {
            var room = new Grid();
            var side = Direction.from2DDataValue(arm ^ 2);
            var mid = START.relative(side).above();
            var end = mid.relative(side);
            room.set(mid.below(), slab);
            for (int row = 0; row < 8; row++) for (var p : List.of(START, mid, end)) {
                room.set(p.above(row), supported(rail, room.state(p.above(row).below())));
            }
            for (int row = 0; row < 8; row++) {
                assertEquals(4, room.at(START.above(row)).rise(arm));
                assertEquals(-4, room.at(mid.above(row)).rise(arm ^ 2));
                assertEquals(4, room.at(mid.above(row)).rise(arm));
                assertEquals(-4, room.at(end.above(row)).rise(arm ^ 2));
            }
        }
        // Stack parity must never split ordinary level runs.
        for (int arm = 0; arm < 16; arm++) {
            var room = new Grid();
            var other = START.offset(dx(arm), 0, dz(arm));
            room.set(START.below(), rail);
            room.set(START, supported(rail, rail));
            room.set(other, rail);
            assertEquals(1 << arm, room.at(START).arms());
            assertEquals(1 << (arm ^ 2), room.at(other).arms());
        }
    }

    @Test void aStackBesideAStairCannotReachTheSameSideOfALandingTwice() {
        var rail = railing("bronze", "modern");
        var room = new Grid();
        room.set(START, rail);
        room.set(START.above(), supported(rail, rail));
        var upper = START.above().east();
        room.set(upper, rail.setValue(PROFILE, Profile.STEEP_NORTH));
        assertEquals(0, room.at(START).arms());
        assertEquals(2, room.at(START.above()).arms());
        assertEquals(-4, room.at(START.above()).rise(1));
        assertEquals(4, room.at(upper).rise(3));
    }

    @Test void slabsLandingsAndSupportChangesKeepTheWholeColumnSeated() {
        var rail = railing("bronze", "gothic");
        var slab = Blocks.SMOOTH_STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.BOTTOM);
        var room = new Grid();
        room.set(START, rail);
        room.set(START.east().above(), supported(rail, slab));
        room.set(START.east(2).above(), rail);
        assertEquals(4, room.at(START).rise(1));
        assertEquals(-4, room.at(START.east().above()).rise(3));
        assertEquals(4, room.at(START.east().above()).rise(1));
        assertEquals(-4, room.at(START.east(2).above()).rise(3));
        var stairs = Blocks.STONE_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
        assertEquals(Profile.FLAT, support(stairs.setValue(BlockStateProperties.HALF, Half.TOP)));
        var below = stairs;
        for (int y = 0; y < 7; y++) {
            below = rail.updateShape(Direction.DOWN, below, null, START.above(y), START.above(y-1));
            assertEquals(Profile.STEEP_NORTH, below.getValue(PROFILE));
        }
        assertEquals(Profile.FLAT, supported(below, Blocks.AIR.defaultBlockState()).getValue(PROFILE));
        var step = new Grid();
        step.set(START, supported(rail, slab));
        var shape = step.state(START).getShape(step, START);
        assertEquals(-.5, shape.min(Direction.Axis.Y));
        assertEquals(.5, shape.max(Direction.Axis.Y));
        assertNotNull(shape.clip(Vec3.atCenterOf(START).add(-1,-.75,0), Vec3.atCenterOf(START).add(1,-.75,0), START));
    }

    private static BlockState layer(int count) {
        return Oikos.POLISHED.get("oak_polished_layer").defaultBlockState().setValue(BlockStateProperties.LAYERS,count);
    }

    // Mirror the optional blocks' actual state and shape contracts, without
    // requiring any of those mods on the test classpath.
    private static BlockState fixture(String id, Function<BlockState,VoxelShape> shape, Property<?>... fields) {
        var block = new Block(BlockBehaviour.Properties.of().noOcclusion().dynamicShape()) {
            @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
                b.add(fields);
            }
            @Override public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
                assertSame(EmptyBlockGetter.INSTANCE,world);
                return shape.apply(state);
            }
        };
        return Registry.register(BuiltInRegistries.BLOCK, ResourceLocation.parse(id), block).defaultBlockState();
    }

    private static BlockState lawn, soil, slab, timber, custom, unnamed, uneven, wall, square,
            circular, gothic, entasis, narrow, floor, veneer, oldLawn;
    private static IntegerProperty settings, height, levels, count;
    private static BooleanProperty top;
    private static int[] eighths;
    private static List<BlockState> excluded;

    static void registerFixtures() {
        Function<BlockState,VoxelShape> surface = s -> Block.box(0,0,0,16,2*s.getValue(BlockStateProperties.LAYERS),16);
        lawn = fixture("botanikos:test_mowed_lawn_layer", surface,
                BlockStateProperties.LAYERS, BlockStateProperties.HORIZONTAL_FACING, BlockStateProperties.WATERLOGGED);
        soil = fixture("conquest:test_ash_layer", surface, BlockStateProperties.LAYERS, BlockStateProperties.WATERLOGGED);
        slab = fixture("conquest:test_andesite_slab", surface, BlockStateProperties.LAYERS, BlockStateProperties.SLAB_TYPE);
        settings = IntegerProperty.create("layer",1,4);
        eighths = new int[]{1,2,4,6};
        timber = fixture("conquest:test_acacia_log_slab", s ->
                Block.box(0,0,0,16,2*eighths[s.getValue(settings)-1],16),settings,BlockStateProperties.SLAB_TYPE);
        height = IntegerProperty.create("height",1,8);
        custom = fixture("example:test_earth", s ->
                Block.box(0,0,0,16,2*s.getValue(height),16),height);
        levels = IntegerProperty.create("depth_step",0,7);
        unnamed = fixture("example:test_terrain", s ->
                Block.box(0,0,0,16,2*(1+s.getValue(levels)),16),levels);
        uneven = fixture("example:test_corners", s -> Shapes.or(
                Block.box(0,0,0,8,4,8), Block.box(8,0,8,16,4,16)),levels);
        wall = fixture("example:test_cladding", s ->
                Block.box(0,0,0,16,16,2*s.getValue(BlockStateProperties.LAYERS)),BlockStateProperties.LAYERS);
        Function<BlockState,VoxelShape> shaft = s -> Block.box(4,0,4,12,16,12);
        square = fixture("erydon:test_column_square",shaft);
        circular = fixture("erydon:test_aged_column_circular",shaft);
        gothic = fixture("erydon:test_column_gothic",shaft);
        entasis = fixture("daedalon:test_entasis_column",shaft);
        narrow = fixture("conquest:test_acacia_log_pillar",s ->
                Block.box(7,0,7,9,16,9), BlockStateProperties.AXIS).setValue(BlockStateProperties.AXIS,Direction.Axis.Y);
        excluded = List.of(fixture("erydon:test_column_circular_double",shaft),
                fixture("erydon:test_column_circular_pilaster",shaft),narrow.setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        count = IntegerProperty.create("layers",1,8);
        top = BooleanProperty.create("top");
        floor = Registry.register(BuiltInRegistries.BLOCK, ResourceLocation.parse("erydon:test_timber_floor"), new Block(BlockBehaviour.Properties.of()) {
            @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
                b.add(count, top);
            }
        }).defaultBlockState().setValue(top,false);
        veneer = Registry.register(BuiltInRegistries.BLOCK, ResourceLocation.parse("erydon:test_timber_veneer"), new Block(BlockBehaviour.Properties.of()) {
            @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
                b.add(count, BlockStateProperties.DOWN, BlockStateProperties.UP, BlockStateProperties.WEST, BlockStateProperties.EAST, BlockStateProperties.NORTH, BlockStateProperties.SOUTH);
            }
        }).defaultBlockState().setValue(BlockStateProperties.DOWN,true).setValue(BlockStateProperties.UP,false).setValue(BlockStateProperties.NORTH,false)
                .setValue(BlockStateProperties.EAST,false).setValue(BlockStateProperties.SOUTH,false).setValue(BlockStateProperties.WEST,false);
        oldLawn = fixture("botanikos:older_lawn_layer", s ->
                Block.box(0,0,0,16,2*s.getValue(BlockStateProperties.LAYERS),16),
                BlockStateProperties.LAYERS, BlockStateProperties.HORIZONTAL_FACING);
    }

    @Test void lawnConquestLayersAndAdjustableSlabsUseTheirActualSurface() {
        assertEquals(Profile.FLAT, support(uneven));
        for (int i=1;i<=8;i++) {
            var seat = support(layer(i));
            for (var front : Direction.Plane.HORIZONTAL) {
                var state = lawn.setValue(BlockStateProperties.HORIZONTAL_FACING,front).setValue(BlockStateProperties.LAYERS,i);
                assertEquals(seat,support(state.setValue(WATERLOGGED,true)));
                assertEquals(seat,support(state.setValue(WATERLOGGED,false)));
            }
            assertEquals(seat,support(Blocks.SNOW.defaultBlockState().setValue(BlockStateProperties.LAYERS,i)));
            assertEquals(seat,support(soil.setValue(BlockStateProperties.LAYERS,i)));
            assertEquals(seat,support(custom.setValue(height,i)));
            assertEquals(seat,support(unnamed.setValue(levels,i-1)));
            assertEquals(Profile.FLAT,support(wall.setValue(BlockStateProperties.LAYERS,i)));
            for (var type : SlabType.values()) {
                var state = slab.setValue(BlockStateProperties.SLAB_TYPE,type).setValue(BlockStateProperties.LAYERS,i);
                assertEquals(type == SlabType.BOTTOM ? seat : Profile.FLAT,support(state));
                if (i > 4) continue;
                var wood = timber.setValue(BlockStateProperties.SLAB_TYPE,type).setValue(settings,i);
                assertEquals(type == SlabType.BOTTOM ? support(layer(eighths[i-1])) : Profile.FLAT,support(wood));
            }
        }
    }

    @Test void uprightColumnEndsReachTheShaftAndDoNotJoinTheSpacingCluster() {
        var rail = railing("iron","gothic").setValue(SPACING,Spacing.NONE);
        for (int arm=0;arm<4;arm++) {
            var side = Direction.from2DDataValue(arm ^ 2);
            var end = START.relative(side);
            var room = new Grid();
            room.set(START,rail);
            for (var other : excluded) {
                room.set(end,other);
                assertEquals(0,room.at(START).arms());
            }
            for (var column : List.of(square,circular,gothic,entasis,narrow)) {
                room.set(end,column);
                var layout = room.at(START);
                int extra = column == narrow ? 2 : 0;
                assertEquals(1<<arm,layout.arms());
                assertEquals(1<<arm,layout.columns());
                assertEquals(extra,layout.extension(arm));
                assertFalse(layout.pier());
                var shape = rail.getCollisionShape(room,START);
                double reach = side.getAxisDirection() == Direction.AxisDirection.POSITIVE
                        ? shape.max(side.getAxis())-1 : -shape.min(side.getAxis());
                assertEquals((5+extra)/16., reach, 1e-8);
            }
            room.set(START.above(),supported(rail,rail));
            room.set(end.above(),narrow);
            assertEquals(1<<arm,room.at(START).above());
            room.set(end.above(),gothic);
            assertEquals(0,room.at(START).above());
            assertEquals(0,room.at(START.above()).below());
            room.cells.remove(START.above());
            room.cells.remove(end.above());
            room.set(START,rail.setValue(PROFILE,Profile.slope(4,side.getOpposite())));
            assertEquals(1<<arm,room.at(START).columns());
            assertEquals(0,room.at(START).rise(arm));
            room.cells.remove(end);
            room.set(end.below(),gothic);
            room.set(START,supported(rail,layer(2)));
            assertEquals(1<<arm,room.at(START).columns());
            assertTrue(editSpacing(room,START,Spacing.EVERY_2));
            assertSame(gothic,room.state(end.below()));
            room.cells.remove(end.below());
            assertEquals(0,room.at(START).columns());
            room.set(START,rail);
            room.set(end,gothic);
            var diagonal = START.offset(dx(arm+4),0,dz(arm+4));
            room.set(diagonal,rail);
            assertEquals(1<<(arm+4),room.at(START).arms());
            assertEquals(1<<((arm+4)^2),room.at(diagonal).arms());
            assertEquals(0,room.at(START).columns());
        }
    }

    @Test void actualLayersAndErydonCompatibleStatesTransferEverySeatToTheWholeColumn() {
        // ERYDON declares its own equally named properties. Exercise that
        // contract and its optional multiface block without a hard dependency.
        var rail = railing("bronze","modern").setValue(SPACING,Spacing.EVERY_3);
        var room = new Grid();
        for (int n : List.of(1,2,3,4,5,6,7,8,6,5,1)) {
            var surface = layer(n);
            assertEquals(8-n, support(surface).drop);
            assertEquals(support(surface), support(floor.setValue(count,n)));
            assertEquals(support(surface), support(veneer.setValue(count,n)));
            assertEquals(Profile.FLAT, support(veneer.setValue(count,n).setValue(BlockStateProperties.EAST,true)));
            assertEquals(Profile.FLAT, support(floor.setValue(count,n).setValue(top,true)));
            assertEquals(Profile.FLAT, support(surface.setValue(WoodLayerBlock.TOP,true)));
            room.set(START.below(),surface);
            for (int y=0;y<9;y++) {
                var pos = START.above(y);
                var old = room.cells.getOrDefault(pos,rail);
                var state = old.updateShape(Direction.DOWN,room.state(pos.below()),null,pos,pos.below());
                room.set(pos,state);
                assertEquals(Spacing.EVERY_3, state.getValue(SPACING));
                assertEquals(y%2 == 1, state.getValue(PROFILE).odd());
                assertEquals(n-8, room.at(pos).base());
                var shape = state.getCollisionShape(room,pos);
                assertEquals(n/8.-1, shape.min(Direction.Axis.Y));
                assertEquals(n/8., shape.max(Direction.Axis.Y));
            }
        }
        assertSame(Profile.FLAT, support(Oikos.POLISHED.get("oak_polished_layer_vertical").defaultBlockState()));
    }

    @Test void allPairsOfEighthsJoinInBothDirectionsOnStraightDiagonalAndObliqueRuns() {
        for (int arm=0; arm<16; arm++) for (int a=1; a<=8; a++) for (int b=1; b<=8; b++) {
            var rail = railing("iron", List.of("modern","gothic","georgian").get((a+b+arm)%3));
            var other = START.offset(dx(arm),0,dz(arm));
            var room = new Grid();
            room.set(START.below(),layer(a));
            room.set(other.below(),layer(b));
            for (int i=0;i<3;i++) for (var p : List.of(START,other)) {
                room.set(p.above(i),supported(rail,room.state(p.above(i-1))));
            }
            for (int i=0;i<3;i++) {
                var from = room.at(START.above(i));
                var to = room.at(other.above(i));
                assertEquals(1<<arm, from.arms());
                assertEquals(1<<(arm^2), to.arms());
                assertEquals(b-a, from.rise(arm));
                assertEquals(a-b, to.rise(arm^2));
                assertEquals(from.base()+from.rise(arm), to.base());
                assertEquals(i==0?0:from.arms(), from.below());
                assertEquals(i==2?0:to.arms(), to.above());
            }
            if (arm == 1) {
                var mid = Vec3.atCenterOf(START).add(.5, (a+b)/16.-1, 0);
                var seam = new AABB(mid,mid).inflate(.001);
                for (var p : List.of(START,other)) {
                    var shape = room.state(p).getCollisionShape(room,p);
                    assertTrue(shape.toAabbs().stream().anyMatch(box -> box.move(p).intersects(seam)));
                }
            }
        }
    }

    @Test void theRunContinuesAcrossTheEighthLayerAndWrapsOntoTheNextRow() {
        for (int arm=0;arm<4;arm++) for (int a=2;a<=8;a++) for (int b=1;b<a;b++) {
            var room = new Grid();
            var rail = railing("bronze","gothic");
            var top = START.offset(dx(arm),1,dz(arm));
            room.set(START.below(),layer(a));
            room.set(top.below(),layer(b));
            for (int i=0;i<4;i++) for (var p : List.of(START,top)) {
                room.set(p.above(i), supported(rail,room.state(p.above(i-1))));
            }
            for (int i=0;i<4;i++) {
                var from = room.at(START.above(i));
                var to = room.at(top.above(i));
                assertEquals(8-a+b, from.rise(arm));
                assertEquals(a-b-8, to.rise(arm^2));
                assertEquals(i==3?0:from.arms(), from.above());
                assertEquals(i==0?0:to.arms(), to.below());
            }
            assertTrue(editSpacing(room, START, Spacing.EVERY_5));
            assertEquals(Spacing.EVERY_5, room.state(top.above(3)).getValue(SPACING));
        }
    }

    @Test void spacingEditsRefitOldLawnRunsFromTheBaseUpAndRollBackTheHeightsOnFailure() {
        var room = new Grid();
        var lawn = oldLawn;
        var rail = railing("iron", "georgian").setValue(WATERLOGGED, true);
        for (int x = 0; x < 8; x++) {
            var base = START.east(x);
            room.set(base.below(), lawn.setValue(BlockStateProperties.LAYERS, x+1));
            room.set(base, rail);
            room.set(base.above(), supported(rail, rail));
        }
        var old = Map.copyOf(room.cells);
        room.fail = START.above().east(4);
        assertFalse(editSpacing(room, START.above(), Spacing.EVERY_2));
        assertEquals(old, room.cells);
        room.fail = null;
        assertTrue(editSpacing(room, START.above(), Spacing.EVERY_2));
        for (int x = 0; x < 8; x++) for (int y = 0; y < 2; y++) {
            var pos = START.east(x).above(y);
            assertEquals(x-7, room.at(pos).base());
            assertEquals(Spacing.EVERY_2, room.state(pos).getValue(SPACING));
            assertTrue(room.state(pos).getValue(WATERLOGGED));
        }
    }

    @Test void allSixSpacingSettingsChangeAcrossAnEntireBranchedRunOrRollBack() {
        var room = new Grid();
        var rail = railing("iron", "georgian");
        var bronze = railing("bronze", "georgian").setValue(WATERLOGGED, true);
        for (int i = 0; i < 18; i++) room.set(START.east(i), rail);
        room.set(START.above(), bronze);
        room.set(START.north(2).west(), bronze);
        var end = START.north(2).west().north().west();
        room.set(end, rail);
        for (var spacing : Spacing.values()) {
            assertTrue(editSpacing(room, START.east(12), spacing));
            for (var state : room.cells.values()) assertEquals(spacing, state.getValue(SPACING));
            assertTrue(room.state(START.above()).getValue(WATERLOGGED));
            for (int i = 1; i < 17; i++) {
                var at = START.east(i);
                assertEquals(spacing.interval > 0 && at.getX() % spacing.interval == 0, room.at(at).pier());
            }
            assertEquals(spacing != Spacing.NONE, room.at(START).pier());
        }
        var original = Map.copyOf(room.cells);
        room.denied = end;
        assertFalse(editSpacing(room, START.east(4), Spacing.EVERY_3));
        assertEquals(original, room.cells);
        room.denied = null;
        room.unavailable = end;
        assertFalse(editSpacing(room, START.east(4), Spacing.EVERY_3));
        assertEquals(original, room.cells);
        room.unavailable = null;
        room.fail = end;
        assertFalse(editSpacing(room, START.east(4), Spacing.EVERY_3));
        assertEquals(original, room.cells);
    }
}
