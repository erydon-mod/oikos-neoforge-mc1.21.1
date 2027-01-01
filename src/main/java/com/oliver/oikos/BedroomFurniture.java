package com.oliver.oikos;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;

import static net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;

/** Registry and material keys shared by both woods and their item models. */
public interface BedroomFurniture {
    String wood();
    String style();
    String path();

    /** The same two local checks drive the mesh and the collision shape.
     * Joins work across chunk borders and on pastes which skip neighbour updates. */
    enum Run {
        SINGLE("single"), LEFT("left"), MIDDLE("middle"), RIGHT("right");

        public final String mesh;

        Run(String mesh) { this.mesh = mesh; }

        int min(int width) { return this == RIGHT || this == MIDDLE ? -32 : -width; }
        int max(int width) { return this == LEFT || this == MIDDLE ? 32 : width; }
    }

    static Run run(BlockGetter world, BlockPos pos, BlockState state) {
        if (world == null || pos == null || state == null) return Run.SINGLE;
        var facing = state.getValue(FACING);
        var front = state.getBlock() instanceof FourPosterBedBlock ? facing.getOpposite() : facing;
        var left = front.getClockWise();
        boolean before = matches(state, world.getBlockState(pos.relative(left)));
        boolean after = matches(state, world.getBlockState(pos.relative(left.getOpposite())));
        if (before) return after ? Run.MIDDLE : Run.RIGHT;
        return after ? Run.LEFT : Run.SINGLE;
    }

    static boolean matches(BlockState state, BlockState other) {
        return other.is(state.getBlock()) && state.getValue(FACING) == other.getValue(FACING)
                && (!(state.getBlock() instanceof FourPosterBedBlock)
                || state.getValue(FourPosterBedBlock.PART) == other.getValue(FourPosterBedBlock.PART)
                && state.getValue(FourPosterBedBlock.SECTION).equals(other.getValue(FourPosterBedBlock.SECTION)));
    }

    static BlockState placeTable(BlockState state, BlockPlaceContext context) {
        Direction side = context.getClickedFace();
        if (!context.replacingClickedOnBlock() && side.getAxis().isHorizontal()) {
            var clicked = context.getLevel().getBlockState(context.getClickedPos().relative(side.getOpposite()));
            if (clicked.is(state.getBlock()) && clicked.getValue(FACING).getAxis() != side.getAxis()) return clicked;
        }
        return state.setValue(FACING, context.getHorizontalDirection().getOpposite());
    }
}
