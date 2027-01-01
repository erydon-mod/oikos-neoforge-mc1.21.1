package com.oliver.oikos;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/** One item per suspended cell. Adding a section moves the light body to the new bottom. */
public class CeilingLightBlock extends PictureLightBlock {
    public enum Part implements StringRepresentable {
        SINGLE, TOP, ROD, BOTTOM;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
    private static final ThreadLocal<Boolean> SYNCING = ThreadLocal.withInitial(() -> false);

    public CeilingLightBlock(Properties settings, LightFixture fixture) {
        super(settings, fixture);
        if (!fixture.pendant()) throw new IllegalArgumentException("Only pendants can be extended");
        registerDefaultState(defaultBlockState().setValue(PART, Part.SINGLE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(PART);
    }

    BlockState join(BlockState state, BlockState above, BlockState below) {
        if (above.is(this)) return state.setValue(PART, below.is(this) ? Part.ROD : Part.BOTTOM);
        return state.setValue(PART, below.is(this) ? Part.TOP : Part.SINGLE);
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = super.getStateForPlacement(context);
        if (state == null) return null;
        var pos = context.getClickedPos();
        var world = context.getLevel();
        var above = world.getBlockState(pos.above());
        return join(above.is(this) ? above : state, above, world.getBlockState(pos.below()));
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader world, BlockPos pos) {
        if (!world.getBlockState(pos.above()).is(this) && !super.canSurvive(state, world, pos)) return false;
        // A wide bowl or wheel can also cross diagonally.
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (dx == 0 && dz == 0 || !projects(state, -dx, -dz)) continue;
            var next = pos.offset(dx, 0, dz);
            var other = world.getBlockState(next);
            if (other.isAir()) continue;
            if (Shapes.joinIsNotEmpty(state.getShape(world, pos),
                    other.getShape(world, next).move(dx, 0, dz), BooleanOp.AND)) return false;
        }
        return true;
    }

    @Override
    public BlockState updateShape(BlockState state, Direction side, BlockState neighbour,
                                                LevelAccessor world, BlockPos pos, BlockPos neighbourPos) {
        if (side.getAxis().isHorizontal()) return state;
        if (side == Direction.UP && !neighbour.is(this) && !supports(neighbour, world, neighbourPos, Direction.DOWN)) {
            return Blocks.AIR.defaultBlockState();
        }
        return join(state, side == Direction.UP ? neighbour : world.getBlockState(pos.above()),
                side == Direction.DOWN ? neighbour : world.getBlockState(pos.below()));
    }

    @Override
    public void onPlace(BlockState state, Level world, BlockPos pos, BlockState oldState, boolean notify) {
        if (world.isClientSide || !oldState.is(this) || SYNCING.get()) return;
        if (state.getValue(FACING) == oldState.getValue(FACING) && state.getValue(LIT) == oldState.getValue(LIT)
                && large(state) == large(oldState)) return;
        // Right-click switching and forced debug-stick changes share the same update path.
        // Walk once in each direction, avoiding recursion on very long chains.
        SYNCING.set(true);
        try {
            for (var direction : Direction.Plane.VERTICAL) {
                var cursor = pos.mutable();
                while (true) {
                    cursor.move(direction);
                    var current = world.getBlockState(cursor);
                    if (!current.is(this)) break;
                    var updated = current.setValue(FACING, state.getValue(FACING)).setValue(LIT, state.getValue(LIT)).setValue(SIZE, state.getValue(SIZE));
                    if (updated != current) world.setBlock(cursor, updated, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        } finally {
            SYNCING.remove();
        }
    }
}
