package com.oliver.oikos.mixin.cabinet;

import com.oliver.oikos.SinkMigration;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(NbtUtils.class)
abstract class SinkStructureMixin {
    @ModifyVariable(method = "readBlockState", at = @At("HEAD"), argsOnly = true)
    private static CompoundTag oikos$readOldSinks(CompoundTag tag) {
        return SinkMigration.upgrade(tag);
    }
}
