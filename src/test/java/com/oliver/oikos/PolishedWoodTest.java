package com.oliver.oikos;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.EmptyBlockGetter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.oliver.oikos.WoodLayerBlock.*;
import static net.minecraft.world.level.block.StairBlock.HALF;
import static net.minecraft.world.level.block.StairBlock.SHAPE;
import static net.minecraft.core.Direction.*;
import static org.junit.jupiter.api.Assertions.*;

class PolishedWoodTest {
    private static final EmptyBlockGetter WORLD = EmptyBlockGetter.INSTANCE;
    private static final BlockPos POS = BlockPos.ZERO;

    @BeforeAll
    static void register() {
        BookshelfBlockTest.registerFurniture();
    }

    @Test
    void polishedSetsHaveIdenticalItemsAndOnlyEditableProperties() {
        assertEquals(21, Oikos.POLISHED.size());
        for (var entry : Oikos.POLISHED.entrySet()) {
            var block = entry.getValue();
            assertSame(block, assertInstanceOf(BlockItem.class, block.asItem()).getBlock());
            var controls = switch (entry.getKey().split("_polished_")[1]) {
                case "block" -> List.of();
                case "layer" -> List.of("layers", "top");
                case "layer_vertical", "slice_vertical" -> List.of("facing", "layers");
                case "stairs" -> List.of("facing", "half");
                case "stairs_shallow_bottom", "stairs_shallow_top" -> List.of("facing");
                default -> throw new AssertionError(entry.getKey());
            };
            for (var state : block.getStateDefinition().getPossibleStates()) {
                assertEquals(controls, DebugStickProperties.visible(state.getProperties(), state, WORLD, POS)
                        .stream().map(Property::getName).toList());
            }
        }
    }

    @Test
    void veneersStackOnlyOnTheClickedPieceAndDisplaceWaterWhenFull() {
        for (var block : Oikos.POLISHED.values()) {
            if (!(block instanceof WoodLayerBlock board)) continue;
            var stack = board.asItem().getDefaultInstance();
            var state = board.placement(UP, NORTH, Vec3.ZERO, Blocks.AIR.defaultBlockState(), true);
            var growth = board.kind() == Kind.HORIZONTAL ? UP : SOUTH;
            for (int i = 1; i <= 8; i++) {
                assertEquals(i, state.getValue(LAYERS));
                assertEquals(i < 8, state.getValue(WATERLOGGED));
                assertEquals(i < 8, board.getFluidState(state).is(Fluids.WATER));
                var shape = state.getShape(WORLD, POS);
                assertEquals(i / 8d, shape.max(growth.getAxis()));
                assertEquals(board.kind() == Kind.SLICE ? i / 8d : 1, shape.max(Axis.X));
                var next = board.grow(state, growth, stack, true, false);
                if (i == 8) assertNull(next);
                for (var side : Direction.values()) {
                    boolean grows = side == growth || board.kind() == Kind.HORIZONTAL && side == DOWN
                            || board.kind() == Kind.SLICE && side == EAST;
                    assertSame(grows ? next : null, board.grow(state, side, stack, true, false));
                    assertNull(board.grow(state, side, stack, true, true));
                    assertNull(board.grow(state, side, stack, false, false));
                    assertNull(board.grow(state, side, stack, false, true));
                }
                state = next;
            }
        }
    }

    @Test
    void ceilingBoardsAndCornerPostsUseTheHitAndRepeatTheirAnchorVertically() {
        var horizontal = (WoodLayerBlock) Oikos.POLISHED.get("oak_polished_layer");
        var slice = (WoodLayerBlock) Oikos.POLISHED.get("oak_polished_slice_vertical");
        var stone = Blocks.STONE.defaultBlockState();
        assertTrue(horizontal.placement(DOWN, NORTH, Vec3.ZERO, stone, false).getValue(TOP));
        assertTrue(horizontal.placement(WEST, NORTH, new Vec3(0, .9, 0), stone, false).getValue(TOP));
        for (var anchor : Direction.Plane.HORIZONTAL) {
            var x = anchor == EAST || anchor == SOUTH ? .95 : .05;
            var z = anchor == WEST || anchor == SOUTH ? .95 : .05;
            var state = slice.placement(UP, NORTH, new Vec3(x, 0, z), stone, false);
            assertEquals(anchor, state.getValue(FACING));
            assertTrue(state.getShape(WORLD, POS).bounds().contains(x, .5, z));
            assertEquals(anchor.getClockWise(), state.rotate(Rotation.CLOCKWISE_90).getValue(FACING));
            var reflected = state.mirror(Mirror.FRONT_BACK);
            assertTrue(reflected.getShape(WORLD, POS).bounds().contains(1 - x, .5, z));
            for (var side : Direction.Plane.VERTICAL) {
                assertNull(slice.grow(state, side, slice.asItem().getDefaultInstance(), true, false));
                assertSame(state, slice.placement(side, SOUTH, Vec3.ZERO, state.setValue(LAYERS, 3), false));
            }
        }
    }

    @Test
    void upperAndLowerStairsHaveMatchingSlopesAndTwoQuarterHeightTreads() {
        for (var block : Oikos.POLISHED.values()) {
            if (!(block instanceof ShallowStairsBlock stairs)) continue;
            var state = stairs.defaultBlockState().setValue(FACING, NORTH);
            assertEquals(stairs.upper() ? Half.TOP : Half.BOTTOM, state.getValue(HALF));
            double base = stairs.upper() ? .5 : 0;
            var shape = state.getShape(WORLD, POS);
            assertEquals(base - .5, shape.min(Axis.Y));
            assertEquals(base + .25, shape.clip(new Vec3(.5, 2, .75), new Vec3(.5, -1, .75), POS).getLocation().y);
            assertEquals(base + .5, shape.clip(new Vec3(.5, 2, .25), new Vec3(.5, -1, .25), POS).getLocation().y);
            for (var variant : stairs.getStateDefinition().getPossibleStates()) {
                var outline = variant.getShape(WORLD, POS);
                assertSame(outline, variant.cycle(HALF).cycle(WATERLOGGED).getShape(WORLD, POS));
                assertEquals(outline.bounds(), variant.getCollisionShape(WORLD, POS).bounds());
            }
            assertEquals(StairsShape.OUTER_RIGHT, state.setValue(SHAPE, StairsShape.OUTER_LEFT)
                    .mirror(Mirror.FRONT_BACK).getValue(SHAPE));
        }
    }
}
