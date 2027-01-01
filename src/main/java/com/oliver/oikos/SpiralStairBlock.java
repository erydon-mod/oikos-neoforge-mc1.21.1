package com.oliver.oikos;

import com.google.gson.Gson;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;

/** One quarter turn per pivot. Only the highest pivot carries the landing. */
public final class SpiralStairBlock extends FurnitureBlock {
    public static final BooleanProperty CAP = BooleanProperty.create("cap");
    private final String wood;

    public SpiralStairBlock(Properties settings, String wood) {
        super(settings.noOcclusion());
        this.wood = wood;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(CAP, true));
    }

    public String wood() { return wood; }
    public String path() { return wood + "_polished_stairs_spiral_large"; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, CAP);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var world = context.getLevel();
        var pos = context.getClickedPos();
        return placement(world.getBlockState(pos.below()), world.getBlockState(pos.above()), context.getHorizontalDirection());
    }

    BlockState placement(BlockState below, BlockState above, Direction facing) {
        if (below.getBlock() instanceof SpiralStairBlock) facing = below.getValue(FACING).getClockWise();
        else if (above.getBlock() instanceof SpiralStairBlock) facing = above.getValue(FACING).getCounterClockWise();
        return defaultBlockState().setValue(FACING, facing).setValue(CAP, !(above.getBlock() instanceof SpiralStairBlock));
    }

    // Axiom can paste a whole column without running placement or updates.
    static BlockState select(BlockState state, BlockState foot, int height, boolean cap) {
        return state.setValue(FACING, Direction.from2DDataValue(foot.getValue(FACING).get2DDataValue() + height)).setValue(CAP, cap);
    }

    @Override public BlockState updateShape(BlockState state, Direction side, BlockState neighbour,
                                                          LevelAccessor world, BlockPos pos, BlockPos neighbourPos) {
        return side == Direction.UP ? state.setValue(CAP, !(neighbour.getBlock() instanceof SpiralStairBlock)) : state;
    }

    @Override public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override public BlockState mirror(BlockState state, Mirror mirror) {
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
    }

    @Override public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return Shapes.COLLISION[index(state)];
    }

    @Override public VoxelShape getOcclusionShape(BlockState state, BlockGetter world, BlockPos pos) {
        return Shapes.COLLISION[index(state)];
    }

    @Override public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return Shapes.OUTLINE[index(state)];
    }

    @Override public VoxelShape getInteractionShape(BlockState state, BlockGetter world, BlockPos pos) {
        return Shapes.OUTLINE[index(state)];
    }

    private static int index(BlockState state) {
        return state.getValue(FACING).get2DDataValue() + (state.getValue(CAP) ? 4 : 0);
    }

    // ERYDON's interaction grid includes the visible sides of each tread.
    // Collision uses the same separate walkable plates and rounded shaft
    // as the stone stair. All finishes share the eight pairs of shapes.
    private static final class Shapes {
        private static final VoxelShape[] COLLISION = new VoxelShape[8], OUTLINE = new VoxelShape[8];
        private record Parts(double[][] collision, double[][] top, double[][] flight, double[][] capped) {}
        static {
            String path = "/assets/oikos/spiral/shapes.json.gz";
            try (var stream = Shapes.class.getResourceAsStream(path)) {
                if (stream == null) throw new IOException("Missing " + path);
                try (var reader = new InputStreamReader(new GZIPInputStream(stream), StandardCharsets.UTF_8)) {
                    var parts = new Gson().fromJson(reader, Parts.class);
                    var capped = Arrays.copyOf(parts.collision, parts.collision.length + parts.top.length);
                    System.arraycopy(parts.top, 0, capped, parts.collision.length, parts.top.length);
                    for (var facing : Direction.Plane.HORIZONTAL) {
                        int i = facing.get2DDataValue();
                        // The unrotated ERYDON model is the west-facing state.
                        var front = facing.getCounterClockWise();
                        COLLISION[i] = JoineryLayout.grid(parts.collision, front);
                        COLLISION[i+4] = JoineryLayout.grid(capped, front);
                        OUTLINE[i] = JoineryLayout.grid(parts.flight, front);
                        OUTLINE[i+4] = JoineryLayout.grid(parts.capped, front);
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }
}
