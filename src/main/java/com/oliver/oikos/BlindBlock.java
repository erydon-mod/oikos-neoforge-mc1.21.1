package com.oliver.oikos;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;

import java.util.Locale;

/** Matching sections in one wall plane move together, with one headrail per column. */
public final class BlindBlock extends FurnitureBlock {
    public enum Position implements StringRepresentable {
        CLOSED, TILTED, RAISED;
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }

        public Position next() {
            return switch (this) {
                case CLOSED -> RAISED;
                case RAISED -> TILTED;
                case TILTED -> CLOSED;
            };
        }
    }

    public static final EnumProperty<Position> POSITION = EnumProperty.create("position", Position.class);
    private static final VoxelShape[] CLOSED = new VoxelShape[4], TILTED = new VoxelShape[4], HEAD = new VoxelShape[4];

    static {
        for (var side : Direction.Plane.HORIZONTAL) {
            int i = side.get2DDataValue();
            CLOSED[i] = strip(side, 0, 64);
            HEAD[i] = strip(side, 58, 64);
            TILTED[i] = Shapes.empty();
            for (int y = 2; y < 64; y += 8) TILTED[i] = Shapes.or(TILTED[i], strip(side, y, y + 4));
        }
    }

    private static VoxelShape strip(Direction front, int bottom, int top) {
        return JoineryBlock.box(front, 0, bottom, 0, 64, top, 10);
    }

    public final String wood;

    BlindBlock(Properties settings, String wood) {
        // Collision, opacity and transparency depend only on the block state.
        // Minecraft can cache all three. The live outline still checks the rail.
        super(settings.noOcclusion());
        this.wood = wood;
        registerDefaultState(defaultBlockState().setValue(POSITION, Position.CLOSED));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, POSITION);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction side = context.getClickedFace();
        var neighbour = context.getLevel().getBlockState(context.getClickedPos().relative(side.getOpposite()));
        if (neighbour.is(this)) return neighbour;
        return defaultBlockState().setValue(FACING, side.getAxis().isHorizontal() ? side
                : context.getHorizontalDirection().getOpposite());
    }

    public static boolean head(BlockGetter world, BlockPos pos, BlockState state) {
        if (world == null || pos == null) return true;
        var above = world.getBlockState(pos.above());
        return !above.is(state.getBlock()) || above.getValue(FACING) != state.getValue(FACING);
    }

    public static VoxelShape shadow(BlockState state) {
        int face = state.getValue(FACING).get2DDataValue();
        return switch (state.getValue(POSITION)) {
            case RAISED -> Shapes.empty();
            case TILTED -> TILTED[face];
            case CLOSED -> CLOSED[face];
        };
    }

    @Override public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        if (state.getValue(POSITION) == Position.RAISED)
            return head(world, pos, state) ? HEAD[state.getValue(FACING).get2DDataValue()] : Shapes.empty();
        return CLOSED[state.getValue(FACING).get2DDataValue()];
    }

    @Override public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return state.getValue(POSITION) == Position.CLOSED ? CLOSED[state.getValue(FACING).get2DDataValue()] : Shapes.empty();
    }

    @Override public VoxelShape getOcclusionShape(BlockState state, BlockGetter world, BlockPos pos) {
        // Only picking needs the position of the top rail.
        return state.getValue(POSITION) == Position.RAISED ? Shapes.empty() : CLOSED[state.getValue(FACING).get2DDataValue()];
    }

    @Override public boolean propagatesSkylightDown(BlockState state, BlockGetter world, BlockPos pos) {
        return state.getValue(POSITION) == Position.RAISED;
    }

    @Override public int getLightBlock(BlockState state, BlockGetter world, BlockPos pos) {
        return switch (state.getValue(POSITION)) { case CLOSED -> 15; case TILTED -> 7; case RAISED -> 0; };
    }

    @Override public InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        InteractionHand hand = InteractionHand.MAIN_HAND;
        if (player.isShiftKeyDown() || !PrimaryUse.available(state, player, hand)) return InteractionResult.PASS;
        if (!world.isClientSide && player instanceof net.minecraft.server.level.ServerPlayer server) {
            return SwitchLights.adjustBlind(server, pos, state.getValue(POSITION).next())
                    ? InteractionResult.CONSUME : InteractionResult.FAIL;
        }
        return InteractionResult.SUCCESS;
    }
}
