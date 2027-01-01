package com.oliver.oikos.mixin.client;

import com.llamalad7.mixinextras.sugar.Local;
import com.oliver.oikos.client.DoorTargeting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(MultiPlayerGameMode.class)
abstract class DoorInteractionMixin {
    @ModifyVariable(method = "useItemOn", at = @At("HEAD"), argsOnly = true)
    private BlockHitResult oikos$useLeaf(BlockHitResult hit, @Local(argsOnly = true) LocalPlayer player) {
        return DoorTargeting.interactionHit(player.level(), hit);
    }
}
