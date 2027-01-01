package com.oliver.oikos.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.oliver.oikos.HingeMotion;
import net.minecraft.client.PrioritizeChunkUpdates;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Vanilla's default NONE otherwise ignores the immediate redraw flag. */
@Mixin(LevelRenderer.class)
abstract class WorldRendererDoorMixin {
    // Only the second mode check, for sections already scheduled to rebuild.
    // Replacement terrain renderers such as Sodium can omit this vanilla path.
    @ModifyExpressionValue(method = "compileSections", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/OptionInstance;get()Ljava/lang/Object;", ordinal = 1))
    private Object oikos$prioritiseDoorSection(Object mode, @Local SectionPos section) {
        return mode == PrioritizeChunkUpdates.NONE && HingeMotion.needsRedraw(section)
                ? PrioritizeChunkUpdates.PLAYER_AFFECTED : mode;
    }
}
