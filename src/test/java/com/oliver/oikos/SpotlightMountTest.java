package com.oliver.oikos;

import com.oliver.oikos.client.DoorTargeting;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.BlockGetter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static com.oliver.oikos.SpotlightMount.backing;
import static com.oliver.oikos.SpotlightMount.rise;
import static org.junit.jupiter.api.Assertions.*;

class SpotlightMountTest {
    private static final BlockPos OWNER = new BlockPos(15, 79, -16);

    private enum Mask implements StringRepresentable {
        U00, U01, U08, U10, U80, UFF;
        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }
    private static final EnumProperty<Mask> MASK = EnumProperty.create("unused", Mask.class);

    @BeforeAll static void register() {
        BookshelfBlockTest.registerFurniture();
    }

    // Mirror the optional mod's registry and property contracts without loading its classes.
    private static BlockState erydon(String path, Property<?>... fields) {
        var block = new Block(BlockBehaviour.Properties.of().noOcclusion()) {
            @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
                builder.add(fields);
            }
        };
        return Registry.register(BuiltInRegistries.BLOCK, ResourceLocation.fromNamespaceAndPath("erydon", path), block).defaultBlockState();
    }

    private static BooleanProperty panel, obstructed, upper;
    private static IntegerProperty thickness;
    private static BlockState assemblyTop, stone, stoneVeneer, targetVeneer;

    private static BlockState registered(String path) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("erydon", path)).defaultBlockState();
    }

    static void registerFixtures() {
        for (String finish : List.of("black", "white", "bronze", "silver")) {
            erydon("cover_spotlight_test_" + finish, BlockStateProperties.FACING, BlockStateProperties.WATERLOGGED);
        }
        erydon("cover_spotlight_target", BlockStateProperties.FACING);
        for (String prefix : List.of("", "test_marble_")) {
            for (String style : List.of("georgian", "modern", "byzantine")) {
                erydon(prefix + "ceiling_coffered_" + style + "_spotlight_test", MASK);
            }
        }
        panel = BooleanProperty.create("panel");
        obstructed = BooleanProperty.create("obstructed");
        var assembly = new Block(BlockBehaviour.Properties.of().dynamicShape().noOcclusion()) {
            @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
                builder.add(panel, obstructed);
            }
            @Override public net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState state, BlockGetter world,
                    BlockPos pos, net.minecraft.world.phys.shapes.CollisionContext context) {
                assertEquals(OWNER.above(), pos);
                var cornice = box(0, 12, 0, state.getValue(obstructed) ? 10 : 3, 16, 16);
                return state.getValue(panel) ? net.minecraft.world.phys.shapes.Shapes.or(cornice,
                        box(0, 15.99, 0, 16, 16, 16)) : cornice;
            }
        };
        assemblyTop = Registry.register(BuiltInRegistries.BLOCK, ResourceLocation.fromNamespaceAndPath("erydon", "cornice_assembly"), assembly)
                .defaultBlockState().setValue(panel, true).setValue(obstructed, false);
        thickness = IntegerProperty.create("layers", 1, 8);
        upper = BooleanProperty.create("top");
        stone = erydon("spotlight_test_layer", thickness, upper);
        stoneVeneer = erydon("spotlight_test_layer_multiface", BlockStateProperties.LAYERS, BlockStateProperties.UP, BlockStateProperties.DOWN,
                BlockStateProperties.NORTH, BlockStateProperties.SOUTH, BlockStateProperties.EAST, BlockStateProperties.WEST);
        targetVeneer = erydon("spotlight_target_layer_multiface", BlockStateProperties.LAYERS, BlockStateProperties.UP, BlockStateProperties.DOWN,
                BlockStateProperties.NORTH, BlockStateProperties.SOUTH, BlockStateProperties.EAST, BlockStateProperties.WEST)
                .setValue(BlockStateProperties.NORTH, false).setValue(BlockStateProperties.SOUTH, false)
                .setValue(BlockStateProperties.EAST, false).setValue(BlockStateProperties.WEST, false)
                .setValue(BlockStateProperties.LAYERS, 1).setValue(BlockStateProperties.UP, true).setValue(BlockStateProperties.DOWN, false);
    }

    @Test void fitsAllOikosCeilingsAndEveryThicknessOfHorizontalTimber() {
        for (var coffer : Oikos.COFFERS) assertEquals(3d / 16, rise(coffer.defaultBlockState()));
        for (var block : BuiltInRegistries.BLOCK) {
            if (!(block instanceof WoodLayerBlock layer) || layer.kind() != WoodLayerBlock.Kind.HORIZONTAL) continue;
            for (var state : block.getStateDefinition().getPossibleStates()) {
                double expected = state.getValue(WoodLayerBlock.TOP) ? 1 - state.getValue(BlockStateProperties.LAYERS) / 8d : 0;
                assertEquals(expected, rise(state));
            }
        }
        assertEquals(0, rise(Blocks.STONE.defaultBlockState()));
        var slab = Blocks.QUARTZ_SLAB.defaultBlockState();
        for (var type : SlabType.values())
            assertEquals(type == SlabType.TOP ? .5 : 0, rise(slab.setValue(BlockStateProperties.SLAB_TYPE, type)));
        assertEquals(-1, rise(Blocks.AIR.defaultBlockState()));
        assertEquals(-1, rise(Blocks.OAK_FENCE.defaultBlockState()));
        assertEquals(-1, rise(Oikos.POLISHED.get("oak_polished_layer_vertical").defaultBlockState()));
    }

    @Test void undersideOfAThinCoverUsesItsVisibleFaceRegardlessOfFinish() {
        for (String finish : List.of("black", "white", "bronze", "silver")) {
            var cover = registered("cover_spotlight_test_" + finish);
            for (var side : Direction.values()) for (boolean wet : List.of(true, false)) {
                var state = cover.setValue(BlockStateProperties.FACING, side).setValue(BlockStateProperties.WATERLOGGED, wet);
                assertEquals(side == Direction.UP ? 15.94 / 16 : -1, rise(state), 1e-9);
                assertEquals(0, backing(rise(state)));
            }
        }
    }

    @Test void coverSharingACorniceOnlyFitsWithAFreeCentreAndAnUpperSkin() {
        var upper = assemblyTop;
        assertEquals(15.94 / 16, rise(new Scene(upper), OWNER));
        for (var state : List.of(upper.setValue(panel, false), upper.setValue(obstructed, true)))
            assertEquals(-1, rise(new Scene(state), OWNER.above(), state));
    }

    @Test void cofferCentreStaysClearOfTheEdgeStemsAndCarvedRosette() {
        for (String prefix : List.of("", "test_marble_")) {
            var georgian = registered(prefix + "ceiling_coffered_georgian_spotlight_test");
            var modern = registered(prefix + "ceiling_coffered_modern_spotlight_test");
            var byzantine = registered(prefix + "ceiling_coffered_byzantine_spotlight_test");
            for (var mask : Mask.values()) {
                assertEquals(15.5 / 16, rise(georgian.setValue(MASK, mask)));
                assertEquals((mask == Mask.U00 ? 15.5 : prefix.isEmpty() ? 14.5 : 14) / 16,
                        rise(modern.setValue(MASK, mask)));
                var state = byzantine.setValue(MASK, mask);
                double y = switch (mask) {
                    case U00 -> 14.57972;
                    case U01, U08 -> 13.51656;
                    default -> 13.5;
                };
                assertEquals(y / 16, rise(state));
                assertEquals((mask == Mask.U00 ? 15 : y) / 16, rise(state) + backing(rise(state)), 1e-9);
            }
        }
    }

    @Test void reverseStoneLayersAndVeneersDoNotUseTheInvisibleTargetingPost() {
        var veneer = stoneVeneer;
        for (var field : List.of(BlockStateProperties.NORTH, BlockStateProperties.SOUTH, BlockStateProperties.EAST, BlockStateProperties.WEST, BlockStateProperties.DOWN))
            veneer = veneer.setValue(field, false);
        var timber = Oikos.PANELLING.get(0).defaultBlockState();
        int ceiling = PanellingBlock.bit(Direction.UP);
        for (int count = 1; count <= 8; count++) {
            double lift = 1 - count / 8d;
            var slab = stone.setValue(thickness, count);
            assertEquals(lift, rise(slab.setValue(upper, true)));
            assertEquals(0, rise(slab.setValue(upper, false)));
            var top = veneer.setValue(BlockStateProperties.LAYERS, count).setValue(BlockStateProperties.UP, true);
            assertEquals(lift, rise(top));
            assertEquals(count < 8, SpotlightMount.helper(top));
            assertEquals(0, rise(top.setValue(BlockStateProperties.DOWN, true)));
            assertFalse(SpotlightMount.helper(top.setValue(BlockStateProperties.DOWN, true)));
            assertEquals(-1, rise(top.setValue(BlockStateProperties.UP, false)));
            assertEquals(count < 4 ? lift : count == 4 ? -1 : 0, rise(top.setValue(BlockStateProperties.NORTH, true)));
            var panel = timber.setValue(PanellingBlock.LAYERS, count);
            assertEquals(lift, rise(PanellingBlock.withFaces(panel, ceiling)));
            assertEquals(0, rise(PanellingBlock.withFaces(panel, ceiling | PanellingBlock.bit(Direction.DOWN))));
            assertEquals(rise(top.setValue(BlockStateProperties.NORTH, true)),
                    rise(PanellingBlock.withFaces(panel, ceiling | PanellingBlock.bit(Direction.NORTH))));
        }
    }

    @Test void changesToTheSupportMoveTheOutlineAndApertureWithOneReadEach() {
        class Room implements BlockGetter {
            BlockState ceiling;
            int reads;
            public int getHeight() { return 384; }
            public int getMinBuildHeight() { return -64; }
            public BlockEntity getBlockEntity(BlockPos pos) { throw new AssertionError(); }
            public FluidState getFluidState(BlockPos pos) { throw new AssertionError(); }
            public BlockState getBlockState(BlockPos pos) {
                assertEquals(OWNER.above(), pos);
                reads++;
                return ceiling;
            }
        }
        var room = new Room();
        var top = Oikos.POLISHED.get("oak_polished_layer").defaultBlockState().setValue(WoodLayerBlock.TOP, true);
        var lamps = Oikos.LIGHTS.stream().filter(light -> light.fixture().spotlight()).toList();
        assertEquals(4, lamps.size());
        for (var lamp : lamps) for (var state : lamp.getStateDefinition().getPossibleStates()) {
            for (int layers = 1; layers <= 8; layers++) {
                room.ceiling = top.setValue(BlockStateProperties.LAYERS, layers);
                double lift = 1 - layers / 8d;
                room.reads = 0;
                assertSame(state, state.updateShape(Direction.UP, room.ceiling, null, OWNER, OWNER.above()));
                assertEquals(1 + lift, state.getShape(room, OWNER).max(Direction.Axis.Y), 1e-9);
                assertEquals(OWNER.getY() + lamp.fixture().sourceY / 64 + lift,
                        PictureLightBlock.source(room, OWNER, state).y, 1e-9);
                assertEquals(2, room.reads);
            }
            room.ceiling = Blocks.AIR.defaultBlockState();
            assertTrue(state.updateShape(Direction.UP, room.ceiling, null, OWNER, OWNER.above()).isAir());
            assertEquals(0, rise(room, OWNER));
        }
    }

    @Test void lookingUpOrAcrossACoverKeepsTheTrueAimAndSendsTheOwnerCell() {
        var cover = registered("cover_spotlight_target").setValue(BlockStateProperties.FACING, Direction.UP);
        var world = new Scene(cover);
        var top = Vec3.atBottomCenterOf(OWNER.above());
        var ceilingHit = new BlockHitResult(top.add(0, 15.99 / 16, 0), Direction.DOWN, OWNER.above(), false);
        var hit = DoorTargeting.pick(world, top.add(0, -2, 0), ceilingHit, null, 4);
        assertEquals(top.y + 15.94 / 16 - .01, hit.getLocation().y, 1e-7);
        checkPacket(world, hit);

        // A grazing ray never visits the owner's Y level.
        var point = top.add(0, 15.94 / 16 - .005, 0);
        for (var side : Direction.Plane.HORIZONTAL) {
            var eye = point.relative(side, 2);
            var end = point.relative(side, -2);
            var miss = BlockHitResult.miss(end, side, BlockPos.containing(end));
            var fromSide = DoorTargeting.pick(world, eye, miss, null, 4);
            assertEquals(side, fromSide.getDirection());
            assertEquals(.06, fromSide.getLocation().distanceTo(point), 1e-7);
            checkPacket(world, fromSide);
            var nearer = new BlockHitResult(point.relative(side, 1), side, OWNER.above().relative(side), false);
            assertSame(nearer, DoorTargeting.pick(world, eye, nearer, null, 4));
        }
    }

    @Test void aMultifaceSelectionPostDoesNotStealTheHitOrExtendReach() {
        var veneer = targetVeneer;
        var world = new Scene(veneer);
        var post = Vec3.atBottomCenterOf(OWNER.above());
        var eye = post.add(0, -2, 0);
        var target = new BlockHitResult(post, Direction.DOWN, OWNER.above(), false);
        assertEquals(OWNER.above(), DoorTargeting.pick(world, eye, target, null, 2.5).getBlockPos());
        var hit = DoorTargeting.pick(world, eye, target, null, 3);
        assertEquals(post.y + .875 - .01, hit.getLocation().y, 1e-7);
        checkPacket(world, hit);

        // At 45 degrees vanilla hits the side of the 4/16-wide picking post.
        // Oblique rays must still reach the disc, with the normal reach limit.
        var centre = post.add(0, .875 - .01, 0);
        for (var side : Direction.Plane.HORIZONTAL) {
            var from = centre.relative(side, 2).add(0, -2, 0);
            var sideHit = new BlockHitResult(centre.relative(side, .125).add(0, -.125, 0),
                    side, OWNER.above(), false);
            assertEquals(OWNER.above(), DoorTargeting.pick(world, from, sideHit, null, 2.7).getBlockPos());
            var oblique = DoorTargeting.pick(world, from, sideHit, null, 3);
            assertEquals(0, centre.distanceTo(oblique.getLocation()), 1e-7);
            checkPacket(world, oblique);
        }
    }

    private static void checkPacket(Scene world, BlockHitResult hit) {
        assertEquals(HitResult.Type.BLOCK, hit.getType());
        assertEquals(OWNER, hit.getBlockPos());
        assertEquals(OWNER.above(), BlockPos.containing(hit.getLocation()));
        var packet = DoorTargeting.interactionHit(world, hit);
        assertSame(packet, DoorTargeting.interactionHit(world, packet));
        var buf = PacketByteBufs.create();
        try {
            buf.writeBlockHitResult(packet);
            var decoded = buf.readBlockHitResult();
            assertEquals(OWNER, decoded.getBlockPos());
            assertEquals(OWNER, BlockPos.containing(decoded.getLocation()));
            assertEquals(hit.getDirection(), decoded.getDirection());
            assertEquals(0, decoded.getLocation().add(0, rise(world.ceiling), 0).distanceTo(hit.getLocation()), 1e-6);
        } finally {
            buf.release();
        }
    }

    private static final class Scene implements BlockGetter {
        final BlockState ceiling;
        final BlockState lamp = Oikos.LIGHTS.stream().filter(light -> light.fixture().spotlight())
                .findFirst().orElseThrow().defaultBlockState();
        Scene(BlockState ceiling) { this.ceiling = ceiling; }
        public int getHeight() { return 384; }
        public int getMinBuildHeight() { return -64; }
        public BlockEntity getBlockEntity(BlockPos pos) { throw new AssertionError(); }
        public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        public BlockState getBlockState(BlockPos pos) {
            return OWNER.equals(pos) ? lamp : OWNER.above().equals(pos) ? ceiling : Blocks.AIR.defaultBlockState();
        }
    }
}
