package com.oliver.oikos.mixin.client;

import com.oliver.oikos.client.PictureLightShader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.uniforms.CommonUniforms", remap = false)
abstract class PictureLightUniformMixin {
    @Inject(method = "addNonDynamicUniforms", at = @At("TAIL"), require = 0, remap = false)
    private static void oikos$pictureLights(@Coerce Object uniforms, @Coerce Object idMap,
                                           @Coerce Object directives, @Coerce Object notifier, CallbackInfo ci) {
        PictureLightShader.addUniforms(uniforms);
    }
}
