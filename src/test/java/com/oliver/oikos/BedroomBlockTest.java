package com.oliver.oikos;

import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.item.BlockItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.oliver.oikos.BedroomFurniture.Run;
import static com.oliver.oikos.BedroomFurniture.run;
import static com.oliver.oikos.FourPosterBedBlock.*;
import static org.junit.jupiter.api.Assertions.*;

class BedroomBlockTest {
    @BeforeAll
    static void register() {
        BookshelfBlockTest.registerFurniture();
    }

    private static final class Room implements BlockGetter {
        private final Map<BlockPos, BlockState> blocks = new HashMap<>();

        public int getMinBuildHeight() { return -64; }
        public int getHeight() { return 384; }
        public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        public BlockState getBlockState(BlockPos pos) { return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState()); }

        // Propagate shape updates to the rest of a bed when one cell changes.
        boolean put(BlockPos pos, BlockState state) {
            if (getBlockState(pos) == state) return false;
            if (state.isAir()) blocks.remove(pos);
            else blocks.put(pos, state);
            for (var side : Direction.values()) {
                var near = pos.relative(side);
                var next = getBlockState(near);
                if (next.isAir()) continue;
                put(near, next.updateShape(side.getOpposite(), state, null, near, pos));
            }
            return true;
        }

        // Intercept the small WorldAccess surface used for a staged placement.
        int notifications;

        LevelAccessor world(BlockPos reject) {
            return (LevelAccessor) Proxy.newProxyInstance(Room.class.getClassLoader(),
                    new Class<?>[]{LevelAccessor.class}, (proxy, method, args) -> switch (method.getName()) {
                        case "getBlockState" -> getBlockState((BlockPos) args[0]);
                        case "setBlock" -> {
                            var at = (BlockPos) args[0];
                            int flags = (int) args[2];
                            assertTrue((flags & Block.UPDATE_KNOWN_SHAPE) != 0);
                            assertEquals(0, flags & Block.UPDATE_NEIGHBORS);
                            if (at.equals(reject)) yield false;
                            var state = (BlockState) args[1];
                            if (state.isAir()) blocks.remove(at);
                            else blocks.put(at, state);
                            yield true;
                        }
                        case "blockUpdated" -> {
                            notifications++;
                            yield null;
                        }
                        case "neighborShapeChanged" -> {
                            var near = ((BlockPos) args[2]).immutable();
                            var adjacent = getBlockState(near);
                            if (!adjacent.isAir()) put(near, adjacent.updateShape((Direction) args[0],
                                    (BlockState) args[1], null, near, (BlockPos) args[3]));
                            yield null;
                        }
                        default -> throw new AssertionError(method);
                    });
        }

        void bed(BlockPos pos, BlockState state) {
            int count = notifications;
            assertTrue(BedroomItem.assemble(world(null), pos, state));
            assertEquals(count + 6, notifications);
        }
    }

    @Test
    void eachBedroomPieceRegistersWithTheCorrectWoodAndMatchingItem() {
        for (var wood : List.of("walnut", "oak", "ebony")) for (var style : List.of("modern", "georgian", "gothic")) {
            for (var name : List.of("bedside_table", "dressing_table", "four_poster_bed")) {
                var id = ResourceLocation.fromNamespaceAndPath("oikos", wood + "_" + style + "_" + name);
                Block block = BuiltInRegistries.BLOCK.get(id);
                var piece = assertInstanceOf(BedroomFurniture.class, block);
                assertTrue(Oikos.BEDROOM.contains(piece));
                assertEquals(wood, piece.wood());
                assertEquals(style, piece.style());
                assertEquals(id.getPath(), piece.path());
                var item = assertInstanceOf(BlockItem.class, BuiltInRegistries.ITEM.get(id));
                assertSame(block, item.getBlock());
                assertEquals(block instanceof FourPosterBedBlock, item instanceof BedroomItem);
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    assertEquals(RenderShape.MODEL, state.getRenderShape());
                    for (var rotation : Rotation.values()) {
                        assertSame(state.setValue(FACING, rotation.rotate(state.getValue(FACING))), state.rotate(rotation));
                    }
                    for (var mirror : Mirror.values()) {
                        assertEquals(mirror.mirror(state.getValue(FACING)), state.mirror(mirror).getValue(FACING));
                        assertSame(state, state.mirror(mirror).mirror(mirror));
                    }
                    var shape = state.getCollisionShape(new Room(), BlockPos.ZERO);
                    assertFalse(shape.isEmpty());
                    if (block instanceof FourPosterBedBlock bed) {
                        assertInstanceOf(BedBlock.class, block);
                        assertNull(bed.newBlockEntity(BlockPos.ZERO, state));
                        assertFalse(state.isSuffocating(new Room(), BlockPos.ZERO));
                        assertEquals(state.getValue(BEDDING), state.mirror(Mirror.FRONT_BACK).getValue(BEDDING));
                    } else {
                        assertEquals((block instanceof BedsideBlock ? 40 : 64) / 64.0, shape.max(Direction.Axis.Y));
                    }
                }
            }
        }
    }

    @Test
    void adjacentBedsJoinAtEitherEndWithIndependentOccupancyAndSeparateOnBreak() {
        var origin = new BlockPos(-16, 64, 15);
        for (var furniture : Oikos.BEDROOM) {
            if (!(furniture instanceof FourPosterBedBlock bed)) continue;
            for (var facing : Direction.Plane.HORIZONTAL) for (var end : BedPart.values()) for (int y = 0; y < 3; ++y) {
                var room = new Room();
                var right = facing.getClockWise();
                var second = origin.relative(right);
                var first = bed.placement(room, origin, facing, Direction.UP);
                room.bed(origin, first);
                var clicked = end == BedPart.HEAD ? origin.relative(facing) : origin;
                var start = clicked.relative(right);
                var next = bed.placement(room, start, right, right);
                assertEquals(end, next.getValue(PART));
                assertEquals(facing, next.getValue(FACING));
                room.bed(start, next);
                assertEquals(12, room.blocks.size());
                for (var piece : room.blocks.entrySet()) {
                    var pos = piece.getKey();
                    var state = piece.getValue();
                    assertEquals(pos.getY() - origin.getY(), state.getValue(SECTION));
                    var type = pos.get(right.getAxis()) == origin.get(right.getAxis())
                            ? Run.LEFT : Run.RIGHT;
                    assertEquals(type, run(room, pos, state));
                    // No centre post in the gap between the two sleepers.
                    if (state.getValue(SECTION) == 1 && state.getValue(PART) == BedPart.FOOT) {
                        var inside = new Vec3(.5, .5, .5).relative(facing, -.45)
                                .relative(right, type == Run.LEFT ? .45 : -.45);
                        assertFalse(state.getShape(room, pos).toAabbs().stream()
                                .anyMatch(box -> box.contains(inside)));
                    }
                }
                var pillow = second.relative(facing);
                room.put(pillow, room.getBlockState(pillow).setValue(OCCUPIED, true));
                assertTrue(room.getBlockState(second).getValue(OCCUPIED));
                assertFalse(room.getBlockState(origin).getValue(OCCUPIED));
                room.put(clicked.above(y), Blocks.AIR.defaultBlockState());
                assertEquals(6, room.blocks.size());
                assertTrue(room.getBlockState(pillow).getValue(OCCUPIED));
                room.blocks.forEach((at, s) -> assertEquals(Run.SINGLE, run(room, at, s)));
            }
        }
    }

    @Test
    void aLowCeilingStopsTheEntireBedAndAnotherFinishNeverJoins() {
        var bed = (FourPosterBedBlock) BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("oikos", "oak_modern_four_poster_bed"));
        var room = new Room();
        var pos = BlockPos.ZERO;
        var foot = bed.placement(room, pos, Direction.NORTH, Direction.UP);
        room.put(pos.north().above(2), Blocks.STONE.defaultBlockState());
        assertFalse(extensions(pos, foot, (at, piece) -> room.getBlockState(at).isAir()));
        room.put(pos.north().above(2), Blocks.AIR.defaultBlockState());
        room.bed(pos, foot);
        assertEquals(Run.LEFT, run(room, pos.west(), bed.placement(room, pos.west(), Direction.NORTH, Direction.UP)));
        for (var piece : Oikos.BEDROOM) if (piece instanceof FourPosterBedBlock other && other != bed) {
            assertEquals(Run.SINGLE, run(room, pos.west(), other.placement(room, pos.west(), Direction.NORTH, Direction.UP)));
        }
    }

    @Test
    void rejectedWritesRestoreEveryReplacedCellWithoutNotifyingNeighbours() {
        var origin = BlockPos.ZERO;
        for (var piece : Oikos.BEDROOM) {
            if (!(piece instanceof FourPosterBedBlock)) continue;
            var state = ((Block) piece).defaultBlockState().setValue(FACING, Direction.NORTH);
            var reject = origin.north().above(2);
            var room = new Room();
            room.blocks.put(origin, Blocks.SHORT_GRASS.defaultBlockState());
            var before = Map.copyOf(room.blocks);
            assertFalse(BedroomItem.assemble(room.world(reject), origin, state));
            assertEquals(before, room.blocks);
            assertEquals(0, room.notifications);
        }
    }

    @Test
    void longBedsShareBeddingButKeepOccupancyAcrossChunkBorders() {
        for (var piece : Oikos.BEDROOM) if (piece instanceof FourPosterBedBlock bed) {
            var room = new Room();
            var first = new BlockPos(-17, 64, 15);
            for (int i = 0; i < 36; i++) {
                var at = first.east(i);
                var foot = bed.placement(room, at, Direction.NORTH, i == 0 ? Direction.UP : Direction.EAST);
                if (i == 0) foot = foot.setValue(BEDDING, SilkColour.DUCK_EGG);
                assertEquals(SilkColour.DUCK_EGG, foot.getValue(BEDDING));
                room.bed(at, foot);
            }
            for (int i = 0; i < 36; i++) {
                var at = first.east(i).above();
                var state = room.getBlockState(at);
                var expected = i == 0 ? Run.LEFT : i == 35 ? Run.RIGHT : Run.MIDDLE;
                assertEquals(expected, run(room, at, state));
                assertEquals(expected == Run.MIDDLE, state.getCollisionShape(room, at).isEmpty());
            }
            var centre = first.east(17);
            room.put(centre, room.getBlockState(centre).setValue(OCCUPIED, true));
            var canopy = centre.north().above(2);
            var chosen = room.getBlockState(canopy).setValue(BEDDING, SilkColour.IVORY);
            var original = Map.copyOf(room.blocks);
            assertFalse(dress(room.world(null), canopy, chosen, at -> !at.equals(first)));
            assertEquals(original, room.blocks);
            assertFalse(dress(room.world(first), canopy, chosen, at -> true));
            assertEquals(original, room.blocks);
            assertTrue(dress(room.world(null), canopy, chosen, at -> true));
            assertTrue(room.getBlockState(centre).getValue(OCCUPIED));
            assertTrue(room.getBlockState(centre.north()).getValue(OCCUPIED));
            room.blocks.forEach((p,s) -> assertEquals(SilkColour.IVORY, s.getValue(BEDDING)));
            room.put(centre, Blocks.AIR.defaultBlockState());
            assertEquals(35 * 6, room.blocks.size());
            assertTrue(dress(room.world(null), first, room.getBlockState(first).setValue(BEDDING, SilkColour.BURGUNDY), at -> true));
            room.blocks.forEach((p,s) -> assertEquals(p.getX() < 0 ? SilkColour.BURGUNDY : SilkColour.IVORY, s.getValue(BEDDING)));
            assertEquals(Run.RIGHT, run(room, centre.west(), room.getBlockState(centre.west())));
            assertEquals(Run.LEFT, run(room, centre.east(), room.getBlockState(centre.east())));
        }
    }

    @Test
    void bedsideAndDressingTablesConnectWithoutPairingOrCascading() {
        for (var piece : Oikos.BEDROOM) {
            if (!(piece instanceof BedsideBlock || piece instanceof DressingTableBlock)) continue;
            for (var front : Direction.Plane.HORIZONTAL) {
                var side = front.getCounterClockWise();
                var origin = new BlockPos(-16, 64, 15);
                var state = ((Block) piece).defaultBlockState().setValue(FACING, front);
                var room = new Room();
                room.put(origin, state);
                assertEquals(Run.SINGLE, run(room, origin, state));
                for (int i = 1; i < 48; i++) room.put(origin.relative(side, i), state);
                for (int i = 0; i < 48; i++) {
                    var at = origin.relative(side, i);
                    assertEquals(i == 0 ? Run.LEFT : i == 47 ? Run.RIGHT : Run.MIDDLE, run(room, at, state));
                    var shape = state.getCollisionShape(room, at);
                    if (i > 0 && i < 47) {
                        assertEquals(0, shape.min(side.getAxis()));
                        assertEquals(1, shape.max(side.getAxis()));
                    }
                }
                var gap = origin.relative(side, 21);
                room.put(gap, Blocks.AIR.defaultBlockState());
                assertEquals(47, room.blocks.size());
                room.put(gap, state.setValue(FACING, front.getOpposite()));
                assertEquals(Run.RIGHT, run(room, gap.relative(side.getOpposite()), state));
                assertEquals(Run.LEFT, run(room, gap.relative(side), state));
            }
        }
    }

    @Test
    void everyDressingTableTopAcceptsDeskAndTableLampsAtExactlyOneMetre() {
        var pos = new BlockPos(15, 70, -16);
        var above = pos.above();
        for (var piece : Oikos.BEDROOM) {
            if (!(piece instanceof DressingTableBlock table)) continue;
            for (var front : Direction.Plane.HORIZONTAL) for (var run : Run.values()) {
                var room = new Room();
                var world = room.world(null);
                var desk = table.defaultBlockState().setValue(FACING, front);
                room.put(pos, desk);
                var side = front.getClockWise();
                if (run == Run.RIGHT || run == Run.MIDDLE) room.put(pos.relative(side), desk);
                if (run == Run.LEFT || run == Run.MIDDLE) room.put(pos.relative(side.getOpposite()), desk);
                var surface = Vec3.atBottomCenterOf(above);
                var eye = surface.relative(front, 1.1).add(0, .62, 0);
                var hit = desk.getShape(room, pos).clip(eye, surface.add(0, -.01, 0), pos);
                assertNotNull(hit);
                assertEquals(Direction.UP, hit.getDirection());
                assertEquals(above, hit.getBlockPos().relative(hit.getDirection()));
                assertEquals(surface.y, hit.getLocation().y, 1e-6);
                assertEquals(1, desk.getCollisionShape(room, pos).max(Direction.Axis.Y));
                for (var lamp : Oikos.LIGHTS) {
                    if (!lamp.deskMounted()) continue;
                    var state = lamp.defaultBlockState().setValue(FACING, front);
                    assertTrue(state.canSurvive(world, above), state::toString);
                    room.put(above, state);
                    assertEquals(0, state.getShape(room, above).min(Direction.Axis.Y));
                    assertEquals(surface.y + lamp.fixture().sourceY / 64,
                            PictureLightBlock.source(room, above, state).y, 1e-6);
                    room.put(pos, Blocks.AIR.defaultBlockState());
                    assertTrue(room.getBlockState(above).isAir());
                    room.put(pos, desk);
                }
            }
        }
    }

    @Test
    void everyChairCentresAndClearsTheEntireDressingTableThroughoutItsSlide() {
        var pos = BlockPos.ZERO;
        for (var furniture : Oikos.BEDROOM) {
            if (!(furniture instanceof DressingTableBlock table)) continue;
            for (var front : Direction.Plane.HORIZONTAL) for (var run : Run.values()) {
                var room = new Room();
                var desk = table.defaultBlockState().setValue(FACING, front);
                room.put(pos, desk);
                if (run == Run.RIGHT || run == Run.MIDDLE) room.put(pos.relative(front.getClockWise()), desk);
                if (run == Run.LEFT || run == Run.MIDDLE) room.put(pos.relative(front.getCounterClockWise()), desk);
                assertEquals(run, run(room, pos, desk));
                var side = run == Run.RIGHT ? front.getClockWise() : front.getCounterClockWise();
                var base = pos.relative(front);
                for (var chair : Oikos.CHAIRS) {
                    var seat = chair.placement(room, base, side, front);
                    var upper = seat.setValue(ChairBlock.HALF, DoubleBlockHalf.UPPER);
                    assertEquals(front.getOpposite(), seat.getValue(FACING));
                    assertTrue(ChairBlock.canTuck(room, base, seat));
                    float offset = run == Run.LEFT ? .5f : run == Run.RIGHT ? -.5f : 0;
                    assertEquals(offset, ChairBlock.lateral(room, base, seat));
                    assertEquals(offset, ChairBlock.lateral(room, base.above(), upper));
                    float slide = ChairBlock.travel(seat.cycle(ChairBlock.TUCKED));
                    for (var box : seat.getCollisionShape(room, base).toAabbs()) {
                        var sweep = box.move(base).expandTowards(-front.getStepX() * slide, 0, -front.getStepZ() * slide);
                        for (var at : room.blocks.keySet()) {
                            var tableShape = room.getBlockState(at).getCollisionShape(room, at);
                            assertFalse(tableShape.toAabbs().stream().anyMatch(b -> sweep.intersects(b.move(at))),
                                    () -> chair.path() + " overlaps " + table.path() + " at " + run);
                        }
                    }
                    room.put(base.relative(side).above(), Blocks.STONE.defaultBlockState());
                    assertEquals(offset == 0, ChairBlock.canTuck(room, base, seat));
                    assertEquals(0, ChairBlock.lateral(room, base.above(), upper));
                    room.put(base.relative(side).above(), Blocks.AIR.defaultBlockState());
                }
            }
        }
    }
}
