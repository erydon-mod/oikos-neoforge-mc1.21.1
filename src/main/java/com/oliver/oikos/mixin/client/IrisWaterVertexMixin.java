package com.oliver.oikos.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.oliver.oikos.client.BasinWater;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.vertices.sodium.terrain.XHFPTerrainVertex", remap = false)
abstract class IrisWaterVertexMixin {
    @ModifyExpressionValue(method = "write", at = @At(value = "INVOKE",
            target = "Lnet/irisshaders/iris/vertices/sodium/terrain/XHFPTerrainVertex;"
                    + "packBlockId(Lnet/irisshaders/iris/vertices/sodium/terrain/BlockContextHolder;)I"))
    private int oikos$blockId(int original) {
        int water = BasinWater.materialForQuad();
        // Iris reserves the low bit for the fluid flag.
        return water == -1 ? original : ((water + 1) << 1) | 1;
    }
}
