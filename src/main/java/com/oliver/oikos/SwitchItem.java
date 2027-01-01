package com.oliver.oikos;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.Item.TooltipContext;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.ChatFormatting;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class SwitchItem extends BlockItem {
    public SwitchItem(SwitchBlock block, Properties settings) {
        super(block, settings.stacksTo(1));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer server) {
            int slot = hand == InteractionHand.OFF_HAND ? 40 : SwitchRack.handSlot(server);
            SwitchNetwork.open(server, slot, null);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), world.isClientSide);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        var pos = context.getClickedPos();
        var state = context.getLevel().getBlockState(pos);
        var stack = context.getItemInHand();
        if (stack.getCount() != 1 || stack.has(net.minecraft.core.component.DataComponents.BLOCK_STATE)) return InteractionResult.FAIL;
        var data = SwitchData.read(stack);
        if (data != null) {
            // Sneaking with a configured switch bypasses Block.onUse.
            if (player != null && player.isShiftKeyDown() && state.getBlock() instanceof SwitchBlock) {
                return addToPlate(context, player, state, data);
            }
            var target = new net.minecraft.world.item.context.BlockPlaceContext(context).getClickedPos();
            if (!data.dimension().equals(context.getLevel().dimension().location())
                    || !SwitchNetwork.near(target, data.lights())) {
                if (context.getLevel().isClientSide && player != null)
                    player.displayClientMessage(Component.translatable("oikos.switch.mount_distance"), true);
                return InteractionResult.FAIL;
            }
            return super.useOn(context);
        }
        return player == null ? InteractionResult.PASS : use(context.getLevel(), player, context.getHand()).getResult();
    }

    private InteractionResult addToPlate(UseOnContext context, Player player, BlockState state, SwitchData data) {
        var world = context.getLevel();
        var pos = context.getClickedPos();
        if (player.isSpectator() || !player.mayBuild() || !world.mayInteract(player, pos))
            return InteractionResult.FAIL;
        int key = state.getValue(SwitchBlock.COUNT);
        String reason = !state.is(getBlock()) ? "match_style" : key == SwitchLayout.MAX ? "plate_full"
                : !data.dimension().equals(world.dimension().location()) || !SwitchNetwork.near(pos, data.lights())
                ? "mount_distance" : null;
        if (reason != null) {
            if (world.isClientSide) player.displayClientMessage(Component.translatable("oikos.switch." + reason), true);
            return InteractionResult.FAIL;
        }
        if (world.isClientSide) return InteractionResult.SUCCESS;
        if (!(world.getBlockEntity(pos) instanceof SwitchBlockEntity plate)) return InteractionResult.FAIL;
        var next = state.setValue(SwitchBlock.COUNT, key + 1);
        if (!world.setBlock(pos, next, Block.UPDATE_CLIENTS)) return InteractionResult.FAIL;
        plate.setData(key, data);
        if (!player.isCreative()) context.getItemInHand().shrink(1);
        world.playSound(null, pos, SoundEvents.METAL_PLACE, SoundSource.BLOCKS, .65f, 1.1f);
        return InteractionResult.CONSUME;
    }

    // Copy only the validated switch data. Ignore any attached generic BlockEntityTag.
    @Override
    protected boolean updateCustomBlockEntityTag(BlockPos pos, Level world, @Nullable Player player, ItemStack stack,
                                    BlockState state) {
        if (!world.isClientSide && world.getBlockEntity(pos) instanceof SwitchBlockEntity plate) {
            plate.setData(SwitchData.read(stack));
            return true;
        }
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag type) {
        var data = SwitchData.read(stack);
        if (data == null) {
            lines.add(Component.translatable("oikos.switch.unpaired").withStyle(ChatFormatting.GRAY));
        } else {
            lines.add(getDescription().copy().withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("oikos.switch.linked", data.lights().size()).withStyle(ChatFormatting.GOLD));
            lines.add(Component.translatable("oikos.switch.edit").withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("oikos.switch.combine").withStyle(ChatFormatting.GRAY));
        }
    }
}
