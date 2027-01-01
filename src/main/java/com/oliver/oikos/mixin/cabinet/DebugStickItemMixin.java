package com.oliver.oikos.mixin.cabinet;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.oliver.oikos.BathroomBlock;
import com.oliver.oikos.CabinetBlock;
import com.oliver.oikos.DebugStickProperties;
import com.oliver.oikos.Oikos;
import com.oliver.oikos.PictureLightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DebugStickItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

import java.util.Collection;

/** Keep vanilla property selection, permissions, and forward/reverse cycling. */
@Mixin(DebugStickItem.class)
abstract class DebugStickItemMixin {
    private static final String USE = "handleInteraction";

    // Filter the stored result so ERYDON can still redirect the state manager calls.
    @ModifyVariable(method = USE, at = @At(value = "STORE", ordinal = 0), ordinal = 0)
    private Collection<Property<?>> oikos$controls(Collection<Property<?>> properties, Player player,
                                                   BlockState state, LevelAccessor world, BlockPos pos) {
        return DebugStickProperties.visible(properties, state, world, pos);
    }

    // A stick remembers a property per block ID, even across different stack
    // positions. Re-select instead of applying an edit to an unrelated field.
    @ModifyVariable(method = USE, at = @At(value = "STORE", ordinal = 0), ordinal = 0)
    private Property<?> oikos$remembered(Property<?> selected, @Local(ordinal = 0) Collection<Property<?>> controls,
                                         @Local(argsOnly = true) BlockState state,
                                         @Local(argsOnly = true) LocalBooleanRef update) {
        if (selected != null && !controls.contains(selected)
                && Oikos.MOD_ID.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace())) {
            update.set(false);
            return null;
        }
        return selected;
    }

    // Keep vanilla cycling (including sneaking) and permissions. Intercept
    // its one write before the clicked cell can get out of step with the rest.
    @WrapOperation(method = USE, at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/LevelAccessor;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
    private boolean oikos$cluster(LevelAccessor access, BlockPos pos, BlockState next, int flags,
                                   Operation<Boolean> original, @Local(argsOnly = true) Player player,
                                   @Local(argsOnly = true) BlockState state) {
        if (state.getBlock() instanceof PictureLightBlock light && light.fixture().deskLamp()
                && state.getValue(PictureLightBlock.FACING) != next.getValue(PictureLightBlock.FACING)) {
            return original.call(access, pos, DebugStickProperties.turnDeskLamp(state, player.isSecondaryUseActive()), flags);
        }
        // Never fall through to a forced write on one half of a stale or unverified fixture.
        if (state.getBlock() instanceof BathroomBlock && (!(player instanceof ServerPlayer)
                || !(access instanceof Level) || access.getBlockState(pos) != state)) return false;
        if (player instanceof ServerPlayer server && access instanceof Level world) {
            Boolean handled = DebugStickProperties.editCluster(server, world, pos, next);
            if (handled != null) return handled;
        }
        return original.call(access, pos, next, flags);
    }

    // Both the select and update messages include a property name and a value.
    // At this point the world contains the selected block's final state. Send
    // a nested translation so each player gets the name in their own language.
    @ModifyArgs(method = USE,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/network/chat/Component;translatable(Ljava/lang/String;[Ljava/lang/Object;)Lnet/minecraft/network/chat/MutableComponent;"))
    private void oikos$displayName(Args args, Player player, BlockState original, LevelAccessor world,
                                   BlockPos pos, boolean update, ItemStack stack) {
        if (!Oikos.MOD_ID.equals(BuiltInRegistries.BLOCK.getKey(original.getBlock()).getNamespace())) return;
        Object[] values = args.get(1);
        if (values.length != 2) return;
        var current = world.getBlockState(pos);
        if (!current.is(original.getBlock())) return;
        if (current.hasProperty(PictureLightBlock.DIAGONAL) && PictureLightBlock.FACING.getName().equals(values[0])) {
            values[1] = DebugStickProperties.deskHeading(current);
        } else if (original.getBlock() instanceof CabinetBlock && CabinetBlock.DISPLAY.getName().equals(values[0])) {
            values[1] = Component.translatable("oikos.display." + CabinetBlock.displayId(current));
        } else if (update) {
            // A wide assembly flips instead of turning sideways. A refused edit
            // leaves the previous value in place. Report the actual server state.
            var property = current.getBlock().getStateDefinition().getProperty(values[0].toString());
            if (property != null) values[1] = oikos$value(current, property);
        }
    }

    private static <T extends Comparable<T>> String oikos$value(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }
}
