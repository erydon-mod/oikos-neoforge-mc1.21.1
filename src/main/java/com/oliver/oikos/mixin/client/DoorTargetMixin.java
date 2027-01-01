package com.oliver.oikos.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.oliver.oikos.client.DoorTargeting;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameRenderer.class)
abstract class DoorTargetMixin {
    // Supplement only the crosshair's block pick, before the normal entity comparison.
    @WrapOperation(method = "pick(Lnet/minecraft/world/entity/Entity;DDF)Lnet/minecraft/world/phys/HitResult;",
            at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;pick(DFZ)Lnet/minecraft/world/phys/HitResult;"))
    private HitResult oikos$pickLeaf(Entity camera, double reach, float tickDelta, boolean fluids,
                                     Operation<HitResult> original) {
        var hit = original.call(camera, reach, tickDelta, fluids);
        return hit instanceof BlockHitResult block
                ? DoorTargeting.pick(camera.level(), camera.getEyePosition(tickDelta), block, camera, reach) : hit;
    }
}
