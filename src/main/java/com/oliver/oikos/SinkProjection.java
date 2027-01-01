package com.oliver.oikos;

import net.minecraft.world.level.block.state.BlockState;

/** Which neighbouring cells can contain part of a single-block sink. */
public final class SinkProjection {
    private SinkProjection() {}

    public static boolean sink(BlockState state) {
        return state.getBlock() instanceof BathroomBlock fixture && fixture.fixture() == BathroomBlock.Fixture.SINK;
    }

    public static boolean sideways(BlockState state) {
        return sink(state) && (state.getValue(BathroomBlock.LARGE) || BathroomBlock.offsetUnits(state) != 0);
    }

    public static boolean above(BlockState state) {
        return sink(state) && state.getValue(BathroomBlock.PEDESTAL);
    }

    public static boolean diagonal(BlockState state) {
        // The ceramic rim ends at one block. Only a shifted tap reaches two axes away.
        return above(state) && BathroomBlock.offsetUnits(state) != 0;
    }
}
