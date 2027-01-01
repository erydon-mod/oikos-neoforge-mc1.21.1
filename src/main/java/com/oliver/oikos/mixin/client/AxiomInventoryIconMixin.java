package com.oliver.oikos.mixin.client;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps Axiom's Oikos palette icons on the same item-rendering path used by
 * the Creative inventory and item viewers. Axiom still owns and bounds its
 * icon cache; this only changes which renderer supplies a newly cached icon.
 */
@Pseudo
@Mixin(targets = "com.moulberry.axiom.render.BlockRenderCache", remap = false)
abstract class AxiomInventoryIconMixin {
    @Inject(
            method = "shouldRenderAsItem",
            at = @At("HEAD"),
            cancellable = true,
            remap = false,
            require = 0
    )
    private static void oikos$useInventoryIcon(
            BlockState state,
            ItemStack stack,
            CallbackInfoReturnable<Boolean> callbackInfo
    ) {
        if (stack.isEmpty()) {
            return;
        }

        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (itemId != null && "oikos".equals(itemId.getNamespace())) {
            callbackInfo.setReturnValue(true);
        }
    }
}
