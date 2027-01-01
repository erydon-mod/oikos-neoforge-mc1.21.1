package com.oliver.oikos.mixin.client;

import com.oliver.oikos.client.SofaNormals;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.vertices.sodium.terrain.XHFPTerrainVertex", remap = false)
abstract class IrisSofaNormalsMixin {
    // In Iris 1.8.8+mc1.21.1 the ninth integer write is the normal/tangent word.
    @ModifyArg(method = "write", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/system/MemoryUtil;memPutInt(JI)V", ordinal = 8), index = 1)
    private int oikos$fabricNormal(int face) {
        return SofaNormals.encodeNext(face);
    }
}
