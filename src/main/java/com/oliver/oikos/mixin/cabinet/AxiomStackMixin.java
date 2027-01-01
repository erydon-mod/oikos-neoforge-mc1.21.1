package com.oliver.oikos.mixin.cabinet;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.oliver.oikos.SynapheiaColumns;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Axiom's Stack tool writes directly to sections without invoking block callbacks. */
@Pseudo
@Mixin(targets = "com.moulberry.axiom.packets.AxiomServerboundSetBuffer$SetBlockBufferChunkProcessHandler",
        remap = false)
abstract class AxiomStackMixin {
    @WrapOperation(method = "processChunk", require = 0, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState oikos$record(LevelChunkSection section, int x, int y, int z, BlockState state, boolean lock,
                                     Operation<BlockState> original, @Local(argsOnly = true) LevelChunk chunk,
                                     @Share("columns") LocalRef<SynapheiaColumns> edits) {
        var old = original.call(section, x, y, z, state, lock);
        if (old != state && (SynapheiaColumns.tracked(old) || SynapheiaColumns.tracked(state)
                || SynapheiaColumns.supportsRailing(chunk, section, x, y, z))) {
            if (edits.get() == null) edits.set(new SynapheiaColumns(chunk.getMinBuildHeight(), chunk.getHeight()));
            edits.get().mark(chunk, section, x, y, z, old, state);
        }
        return old;
    }

    @Inject(method = "processChunk", at = @At("RETURN"), require = 0)
    private void oikos$regroup(CallbackInfo ci, @Local(argsOnly = true) LevelChunk chunk,
                               @Share("columns") LocalRef<SynapheiaColumns> edits) {
        if (edits.get() != null) edits.get().finish(chunk);
    }
}
