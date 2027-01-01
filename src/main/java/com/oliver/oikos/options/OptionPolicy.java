package com.oliver.oikos.options;

import com.oliver.oikos.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import java.util.ArrayList;
import java.util.List;

/** Expose authored controls, never the generated section or a hidden companion cell. */
public final class OptionPolicy {
    public static BlockPos anchor(BlockGetter world, BlockPos pos) { return pos; }

    public static List<Property<?>> controls(BlockGetter world, BlockPos pos, BlockState state) {
        var b = state.getBlock();
        if (b instanceof PanellingBlock) return PanelSides.controls(state);
        if (!(b instanceof BathroomBlock || b instanceof PictureLightBlock || b instanceof ChairBlock
                || b instanceof CabinetBlock || b instanceof SofaBlock || b instanceof TableBlock
                || b instanceof BedroomFurniture || b instanceof FourPosterBedBlock || b instanceof WindowBlock
                || b instanceof BlindBlock || b instanceof RailingBlock || b instanceof JoineryBlock
                || b instanceof WineRackBlock || b instanceof WoodLayerBlock
                || b instanceof WoodStairsBlock || BookshelfDoorBlock.isDoor(state))) return List.of();
        var start = world.getBlockState(pos);
        return DebugStickProperties.visible(state.getProperties(), state, world, pos).stream()
                .filter(state::hasProperty)
                .filter(p -> !p.getName().matches("waterlogged|part|half|middle|secondary|extension|open_back|shape|hinge|powered"))
                .filter(p -> compatible(start, state, p)).toList();
    }

    private static boolean compatible(BlockState start, BlockState state, Property<?> p) {
        if (!start.is(state.getBlock()) || start == state) return true;
        if (state.getBlock() instanceof BlindBlock || state.getBlock() instanceof JoineryBlock)
            return start.getValue(p) != state.getValue(p);
        if (BookshelfDoorBlock.isDoor(state))
            return (p == BookshelfDoorBlock.OPEN) == (start.getValue(BookshelfDoorBlock.OPEN) != state.getValue(BookshelfDoorBlock.OPEN));
        return true;
    }

    public static List<BlockState> choices(BlockGetter world, BlockPos pos, BlockState state, Property<?> p) {
        if (state.getBlock() instanceof PanellingBlock) {
            var side = PanelSides.of(p);
            if (side != null) return side.choices(world, pos, state);
            if (p != PanellingBlock.LAYERS && (p != PanellingBlock.INLAY || !state.hasProperty(p))) return List.of();
        }
        if (p == PictureLightBlock.FACING && state.hasProperty(PictureLightBlock.DIAGONAL)) {
            var headings = new ArrayList<BlockState>();
            var heading = state.setValue(PictureLightBlock.DIAGONAL, false)
                    .setValue(PictureLightBlock.FACING, state.getBlock().defaultBlockState().getValue(PictureLightBlock.FACING));
            for (int i=0; i<8; i++) {
                headings.add(heading);
                heading = DebugStickProperties.turnDeskLamp(heading, false);
            }
            return headings;
        }
        if (p == HorizontalDirectionalBlock.FACING && (state.getBlock() instanceof SofaBlock
                || state.getBlock() instanceof BedroomFurniture || state.getBlock() instanceof WindowBlock
                || BookshelfDoorBlock.isDoor(state))) {
            var original = world.getBlockState(pos);
            if (!original.is(state.getBlock())) return List.of();
            var front = original.getValue(HorizontalDirectionalBlock.FACING);
            for (var side : List.of(front.getClockWise(), front.getCounterClockWise())) {
                var neighbour = world.getBlockState(pos.relative(side));
                if (state.getBlock() instanceof SofaBlock ? neighbour == original
                        : neighbour.is(original.getBlock()) && neighbour.getValue(HorizontalDirectionalBlock.FACING) == front)
                    return List.of(state, state.setValue(HorizontalDirectionalBlock.FACING, state.getValue(HorizontalDirectionalBlock.FACING).getOpposite()));
            }
        }
        if (p == ChairBlock.FACING && state.getBlock() instanceof ChairBlock && state.getValue(ChairBlock.TUCKED)) {
            return Options.values(state, p).stream().map(s -> s == state || ChairBlock.canTuck(world, pos, s)
                    ? s : s.setValue(ChairBlock.TUCKED, false)).toList();
        }
        return Options.values(state, p);
    }

    public static String label(BlockState state, Property<?> property) {
        if (state.getBlock() instanceof PanellingBlock) {
            var side = PanelSides.of(property);
            if (side != null) return side.selected(state) ? "On" : "Off";
        }
        if (state.hasProperty(PictureLightBlock.DIAGONAL) && property == PictureLightBlock.FACING)
            return Draft.title(DebugStickProperties.deskHeading(state));
        if (state.getBlock() instanceof CabinetBlock && property == CabinetBlock.DISPLAY)
            return Component.translatable("oikos.display." + CabinetBlock.displayId(state)).getString();
        return null;
    }

    public static boolean apply(ServerPlayer player, BlockPos pos, BlockState old, BlockState desired) {
        return DebugStickProperties.applyOptions(player, pos, old, desired);
    }
}
