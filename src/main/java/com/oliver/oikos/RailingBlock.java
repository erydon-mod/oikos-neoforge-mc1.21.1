package com.oliver.oikos;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.InteractionHand;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

import java.util.Locale;

/** Each railing owns one upright and the near half of each adjoining span. */
public final class RailingBlock extends Block implements SimpleWaterloggedBlock {
    public enum Spacing implements StringRepresentable {
        EVERY_2(2), EVERY_3(3), EVERY_4(4), EVERY_5(5), JOINTS_ONLY(0), NONE(0);

        final int interval;

        Spacing(int interval) { this.interval = interval; }
        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    // A stacked rail needs the walking surface even when it lies many cells
    // below the render section. Only the support profile propagates upwards.
    public enum Profile implements StringRepresentable {
        FLAT(0, null), HALF(4, null),
        STEEP_NORTH(4, Direction.NORTH), STEEP_EAST(4, Direction.EAST),
        STEEP_SOUTH(4, Direction.SOUTH), STEEP_WEST(4, Direction.WEST),
        LOWER_NORTH(6, Direction.NORTH), LOWER_EAST(6, Direction.EAST),
        LOWER_SOUTH(6, Direction.SOUTH), LOWER_WEST(6, Direction.WEST),
        UPPER_NORTH(2, Direction.NORTH), UPPER_EAST(2, Direction.EAST),
        UPPER_SOUTH(2, Direction.SOUTH), UPPER_WEST(2, Direction.WEST),
        FLAT_ODD(0, null), HALF_ODD(4, null),
        LAYER_1(7, null), LAYER_2(6, null), LAYER_3(5, null),
        LAYER_5(3, null), LAYER_6(2, null), LAYER_7(1, null),
        LAYER_1_ODD(7, null), LAYER_2_ODD(6, null), LAYER_3_ODD(5, null),
        LAYER_5_ODD(3, null), LAYER_6_ODD(2, null), LAYER_7_ODD(1, null);

        static final Profile[] ALL = values();
        private static final Profile[] LAYERS = {LAYER_1,LAYER_2,LAYER_3,HALF,LAYER_5,LAYER_6,LAYER_7,FLAT};
        private static final Profile[] ODD = {LAYER_1_ODD,LAYER_2_ODD,LAYER_3_ODD,HALF_ODD,
                LAYER_5_ODD,LAYER_6_ODD,LAYER_7_ODD,FLAT_ODD};
        final int drop;
        final Direction uphill;

        Profile(int drop, Direction uphill) {
            this.drop = drop;
            this.uphill = uphill;
        }

        public Direction uphill() { return uphill; }

        // A layer gives no uphill direction. Match alternating tiers so a
        // tall stack crossing a block boundary cannot connect to the wrong row.
        Profile stacked() {
            return uphill == null ? (odd() ? LAYERS : ODD)[7-drop] : this;
        }

        boolean odd() { return uphill == null && ODD[7-drop] == this; }

        static Profile slope(int drop, Direction uphill) {
            int start = drop == 4 ? 2 : drop == 6 ? 6 : 10;
            return ALL[start + (uphill.get2DDataValue() ^ 2)];
        }

        int riseToEdge(Direction direction) {
            if (uphill == null || uphill.getAxis() != direction.getAxis()) return 0;
            return (drop == 4 ? 4 : 2) * (direction == uphill ? 1 : -1);
        }

        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    public static final EnumProperty<Spacing> SPACING = EnumProperty.create("spacing", Spacing.class);
    public static final EnumProperty<Profile> PROFILE = EnumProperty.create("profile", Profile.class);
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    // Clockwise groups of four starting north, north-east, north-north-east
    // and north-north-west. Opposites always differ by bit 1.
    private static final int[] DX = {0,1,0,-1, 1,1,-1,-1, 1,2,-1,-2, -1,2,1,-2};
    private static final int[] DZ = {-1,0,1,0, -1,1,1,-1, -2,1,2,-1, -2,-1,2,1};

    public static int dx(int arm) { return DX[arm]; }
    public static int dz(int arm) { return DZ[arm]; }

    // Signed bytes keep +8 and -8 distinct on full-height stair runs.
    static int grade(long slopes, long obliques, int arm) {
        return (byte) ((arm < 8 ? slopes : obliques) >> (8*(arm & 7)));
    }

    /** Heights are in eighths of a block. Rise describes the entire span,
     * so each arm rises half that distance before meeting its counterpart. */
    public record Layout(int arms, long slopes, int base, boolean top, boolean bottom, boolean pier,
                         int above, int below, int columns, long obliques, int extensions) {
        public Layout(int arms, long slopes, int base, boolean top, boolean bottom, boolean pier) {
            this(arms, slopes, base, top, bottom, pier, 0, 0, 0, 0, 0);
        }

        public int rise(int arm) {
            return grade(slopes, obliques, arm);
        }

        /** Extra sixteenths past the Georgian wall's standard five-pixel reach. */
        public int extension(int arm) { return (extensions >>> (2*arm)) & 3; }
    }

    public static final Layout ICON = new Layout(10, 0, 0, true, true, true);
    private final String material, style;

    public RailingBlock(Properties settings, String material, String style) {
        super(settings.noOcclusion().dynamicShape());
        this.material = material;
        this.style = style;
        registerDefaultState(defaultBlockState().setValue(SPACING, Spacing.EVERY_4)
                .setValue(PROFILE, Profile.FLAT).setValue(WATERLOGGED, false));
    }

    public boolean timber() { return style.equals("wall"); }
    public String material() { return material; }
    public String metal() { return material; }
    public String style() { return style; }
    public String path() { return material + (timber() ? "_georgian_wall" : "_" + style + "_railing"); }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(SPACING, PROFILE, WATERLOGGED);
    }

    @Override public BlockState rotate(BlockState state, Rotation rotation) {
        var p = state.getValue(PROFILE);
        return p.uphill == null ? state : state.setValue(PROFILE, Profile.slope(p.drop, rotation.rotate(p.uphill)));
    }

    @Override public BlockState mirror(BlockState state, Mirror mirror) {
        var p = state.getValue(PROFILE);
        return p.uphill == null ? state : state.setValue(PROFILE, Profile.slope(p.drop, mirror.mirror(p.uphill)));
    }

    static Profile support(BlockState state) {
        if (state.getBlock() instanceof RailingBlock) return state.getValue(PROFILE).stacked();
        if (state.isAir()) return Profile.FLAT;
        if (state.hasProperty(BlockStateProperties.SLAB_TYPE) && state.getValue(BlockStateProperties.SLAB_TYPE) != SlabType.BOTTOM)
            return Profile.FLAT;
        int depth = LayerSupport.depth(state);
        if (depth != 0) {
            // ERYDON uses equal 1..8 and top properties, plus a multiface
            // veneer. Only an isolated floor face is a horizontal support.
            Boolean top = LayerSupport.top(state);
            if (top != null) {
                return top ? Profile.FLAT : Profile.LAYERS[depth-1];
            }
            if (state.hasProperty(BlockStateProperties.DOWN) && state.hasProperty(BlockStateProperties.UP)) {
                if (!state.getValue(BlockStateProperties.DOWN)) return Profile.FLAT;
                for (var direction : Direction.values()) {
                    if (direction == Direction.DOWN) continue;
                    var face = net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(direction);
                    if (!state.hasProperty(face) || state.getValue(face)) return Profile.FLAT;
                }
                return Profile.LAYERS[depth-1];
            }
        }
        var properties = state.getBlock().getStateDefinition();
        // Lawn and terrain layers may have a facing but no top flag. Some
        // Conquest slabs also store a layer count alongside vanilla slab type.
        // Resolve them before ordinary slabs and before looking at facing.
        if (properties.getProperty("layers") != null || properties.getProperty("layer") != null
                || properties.getProperty("height") instanceof IntegerProperty || properties.getProperty("thickness") instanceof IntegerProperty
                || BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().contains("_layer")) {
            return layerSeat(state);
        }
        // Other mods can give an eight-step floor its own property name.
        // Require a full-width, flat outline before treating it as a layer.
        for (var field : state.getProperties()) {
            if (field instanceof IntegerProperty variable && variable.getPossibleValues().size() == 8
                    && variable.getPossibleValues().contains(1)) return layerSeat(state);
        }
        if (state.hasProperty(BlockStateProperties.SLAB_TYPE)) return Profile.HALF;
        if (!state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return Profile.FLAT;
        var front = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        if (state.getBlock() instanceof ShallowStairsBlock stair) {
            return Profile.slope(stair.upper() ? 2 : 6, front);
        }
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        // ERYDON is optional. Its solid ramps face downhill, unlike its
        // framed glazing and stairs. The two shallow stair IDs own the half.
        if (id.getNamespace().equals("erydon")) {
            String path = id.getPath();
            if (path.endsWith("_stairs_shallow_top")) return Profile.slope(2, front);
            if (path.endsWith("_stairs_shallow_bottom")) return Profile.slope(6, front);
            if (path.startsWith("glazing_")) {
                if (path.endsWith("_shallow_slope_lower")) return Profile.slope(6, front);
                if (path.endsWith("_shallow_slope_upper")) return Profile.slope(2, front);
                if (path.endsWith("_slope")) return Profile.slope(4, front);
            }
            if (state.hasProperty(BlockStateProperties.HALF) && state.getValue(BlockStateProperties.HALF) == Half.TOP) {
                return Profile.FLAT;
            }
            if (path.endsWith("_slope_shallow_lower")) return Profile.slope(6, front.getOpposite());
            if (path.endsWith("_slope_shallow_upper")) return Profile.slope(2, front.getOpposite());
            if (path.endsWith("_slope")) return Profile.slope(4, front.getOpposite());
        }
        return state.getBlock() instanceof StairBlock && state.getValue(BlockStateProperties.HALF) == Half.BOTTOM
                ? Profile.slope(4, front) : Profile.FLAT;
    }

    // Only called for placement and support changes. A state-only outline
    // keeps snow's visible height and handles nonuniform steps (1,2,4,6)
    // without asking a chunk for neighbours. Reject upright boards, narrow
    // pillars, corner slabs and top-mounted covers even if named "layer".
    private static Profile layerSeat(BlockState state) {
        var shape = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        if (shape.isEmpty()) return Profile.FLAT;
        var box = shape.bounds();
        if (box.minX != 0 || box.minY != 0 || box.minZ != 0 || box.maxX != 1 || box.maxZ != 1)
            return Profile.FLAT;
        if (box.maxY >= 1 || Shapes.joinIsNotEmpty(Shapes.create(box), shape,
                BooleanOp.ONLY_FIRST)) return Profile.FLAT;
        int eighths = Math.max(1, Math.min(8, (int)Math.round(box.maxY * 8)));
        return Profile.LAYERS[eighths-1];
    }

    public static BlockState supported(BlockState state, BlockState below) {
        var seat = support(below);
        // The authored timber walls have flat, slab and inclined components.
        if (seat.uphill == null && seat.drop % 4 != 0 && ((RailingBlock) state.getBlock()).timber()) {
            seat = seat.odd() ? Profile.FLAT_ODD : Profile.FLAT;
        }
        return state.setValue(PROFILE, seat);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var world = context.getLevel();
        var pos = context.getClickedPos();
        var state = supported(defaultBlockState(), world.getBlockState(pos.below()))
                .setValue(WATERLOGGED, world.getFluidState(pos).getType() == Fluids.WATER);
        var clicked = world.getBlockState(pos.relative(context.getClickedFace().getOpposite()));
        return state.setValue(SPACING, clicked.getBlock() instanceof RailingBlock rail
                && (rail.style.equals(style) || !context.getClickedFace().getAxis().isHorizontal()) ? clicked.getValue(SPACING)
                : new RailingConnections(world).inherit(pos, state));
    }

    @Override public FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override public BlockState updateShape(BlockState state, Direction side, BlockState neighbour,
                                                          LevelAccessor world, BlockPos pos, BlockPos other) {
        if (state.getValue(WATERLOGGED)) world.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(world));
        return side == Direction.DOWN ? supported(state, neighbour) : state;
    }

    @Override public void onPlace(BlockState state, Level world, BlockPos pos, BlockState old, boolean notify) {
        if (world.isClientSide || old.is(this)) return;
        // Commands and builder tools may place a default state directly.
        var seated = supported(state, world.getBlockState(pos.below()));
        if (seated != state) world.setBlock(pos, seated, UPDATE_ALL);
    }

    static boolean editSpacing(BookshelfDoorBlock.PanelAccess world, BlockPos seed, Spacing next) {
        return new RailingConnections(world).edit(seed, next);
    }

    @Override public InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos,
                                        Player player, BlockHitResult hit) {
        InteractionHand hand = InteractionHand.MAIN_HAND;
        if (!player.mayBuild() || player.isShiftKeyDown() || !hit.getDirection().getAxis().isHorizontal()
                || !PrimaryUse.available(state, player, hand)) return InteractionResult.PASS;
        if (world.isClientSide) return InteractionResult.SUCCESS;
        var next = state.cycle(SPACING).getValue(SPACING);
        boolean changed = editSpacing(new BookshelfDoorBlock.ServerPanel(world, player, true), pos, next);
        player.displayClientMessage(changed ? Component.translatable("message.oikos.railing.spacing",
                        Component.translatable("message.oikos.railing." + next.getSerializedName()))
                : Component.translatable("message.oikos.railing.failed"), true);
        return InteractionResult.CONSUME;
    }

    public static Layout layout(BlockGetter world, BlockPos pos, BlockState state) {
        if (state == null) return ICON;
        if (world == null || pos == null || world == EmptyBlockGetter.INSTANCE
                || world instanceof ServerLevel server && !server.getServer().isSameThread()) {
            return new Layout(0, 0, -state.getValue(PROFILE).drop, true, true, state.getValue(SPACING) != Spacing.NONE);
        }
        return new RailingConnections(world).layout(pos, state);
    }

    // Starlight samples faces on chunk workers. Never enter the route resolver here.
    @Override public VoxelShape getOcclusionShape(BlockState state, BlockGetter world, BlockPos pos) {
        return Shapes.empty();
    }

    @Override public boolean propagatesSkylightDown(BlockState state, BlockGetter world, BlockPos pos) {
        return !state.getValue(WATERLOGGED);
    }

    @Override public int getLightBlock(BlockState state, BlockGetter world, BlockPos pos) {
        return state.getValue(WATERLOGGED) ? 1 : 0;
    }

    // Share the same interaction shapes between finishes. The cap and plinth
    // artwork changes on stacking, but not the usable width of a span.
    private static final Cache<Shape, VoxelShape> SHAPES = CacheBuilder.newBuilder().maximumSize(512).build();
    private record Shape(int arms, long slopes, long obliques, int base, boolean pier, int columns, int extensions, boolean timber) {
        private static final int MAX_BOXES = 50;
        private static final int[] STRIDES = {1, 2, 3, 4, 5, 10};

        VoxelShape build() {
            // Count merged boxes only on cache misses. A busy junction can
            // split into many more boxes than the slices used to build it.
            for (int stride : STRIDES) {
                var shape = build(stride, 0, 1, false);
                if (shape.toAabbs().size() <= MAX_BOXES) return shape;
            }
            // A mix of different grades can fragment even one slice per arm.
            // Keep that horizontal footprint and its full vertical extent.
            // All rectangles touch the centre, giving one contiguous interval
            // per horizontal strip (at most 33 strips for 16 arms and a post).
            int low = 0, high = 0;
            for (int bits = arms; bits != 0; bits &= bits - 1) {
                int rise = grade(slopes, obliques, Integer.numberOfTrailingZeros(bits));
                low = Math.min(low, rise);
                high = Math.max(high, rise);
            }
            return build(10, low / 16., 1 + high / 16., true);
        }

        private VoxelShape build(int stride, double minY, double maxY, boolean flat) {
            double radius = (timber ? pier ? 5.86867 : 4 : pier ? 1.75 : .75)/16;
            double width = (timber ? 3.25 : .875)/16;
            var result = Shapes.box(.5-radius, minY, .5-radius, .5+radius, maxY, .5+radius);
            for (int bits = arms; bits != 0; bits &= bits - 1) {
                int arm = Integer.numberOfTrailingZeros(bits);
                int rise = grade(slopes, obliques, arm);
                int steps = arm >= 8 ? 10 : arm >= 4 ? 6 : rise == 0 ? 1 : 4;
                double length = (columns & 1 << arm) != 0 ? .5 + (5 + ((extensions >>> (2*arm)) & 3))/16. : .5;
                double x = dx(arm) * length / steps, z = dz(arm) * length / steps;
                double y = rise / (16.0 * steps);
                double rx = arm >= 4 || x == 0 ? width : 0;
                double rz = arm >= 4 || z == 0 ? width : 0;
                // Merge adjacent slices along each arm without moving either
                // endpoint, the central post or the seat of the junction.
                for (int i = 0; i < steps; i += stride) {
                    int last = Math.min(i + stride, steps) - 1;
                    double x0 = .5 + i*x, x1 = .5 + last*x + x;
                    double z0 = .5 + i*z, z1 = .5 + last*z + z;
                    double bottom = flat ? minY : (y < 0 ? last : i)*y + Math.min(0,y);
                    double top = flat ? maxY : 1 + (y < 0 ? i : last)*y + Math.max(0,y);
                    var slice = Shapes.box(Math.min(x0, x1)-rx, bottom, Math.min(z0, z1)-rz,
                            Math.max(x0, x1)+rx, top, Math.max(z0, z1)+rz);
                    result = Shapes.joinUnoptimized(result, slice, BooleanOp.OR);
                }
            }
            return result.optimize().move(0, base/8., 0);
        }
    }

    @Override public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        var l = layout(world, pos, state);
        var key = new Shape(l.arms, l.slopes, l.obliques, l.base, l.pier, l.columns, l.extensions, timber());
        return SHAPES.asMap().computeIfAbsent(key, Shape::build);
    }
}
