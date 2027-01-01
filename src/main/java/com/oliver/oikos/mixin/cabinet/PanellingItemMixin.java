package com.oliver.oikos.mixin.cabinet;

import com.oliver.oikos.PanellingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
abstract class PanellingItemMixin {
    // Panelling already applied the copied layout on fresh placement. Vanilla
    // would apply it again after a click and undo face additions or thickening.
    @Inject(method = "updateBlockStateFromTag", at = @At("HEAD"), cancellable = true)
    private void oikos$keepPanelEdit(BlockPos pos, Level world, ItemStack stack, BlockState state,
                                     CallbackInfoReturnable<BlockState> result) {
        if (state.getBlock() instanceof PanellingBlock) result.setReturnValue(state);
    }
}
