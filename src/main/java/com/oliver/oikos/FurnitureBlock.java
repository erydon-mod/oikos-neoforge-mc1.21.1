package com.oliver.oikos;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;

/** Each design and finish has its own registered singleton. Its state codec
 * still serializes the published block ID and the complete property map. */
abstract class FurnitureBlock extends HorizontalDirectionalBlock {
    protected FurnitureBlock(Properties settings) {
        super(settings);
    }

    @Override
    protected final MapCodec<? extends FurnitureBlock> codec() {
        return MapCodec.unit(this);
    }
}
