package com.oliver.oikos;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;

import java.util.Collection;

/** Player controls only. Saved states and the state manager stay intact. */
public final class DebugStickProperties {
    private DebugStickProperties() {}

    public static BlockState turnDeskLamp(BlockState state, boolean reverse) {
        int heading = state.getValue(PictureLightBlock.FACING).get2DDataValue() * 2 + (PictureLightBlock.diagonal(state) ? 1 : 0);
        return PictureLightBlock.deskFacing(state, heading + (reverse ? -1 : 1));
    }

    public static String deskHeading(BlockState state) {
        var front = state.getValue(PictureLightBlock.FACING);
        if (!PictureLightBlock.diagonal(state)) return front.getSerializedName();
        var next = front.getClockWise();
        return front.getStepX() == 0 ? front.getSerializedName() + "_" + next.getSerializedName() : next.getSerializedName() + "_" + front.getSerializedName();
    }

    /** Return null when vanilla should handle the edit itself. */
    public static Boolean editCluster(ServerPlayer player, Level world, BlockPos pos, BlockState next) {
        var old = world.getBlockState(pos);
        if (!next.is(old.getBlock())) return null;
        if (old.getBlock() instanceof BathroomBlock) {
            if (old.hasProperty(BathroomBlock.OFFSET)
                    && old.setValue(BathroomBlock.OFFSET, next.getValue(BathroomBlock.OFFSET)) == next) return null;
            // Only one-cell fixtures can accept vanilla's single-cell turn.
            if (!BathroomBlock.isPaired(old) && old.setValue(BathroomBlock.FACING, next.getValue(BathroomBlock.FACING)) == next) {
                return BathroomBlock.headroom(world, pos, next) ? null : Boolean.FALSE;
            }
            for (var control : BathroomBlock.CONTROLS) {
                if (old.hasProperty(control) && old.cycle(control) == next) {
                    return BathroomBlock.toggle(world, pos, old, player, control);
                }
            }
            return false;
        }
        if (old.getBlock() instanceof WindowBlock) {
            return WindowBlock.edit(new BookshelfDoorBlock.ServerPanel(world, player, true), pos, next);
        }
        if (old.getBlock() instanceof JoineryBlock joinery) {
            if (JoineryBlock.depth(old) != JoineryBlock.depth(next)) return null;
            return joinery.editFacing(new BookshelfDoorBlock.ServerPanel(world, player, true),
                    pos, next.getValue(JoineryBlock.FACING));
        }
        if (old.getBlock() instanceof RailingBlock) {
            return RailingBlock.editSpacing(new BookshelfDoorBlock.ServerPanel(world, player, true),
                    pos, next.getValue(RailingBlock.SPACING));
        }
        if (old.getBlock() instanceof WineRackBlock rack) {
            return rack.edit(new BookshelfDoorBlock.ServerPanel(world, player, true), pos, next);
        }
        if (old.getBlock() instanceof FourPosterBedBlock) {
            return FourPosterBedBlock.dress(world, pos, next, at ->
                    world.hasChunkAt(at) && world.mayInteract(player, at));
        }
        if (old.getBlock() instanceof BlindBlock && old.getValue(BlindBlock.POSITION) != next.getValue(BlindBlock.POSITION)) {
            return SwitchLights.adjustBlind(player, pos, next.getValue(BlindBlock.POSITION));
        }
        if (old.getBlock() instanceof BlindBlock) {
            return SwitchLights.rotateBlind(player, pos, next.getValue(BlindBlock.FACING));
        }
        if (old.getBlock() instanceof TableBlock || old.getBlock() instanceof BedroomFurniture
                || old.getBlock() instanceof SofaBlock) {
            return FurnitureCluster.edit(new BookshelfDoorBlock.ServerPanel(world, player, true), pos, next);
        }
        if (BookshelfDoorBlock.isDoor(old)) {
            return BookshelfDoorBlock.editPanel(new BookshelfDoorBlock.ServerPanel(world, player, true), pos, next);
        }
        return null;
    }

    /** Preflight the auxiliary cells that mirror a normal block-state change. */
    public static boolean applyOptions(ServerPlayer player, BlockPos pos, BlockState old, BlockState next) {
        Level world = player.serverLevel();
        if (world.getBlockState(pos) != old || !next.is(old.getBlock())) return false;
        var block = old.getBlock();
        if (block instanceof CabinetBlock) {
            var other = CabinetBlock.partner(world, pos, old);
            if (other != null && !editable(player, world, other)) return false;
        }
        if (block instanceof ChairBlock) {
            var other = old.getValue(ChairBlock.HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER ? pos.above() : pos.below();
            if (!editable(player, world, other) || !world.getBlockState(other).is(block)
                    || world.getBlockState(other).getValue(ChairBlock.HALF) == old.getValue(ChairBlock.HALF)
                    || next.getValue(ChairBlock.TUCKED) && !ChairBlock.canTuck(world, pos, next)) return false;
        }
        if (block instanceof CeilingLightBlock) {
            for (var side : net.minecraft.core.Direction.Plane.VERTICAL) {
                for (BlockPos at = pos.relative(side); world.isInWorldBounds(at) && world.getBlockState(at).is(block);
                     at = at.relative(side)) if (!editable(player, world, at)) return false;
            }
        }
        if (block instanceof BathroomBlock) return BathroomBlock.applyOptions(world, player, pos, old, next);
        // The door, joinery and blind planners each handle one operation at a time.
        if (BookshelfDoorBlock.isDoor(old) && old.getValue(BookshelfDoorBlock.OPEN) != next.getValue(BookshelfDoorBlock.OPEN)
                && old.cycle(BookshelfDoorBlock.OPEN) != next) return false;
        if (block instanceof BlindBlock && old.getValue(BlindBlock.POSITION) != next.getValue(BlindBlock.POSITION)
                && old.getValue(BlindBlock.FACING) != next.getValue(BlindBlock.FACING)) return false;
        if (block instanceof JoineryBlock && JoineryBlock.depth(old) != JoineryBlock.depth(next)
                && old.getValue(JoineryBlock.FACING) != next.getValue(JoineryBlock.FACING)) return false;
        Boolean handled = editCluster(player, world, pos, next);
        if (handled != null) return handled;
        return next.canSurvive(world, pos) && world.setBlock(pos, next, net.minecraft.world.level.block.Block.UPDATE_ALL);
    }

    private static boolean editable(ServerPlayer player, Level world, BlockPos pos) {
        return world.hasChunkAt(pos) && world.isInWorldBounds(pos)
                && world.getWorldBorder().isWithinBounds(pos) && world.mayInteract(player, pos);
    }

    public static Collection<Property<?>> visible(Collection<Property<?>> properties, BlockState state,
                                                   BlockGetter world, BlockPos pos) {
        var block = state.getBlock();
        if (block instanceof BathroomBlock && state.hasProperty(BathroomBlock.SECONDARY)) {
            return properties.stream().filter(p -> BathroomBlock.CONTROLS.contains(p)
                    || p == BathroomBlock.FACING && !BathroomBlock.isPaired(state)).toList();
        }
        if (block instanceof SofaBlock) return java.util.List.of(SofaBlock.SILK, SofaBlock.FACING);
        if (block instanceof RailingBlock) return java.util.List.of(RailingBlock.SPACING);
        if (block instanceof JoineryBlock) return state.hasProperty(JoineryBlock.LAYERS)
                ? java.util.List.of(JoineryBlock.FACING, JoineryBlock.LAYERS) : java.util.List.of(JoineryBlock.FACING);
        if (block instanceof SwitchBlock) return java.util.List.of();
        if (block instanceof FourPosterBedBlock) return java.util.List.of(FourPosterBedBlock.BEDDING);
        if (block instanceof SpiralStairBlock) return java.util.List.of();
        if (block instanceof WindowBlock) return java.util.List.of(WindowBlock.GLASS, WindowBlock.SILL_SIDE,
                WindowBlock.FACING, WindowBlock.OPEN);
        if (block instanceof WoodLayerBlock) {
            return properties.stream().filter(p -> p != WoodLayerBlock.WATERLOGGED).toList();
        }
        if (block instanceof WoodStairsBlock) {
            return properties.stream().filter(p -> p == WoodStairsBlock.FACING
                    || p == WoodStairsBlock.HALF && !(block instanceof ShallowStairsBlock)).toList();
        }
        if (block instanceof PictureLightBlock light) {
            // Freestanding wall lights can be rotated inside niches.
            boolean rotate = light.wallMounted() || light.fixture().pendant()
                    || light.deskMounted() && light.fixture() != LightFixture.GOTHIC_TABLE
                    && light.fixture() != LightFixture.MODERN_TABLE;
            return properties.stream().filter(p -> p != CeilingLightBlock.PART && p != PictureLightBlock.DIAGONAL
                    && (p != PictureLightBlock.FACING || rotate)).toList();
        }
        if (block instanceof ChairBlock) {
            boolean canMove = state.getValue(ChairBlock.TUCKED) || ChairBlock.canTuck(world, pos, state);
            return properties.stream().filter(p -> p != ChairBlock.HALF && (p != ChairBlock.TUCKED || canMove)).toList();
        }
        if (block instanceof PanelDoorBlock) return java.util.List.of(PanelDoorBlock.FACING,
                BookshelfDoorBlock.OPEN, PanelDoorBlock.OFFSET);
        if (block instanceof PanellingBlock) {
            boolean inlaid = PanellingBlock.hasVeneer(state);
            return properties.stream().filter(p -> p != PanellingBlock.LAYOUT && p != PanellingBlock.WATERLOGGED
                    && (p != PanellingBlock.INLAY || inlaid)).toList();
        }
        if (block instanceof CabinetBlock) {
            return properties.stream().filter(p -> p != CabinetBlock.PART).toList();
        }
        if (block instanceof BookshelfDoorBlock) {
            return properties.stream().filter(p -> p != BookshelfDoorBlock.SWING_BACK).toList();
        }
        return properties;
    }
}
