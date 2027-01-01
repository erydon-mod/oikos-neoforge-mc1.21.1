package com.oliver.oikos.mixin.cabinet;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.oliver.oikos.SinkProjection;
import com.oliver.oikos.SpiralStairBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.BlockCollisions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Vanilla ordinarily skips a diagonal neighbour unless it is a moving piston.
 * Chain with ERYDON's own exception for its overhanging stonework. */
@Mixin(BlockCollisions.class)
abstract class SpiralStairCollisionIteratorMixin {
    @WrapOperation(method = "computeNext", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;is(Lnet/minecraft/world/level/block/Block;)Z"))
    private boolean oikos$reachTimberStair(BlockState state, Block tested, Operation<Boolean> original) {
        return original.call(state, tested) || tested == Blocks.MOVING_PISTON
                && (state.getBlock() instanceof SpiralStairBlock || SinkProjection.diagonal(state));
    }
}
