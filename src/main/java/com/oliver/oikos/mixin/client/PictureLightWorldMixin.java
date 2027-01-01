package com.oliver.oikos.mixin.client;

import com.oliver.oikos.client.PictureLighting;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class PictureLightWorldMixin {
    @Inject(method = "setBlocksDirty", at = @At("HEAD"))
    private void oikos$pictureLightChanged(BlockPos pos, BlockState before, BlockState after, CallbackInfo ci) {
        PictureLighting.changed((ClientLevel) (Object) this, pos, before, after);
    }
}
