package com.oliver.oikos;

import com.oliver.oikos.client.DoorTargeting;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.item.BlockItem;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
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

import static com.oliver.oikos.CeilingLightBlock.PART;
import static com.oliver.oikos.CeilingLightBlock.Part;
import static com.oliver.oikos.PanellingBlock.LAYERS;
import static com.oliver.oikos.PictureLightBlock.*;
import static org.junit.jupiter.api.Assertions.*;

class PictureLightBlockTest {
    private static final BlockPos WALL = new BlockPos(-16, 71, 15);
    private static PictureLightBlock light;

    @BeforeAll
    static void register() {
        BookshelfBlockTest.registerFurniture();
        light = Oikos.GEORGIAN_PICTURE_LIGHT;
    }

    @Test
    void bothSwitchPositionsLeaveThePassageAndVanillaLightingAlone() {
        assertSame(light, assertInstanceOf(BlockItem.class, light.asItem()).getBlock());
        assertTrue(light.defaultBlockState().getValue(LIT));
        assertEquals(256, light.getStateDefinition().getPossibleStates().size());
        var world = new Wall();
        world.blocks.put(WALL, Blocks.STONE.defaultBlockState());
        for (var state : light.getStateDefinition().getPossibleStates()) {
            var front = state.getValue(FACING);
            var pos = WALL.relative(front);
            assertTrue(supports(world.getBlockState(WALL), world, WALL, front));
            assertFalse(supports(Blocks.OAK_SLAB.defaultBlockState(), world, WALL, front));
            assertEquals(state.getValue(OFFSET) / 8.0, inset(world, pos, state));
            assertEquals(0, state.getLightEmission());
            assertFalse(state.canOcclude());
            assertFalse(state.requiresCorrectToolForDrops());
            assertFalse(state.hasBlockEntity());
            assertTrue(state.getCollisionShape(world, pos).isEmpty());
            assertTrue(state.isPathfindable(PathComputationType.LAND));
            assertTrue(state.isPathfindable(PathComputationType.AIR));
            for (var rotation : Rotation.values()) {
                assertSame(state.setValue(FACING, rotation.rotate(front)), state.rotate(rotation));
            }
            for (var mirror : Mirror.values()) {
                assertSame(state.setValue(FACING, mirror.mirror(front)), state.mirror(mirror));
            }
            var air = Blocks.AIR.defaultBlockState();
            assertSame(state, state.updateShape(front, air, null, pos, pos.relative(front)));
            assertSame(state, state.updateShape(front.getOpposite(), air, null, pos, WALL));
        }
    }

    @Test
    void bothFacesFollowTheActualCarvingAtEveryDepthWithoutChangingTheLightState() {
        var world = new Wall();
        for (var panel : Oikos.PANELLING) {
            for (var growth : Direction.Plane.HORIZONTAL) {
                for (int layers = 1; layers <= 8; layers++) {
                    var wall = panel.defaultBlockState().setValue(FACING, growth).setValue(LAYERS, layers);
                    world.blocks.put(WALL, wall);
                    for (var side : Direction.Plane.VERTICAL) {
                        assertEquals(layers == 8, supports(wall, world, WALL, side));
                    }
                    var body = wall.getShape(world, WALL).bounds().move(WALL);
                    for (var front : Direction.Plane.HORIZONTAL) {
                        var state = light.defaultBlockState().setValue(FACING, front);
                        var pos = WALL.relative(front);
                        var next = state.updateShape(front.getOpposite(), wall, null, pos, WALL);
                        if (growth.getAxis() != front.getAxis()) {
                            assertSame(state, next);
                            continue;
                        }
                        assertSame(state, next);
                        assertEquals(front == growth ? 1 - layers / 8.0 : 0, inset(world, pos, state));
                        var axis = front.getAxis();
                        boolean positive = front.getAxisDirection() == Direction.AxisDirection.POSITIVE;
                        double face = positive ? body.max(axis) : body.min(axis);
                        var opening = Vec3.atBottomCenterOf(WALL).with(axis, face)
                                .relative(front, 30.5 / 64).add(0, 36 / 64., 0);
                        assertEquals(opening, source(world, pos, state));
                        var shape = state.getShape(world, pos);
                        assertSame(shape, state.cycle(LIT).getShape(world, pos));
                        var bounds = shape.bounds().move(pos);
                        assertEquals(face, positive ? bounds.min(axis) : bounds.max(axis));
                        assertEquals(34.5 / 64, bounds.max(axis) - bounds.min(axis));
                        assertEquals(WALL.getY() + 36 / 64., bounds.minY);
                        assertEquals(WALL.getY() + 52.25 / 64, bounds.maxY);
                    }
                }
            }
        }
    }

    @Test
    void wallLampFollowsTheNearestBoardOnItsAxis() {
        var world = new Wall();
        var panel = Oikos.PANELLING.get(0).defaultBlockState();
        for (var front : Direction.Plane.HORIZONTAL) {
            var state = light.defaultBlockState().setValue(FACING, front);
            int side = PanellingBlock.bit(front.getClockWise());
            int corner = side | PanellingBlock.bit(front.getOpposite());
            assertFalse(supports(PanellingBlock.withFaces(panel, side), world, WALL, front));
            var support = PanellingBlock.withFaces(panel, corner);
            assertTrue(supports(support, world, WALL, front));
            world.blocks.put(WALL, support);
            assertEquals(.875, inset(world, WALL.relative(front), state));
            world.blocks.put(WALL, PanellingBlock.withFaces(panel, corner | PanellingBlock.bit(front)));
            assertEquals(0, inset(world, WALL.relative(front), state));
        }
    }

    @Test
    void grazingRaysHitTheRoseArmAndShadeEvenWhenTheyNeverCrossTheOwner() {
        for (var front : Direction.Plane.HORIZONTAL) {
            var world = new Wall();
            var owner = WALL.relative(front);
            var state = light.defaultBlockState().setValue(FACING, front);
            world.blocks.put(owner, state);
            var panel = Oikos.PANELLING.get(0).defaultBlockState().setValue(FACING, front);
            for (int layers = 1; layers < 8; layers++) {
                world.blocks.put(WALL, panel.setValue(LAYERS, layers));
                var mount = Vec3.atBottomCenterOf(WALL).relative(front, layers / 8. - .5);
                var shape = state.getShape(world, owner);
                for (var point : List.of(mount.add(0, 46 / 64., 0).relative(front, 1 / 64.),
                        mount.add(0, 46 / 64., 0).relative(front, 5.6 / 64),
                        mount.add(0, 49 / 64., 0).relative(front, 17 / 64.),
                        mount.add(0, 43.4 / 64, 0).relative(front, 30.5 / 64),
                        mount.add(0, 38 / 64., 0).relative(front, 30.5 / 64))) {
                    if (!BlockPos.containing(point).equals(WALL)) continue;
                    for (var view : List.of(front.getClockWise(), front.getCounterClockWise())) {
                        var eye = point.relative(view, -1.5);
                        var end = point.relative(view, 1.5);
                        var miss = BlockHitResult.miss(end, view, BlockPos.containing(end));
                        var actual = DoorTargeting.pick(world, eye, miss, null);
                        assertEquals(HitResult.Type.BLOCK, actual.getType());
                        assertEquals(owner, actual.getBlockPos());
                        assertEquals(view.getOpposite(), actual.getDirection());
                        var exact = shape.clip(eye, end, owner);
                        assertNotNull(exact);
                        assertEquals(exact.getLocation(), actual.getLocation());

                        var packet = DoorTargeting.interactionHit(world, actual);
                        assertEquals(owner, packet.getBlockPos());
                        assertEquals(owner, BlockPos.containing(packet.getLocation()));
                        assertEquals(actual.getDirection(), packet.getDirection());
                        assertSame(packet, DoorTargeting.interactionHit(world, packet));
                        var stop = point.relative(view, -.4);
                        var nearer = new BlockHitResult(stop, view.getOpposite(), WALL, false);
                        assertSame(nearer, DoorTargeting.pick(world, eye, nearer, null));
                    }
                }
            }
        }
    }

    @Test
    void eachFittingHasOneItemNoCollisionAndTracksOnlyItsOwnSupport() {
        assertEquals(20, Oikos.LIGHTS.size());
        var world = new Wall();
        var air = Blocks.AIR.defaultBlockState();
        var wall = Oikos.PANELLING.get(0).defaultBlockState().setValue(LAYERS, 1);
        for (var lamp : Oikos.LIGHTS) {
            var fixture = lamp.fixture();
            assertSame(lamp, assertInstanceOf(BlockItem.class, lamp.asItem()).getBlock());
            int variants = fixture.spotlight() ? 1 : lamp.wallMounted() ? 64 : fixture.pendant() ? 32
                    : fixture == LightFixture.GOTHIC_DESK ? 12 : 8;
            int options = fixture.picture() || fixture == LightFixture.MODERN_TABLE || fixture.deskLamp() ? 2 : 1;
            if (fixture.tableLamp()) {
                options *= 7;
                assertEquals(SilkColour.IVORY, lamp.defaultBlockState().getValue(silkProperty(fixture)));
            }
            assertEquals(fixture == LightFixture.GEORGIAN_TABLE || fixture == LightFixture.MODERN_TABLE,
                    lamp.defaultBlockState().hasProperty(FABRIC));
            assertEquals(variants * 2 * options, lamp.getStateDefinition().getPossibleStates().size());
            assertEquals(fixture == LightFixture.GOTHIC_TABLE, lamp.defaultBlockState().hasProperty(SILK));
            assertEquals(fixture == LightFixture.MODERN_TABLE, lamp.defaultBlockState().hasProperty(SHADE));
            assertEquals(fixture.pendant(), lamp instanceof CeilingLightBlock);
            for (var front : Direction.Plane.HORIZONTAL) {
                var state = fixture.spotlight() ? lamp.defaultBlockState() : lamp.defaultBlockState().setValue(FACING, front);
                var face = switch (fixture.mount) {
                    case WALL -> front;
                    case DESK -> Direction.UP;
                    case CEILING -> Direction.DOWN;
                };
                var pos = WALL.relative(front);
                world.blocks.put(WALL, wall.setValue(FACING, front));
                double recess = lamp.wallMounted() ? .875 : 0;
                assertEquals(recess, inset(world, pos, state));
                var aperture = Vec3.atBottomCenterOf(pos).add(0, fixture.sourceY / 64, 0)
                        .relative(front, fixture.sourceDepth / 64 - .5 - recess);
                assertEquals(aperture, source(world, pos, state));
                assertTrue(state.getCollisionShape(world, pos).isEmpty());
                var shape = state.getShape(world, pos);
                assertFalse(shape.isEmpty());
                assertSame(shape, state.cycle(LIT).getShape(world, pos));
                assertEquals(0, state.getLightEmission());
                assertFalse(state.hasBlockEntity());
                assertEquals(!lamp.wallMounted(), state.updateShape(face.getOpposite(), air, null, pos,
                        pos.relative(face.getOpposite())).isAir());
                if (fixture.mount == LightFixture.Mount.DESK) {
                    assertEquals(0, shape.min(Direction.Axis.Y));
                    for (var table : Oikos.TABLES) assertSame(state, state.updateShape(
                            Direction.DOWN, table.defaultBlockState(), null, pos, pos.below()));
                }
                if (fixture.mount == LightFixture.Mount.CEILING) assertEquals(1, shape.max(Direction.Axis.Y));
            }
        }
    }

    @Test
    void deskLampsFaceTheBuilderAndSaveAllEightHeadings() {
        var names = List.of("north", "north_east", "east", "south_east", "south", "south_west", "west", "north_west");
        var lookup = BuiltInRegistries.BLOCK.asLookup();
        var world = new Wall();
        world.blocks.put(WALL.below(), Blocks.OAK_SLAB.defaultBlockState());
        for (var block : Oikos.LIGHTS) {
            var start = block.defaultBlockState();
            assertEquals(block.fixture().id.endsWith("_desk_lamp"), start.hasProperty(DIAGONAL));
            if (!start.hasProperty(DIAGONAL)) continue;
            assertFalse(diagonal(start));
            var state = start.setValue(LIT, false).setValue(sizeProperty(block.fixture()), Size.LARGE);
            for (int i = 0; i < 8; i++) {
                assertEquals(names.get(i), DebugStickProperties.deskHeading(state));
                for (float side : new float[]{-22.4f, 0, 22.4f}) {
                    assertSame(state, deskPlacement(state, 45 * i + side - 360));
                }
                var saved = NbtUtils.writeBlockState(state);
                assertSame(state, NbtUtils.readBlockState(lookup, saved));
                saved.getCompound("Properties").remove("diagonal");
                assertSame(state.setValue(DIAGONAL, false), NbtUtils.readBlockState(lookup, saved));
                assertSame(deskPlacement(state, 45 * (i + 2)), state.rotate(Rotation.CLOCKWISE_90));
                assertSame(deskPlacement(state, -45 * i), state.mirror(Mirror.FRONT_BACK));
                assertSame(deskPlacement(state, 180 - 45 * i), state.mirror(Mirror.LEFT_RIGHT));
                var shape = state.getShape(world, WALL);
                var opening = source(world, WALL, state);
                assertNotNull(shape.clip(opening.add(0, 1, 0), opening.add(0, -.1, 0), WALL));
                if (block.fixture() == LightFixture.GEORGIAN_DESK) {
                    // Follow the outer part of the long shade, then probe
                    // the empty corner its overall bounding box would fill.
                    double angle = i * Math.PI / 4;
                    var across = new Vec3(Math.cos(angle), 0, Math.sin(angle));
                    var edge = opening.add(across.scale(24.0 / 64));
                    assertNotNull(shape.clip(edge.add(0, 1, 0), edge, WALL));
                    var empty = opening.add(new Vec3(-across.z, 0, across.x).scale(22.0 / 64));
                    if (diagonal(state)) assertTrue(shape.bounds().move(WALL).contains(empty));
                    assertNull(shape.clip(empty.add(0, 1, 0), empty, WALL));
                }
                var next = DebugStickProperties.turnDeskLamp(state, false);
                assertSame(state, DebugStickProperties.turnDeskLamp(next, true));
                state = next;
            }
            assertSame(start.setValue(LIT, false).setValue(sizeProperty(block.fixture()), Size.LARGE), state);
        }
    }

    @Test
    void freestandingWallLightsKeepTheirApertureAndPickingShapeInStep() {
        var world = new Wall();
        for (var lamp : Oikos.LIGHTS) {
            if (!lamp.wallMounted()) continue;
            assertEquals(0, lamp.defaultBlockState().getValue(OFFSET));
            assertEquals(0, extension(lamp.defaultBlockState()));
            for (var state : lamp.getStateDefinition().getPossibleStates()) {
                var front = state.getValue(FACING);
                var pos = WALL.relative(front);
                var base = state.setValue(OFFSET, 0);
                var delta = Vec3.ZERO.relative(front, -state.getValue(OFFSET) / 8.);
                var shape = state.getShape(world, pos);
                var before = base.getShape(world, pos).bounds();
                assertEquals(before.move(delta), shape.bounds());
                assertEquals(0, source(world, pos, base).add(delta).distanceTo(source(world, pos, state)), 1e-10);
                assertTrue(before.min(front.getAxis()) >= 0 && before.max(front.getAxis()) <= 1);
                assertSame(state, state.updateShape(front.getOpposite(), Blocks.AIR.defaultBlockState(),
                        null, pos, WALL));
                if (extension(state) > 0) {
                    assertEquals(55/64., sourceDepth(state), 1e-9);
                    assertTrue(before.max(front.getAxis()) - before.min(front.getAxis()) > .9);
                }
            }
        }
    }

    @Test
    void onlyGothicDeskHasAGrandSizeAndAllSavedSizesKeepTheirNames() {
        var lookup = BuiltInRegistries.BLOCK.asLookup();
        for (var block : Oikos.LIGHTS) {
            if (block.fixture().spotlight()) continue;
            var property = sizeProperty(block.fixture());
            boolean candle = block.fixture() == LightFixture.GOTHIC_DESK;
            assertEquals(candle, property.getPossibleValues().contains(Size.GRAND));
            assertEquals(candle, block.defaultBlockState().hasProperty(CANDLE_SIZE));
            if (!candle) continue;
            assertEquals(48, block.getStateDefinition().getPossibleStates().size());
            for (var state : block.getStateDefinition().getPossibleStates()) {
                var data = NbtUtils.writeBlockState(state);
                assertEquals(state.getValue(property).getSerializedName(), data.getCompound("Properties").getString("size"));
                assertSame(state, NbtUtils.readBlockState(lookup, data));
            }
        }
    }

    @Test
    void adjustableFixturesHaveLargerPickTargetsAndSpotlightsHaveOneSize() {
        var world = new Wall();
        for (var lamp : Oikos.LIGHTS) {
            var standard = lamp.defaultBlockState();
            if (lamp.fixture().spotlight()) {
                assertEquals(java.util.Set.of(LIT), java.util.Set.copyOf(standard.getProperties()));
                continue;
            }
            var property = sizeProperty(lamp.fixture());
            assertEquals(Size.SMALL, standard.getValue(property));
            for (var dir : Direction.Plane.HORIZONTAL) {
                var small = standard.setValue(FACING, dir);
                var large = small.cycle(property);
                assertEquals(Size.LARGE, large.getValue(property));
                assertFalse(large.cycle(LIT).getValue(LIT));
                var a = small.getShape(world, WALL).bounds();
                var b = large.getShape(world, WALL).bounds();
                assertTrue(b.getXsize() > a.getXsize() || b.getZsize() > a.getZsize(), large::toString);
                assertTrue(b.minY >= 0 && b.maxY <= 1);
                assertTrue(b.move(WALL).inflate(.02/64).contains(source(world, WALL, large)), large::toString);
                if (lamp instanceof CeilingLightBlock chain) {
                    var bottom = chain.join(large, large, Blocks.AIR.defaultBlockState());
                    assertTrue(large(bottom));
                    assertEquals(Part.BOTTOM, bottom.getValue(PART));
                }
            }
        }
    }

    @Test
    void modernTableLampDefaultsToSquareAndKeepsTheSameBulbWhenChangingShades() {
        var world = new Wall();
        var square = Oikos.LIGHTS.stream().filter(b -> b.fixture() == LightFixture.MODERN_TABLE)
                .findFirst().orElseThrow().defaultBlockState();
        assertEquals(Shade.SQUARE, square.getValue(SHADE));
        var round = square.cycle(SHADE);
        assertEquals(Shade.ROUND, round.getValue(SHADE));
        assertEquals(source(world, WALL, square), source(world, WALL, round));
        assertEquals(27.14 / 64, square.getShape(world, WALL).bounds().getXsize(), 1e-6);
        assertEquals(30.72 / 64, round.getShape(world, WALL).bounds().getXsize(), 1e-6);
        assertSame(square, round.cycle(SHADE));
    }

    @Test
    void changingTheDeskHeightMovesTheFootAndApertureTogether() {
        var world = new Wall();
        var owner = WALL.above();
        for (var lamp : Oikos.LIGHTS) {
            if (!lamp.deskMounted()) continue;
            for (var front : Direction.Plane.HORIZONTAL) {
                var state = lamp.defaultBlockState().setValue(FACING, front);
                world.blocks.put(owner, state);
                for (var wood : Oikos.WOODS) {
                    var board = Oikos.POLISHED.get(wood + "_polished_layer").defaultBlockState();
                    for (int i = 1; i <= 8; i++) {
                        var bottom = board.setValue(LAYERS, i);
                        checkDesk(world, state, bottom, i * 8);
                        checkDesk(world, state, bottom.setValue(WoodLayerBlock.TOP, true), 64);
                    }
                }
                for (int i = 1; i <= 8; i++) {
                    var panel = Oikos.PANELLING.get(0).defaultBlockState().setValue(LAYERS, i);
                    checkDesk(world, state, PanellingBlock.withFaces(panel, PanellingBlock.bit(Direction.DOWN)), i * 8);
                    checkDesk(world, state, PanellingBlock.withFaces(panel, PanellingBlock.bit(Direction.UP)), 64);
                }
                for (var table : Oikos.TABLES) {
                    checkDesk(world, state, table.defaultBlockState().setValue(TableBlock.HEIGHT, TableBlock.Height.LOW), 32);
                    checkDesk(world, state, table.defaultBlockState(), 64);
                }
                for (var piece : Oikos.BEDROOM) {
                    if (piece instanceof BedsideBlock bedside) checkDesk(world, state, bedside.defaultBlockState(), 40);
                    if (piece instanceof DressingTableBlock table) checkDesk(world, state, table.defaultBlockState(), 64);
                }
                for (var type : SlabType.values()) {
                    var slab = Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, type);
                    checkDesk(world, state, slab, type == SlabType.BOTTOM ? 32 : 64);
                }
                for (var key : List.of("oak_polished_layer_vertical", "walnut_polished_slice_vertical")) {
                    var narrow = Oikos.POLISHED.get(key).defaultBlockState().setValue(LAYERS, 7);
                    assertFalse(supports(narrow, world, WALL, Direction.UP));
                    assertTrue(state.updateShape(Direction.DOWN, narrow, null, owner, WALL).isAir());
                }
            }
        }
    }

    private static void checkDesk(Wall world, BlockState state, BlockState support, int height) {
        var owner = WALL.above();
        var fixture = ((PictureLightBlock) state.getBlock()).fixture();
        var front = state.getValue(FACING);
        world.blocks.put(WALL, support);
        assertTrue(supports(support, world, WALL, Direction.UP));
        assertSame(state, state.updateShape(Direction.DOWN, support, null, owner, WALL));
        assertEquals(64 - height, deskDrop64(world, owner));
        var surface = Vec3.atBottomCenterOf(WALL).add(0, height / 64d, 0);
        var shape = state.getShape(world, owner);
        assertEquals(surface.y, shape.bounds().move(owner).minY);
        assertSame(shape, state.cycle(LIT).getShape(world, owner));
        var expected = surface.relative(front, fixture.sourceDepth / 64 - .5).add(0, fixture.sourceY / 64, 0);
        assertEquals(expected, source(world, owner, state));
        if (height == 64) return;

        // A ray grazing the foot can stay entirely in the board's cell.
        var point = surface.add(0, 1 / 64d, 0);
        var eye = point.relative(front, 1.5);
        var end = point.relative(front, -1.5);
        var miss = BlockHitResult.miss(end, front.getOpposite(), BlockPos.containing(end));
        var hit = DoorTargeting.pick(world, eye, miss, null);
        assertEquals(HitResult.Type.BLOCK, hit.getType());
        assertEquals(owner, hit.getBlockPos());
        assertEquals(WALL, BlockPos.containing(hit.getLocation()));
        assertEquals(front, hit.getDirection());
        assertEquals(shape.clip(eye, end, owner).getLocation(), hit.getLocation());
        var packet = DoorTargeting.interactionHit(world, hit);
        assertEquals(owner, packet.getBlockPos());
        assertEquals(owner, BlockPos.containing(packet.getLocation()));
        assertEquals(hit.getLocation().add(0, 1 - height / 64d, 0), packet.getLocation());
        assertEquals(front, packet.getDirection());
        assertSame(packet, DoorTargeting.interactionHit(world, packet));
        var nearer = new BlockHitResult(point.relative(front, .45), front, WALL, false);
        assertSame(nearer, DoorTargeting.pick(world, eye, nearer, null));
    }

    @Test
    void onlyMatchingPendantsJoinAndTheSuspensionsSpanTheirEntireCell() {
        var world = new Wall();
        var air = Blocks.AIR.defaultBlockState();
        for (var lamp : Oikos.LIGHTS) {
            if (!(lamp instanceof CeilingLightBlock pendant)) continue;
            var single = lamp.defaultBlockState().setValue(LIT, false);
            var top = pendant.join(single, air, single);
            var bottom = pendant.join(single, top, air);
            var rod = pendant.join(bottom, top, single);
            assertEquals(Part.SINGLE, single.getValue(PART));
            assertEquals(Part.TOP, top.getValue(PART));
            assertEquals(Part.ROD, rod.getValue(PART));
            assertEquals(Part.BOTTOM, bottom.getValue(PART));
            assertSame(single, pendant.join(top, air, air));
            assertSame(bottom, pendant.join(rod, top, air));
            for (var other : Oikos.LIGHTS) {
                if (other != lamp) assertSame(single, pendant.join(top, air, other.defaultBlockState()));
            }
            for (var segment : List.of(top, rod)) {
                var shape = segment.getShape(world, WALL);
                assertEquals(0, shape.min(Direction.Axis.Y));
                assertEquals(1, shape.max(Direction.Axis.Y));
                var origin = Vec3.atCenterOf(WALL);
                var centred = shape.clip(origin.add(0, 0, -.5), origin.add(0, 0, .5), WALL);
                assertEquals(lamp.fixture() == LightFixture.MODERN_PENDANT, centred == null);
            }
            assertEquals(lamp.fixture() == LightFixture.MODERN_PENDANT ? 2 : 1,
                    rod.getShape(world, WALL).toAabbs().size());
        }
    }

    @Test
    void longBarAndIronHoopCanBePickedOutsideTheirOwnerCell() {
        var world = new Wall();
        for (var lamp : Oikos.LIGHTS) {
            boolean bar = lamp.fixture() == LightFixture.MODERN_PENDANT;
            if (!bar && lamp.fixture() != LightFixture.GOTHIC_PENDANT) continue;
            for (var part : List.of(Part.SINGLE, Part.BOTTOM)) {
                for (var front : Direction.Plane.HORIZONTAL) {
                    var state = lamp.defaultBlockState().setValue(FACING, front).setValue(PART, part);
                    world.blocks.put(WALL, state);
                    for (int sign : new int[]{-1, 1}) {
                        var point = Vec3.atBottomCenterOf(WALL).add(0, (bar ? 17 : 9) / 64., 0)
                                .relative(front.getClockWise(), sign * (bar ? 48 : 33) / 64.);
                        var end = point.relative(front, 1);
                        var miss = BlockHitResult.miss(end, front, BlockPos.containing(end));
                        var hit = DoorTargeting.pick(world, point.relative(front, -1), miss, null);
                        assertEquals(HitResult.Type.BLOCK, hit.getType());
                        assertEquals(WALL, hit.getBlockPos());
                        assertSame(hit, DoorTargeting.interactionHit(world, hit));
                    }
                }
            }
        }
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
