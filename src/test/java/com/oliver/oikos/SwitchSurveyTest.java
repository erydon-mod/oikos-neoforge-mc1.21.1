package com.oliver.oikos;

import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.BlockGetter;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SwitchSurveyTest {
    private static BlockState layer, vault, lantern, cover, coffer;

    private static BlockState partial(String id, Property<?>... stateProperties) {
        var block = new Block(BlockBehaviour.Properties.of().noOcclusion()) {
            @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
                builder.add(stateProperties);
            }
            @Override public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
                return box(0, 0, 0, 2, 16, 16);
            }
        };
        return Registry.register(BuiltInRegistries.BLOCK, ResourceLocation.parse(id), block).defaultBlockState();
    }

    static void registerFixtures() {
        cover = partial("erydon:cover_survey_gloss", BlockStateProperties.FACING).setValue(BlockStateProperties.FACING, Direction.UP);
        coffer = partial("erydon:ceiling_coffered_georgian_survey", BlockStateProperties.WATERLOGGED);
        layer = partial("erydon:survey_layer_vertical", BlockStateProperties.LAYERS);
        vault = partial("erydon:survey_slope_shallow_lower", BlockStateProperties.HALF)
                .setValue(BlockStateProperties.HALF, net.minecraft.world.level.block.state.properties.Half.TOP);
        lantern = partial("daedalon:survey_lantern", BlockStateProperties.LIT).setValue(BlockStateProperties.LIT, true);
    }

    private static class Scene implements BlockGetter, SwitchLights.Access {
        final Map<BlockPos,BlockState> blocks = new HashMap<>();
        int reads;
        public int getHeight() { return 384; }
        public int getMinBuildHeight() { return -64; }
        public BlockEntity getBlockEntity(BlockPos pos) { throw new AssertionError(); }
        public FluidState getFluidState(BlockPos pos) { throw new AssertionError(); }
        public boolean loaded(BlockPos pos) { return !isOutsideBuildHeight(pos); }
        public BlockState getBlockState(BlockPos pos) {
            assertTrue(loaded(pos));
            reads++;
            return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState());
        }
        public BlockState state(BlockPos pos) { return getBlockState(pos); }
        public boolean permitted(BlockPos pos) { throw new AssertionError(); }
        public boolean set(BlockPos pos, BlockState state) { throw new AssertionError(); }
    }

    @Test void seesEveryBayOfAVaultedCellarWithoutTheSurroundingGallery() {
        var scene = new Scene();
        var racks = new HashSet<BlockPos>();
        var lamps = new HashSet<BlockPos>();
        var floor = new HashSet<BlockPos>();
        var rack = Oikos.WINE_RACKS.get("ebony_wine_rack").defaultBlockState();
        for (int x = -4; x <= 4; x++) for (int z = -8; z <= 8; z++) {
            var foot = new BlockPos(x, 0, z);
            floor.add(foot.below());
            scene.blocks.put(foot.below(), Blocks.OAK_PLANKS.defaultBlockState());
            boolean pillar = x%4 == 0 && z%4 == 0;
            boolean eastWest = Math.abs(x) == 4, northSouth = Math.abs(z) == 8;
            if (pillar) {
                for (int i = 0; i < 5; i++) scene.blocks.put(foot.above(i), Blocks.STONE.defaultBlockState());
            } else if (eastWest || northSouth) {
                var face = eastWest ? x > 0 ? Direction.WEST : Direction.EAST : z > 0 ? Direction.NORTH : Direction.SOUTH;
                for (int i = 0; i < 3; i++) {
                    var p = foot.above(i);
                    racks.add(p);
                    scene.blocks.put(p, rack.setValue(WineRackBlock.FACING, face));
                    scene.blocks.put(p.relative(face.getOpposite()), layer);
                }
                scene.blocks.put(foot.above(4).relative(face.getOpposite(), 2), lantern);
            }
            if (Math.abs(x) == 2 && Math.abs(z)%4 == 2) {
                lamps.add(foot.above(4));
                scene.blocks.put(foot.above(4), lantern);
            }
            scene.blocks.put(foot.above(5), vault);
            scene.blocks.put(foot.above(6), lantern);
        }
        // A chain hole in one vault leaves the other ceilings unchanged.
        scene.blocks.remove(new BlockPos(2, 5, 2));
        scene.blocks.put(new BlockPos(2, 6, 2), Blocks.STONE.defaultBlockState());
        scene.blocks.put(new BlockPos(0, 5, 0), Blocks.STONE.defaultBlockState());
        var player = new BlockPos(1, 0, 2);
        var room = SwitchSurvey.room(scene, player);
        var switches = SwitchSurvey.room(scene, player, true);
        var devices = SwitchSurvey.devices(switches, p -> SwitchLights.resolve(scene, p));
        assertEquals(153, floor.size());
        assertTrue(room.blocks().containsAll(floor));
        assertEquals(108, racks.size());
        assertTrue(room.blocks().containsAll(racks));
        assertTrue(room.blocks().containsAll(lamps));
        assertTrue(room.blocks().stream().noneMatch(p -> p.getY() >= 5));
        assertEquals(108 + 8, switches.blocks().size());
        assertEquals(12 + 8, devices.size());
        assertTrue(devices.values().containsAll(lamps));
        assertTrue(room.blocks().containsAll(devices.values()));
        for (var p : racks) assertFalse(room.cut(p, 15));
        assertFalse(room.cut(new BlockPos(0, 1, 0), 15), "interior pier");
        var east = new BlockPos(5, 1, 1);
        assertTrue(room.cut(east, SwitchSurvey.EAST));
        assertFalse(room.cut(east, SwitchSurvey.WEST));
        assertFalse(room.cut(east, 0));
    }

    @Test void ceilingCutawayKeepsTheSpotlightAndOmitsTheFloorAbove() {
        var wood = Oikos.POLISHED.get("oak_polished_layer").defaultBlockState().setValue(WoodLayerBlock.TOP, true);
        var spot = Oikos.LIGHTS.stream().filter(l -> l.fixture().spotlight()).findFirst().orElseThrow();
        var foot = BlockPos.ZERO;
        for (var ceiling : java.util.List.of(cover, coffer, wood)) {
            var scene = new Scene();
            scene.blocks.put(foot.below(), Blocks.OAK_PLANKS.defaultBlockState());
            scene.blocks.put(foot.above(3), spot.defaultBlockState());
            scene.blocks.put(foot.above(4), ceiling);
            scene.blocks.put(foot.above(5), lantern);
            var room = SwitchSurvey.room(scene, foot);
            assertTrue(room.blocks().contains(foot.below()));
            assertTrue(room.blocks().contains(foot.above(3)));
            assertFalse(room.blocks().contains(foot.above(4)));
            assertFalse(room.blocks().contains(foot.above(5)));
            assertEquals(java.util.List.of(foot.above(3)), SwitchSurvey.room(scene, foot, true).blocks());
        }
    }

    @Test void theSurveyIsBoundedEvenOutdoorsAndStopsAtAClosedDoor() {
        var scene = new Scene();
        var origin = BlockPos.ZERO;
        scene.blocks.put(origin.below(), Blocks.STONE.defaultBlockState());
        for (int i = -18; i <= 18; i++) scene.blocks.put(origin.above().east(2).south(i), layer);
        var entrance = origin.east(2).above();
        var door = Blocks.OAK_DOOR.defaultBlockState();
        scene.blocks.put(entrance, door);
        var beyond = origin.east(3);
        var far = origin.west(18);
        for (var p : java.util.List.of(beyond, far, far.west())) scene.blocks.put(p, lantern);
        var closed = SwitchSurvey.room(scene, origin);
        assertFalse(closed.blocks().contains(beyond));
        assertTrue(closed.blocks().contains(far));
        assertFalse(closed.blocks().contains(far.west()));
        scene.blocks.put(entrance, door.setValue(BlockStateProperties.OPEN, true));
        scene.reads = 0;
        assertTrue(SwitchSurvey.room(scene, origin).blocks().contains(beyond));
        assertTrue(scene.reads < 13_000, "fixed radius and height, independent of sight line length");
    }
}
