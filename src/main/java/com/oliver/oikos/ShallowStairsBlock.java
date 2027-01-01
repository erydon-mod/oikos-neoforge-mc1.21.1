package com.oliver.oikos;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;

/** Two fixed stair sections complete a one-block rise over a two-block run. */
public final class ShallowStairsBlock extends WoodStairsBlock {
    private static final VoxelShape[][][] SHAPES = new VoxelShape[2][4][StairsShape.values().length];
    private final boolean upper;

    static {
        for (var front : Direction.Plane.HORIZONTAL) {
            for (var shape : StairsShape.values()) {
                var lower = profile(front, shape);
                SHAPES[0][front.get2DDataValue()][shape.ordinal()] = lower;
                SHAPES[1][front.get2DDataValue()][shape.ordinal()] = lower.move(0, .5, 0);
            }
        }
    }

    ShallowStairsBlock(BlockState base, Properties settings, boolean upper) {
        super(base, settings);
        this.upper = upper;
        registerDefaultState(defaultBlockState().setValue(HALF, upper ? Half.TOP : Half.BOTTOM));
    }

    public boolean upper() {
        return upper;
    }

    // Build each horizontal contour once. Rounded to a sixteenth, the underside
    // rises by one unit every two units of run. At corners the uphill planes
    // meet on the diagonal, so their lower contours intersect for inside turns.
    private static VoxelShape profile(Direction front, StairsShape shape) {
        boolean inside = shape == StairsShape.INNER_LEFT || shape == StairsShape.INNER_RIGHT;
        boolean left = shape == StairsShape.INNER_LEFT || shape == StairsShape.OUTER_LEFT;
        Direction turn = left ? front.getCounterClockWise() : front.getClockWise();
        VoxelShape result = box(0, 0, 0, 16, 4, 16);
        for (int i = 0; i <= 8; i++) {
            boolean high = i == 8;
            int y = high ? 4 : i - 8;
            int length = high ? 8 : 2 * i + 1;
            var band = strip(front, high, y, length);
            if (shape != StairsShape.STRAIGHT) {
                var wing = strip(turn, high, y, length);
                band = Shapes.joinUnoptimized(band, wing, inside == high ? BooleanOp.OR : BooleanOp.AND);
            }
            result = Shapes.joinUnoptimized(result, band, BooleanOp.OR);
        }
        return result;
    }

    private static VoxelShape strip(Direction facing, boolean high, int y, int length) {
        var side = high ? facing : facing.getOpposite();
        int x = side == Direction.EAST ? 16 - length : 0;
        int z = side == Direction.SOUTH ? 16 - length : 0;
        return box(x, y, z, side == Direction.WEST ? length : 16, y + (high ? 4 : 1),
                side == Direction.NORTH ? length : 16);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return SHAPES[upper ? 1 : 0][state.getValue(FACING).get2DDataValue()][state.getValue(SHAPE).ordinal()];
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var world = context.getLevel();
        var pos = context.getClickedPos();
        var state = defaultBlockState().setValue(FACING, context.getHorizontalDirection())
                .setValue(WATERLOGGED, world.getFluidState(pos).getType() == Fluids.WATER);
        return state.setValue(SHAPE, corner(state, world, pos));
    }

    @Override
    public BlockState updateShape(BlockState state, Direction side, BlockState neighbour,
                                                LevelAccessor world, BlockPos pos, BlockPos neighbourPos) {
        if (state.getValue(WATERLOGGED)) world.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(world));
        return side.getAxis().isHorizontal() ? state.setValue(SHAPE, corner(state, world, pos)) : state;
    }

    // Builder tools may flip HALF independently of the section selected by the item.
    private boolean matches(BlockState other) {
        if (other.getBlock() instanceof ShallowStairsBlock section) return upper == section.upper;
        return isStairs(other) && other.getValue(HALF) == defaultBlockState().getValue(HALF);
    }

    StairsShape corner(BlockState state, BlockGetter world, BlockPos pos) {
        var front = state.getValue(FACING);
        for (int offset = 1; offset >= -1; offset -= 2) {
            var neighbour = world.getBlockState(pos.relative(front, offset));
            if (!matches(neighbour)) continue;
            var turn = neighbour.getValue(FACING);
            if (turn.getAxis() == front.getAxis()) continue;
            var across = world.getBlockState(pos.relative(turn, -offset));
            if (matches(across) && across.getValue(FACING) == front) continue;
            boolean left = turn == front.getCounterClockWise();
            if (offset > 0) return left ? StairsShape.OUTER_LEFT : StairsShape.OUTER_RIGHT;
            return left ? StairsShape.INNER_LEFT : StairsShape.INNER_RIGHT;
        }
        return StairsShape.STRAIGHT;
    }
}
