package com.oliver.oikos.mixin.cabinet;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.serialization.Codec;
import com.oliver.oikos.SinkMigration;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockState.class)
abstract class SinkPaletteMixin {
    @ModifyExpressionValue(method = "<clinit>", at = @At(value = "INVOKE",
            target = "Lcom/mojang/serialization/Codec;stable()Lcom/mojang/serialization/Codec;", remap = false))
    private static Codec<BlockState> oikos$readOldSinks(Codec<BlockState> codec) {
        return SinkMigration.wrap(codec);
    }
}
