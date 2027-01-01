package com.oliver.oikos.mixin.cabinet;

import com.oliver.oikos.ArchDoorEvents;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
abstract class ServerWorldDoorMixin {
    // Includes forced joinery reflows that suppress ordinary neighbour notifications.
    @Inject(method = "onBlockStateChange", at = @At("HEAD"))
    private void oikos$archChanged(BlockPos pos, BlockState before, BlockState after, CallbackInfo ci) {
        ArchDoorEvents.changed((ServerLevel) (Object) this, pos, before, after);
    }
}
