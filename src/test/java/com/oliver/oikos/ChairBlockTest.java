package com.oliver.oikos;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.item.BlockItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.oliver.oikos.ChairBlock.HALF;
import static com.oliver.oikos.ChairBlock.TUCKED;
import static net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;
import static net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER;
import static net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER;
import static org.junit.jupiter.api.Assertions.*;

class ChairBlockTest {
    @BeforeAll
    static void register() {
        BookshelfBlockTest.registerFurniture();
    }

    @Test
    void allDesignsUseTheMatchingItemAndShareCollisionBetweenWoods() {
        assertEquals(15, Oikos.CHAIRS.size());
        for (String design : List.of("klismos", "thronos", "georgian", "gothic", "shell")) {
            var walnut = registered("walnut", design);
            var oak = registered("oak", design);
            for (var state : walnut.getStateDefinition().getPossibleStates()) {
                var matching = oak.defaultBlockState().setValue(FACING, state.getValue(FACING))
                        .setValue(HALF, state.getValue(HALF)).setValue(TUCKED, state.getValue(TUCKED));
                assertSame(state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO),
                        matching.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
            }
        }
    }

    private static ChairBlock registered(String wood, String design) {
        var id = ResourceLocation.fromNamespaceAndPath("oikos", wood + "_" + design + "_chair");
        var block = assertInstanceOf(ChairBlock.class, BuiltInRegistries.BLOCK.get(id));
        assertTrue(Oikos.CHAIRS.contains(block));
        assertEquals(wood, block.wood());
        assertEquals(design, block.design());
        assertEquals(id.getPath(), block.path());
        assertSame(block, assertInstanceOf(BlockItem.class, BuiltInRegistries.ITEM.get(id)).getBlock());
        return block;
    }

    @Test
    void chairsFaceThePlacerAndRotateWithStructures() {
        for (var block : Oikos.CHAIRS) {
            assertEquals(16, block.getStateDefinition().getPossibleStates().size());
            for (Direction player : Direction.Plane.HORIZONTAL) {
                var state = block.placement(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, player, Direction.UP);
                assertEquals(LOWER, state.getValue(HALF));
                assertFalse(state.getValue(TUCKED));
                var front = player.getOpposite();
                assertEquals(front, state.getValue(FACING));
            }
            for (var state : block.getStateDefinition().getPossibleStates()) {
                var front = state.getValue(FACING);
                assertFalse(state.canOcclude());
                assertFalse(state.hasBlockEntity());
                for (var rotation : Rotation.values()) {
                    assertSame(state.setValue(FACING, rotation.rotate(front)), state.rotate(rotation));
                }
                for (var mirror : Mirror.values()) {
                    assertSame(state.setValue(FACING, mirror.mirror(front)), state.mirror(mirror));
                }
            }
        }
    }

    @Test
    void onlyTheTwoHalvesOfOneChairChangeFacingOrBreakTogether() {
        var base = BlockPos.ZERO;
        var air = Blocks.AIR.defaultBlockState();
        for (var chair : Oikos.CHAIRS) {
            for (var state : chair.getStateDefinition().getPossibleStates()) {
                boolean lower = state.getValue(HALF) == LOWER;
                var side = lower ? Direction.UP : Direction.DOWN;
                var other = base.relative(side);
                var partner = state.setValue(HALF, lower ? UPPER : LOWER);
                var rotated = partner.rotate(Rotation.CLOCKWISE_90);
                assertSame(state, state.updateShape(side, partner, null, base, other));
                assertSame(state.rotate(Rotation.CLOCKWISE_90),
                        state.updateShape(side, rotated, null, base, other));
                assertSame(state.cycle(TUCKED),
                        state.updateShape(side, partner.cycle(TUCKED), null, base, other));
                var outside = side.getOpposite();
                assertSame(state, state.updateShape(outside, air, null, base, base.relative(outside)));
                assertSame(air, state.updateShape(side, air, null, base, other));
                assertSame(air, state.updateShape(side, state, null, base, other));
            }
        }
    }

    private static double height(ChairBlock chair) {
        return chair.design().equals("shell") ? 79.0 / 64 : 1.5;
    }

    private static final class Room implements BlockGetter {
        final Map<BlockPos, BlockState> blocks = new HashMap<>();
        public int getMinBuildHeight() { return -64; }
        public int getHeight() { return 384; }
        public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        public BlockState getBlockState(BlockPos pos) { return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState()); }
    }

    @Test
    void tuckingEitherHalfFitsEveryTableAndRemovingItRestoresTheChair() {
        assertEquals(9, Oikos.TABLES.size());
        var base = new BlockPos(-16, 63, 15);
        var air = Blocks.AIR.defaultBlockState();
        for (var chair : Oikos.CHAIRS) for (Direction front : Direction.Plane.HORIZONTAL) {
            var room = new Room();
            var tablePos = base.relative(front);
            var side = front.getOpposite();
            var player = front.getClockWise();
            var lower = chair.defaultBlockState().setValue(FACING, front);
            var upper = lower.setValue(HALF, UPPER);
            assertFalse(ChairBlock.canTuck(room, base, lower));
            room.blocks.put(tablePos, Blocks.OAK_PLANKS.defaultBlockState());
            assertFalse(ChairBlock.canTuck(room, base.above(), upper));
            assertEquals(player.getOpposite(), chair.placement(room, base, player, side).getValue(FACING));
            var tucked = lower.setValue(TUCKED, true);
            float distance = (chair.design().equals("thronos") ? 5 : 26) / 64f;
            for (var part : List.of(lower, upper)) {
                var pos = part == lower ? base : base.above();
                var moved = part.cycle(TUCKED);
                assertEquals(0f, ChairBlock.travel(part));
                assertEquals(distance, ChairBlock.travel(moved));
                var expected = part.getShape(room, pos)
                        .move(front.getStepX() * distance, 0, front.getStepZ() * distance);
                assertEquals(expected.toAabbs(), moved.getShape(room, pos).toAabbs());
                assertEquals(expected.toAabbs(), moved.getCollisionShape(room, pos).toAabbs());
            }
            // Sweep each component of the lower half along the whole slide.
            // Testing the end pose alone would miss feet crossing a table leg.
            var swept = lower.getCollisionShape(room, base).toAabbs().stream()
                    .map(box -> box.expandTowards(front.getStepX() * distance, 0, front.getStepZ() * distance))
                    .toList();
            for (var table : Oikos.TABLES) {
                var top = table.defaultBlockState();
                var coffee = top.setValue(TableBlock.HEIGHT, TableBlock.Height.LOW);
                room.blocks.put(tablePos, coffee);
                assertFalse(ChairBlock.canTuck(room, base, lower));
                assertFalse(ChairBlock.canTuck(room, base.above(), upper));
                assertSame(lower, tucked.updateShape(front, coffee, null, base, tablePos));
                room.blocks.put(tablePos, top);
                assertSame(lower, chair.placement(room, base, player, side));
                assertTrue(ChairBlock.canTuck(room, base, lower));
                assertTrue(ChairBlock.canTuck(room, base.above(), upper));
                var properties = chair.getStateDefinition().getProperties();
                assertEquals(List.of(FACING, TUCKED), DebugStickProperties.visible(properties, lower, room, base));
                assertEquals(List.of(FACING, TUCKED), DebugStickProperties.visible(properties, upper, room, base.above()));
                assertSame(tucked, tucked.updateShape(front, top, null, base, tablePos));
                var shape = top.getCollisionShape(room, tablePos).move(front.getStepX(), 0, front.getStepZ());
                assertFalse(Shapes.joinIsNotEmpty(shape, tucked.getCollisionShape(room, base),
                        BooleanOp.AND), chair.path() + " overlaps " + table.path());
                for (var part : shape.toAabbs()) {
                    assertFalse(swept.stream().anyMatch(part::intersects),
                            () -> chair.path() + " cannot slide under " + table.path());
                }
            }
            assertSame(lower, tucked.updateShape(front, air, null, base, tablePos));
            assertSame(upper, upper.cycle(TUCKED).updateShape(Direction.DOWN, lower, null, base.above(), base));
        }
    }

    @Test
    void onlyAMatchingSecondItemCanRaiseTheClickedCoffeeTable() {
        for (var table : Oikos.TABLES) {
            var full = table.defaultBlockState();
            var low = full.setValue(TableBlock.HEIGHT, TableBlock.Height.LOW);
            for (var other : Oikos.TABLES) {
                var item = other.asItem().getDefaultInstance();
                for (var face : Direction.values()) {
                    assertEquals(other == table && face == Direction.UP, TableBlock.canRaise(low, item, face, true, false));
                    assertFalse(TableBlock.canRaise(low, item, face, true, true));
                    assertFalse(TableBlock.canRaise(low, item, face, false, false));
                    assertFalse(TableBlock.canRaise(low, item, face, false, true));
                    assertFalse(TableBlock.canRaise(full, item, face, true, false));
                    assertFalse(TableBlock.canRaise(full, item, face, true, true));
                }
            }
        }
    }

    @Test
    void onlyPerpendicularChairsSharingTheSameCornerCompeteForSpace() {
        var room = new Room();
        var table = BlockPos.ZERO;
        room.blocks.put(table, Oikos.TABLES.get(0).defaultBlockState());
        var chair = registered("oak", "shell").defaultBlockState().setValue(FACING, Direction.NORTH);
        var throne = registered("walnut", "thronos").defaultBlockState().setValue(FACING, Direction.NORTH);
        for (Direction side : List.of(Direction.EAST, Direction.WEST, Direction.NORTH)) {
            var other = table.relative(side);
            var occupied = chair.setValue(FACING, side.getOpposite()).setValue(TUCKED, true);
            room.blocks.put(other, occupied);
            assertEquals(side == Direction.NORTH, ChairBlock.canTuck(room, table.south(), chair));
            assertTrue(ChairBlock.canTuck(room, table.south(), throne));
            room.blocks.put(other, occupied.setValue(TUCKED, false));
            assertTrue(ChairBlock.canTuck(room, table.south(), chair));
            room.blocks.put(other, throne.setValue(FACING, side.getOpposite()).setValue(TUCKED, true));
            assertTrue(ChairBlock.canTuck(room, table.south(), chair));
            room.blocks.remove(other);
        }
    }

    @Test
    void playerCanTargetTheCrestInTheUpperCell() {
        var pos = BlockPos.ZERO.above();
        for (var chair : Oikos.CHAIRS) {
            // On the thronos, the highest points are the two finials.
            double side = chair.design().equals("thronos") ? 25.5 / 64 : 0;
            for (Direction front : Direction.Plane.HORIZONTAL) {
                var state = chair.defaultBlockState().setValue(FACING, front).setValue(HALF, UPPER);
                var shape = state.getShape(EmptyBlockGetter.INSTANCE, pos);
                var aim = new Vec3(.5, height(chair) - .01, .5).relative(front.getClockWise(), side);
                var hit = shape.clip(aim.relative(front, 1), aim.relative(front, -1), pos);
                assertNotNull(hit, chair::path);
                assertEquals(pos, hit.getBlockPos());
                assertEquals(front, hit.getDirection());
                var above = aim.add(0, .02, 0);
                assertNull(shape.clip(above.relative(front, 1), above.relative(front, -1), pos));
            }
        }
    }

    @Test
    void collisionAndSelectionFollowTheSeatFeetAndBackOfEachDesign() {
        for (var chair : Oikos.CHAIRS) {
            for (Direction front : Direction.Plane.HORIZONTAL) {
                var boxes = new ArrayList<AABB>();
                for (var half : DoubleBlockHalf.values()) {
                    var state = chair.defaultBlockState().setValue(FACING, front).setValue(HALF, half);
                    int offset = half == LOWER ? 0 : 1;
                    var pos = BlockPos.ZERO.above(offset);
                    var outline = state.getShape(EmptyBlockGetter.INSTANCE, pos);
                    var collision = state.getCollisionShape(EmptyBlockGetter.INSTANCE, pos);
                    assertEquals(outline.toAabbs(), collision.toAabbs());
                    var bounds = outline.bounds();
                    assertEquals(0, bounds.minY);
                    assertEquals(offset == 0 ? 1 : height(chair) - 1, bounds.maxY);
                    assertTrue(bounds.minX > 0 && bounds.minZ > 0 && bounds.maxX < 1 && bounds.maxZ < 1);
                    for (var box : collision.toAabbs()) boxes.add(box.move(0, offset, 0));
                }
                assertFalse(contains(boxes, front, 32, 18, 32));
                int seat = chair.design().equals("shell") ? 40 : 45;
                assertTrue(contains(boxes, front, 32, seat - .1, 32));
                assertFalse(contains(boxes, front, 32, seat + .1, 32));
                assertFalse(contains(boxes, front, 32, 86, 10));
                switch (chair.design()) {
                    case "klismos" -> {
                        feet(boxes, front, 10, 3, 57);
                        assertTrue(contains(boxes, front, 32, 86, 57));
                        assertTrue(contains(boxes, front, 32, 95.5, 61));
                        assertFalse(contains(boxes, front, 10, 95.5, 61));
                        assertFalse(contains(boxes, front, 32, 60, 48));
                        for (int x : new int[]{10, 54}) assertTrue(contains(boxes, front, x, 60, 48));
                    }
                    case "thronos" -> {
                        feet(boxes, front, 8, 9, 54);
                        for (int x : new int[]{8, 56}) {
                            assertTrue(contains(boxes, front, x, 60, 32));
                            assertFalse(contains(boxes, front, x, 51, 32));
                            assertTrue(contains(boxes, front, x, 93, 58));
                        }
                        assertTrue(contains(boxes, front, 32, 87, 58));
                    }
                    case "georgian" -> {
                        feet(boxes, front, 11, 5, 56);
                        assertTrue(contains(boxes, front, 32, 52, 50));
                        assertFalse(contains(boxes, front, 32, 68, 53));
                        assertTrue(contains(boxes, front, 39, 68, 53));
                        assertTrue(contains(boxes, front, 32, 95, 57));
                    }
                    case "gothic" -> {
                        feet(boxes, front, 10, 8, 49);
                        assertTrue(contains(boxes, front, 32, 6, 49));
                        assertTrue(contains(boxes, front, 32, 56, 50));
                        assertFalse(contains(boxes, front, 41, 56, 50));
                        assertFalse(contains(boxes, front, 32, 79, 53));
                        assertTrue(contains(boxes, front, 32, 95, 56));
                        assertFalse(contains(boxes, front, 18, 95, 56));
                    }
                    case "shell" -> {
                        feet(boxes, front, 9, 5, 54);
                        assertTrue(contains(boxes, front, 32, 42.9, 6));
                        assertFalse(contains(boxes, front, 32, 43.1, 6));
                        assertTrue(contains(boxes, front, 32, 48, 54));
                        assertFalse(contains(boxes, front, 15, 48, 54));
                        assertTrue(contains(boxes, front, 15, 63.9, 54));
                        assertTrue(contains(boxes, front, 15, 64.1, 54));
                        assertTrue(contains(boxes, front, 32, 78, 59));
                        assertFalse(contains(boxes, front, 32, 80, 59));
                    }
                    default -> fail("Missing shape check for " + chair.path());
                }
            }
        }
    }

    private static void feet(List<AABB> boxes, Direction front, int left, int toe, int heel) {
        for (int x : new int[]{left, 64 - left}) {
            assertTrue(contains(boxes, front, x, 1, toe));
            assertTrue(contains(boxes, front, x, 1, heel));
        }
    }

    private static boolean contains(List<AABB> boxes, Direction front, double x, double y, double z) {
        var point = new Vec3(.5, y / 64, .5).relative(front, (32 - z) / 64)
                .relative(front.getClockWise(), (x - 32) / 64);
        return boxes.stream().anyMatch(box -> box.contains(point));
    }
}
