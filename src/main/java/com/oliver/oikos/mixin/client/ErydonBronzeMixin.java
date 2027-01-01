package com.oliver.oikos.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.oliver.oikos.client.BronzeMaterials;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/**
 * Ask ERYDON's material classifier for its metal and gloss profiles. Only the classifier
 * sees these names. Its lookup builder still reads the actual Oikos sprite,
 * bounds, colour and specular coverage. No whole-block shader ID is assigned.
 */
@Pseudo
@Mixin(targets = "com.oliver.erydon.client.pom.MetallicLookupTexture", remap = false)
abstract class ErydonBronzeMixin {
    @ModifyArgs(method = "rebuildAfterBlockAtlasUpload", require = 0, remap = false,
            at = @At(value = "INVOKE", target = "Lcom/oliver/erydon/client/MetallicMaterials;"
                    + "classify(Ljava/lang/String;Ljava/lang/String;)Lcom/oliver/erydon/client/MetallicMaterials$Candidate;"))
    private static void oikos$bronze(Args args) {
        String profile = BronzeMaterials.classification(args.get(0), args.get(1));
        if (profile == null) return;
        args.set(0, "erydon");
        args.set(1, profile);
    }

    @ModifyExpressionValue(method = "readSprite", require = 0, remap = false,
            at = @At(value = "INVOKE", target = "Lcom/oliver/erydon/client/MetallicMaterials;coverage([I[IZ)[B"))
    private static byte[] oikos$bookGilt(byte[] coverage, @Local(argsOnly = true) TextureAtlasSprite sprite) {
        var id = sprite.contents().name();
        return BronzeMaterials.adjustBookGilt(id.getNamespace(), id.getPath(), coverage);
    }
}
