package com.oliver.oikos.mixin.cabinet;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.oliver.oikos.SinkProjection;
import com.oliver.oikos.SpiralStairBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Lithium 0.15.4 bypasses the vanilla iterator. Allow the same two-axis lookup. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.lithium.common.entity.movement.ChunkAwareBlockCollisionSweeper", remap = false)
abstract class SpiralStairCollisionSweeperMixin {
    @ModifyReturnValue(method = "canInteractWithBlock", at = @At("RETURN"), remap = false)
    private static boolean oikos$reachTimberStair(boolean accepted, BlockState state, int outsideAxes) {
        return accepted || outsideAxes == 2
                && (state.getBlock() instanceof SpiralStairBlock || SinkProjection.diagonal(state));
    }
}
