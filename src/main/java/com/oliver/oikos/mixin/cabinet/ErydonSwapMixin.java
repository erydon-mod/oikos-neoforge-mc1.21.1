package com.oliver.oikos.mixin.cabinet;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.LinkedHashMap;
import java.util.Map;

/** Feed the timber prefix families into ERYDON before it indexes available forms.
 * Its existing selection, permissions, property copy and undo machinery stays in charge. */
@Pseudo
@Mixin(targets = "com.oliver.erydon.command.ErydonSwapFamilyDatabase", remap = false)
abstract class ErydonSwapMixin {
    @Shadow private static void registerPrefix(Map<String, Object> families, String name) {
        throw new AssertionError();
    }

    @Shadow private static void registerMaterialGroup(Map<String, Object> families, String name) {
        throw new AssertionError();
    }

    @Inject(method = "buildFamilies", at = @At("RETURN"), cancellable = true)
    private static void oikos$timbers(CallbackInfoReturnable<Map<String, Object>> result) {
        var families = new LinkedHashMap<>(result.getReturnValue());
        registerPrefix(families, "oak");
        registerPrefix(families, "walnut");
        registerPrefix(families, "ebony");
        registerMaterialGroup(families, "oak");
        registerMaterialGroup(families, "walnut");
        registerMaterialGroup(families, "ebony");
        result.setReturnValue(Map.copyOf(families));
    }

    @Inject(method = "isSupportedNamespace", at = @At("HEAD"), cancellable = true)
    private static void oikos$blocks(String namespace, CallbackInfoReturnable<Boolean> result) {
        if ("oikos".equals(namespace)) result.setReturnValue(true);
    }
}
