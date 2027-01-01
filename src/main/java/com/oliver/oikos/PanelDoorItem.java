package com.oliver.oikos;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.jetbrains.annotations.Nullable;

/** ERYDON intentionally makes the empty middle sections of an arch replaceable.
 * A panel door clicked against that face belongs in the adjacent row instead. */
final class PanelDoorItem extends BlockItem {
    PanelDoorItem(Block block, Properties settings) {
        super(block, settings);
    }

    @Override @Nullable public BlockPlaceContext updatePlacementContext(BlockPlaceContext context) {
        var world = context.getLevel();
        var hit = context.getClickedPos();
        if (!world.isInWorldBounds(hit) || !world.hasChunkAt(hit)) return null;
        var support = world.getBlockState(hit);
        if (!ArchDoorFit.isArch(support)) return context;
        var side = context.getClickedFace();
        if (!context.replacingClickedOnBlock() || !ArchDoorFit.aligned(support, side)) return null;
        var outside = hit.relative(side);
        var player = context.getPlayer();
        if (!world.isInWorldBounds(outside) || !world.hasChunkAt(outside)
                || !world.getWorldBorder().isWithinBounds(outside)
                || player != null && !world.mayInteract(player, outside)
                || ArchDoorFit.isArch(world.getBlockState(outside))) return null;
        var placement = BlockPlaceContext.at(context, outside, side);
        return placement.replacingClickedOnBlock() ? placement : null;
    }
}
