package com.oliver.oikos;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import org.jetbrains.annotations.Nullable;

/** Wood veneers, upright boards and square corner posts share an eighth-block pitch. */
public class WoodLayerBlock extends Block implements SimpleWaterloggedBlock {
    public enum Kind { HORIZONTAL, VERTICAL, SLICE }

    public static final IntegerProperty LAYERS = BlockStateProperties.LAYERS;
    public static final BooleanProperty TOP = BooleanProperty.create("top");
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    private static final VoxelShape[][] HORIZONTAL = new VoxelShape[2][8];
    private static final VoxelShape[][] VERTICAL = new VoxelShape[4][8];
    private static final VoxelShape[][] SLICE = new VoxelShape[4][8];

    static {
        for (int i = 0; i < 8; i++) {
            int d = 2 * (i + 1);
            HORIZONTAL[0][i] = box(0, 0, 0, 16, d, 16);
            HORIZONTAL[1][i] = box(0, 16 - d, 0, 16, 16, 16);
            for (var anchor : Direction.Plane.HORIZONTAL) {
                int x = anchor == Direction.EAST ? 16 - d : 0;
                int z = anchor == Direction.SOUTH ? 16 - d : 0;
                boolean alongX = anchor.getAxis() == Direction.Axis.X;
                int index = anchor.get2DDataValue();
                VERTICAL[index][i] = box(x, 0, z, alongX ? x + d : 16, 16, alongX ? 16 : z + d);
                // Corner labels run clockwise from NORTH = north-west.
                if (anchor == Direction.SOUTH) x = 16 - d;
                if (anchor == Direction.WEST) z = 16 - d;
                SLICE[index][i] = box(x, 0, z, x + d, 16, z + d);
            }
        }
    }

    private final Kind kind;

    static WoodLayerBlock create(Properties settings, Kind kind) {
        return kind == Kind.HORIZONTAL ? new WoodLayerBlock(settings, kind) : new Upright(settings, kind);
    }

    private WoodLayerBlock(Properties settings, Kind kind) {
        super(settings.noOcclusion());
        this.kind = kind;
        var state = defaultBlockState().setValue(LAYERS, 1).setValue(WATERLOGGED, false);
        registerDefaultState(kind == Kind.HORIZONTAL ? state.setValue(TOP, false) : state.setValue(FACING, Direction.NORTH));
    }

    private static final class Upright extends WoodLayerBlock {
        Upright(Properties settings, Kind kind) {
            super(settings, kind);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(LAYERS, FACING, WATERLOGGED);
        }
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LAYERS, TOP, WATERLOGGED);
    }

    public Kind kind() {
        return kind;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        int index = state.getValue(LAYERS) - 1;
        return switch (kind) {
            case HORIZONTAL -> HORIZONTAL[state.getValue(TOP) ? 1 : 0][index];
            case VERTICAL -> VERTICAL[state.getValue(FACING).get2DDataValue()][index];
            case SLICE -> SLICE[state.getValue(FACING).get2DDataValue()][index];
        };
    }

    @Nullable
    BlockState grow(BlockState state, Direction side, ItemStack item, boolean direct, boolean sneaking) {
        // Vanilla also probes the adjacent cell when the clicked face cannot grow.
        int layers = state.getValue(LAYERS);
        if (sneaking || !direct || layers == 8 || !item.is(asItem())) return null;
        if (kind == Kind.HORIZONTAL) {
            if (side.getAxis().isHorizontal()) return null;
        } else {
            var exposed = state.getValue(FACING).getOpposite();
            if (side != exposed && !(kind == Kind.SLICE && side == exposed.getCounterClockWise())) return null;
        }
        var next = state.setValue(LAYERS, layers + 1);
        return layers == 7 ? next.setValue(WATERLOGGED, false) : next;
    }

    @Nullable
    private BlockState grow(BlockState state, BlockPlaceContext context) {
        return grow(state, context.getClickedFace(), context.getItemInHand(), context.replacingClickedOnBlock(),
                context.isSecondaryUseActive());
    }

    @Override
    public boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        return grow(state, context) != null;
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var world = context.getLevel();
        var pos = context.getClickedPos();
        var current = world.getBlockState(pos);
        if (current.is(this)) return grow(current, context);
        var side = context.getClickedFace();
        return placement(side, context.getHorizontalDirection(), context.getClickLocation().subtract(Vec3.atLowerCornerOf(pos)),
                world.getBlockState(pos.relative(side.getOpposite())), world.getFluidState(pos).getType() == Fluids.WATER);
    }

    BlockState placement(Direction side, Direction player, Vec3 hit, BlockState support, boolean water) {
        var state = defaultBlockState().setValue(WATERLOGGED, water);
        boolean lateral = side.getAxis().isHorizontal();
        if (kind == Kind.HORIZONTAL) return state.setValue(TOP, lateral ? hit.y > .5 : side == Direction.DOWN);
        if (!lateral && support.getBlock() instanceof WoodLayerBlock board && board.kind == kind) {
            return state.setValue(FACING, support.getValue(FACING));
        }
        if (kind == Kind.VERTICAL) return state.setValue(FACING, lateral ? side.getOpposite() : player);
        boolean east = side.getAxis() == Direction.Axis.X ? side == Direction.WEST : hit.x >= .5;
        boolean south = side.getAxis() == Direction.Axis.Z ? side == Direction.NORTH : hit.z >= .5;
        if (south) return state.setValue(FACING, east ? Direction.SOUTH : Direction.WEST);
        return state.setValue(FACING, east ? Direction.EAST : Direction.NORTH);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return kind == Kind.HORIZONTAL ? state : state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        if (kind == Kind.HORIZONTAL || mirror == Mirror.NONE) return state;
        var face = mirror.mirror(state.getValue(FACING));
        return state.setValue(FACING, kind == Kind.SLICE ? face.getClockWise() : face);
    }

    @Override
    public boolean canPlaceLiquid(net.minecraft.world.entity.player.Player player, BlockGetter world, BlockPos pos, BlockState state, Fluid fluid) {
        return state.getValue(LAYERS) < 8 && SimpleWaterloggedBlock.super.canPlaceLiquid(player, world, pos, state, fluid);
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction side, BlockState neighbour,
                                                LevelAccessor world, BlockPos pos, BlockPos neighbourPos) {
        if (state.getValue(WATERLOGGED)) world.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(world));
        return state;
    }
}
