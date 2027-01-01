package com.oliver.oikos.mixin.client;

import com.llamalad7.mixinextras.sugar.Local;
import com.oliver.oikos.client.MirrorShader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Inspect the final shader pair after all ProgramSet adapters, including ERYDON. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.shaderpack.programs.ProgramSource", remap = false)
abstract class MirrorProgramMixin {
    private static final String OIKOS_PROGRAM = "<init>(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;"
            + "Ljava/lang/String;Ljava/lang/String;Lnet/irisshaders/iris/shaderpack/programs/ProgramSet;"
            + "Lnet/irisshaders/iris/shaderpack/properties/ShaderProperties;Lnet/irisshaders/iris/gl/blending/BlendModeOverride;)V";

    @ModifyVariable(method = OIKOS_PROGRAM,
            at = @At(value = "INVOKE", target = "Ljava/lang/Object;<init>()V", shift = At.Shift.AFTER),
            argsOnly = true, ordinal = 1, require = 0, remap = false)
    private String oikos$mirror(String vertex, @Local(argsOnly = true, ordinal = 0) String name,
                                @Local(argsOnly = true, ordinal = 5) String fragment) {
        return MirrorShader.adaptVertex(name, vertex, fragment);
    }

    @ModifyVariable(method = OIKOS_PROGRAM,
            at = @At(value = "INVOKE", target = "Ljava/lang/Object;<init>()V", shift = At.Shift.AFTER),
            argsOnly = true, ordinal = 5, require = 0, remap = false)
    private String oikos$mirrorFragment(String fragment, @Local(argsOnly = true, ordinal = 0) String name) {
        return MirrorShader.adaptFragment(name, fragment);
    }
}
