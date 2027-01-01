package com.oliver.oikos;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.function.BiPredicate;

/** Like a vanilla BedItem, suppress neighbour updates until the whole structure exists. */
public final class BedroomItem extends BlockItem {
    private static final int STAGE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_IMMEDIATE;

    public BedroomItem(Block block, Item.Properties settings) {
        super(block, settings);
    }

    static boolean canExtend(BlockPlaceContext context, BlockPos pos, BlockState state) {
        var world = context.getLevel();
        var player = context.getPlayer();
        return world.isInWorldBounds(pos) && world.getWorldBorder().isWithinBounds(pos)
                && (player == null || world.mayInteract(player, pos))
                && BlockPlaceContext.at(context, pos, context.getClickedFace()).replacingClickedOnBlock()
                && world.isUnobstructed(state, pos, player == null ? CollisionContext.empty() : CollisionContext.of(player));
    }

    // A click on a post or the tester widens the bed at mattress level.
    @Override
    @Nullable
    public BlockPlaceContext updatePlacementContext(BlockPlaceContext context) {
        var side = context.getClickedFace();
        if (context.replacingClickedOnBlock() || !side.getAxis().isHorizontal()) return context;
        var target = context.getClickedPos();
        var hit = context.getLevel().getBlockState(target.relative(side.getOpposite()));
        if (!hit.is(getBlock()) || hit.getValue(FourPosterBedBlock.FACING).getAxis() == side.getAxis()) return context;
        int level = hit.getValue(FourPosterBedBlock.SECTION);
        if (level == 0) return context;
        var adjusted = BlockPlaceContext.at(context, target.below(level), side);
        return adjusted.replacingClickedOnBlock() ? adjusted : null;
    }

    @Override
    protected boolean placeBlock(BlockPlaceContext context, BlockState state) {
        return assemble(context.getLevel(), context.getClickedPos(), state);
    }

    static boolean assemble(LevelAccessor world, BlockPos pos, BlockState state) {
        var before = new LinkedHashMap<BlockPos, BlockState>();
        BiPredicate<BlockPos, BlockState> write = (at, piece) -> {
            var old = world.getBlockState(at);
            if (!world.setBlock(at, piece, STAGE)) return false;
            before.put(at, old);
            return true;
        };
        if (!write.test(pos, state)) return false;
        if (!FourPosterBedBlock.extensions(pos, state, write)) {
            before.forEach((at, old) -> world.setBlock(at, old, STAGE));
            return false;
        }
        // A replaced plant can notify the cell above it. By this point every
        // post and rail has a valid partner, and each matching bed can join.
        before.forEach((at, old) -> {
            world.blockUpdated(at, old.getBlock());
            old.updateIndirectNeighbourShapes(world, at, Block.UPDATE_CLIENTS);
            world.getBlockState(at).updateNeighbourShapes(world, at, Block.UPDATE_CLIENTS);
        });
        return true;
    }
}
