package com.oliver.oikos;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.util.StringRepresentable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** One solid top per cell. The apron and legs belong to the exposed perimeter. */
public final class TableBlock extends Block {
    public enum Height implements StringRepresentable {
        FULL, LOW;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final EnumProperty<Height> HEIGHT = EnumProperty.create("height", Height.class);
    private static final Map<String, VoxelShape[][]> PROFILES = new ConcurrentHashMap<>();
    private final String wood, style;
    private final VoxelShape[][] shapes;

    public TableBlock(Properties settings, String wood, String style) {
        super(settings.noOcclusion().dynamicShape());
        this.wood = wood;
        this.style = style;
        // Old saves and bare commands still describe a full-height dining table.
        registerDefaultState(defaultBlockState().setValue(HEIGHT, Height.FULL));
        shapes = PROFILES.computeIfAbsent(style, TableBlock::profiles);
    }

    private static VoxelShape[][] profiles(String style) {
        var result = new VoxelShape[Height.values().length][256];
        for (int mask = 0; mask < 16; mask++) {
            int possible = possibleCorners(mask);
            for (int corners = possible; ; corners = (corners - 1) & possible) {
                for (var height : Height.values()) {
                    result[height.ordinal()][mask | (corners << 4)] = shape(style, height, mask, corners);
                }
                if (corners == 0) break;
            }
        }
        return result;
    }

    public String wood() { return wood; }
    public String style() { return style; }
    public String path() { return wood + "_" + style + "_table"; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HEIGHT);
    }

    public static boolean isFull(BlockState state) {
        return state != null && state.getBlock() instanceof TableBlock && state.getValue(HEIGHT) == Height.FULL;
    }

    public static boolean isLow(BlockState state) {
        return state != null && state.getBlock() instanceof TableBlock && state.getValue(HEIGHT) == Height.LOW;
    }

    // Only raise the clicked top. The second, adjacent replacement probe must
    // never silently raise a table behind the one the player is pointing at.
    static boolean canRaise(BlockState state, ItemStack stack, Direction side, boolean direct, boolean sneaking) {
        return !sneaking && direct && side == Direction.UP && isLow(state) && stack.is(state.getBlock().asItem());
    }

    @Override
    public boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        return canRaise(state, context.getItemInHand(), context.getClickedFace(), context.replacingClickedOnBlock(),
                context.isSecondaryUseActive());
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var current = context.getLevel().getBlockState(context.getClickedPos());
        if (!current.is(this)) return defaultBlockState().setValue(HEIGHT, Height.LOW);
        return canBeReplaced(current, context) ? current.setValue(HEIGHT, Height.FULL) : null;
    }

    @Override
    public void onPlace(BlockState state, Level world, BlockPos pos, BlockState oldState, boolean notify) {
        // The debug stick forces state changes without notifying neighbouring chairs.
        if (world.isClientSide || !isFull(oldState) || !isLow(state)) return;
        for (var side : Direction.Plane.HORIZONTAL) {
            var at = pos.relative(side);
            var seat = world.getBlockState(at);
            if (seat.getBlock() instanceof ChairBlock && seat.getValue(ChairBlock.HALF) == DoubleBlockHalf.LOWER
                    && seat.getValue(ChairBlock.FACING) == side.getOpposite() && seat.getValue(ChairBlock.TUCKED)) {
                world.setBlock(at, seat.setValue(ChairBlock.TUCKED, false), Block.UPDATE_CLIENTS);
            }
        }
    }

    // Query just the immediate neighbours, even on long runs. No join flags
    // to go stale when cells are cloned, pasted or removed by a builder.
    public static int connections(BlockGetter world, BlockPos pos, BlockState state) {
        if (world == null || pos == null || state == null) return 0;
        int mask = 0;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            // Height is the only property, so identity checks finish, style and height together.
            if (world.getBlockState(pos.relative(side)) == state) {
                mask |= 1 << side.get2DDataValue();
            }
        }
        return mask;
    }

    public static boolean exposed(int mask, Direction side) {
        return (mask & (1 << side.get2DDataValue())) == 0;
    }

    // A missing diagonal only matters if both of its sides are present.
    public static int possibleCorners(int mask) {
        return mask & ((mask >> 1) | ((mask & 1) << 3));
    }

    // The low four bits select the edges. The high four turn the inlay
    // through each inside elbow, indexed by its first clockwise edge.
    public static int layout(BlockGetter world, BlockState state, BlockPos pos, int mask) {
        int top = mask;
        if (mask == 0) return top;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            Direction next = side.getClockWise();
            if (exposed(mask, side) || exposed(mask, next)) continue;
            if (world.getBlockState(pos.relative(side).relative(next)) != state) {
                top |= 16 << side.get2DDataValue();
            }
        }
        return top;
    }

    private static VoxelShape shape(String style, Height height, int mask, int corners) {
        boolean low = height == Height.LOW;
        double underside = low ? 7.25 : 15;
        double radius = low ? .5625 : .4375;
        double apron = switch (style) {
            case "gothic" -> low ? 5.09375 : 12.125;
            case "georgian" -> low ? 5.375 : 12.5;
            default -> low ? 6.875 : underside;
        };
        VoxelShape result = box(0, underside, 0, 16, low ? 8 : 16, 16);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            Direction next = side.getClockWise();
            boolean inside = (corners & (1 << side.get2DDataValue())) != 0;
            if (inside || (exposed(mask, side) && exposed(mask, next))) {
                double x = 8 + 7.25 * (side.getStepX() + next.getStepX());
                double z = 8 + 7.25 * (side.getStepZ() + next.getStepZ());
                result = Shapes.or(result, box(
                        x-radius, 0, z-radius, x+radius, underside, z+radius));
            }
            if (exposed(mask, side) && apron < underside) {
                int x = 8 + 7 * side.getStepX(), z = 8 + 7 * side.getStepZ();
                int dx = side.getStepX() == 0 ? 8 : 0;
                int dz = side.getStepZ() == 0 ? 8 : 0;
                result = Shapes.or(result, box(
                        Math.max(0, x-dx-.75), apron, Math.max(0, z-dz-.75),
                        Math.min(16, x+dx+.75), underside, Math.min(16, z+dz+.75)));
            }
        }
        return result.optimize();
    }

    @Override
    public VoxelShape getOcclusionShape(BlockState state, BlockGetter world, BlockPos pos) {
        return Shapes.empty();
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter world, BlockPos pos) {
        return state.getFluidState().isEmpty();
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return shapes[state.getValue(HEIGHT).ordinal()][layout(world, state, pos, connections(world, pos, state))];
    }
}
