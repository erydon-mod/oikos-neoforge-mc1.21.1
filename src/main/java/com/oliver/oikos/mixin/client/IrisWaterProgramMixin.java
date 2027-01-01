package com.oliver.oikos.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.oliver.oikos.client.BasinWater;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Optional;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.shaderpack.programs.ProgramSource", remap = false)
abstract class IrisWaterProgramMixin {
    @Shadow public abstract String getName();

    @ModifyReturnValue(method = "getFragmentSource", at = @At("RETURN"))
    private Optional<String> oikos$water(Optional<String> source) {
        return source.map(text -> BasinWater.fragment(getName(), text));
    }
}
