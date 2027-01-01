package com.oliver.oikos;

import com.oliver.oikos.options.Options;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.InteractionHand;

/** Let matching pieces build, and reserve tools in either hand before Minecraft tries the main hand. */
final class PrimaryUse {
    private PrimaryUse() {}

    static boolean reserved(ItemStack hand) {
        return hand.is(Items.DEBUG_STICK) || hand.getItem() instanceof BucketItem;
    }

    static boolean available(BlockState state, boolean sneaking, ItemStack main, ItemStack off) {
        if (reserved(off) || !Options.primary(state, main)) return false;
        if (sneaking && (main.getItem() instanceof BlockItem || off.getItem() instanceof BlockItem)) return false;
        return !main.isEmpty() || off.isEmpty() || !off.is(state.getBlock().asItem());
    }

    static boolean available(BlockState state, Player player, InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND && available(state, player.isShiftKeyDown(),
                player.getMainHandItem(), player.getOffhandItem());
    }
}
