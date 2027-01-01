package com.oliver.oikos;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;

/** One thin plate. Frame joins are determined at chunk build time. */
public final class MirrorBlock extends FurnitureBlock implements BedroomFurniture {
    private static final VoxelShape[][] SHAPES = new VoxelShape[4][8];

    static {
        for (Direction front : Direction.Plane.HORIZONTAL) {
            for (int inset = 0; inset < 8; inset++) {
                double x = front.getStepX(), z = front.getStepZ();
                double depth = 4 / 64.0;
                double centre = (depth - 1) / 2 - inset / 8.0;
                double cx = .5 + x * centre, cz = .5 + z * centre;
                double rx = x == 0 ? .5 : depth / 2, rz = z == 0 ? .5 : depth / 2;
                SHAPES[front.get2DDataValue()][inset] = Shapes.box(cx-rx, 0, cz-rz, cx+rx, 1, cz+rz);
            }
        }
    }

    private final String wood, style;

    MirrorBlock(Properties settings, String wood, String style) {
        super(settings.noOcclusion().noCollission().dynamicShape());
        this.wood = wood;
        this.style = style;
    }

    public String wood() { return wood; }
    public String style() { return style; }
    public String path() { return wood + "_" + style + "_mirror"; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var front = context.getClickedFace();
        var against = context.getClickedPos().relative(front.getOpposite());
        var neighbor = context.getLevel().getBlockState(against);
        if (neighbor.getBlock() instanceof MirrorBlock) front = neighbor.getValue(FACING);
        if (!front.getAxis().isHorizontal()) front = context.getHorizontalDirection().getOpposite();
        return defaultBlockState().setValue(FACING, front);
    }

    @Override
    public VoxelShape getOcclusionShape(BlockState state, BlockGetter world, BlockPos pos) {
        return Shapes.empty();
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter world, BlockPos pos) {
        return state.getFluidState().isEmpty();
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        var front = state.getValue(FACING);
        int inset = world == null ? 0 : PanellingBlock.insetEighths(world, pos, front);
        return SHAPES[front.get2DDataValue()][inset];
    }
}
