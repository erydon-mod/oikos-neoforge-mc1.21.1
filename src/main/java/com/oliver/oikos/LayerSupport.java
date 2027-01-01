package com.oliver.oikos;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Foreign blocks can declare independent property instances for the same saved values. */
final class LayerSupport {
    private LayerSupport() {}

    /** Zero means the block does not expose the eight-step layer contract. */
    static int depth(BlockState state) {
        if (state.hasProperty(BlockStateProperties.LAYERS)) return state.getValue(BlockStateProperties.LAYERS);
        var field = state.getBlock().getStateDefinition().getProperty("layers");
        if (!(field instanceof IntegerProperty layers)) return 0;
        var range = layers.getPossibleValues();
        return range.size() == 8 && range.contains(1) && range.contains(8) ? state.getValue(layers) : 0;
    }

    /** Null distinguishes a missing top flag from a bottom layer. */
    static Boolean top(BlockState state) {
        var field = state.getBlock().getStateDefinition().getProperty("top");
        return field instanceof BooleanProperty top ? state.getValue(top) : null;
    }
}
