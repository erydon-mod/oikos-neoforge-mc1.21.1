package com.oliver.oikos;

import com.oliver.oikos.client.DoorTargeting;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.BlockGetter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.oliver.oikos.SwitchBlock.*;
import static org.junit.jupiter.api.Assertions.*;

class SwitchBlockTest {
    private static final net.minecraft.core.RegistryAccess REGISTRIES = net.minecraft.core.RegistryAccess.EMPTY;
    private static final net.minecraft.world.level.Level WORLD = org.mockito.Mockito.mock(net.minecraft.world.level.Level.class);
    private static final BlockPos WALL = new BlockPos(-16, 71, 15);

    @BeforeAll
    static void register() {
        BookshelfBlockTest.registerFurniture();
        org.mockito.Mockito.when(WORLD.registryAccess()).thenReturn(REGISTRIES);
    }

    @Test
    void plateOwnsItsDataAcrossMechanicalClicksAndOnlyBroadcastsItsLabel() {
        var data = new SwitchData("Evening reading", List.of(WALL.above(), WALL.south()), ResourceLocation.parse("overworld"));
        assertEquals(List.of("georgian", "gothic", "modern"), Oikos.SWITCHES.stream().map(SwitchBlock::style).toList());
        for (var block : Oikos.SWITCHES) {
            var item = assertInstanceOf(SwitchItem.class, block.asItem());
            assertEquals(1, item.getDefaultMaxStackSize());
            var state = block.defaultBlockState();
            assertFalse(state.getValue(PRESSED));
            assertTrue(state.hasBlockEntity());
            var plate = block.newBlockEntity(WALL, state);
            assertSame(Oikos.SWITCH_ENTITY, plate.getType());
            assertNull(plate.data());
            plate.setData(data);
            var packet = plate.getUpdateTag(REGISTRIES);
            assertEquals(java.util.Set.of("Label0"), packet.getAllKeys());
            assertEquals(data.name(), packet.getString("Label0"));
            plate.setLevel(WORLD);
            assertEquals(packet, plate.getUpdatePacket().getTag());
            var after = block.newBlockEntity(WALL, state.cycle(PRESSED));
            after.loadAdditional(plate.saveWithoutMetadata(REGISTRIES), REGISTRIES);
            assertEquals(data, after.data());
            var stack = item.getDefaultInstance();
            after.data().write(stack);
            assertEquals(data, SwitchData.read(stack));
            assertEquals(data.name(), stack.getHoverName().getString());
            after.loadAdditional(new CompoundTag(), REGISTRIES);
            assertNull(after.data());
        }
    }

    @Test
    void expandingAnOldPlateKeepsEachCircuitSeparateOnSaveSyncRenameAndDrop() {
        var block = Oikos.SWITCHES.get(0);
        var state = block.defaultBlockState();
        var plate = block.newBlockEntity(WALL, state);
        var old = new CompoundTag();
        var dimension = ResourceLocation.parse("overworld");
        var original = new SwitchData("Wine", List.of(WALL.above()), dimension);
        old.put("Circuit", original.toNbt());
        plate.loadAdditional(old, REGISTRIES);
        assertEquals(1, state.getValue(COUNT));
        assertEquals(original, plate.data());
        for (int i = 1; i < 4; i++) {
            state = state.setValue(COUNT, i + 1);
            plate.setData(i, new SwitchData("Lamp " + i, List.of(WALL.east(i)), dimension));
        }
        var restored = block.newBlockEntity(WALL, state);
        restored.loadAdditional(plate.saveWithoutMetadata(REGISTRIES), REGISTRIES);
        var replacement = new SwitchData("Lanterns", List.of(WALL.west()), dimension);
        restored.setData(2, replacement);
        var client = block.newBlockEntity(WALL, state);
        restored.setLevel(WORLD);
        client.loadAdditional(restored.getUpdatePacket().getTag(), REGISTRIES);
        var drops = block.unpack(state, restored, List.of(block.asItem().getDefaultInstance()));
        assertEquals(4, drops.size());
        assertTrue(block.unpack(state, restored, List.of()).isEmpty());
        for (int i = 0; i < 4; i++) {
            var expected = i == 2 ? replacement : plate.data(i);
            assertEquals(expected, restored.data(i));
            assertEquals(expected, SwitchData.read(drops.get(i)));
            assertEquals(expected.name(), client.label(i));
            assertNull(client.data(i));
        }
    }

    @Test
    void eitherTheSwitchOrItsPlaqueSelectsTheSameCircuitOnEveryWallFace() {
        var world = new Wall();
        for (var front : Direction.Plane.HORIZONTAL) for (var block : Oikos.SWITCHES) {
            var pos = WALL.relative(front);
            for (int count = 1; count <= 4; count++) {
                var state = block.defaultBlockState().setValue(FACING, front).setValue(COUNT, count);
                world.blocks.put(pos, state);
                for (var wall : List.of(Blocks.STONE.defaultBlockState(),
                        Oikos.PANELLING.get(0).defaultBlockState().setValue(FACING, front).setValue(PanellingBlock.LAYERS, 1))) {
                    world.blocks.put(WALL, wall);
                    for (int i = 0; i < count; i++) for (float y : new float[]{0, SwitchLayout.LABEL_Y}) {
                        var centre = Vec3.atCenterOf(WALL)
                                .relative(front.getCounterClockWise(), SwitchLayout.x(count, i)/64d)
                                .add(0, (SwitchLayout.y(count, i) + y)/64d, 0);
                        var ray = state.getShape(world, pos).clip(centre.relative(front, 2),
                                centre.relative(front, -1), pos);
                        assertNotNull(ray);
                        var hit = DoorTargeting.interactionHit(world, ray);
                        assertEquals(i, SwitchLayout.pick(state, hit));
                    }
                }
                world.blocks.clear();
            }
        }
    }

    @Test
    void aSwitchOnEitherReturnOfACornerRemainsSeatedAndSelectable() {
        var base = Oikos.PANELLING.get(0).defaultBlockState();
        var panel = PanellingBlock.withFaces(base, PanellingBlock.bit(Direction.NORTH) | PanellingBlock.bit(Direction.WEST));
        var world = new Wall();
        world.blocks.put(WALL, panel);
        for (var front : Direction.Plane.HORIZONTAL) {
            var state = Oikos.SWITCHES.get(0).defaultBlockState().setValue(FACING, front);
            var pos = WALL.relative(front);
            world.blocks.put(pos, state);
            assertSame(state, state.updateShape(front.getOpposite(), panel, null, pos, WALL));
            double inset = PictureLightBlock.inset(world, pos, state);
            assertEquals(front == Direction.SOUTH || front == Direction.EAST, inset >= .875);
            var eye = Vec3.atCenterOf(WALL).relative(front, 2);
            var end = Vec3.atCenterOf(WALL).relative(front, -1);
            var hit = panel.getShape(world, WALL).clip(eye, end, WALL);
            assertNotNull(hit);
            assertEquals(pos, DoorTargeting.pick(world, eye, hit, null, 3).getBlockPos());
            world.blocks.remove(pos);
        }
    }

    @Test
    void targetTracksBothSidesOfEachPanelEvenWhenTheRayMissesTheOwnerCell() {
        var world = new Wall();
        var air = Blocks.AIR.defaultBlockState();
        for (var block : Oikos.SWITCHES) for (var front : Direction.Plane.HORIZONTAL) {
            var state = block.defaultBlockState().setValue(FACING, front);
            var owner = WALL.relative(front);
            world.blocks.put(owner, state);
            assertTrue(state.getCollisionShape(world, owner).isEmpty());
            assertSame(state, state.updateShape(front, air, null, owner, owner.relative(front)));
            assertTrue(state.updateShape(front.getOpposite(), air, null, owner, WALL).isAir());
            for (var panel : Oikos.PANELLING) for (int layers = 1; layers <= 8; layers++) {
                for (var growth : List.of(front, front.getOpposite())) {
                    var backing = panel.defaultBlockState().setValue(FACING, growth).setValue(PanellingBlock.LAYERS, layers);
                    world.blocks.put(WALL, backing);
                    assertSame(state, state.updateShape(front.getOpposite(), backing, null, owner, WALL));
                    var shape = state.getShape(world, owner);
                    assertSame(shape, state.cycle(PRESSED).getShape(world, owner));
                    double inset = PictureLightBlock.inset(world, owner, state);
                    assertTrue(inset > (front == growth ? 1 - layers/8.0 : 0));
                    var point = Vec3.atCenterOf(WALL).relative(front, .5 - inset + 1/64.);
                    assertTrue(shape.bounds().move(owner).contains(point));
                    var across = front.getClockWise();
                    var eye = point.relative(across, -1.5);
                    var end = point.relative(across, 1.5);
                    var miss = BlockHitResult.miss(end, across, BlockPos.containing(end));
                    var hit = DoorTargeting.pick(world, eye, miss, null);
                    assertEquals(HitResult.Type.BLOCK, hit.getType());
                    assertEquals(owner, hit.getBlockPos());
                    assertEquals(WALL, BlockPos.containing(hit.getLocation()));
                    assertEquals(owner, BlockPos.containing(DoorTargeting.interactionHit(world, hit).getLocation()));

                    // The flat panel outline is in front of a recessed rocker.
                    // The pick must reach the real plate from this face only.
                    var outside = point.relative(front, 2);
                    var through = point.relative(front, -2);
                    var panelBox = backing.getShape(world, WALL);
                    var wallHit = panelBox.clip(outside, through, WALL);
                    var picked = DoorTargeting.pick(world, outside, wallHit, null, 3);
                    assertEquals(owner, picked.getBlockPos());
                    var expected = shape.clip(outside, through, owner);
                    assertNotNull(expected);
                    assertEquals(0, expected.getLocation().distanceTo(picked.getLocation()), 1e-6);
                    assertEquals(owner, BlockPos.containing(DoorTargeting.interactionHit(world, picked).getLocation()));
                    var reverse = panelBox.clip(through, outside, WALL);
                    assertEquals(WALL, DoorTargeting.pick(world, through, reverse, null, 3).getBlockPos());
                    double reach = outside.distanceTo(wallHit.getLocation()) + .001;
                    if (outside.distanceTo(picked.getLocation()) > reach) {
                        assertEquals(WALL, DoorTargeting.pick(world, outside, wallHit, null, reach).getBlockPos());
                    }
                }
            }
            world.blocks.clear();
        }
    }

    @Test
    void raisedBlindsKeepTheLiveHeadrailWhileCollisionAndOpacityStayCached() {
        var world = new Wall();
        var blind = Oikos.JOINERY.get("walnut_blinds").defaultBlockState();
        var raised = blind.setValue(BlindBlock.POSITION, BlindBlock.Position.RAISED);
        assertFalse(raised.getShape(world, WALL).isEmpty());
        world.blocks.put(WALL.above(), raised);
        assertTrue(raised.getShape(world, WALL).isEmpty());
        assertTrue(raised.getCollisionShape(world, WALL).isEmpty());
        assertFalse(blind.getCollisionShape(world, WALL).isEmpty());
        assertEquals(0, raised.getLightBlock(world, WALL));
        assertEquals(15, blind.getLightBlock(world, WALL));
        world.blocks.clear();
        assertFalse(raised.getShape(world, WALL).isEmpty());
    }

    @Test
    void surveyStopsAtClosedDoorsAndThinPartitionsButSeesThroughOpenDoors() {
        var world = new Wall();
        var eye = WALL.north(3);
        var lamp = WALL.south(4);
        // Extend the partition to the survey radius, leaving just the test doorway.
        for (int x = -SwitchSurvey.RADIUS; x <= SwitchSurvey.RADIUS; x++)
            world.blocks.put(WALL.east(x), Blocks.STONE.defaultBlockState());
        world.blocks.put(eye, Oikos.GEORGIAN_PICTURE_LIGHT.defaultBlockState());
        world.blocks.put(lamp, Oikos.GEORGIAN_PICTURE_LIGHT.defaultBlockState());
        var door = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("oikos", "oak_leather_bookshelf_door"))
                .defaultBlockState();
        for (var state : List.of(door, Blocks.GLASS_PANE.defaultBlockState(), Blocks.GLASS.defaultBlockState(),
                Oikos.CABINETS.get(0).defaultBlockState(), Oikos.PANELLING.get(0).defaultBlockState(),
                Oikos.COFFERS.get(0).defaultBlockState(), Blocks.OAK_PLANKS.defaultBlockState())) {
            world.blocks.put(WALL, state);
            assertTrue(SwitchSurvey.room(world, eye.below()).blocks().contains(WALL));
            assertFalse(SwitchSurvey.room(world, eye.below()).blocks().contains(lamp));
            assertFalse(SwitchSurvey.room(world, lamp.below()).blocks().contains(eye));
        }
        world.blocks.put(WALL, door.setValue(BookshelfDoorBlock.OPEN, true));
        assertTrue(SwitchSurvey.room(world, eye.below()).blocks().contains(lamp));
        for (var panel : Oikos.PANEL_DOORS) {
            world.blocks.put(WALL, panel.defaultBlockState());
            assertFalse(SwitchSurvey.room(world, eye.below()).blocks().contains(lamp));
            world.blocks.put(WALL, panel.defaultBlockState().setValue(BookshelfDoorBlock.OPEN, true));
            assertTrue(SwitchSurvey.room(world, eye.below()).blocks().contains(lamp));
        }
        world.blocks.put(WALL, Oikos.SWITCHES.get(0).defaultBlockState());
        assertTrue(SwitchSurvey.room(world, lamp.below()).blocks().contains(eye));
    }

    private static final class Wall implements BlockGetter {
        final Map<BlockPos, BlockState> blocks = new HashMap<>();
        public int getMinBuildHeight() { return -64; }
        public int getHeight() { return 384; }
        public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        public BlockState getBlockState(BlockPos pos) { return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState()); }
    }
}
