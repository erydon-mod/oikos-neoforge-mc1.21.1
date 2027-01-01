package com.oliver.oikos;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.item.Item.TooltipContext;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** A carved soffit with a solid deck. Oikos fittings seat directly against the deck. */
public final class CofferedCeilingBlock extends Block {
    public static final double RECESS = 3 / 16.0;
    public static final IntegerProperty LAYERS = BlockStateProperties.LAYERS;

    public enum Mount {
        NONE(""), FLUSH("_flush"), PENDANT("_pendant");

        public final String suffix;
        Mount(String suffix) { this.suffix = suffix; }
    }

    private static final VoxelShape[][] SHAPES = new VoxelShape[8][];
    // Expose only the mounting faces on a thin bay. A torch or switch
    // needs a full wall, while a chain needs a seat before it is placed.
    private static final VoxelShape SUPPORT = Shapes.or(box(0, 0, 0, 16, 1, 16),
            box(0, 15, 0, 16, 16, 16));
    static {
        for (int n = 1; n <= 8; n++) SHAPES[n - 1] = profiles(n);
    }
    private final String wood, style;

    public CofferedCeilingBlock(Properties settings, String wood, String style) {
        super(settings.dynamicShape());
        this.wood = wood;
        this.style = style;
        // The old palette had a name and no properties. A missing layer count
        // must decode to a full ceiling. Only item placement starts at one.
        registerDefaultState(defaultBlockState().setValue(LAYERS, 8));
    }

    public String wood() { return wood; }
    public String style() { return style; }
    public String path() { return wood + "_" + style + "_coffered_ceiling"; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LAYERS);
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag type) {
        lines.add(Component.translatable("oikos.coffer.layers"));
    }

    @Nullable BlockState placement(BlockState current, Direction side, ItemStack held, boolean direct, boolean sneak) {
        if (!current.is(this)) return defaultBlockState().setValue(LAYERS, 1);
        if (sneak || !direct || side != Direction.DOWN || !held.is(asItem())) return null;
        int layers = current.getValue(LAYERS);
        return layers < 8 ? current.setValue(LAYERS, layers + 1) : null;
    }

    private @Nullable BlockState placement(BlockState state, BlockPlaceContext context) {
        return placement(state, context.getClickedFace(), context.getItemInHand(), context.replacingClickedOnBlock(),
                context.isSecondaryUseActive());
    }

    @Override public boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        return placement(state, context) != null;
    }

    @Override public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        return placement(context.getLevel().getBlockState(context.getClickedPos()), context);
    }

    public static double rim(int layers) { return 1 - layers / 8.0; }

    // Retain the three-pixel carving wherever it fits. A single layer has
    // one pixel of relief and a one-pixel deck above it.
    public static double deck(int layers) { return rim(layers) + (layers == 1 ? 1 / 16.0 : RECESS); }

    public static Mount mount(BlockState below) {
        if (below == null || below.isAir()) return Mount.NONE;
        // Oikos fittings bring their own rose up to the deck. Only fixed-height
        // external models need a timber seat to avoid hanging in mid-air.
        if (below.getBlock() instanceof PictureLightBlock) return Mount.NONE;
        if (below.is(Blocks.CHAIN) && below.getValue(BlockStateProperties.AXIS) == Direction.Axis.Y
                || below.getBlock() instanceof LanternBlock && below.getValue(BlockStateProperties.HANGING)) return Mount.PENDANT;
        var id = BuiltInRegistries.BLOCK.getKey(below.getBlock());
        if (id.getNamespace().equals("erydon") && id.getPath().endsWith("_light_pendant")) return Mount.FLUSH;
        if (id.getNamespace().equals("daedalon")) {
            if (id.getPath().equals("lantern_chain")) return Mount.PENDANT;
            var prop = below.getBlock().getStateDefinition().getProperty("mount");
            if (id.getPath().endsWith("_lantern") && prop != null
                    && below.getValue(prop) instanceof StringRepresentable value && value.getSerializedName().equals("hanging"))
                return Mount.PENDANT;
        }
        return Mount.NONE;
    }

    private static VoxelShape[] profiles(int layers) {
        double bottom = 16 * rim(layers), top = 16 * deck(layers);
        VoxelShape frame = box(0, top, 0, 16, 16, 16);
        for (int y = 0; y < 3; y++) {
            double w = 1.5 + .5*y;
            double lower = bottom + (top - bottom) * y / 3, upper = bottom + (top - bottom) * (y + 1) / 3;
            frame = Shapes.or(frame,
                    box(0,lower,0,16,upper,w), box(0,lower,16-w,16,upper,16),
                    box(0,lower,w,w,upper,16-w), box(16-w,lower,w,16,upper,16-w));
        }
        VoxelShape[] profiles = new VoxelShape[Mount.values().length];
        profiles[Mount.NONE.ordinal()] = frame;
        profiles[Mount.FLUSH.ordinal()] = boss(frame, 4.5, top);
        profiles[Mount.PENDANT.ordinal()] = boss(frame, 2.25, top);
        return profiles;
    }

    private static VoxelShape boss(VoxelShape frame, double r, double top) {
        double t = r * .52;
        return Shapes.or(frame, box(8-r, 0, 8-t, 8+r, top, 8+t),
                box(8-t, 0, 8-r, 8+t, top, 8+r),
                box(8-.8*r, 0, 8-.8*r, 8+.8*r, top, 8+.8*r));
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter world, BlockPos pos) {
        return state.getFluidState().isEmpty();
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(LAYERS)-1][mount(world.getBlockState(pos.below())).ordinal()];
    }

    // A light can attach before its mounting block exists. Keep the recessed outline for picking.
    @Override
    public VoxelShape getBlockSupportShape(BlockState state, BlockGetter world, BlockPos pos) {
        return state.getValue(LAYERS) == 8 ? Shapes.block() : SUPPORT;
    }

    @Override
    public VoxelShape getOcclusionShape(BlockState state, BlockGetter world, BlockPos pos) {
        return SHAPES[state.getValue(LAYERS)-1][Mount.NONE.ordinal()];
    }

    @Override
    public int getLightBlock(BlockState state, BlockGetter world, BlockPos pos) {
        return state.getValue(LAYERS) == 8 ? world.getMaxLightLevel() : 0;
    }
}
