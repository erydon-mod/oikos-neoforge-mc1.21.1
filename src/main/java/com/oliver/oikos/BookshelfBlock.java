package com.oliver.oikos;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;

/** Solid furniture with two recessed openings. Only the four closed faces occlude neighbours. */
public class BookshelfBlock extends FurnitureBlock {
    private static final VoxelShape BOARDS = Shapes.or(
            Block.box(0, 0, 0, 16, 0.75, 16),
            Block.box(0, 7.75, 0, 16, 8.25, 16),
            Block.box(0, 15.25, 0, 16, 16, 16));
    private static final VoxelShape NORTH_SOUTH = Shapes.or(BOARDS,
            Block.box(0, 0, 0, 0.75, 16, 16),
            Block.box(15.25, 0, 0, 16, 16, 16),
            Block.box(0, 0, 7.5, 16, 16, 8.5));
    private static final VoxelShape EAST_WEST = Shapes.or(BOARDS,
            Block.box(0, 0, 0, 16, 16, 0.75),
            Block.box(0, 0, 15.25, 16, 16, 16),
            Block.box(7.5, 0, 0, 8.5, 16, 16));

    public BookshelfBlock(Properties settings) {
        super(settings);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return placedFacing(context.getHorizontalDirection());
    }

    BlockState placedFacing(Direction playerFacing) {
        return defaultBlockState().setValue(FACING, playerFacing.getOpposite());
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public VoxelShape getOcclusionShape(BlockState state, BlockGetter world, BlockPos pos) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? NORTH_SOUTH : EAST_WEST;
    }
}
