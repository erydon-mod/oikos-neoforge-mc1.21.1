package com.oliver.oikos.mixin.client;

import com.oliver.oikos.client.BasinWater;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings", remap = false)
abstract class IrisWaterIdsMixin {
    @Inject(method = "setBlockStateIds", at = @At("RETURN"))
    private void oikos$waterIds(Object2IntMap<BlockState> ids, CallbackInfo ci) {
        BasinWater.updateMaterial(ids);
    }
}
