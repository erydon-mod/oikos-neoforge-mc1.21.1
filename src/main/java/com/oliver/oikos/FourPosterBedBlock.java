package com.oliver.oikos;

import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;

import static net.minecraft.world.level.block.state.properties.BedPart.FOOT;
import static net.minecraft.world.level.block.state.properties.BedPart.HEAD;
import static com.oliver.oikos.BedroomFurniture.matches;

/** One two-by-three vertical slice per sleeping place. The frame is shared at any width. */
public final class FourPosterBedBlock extends BedBlock implements BedroomFurniture {
    public static final IntegerProperty SECTION = IntegerProperty.create("section", 0, 2);
    public static final EnumProperty<SilkColour> BEDDING = SilkColour.legacyProperty("bedding");
    private static final Map<String, VoxelShape[][][][]> PROFILES = new ConcurrentHashMap<>();
    private final String wood, style;
    private final VoxelShape[][][][] shapes;

    public FourPosterBedBlock(Properties settings, String wood, String style) {
        super(DyeColor.WHITE, settings.noOcclusion().dynamicShape().isSuffocating((state, world, pos) -> false)
                .pushReaction(PushReaction.DESTROY));
        this.wood = wood;
        this.style = style;
        registerDefaultState(defaultBlockState().setValue(SECTION, 0).setValue(BEDDING, SilkColour.forStyle(style)));
        shapes = PROFILES.computeIfAbsent(style, FourPosterBedBlock::profiles);
    }

    public String wood() { return wood; }
    public String style() { return style; }
    public String path() { return wood + "_" + style + "_four_poster_bed"; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(SECTION, BEDDING);
    }

    // BedBlock supplies vanilla sleep, waking, respawn and dimension checks. Its
    // block entity only serves the vanilla bed renderer. Oikos bakes static meshes.
    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return null;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    private static VoxelShape[][][][] profiles(String style) {
        var shapes = new VoxelShape[Run.values().length][2][3][4];
        for (var run : Run.values()) for (var part : BedPart.values()) {
            int centre = run == Run.LEFT ? -64 : run == Run.RIGHT ? 64 : 0;
            for (int level = 0; level < 3; level++) for (var facing : Direction.Plane.HORIZONTAL) {
                var shape = new BedroomShape(facing.getOpposite(), centre, level * 64, part == HEAD ? -32 : 32);
                addFrame(shape, style, run == Run.SINGLE ? 32 : 96);
                shapes[run.ordinal()][part.ordinal()][level][facing.get2DDataValue()] = shape.build();
            }
        }
        return shapes;
    }

    private static void addFrame(BedroomShape shape, String style, int half) {
        boolean modern = style.equals("modern");
        boolean gothic = style.equals("gothic");
        int deck = modern ? 17 : gothic ? 22 : 23;
        int board = modern ? 65 : gothic ? 121 : 86;
        int post = modern ? 137 : gothic ? 155 : 152;
        int depth = modern ? 5 : 8;
        int width = half - 1;
        int end = 63;
        int rail = modern ? 133 : gothic ? 136 : 135;
        int crest = modern ? 137 : gothic ? 150 : 142;
        // Mattress and boards. No box bridges the open space above the bed.
        shape.box(-width, deck - 8, -58, width, deck + 14, 58);
        shape.box(-width, deck - 8, -end, width, board, -end + depth);
        shape.box(-width, deck - 8, end - depth, width, modern ? deck : gothic ? 38 : 36, end);
        for (int side : new int[]{-1, 1}) {
            int x = side * width - (side > 0 ? depth : 0);
            int z = side * end - (side > 0 ? depth : 0);
            shape.box(x, 0, -end, x + depth, post, -end + depth);
            shape.box(x, 0, end - depth, x + depth, post, end);
            shape.box(x, rail, -end, x + depth, crest, end);
            shape.box(-width, rail, z, width, crest, z + depth);
        }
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
        return shapes[BedroomFurniture.run(world, pos, state).ordinal()][state.getValue(PART).ordinal()]
                [state.getValue(SECTION)][state.getValue(FACING).get2DDataValue()];
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = placement(context.getLevel(), context.getClickedPos(), context.getHorizontalDirection(),
                context.getClickedFace());
        return extensions(context.getClickedPos(), state,
                (at, piece) -> BedroomItem.canExtend(context, at, piece)) ? state : null;
    }

    BlockState placement(BlockGetter world, BlockPos pos, Direction facing, Direction side) {
        var part = FOOT;
        if (side.getAxis().isHorizontal()) {
            var clicked = world.getBlockState(pos.relative(side.getOpposite()));
            if (clicked.is(this) && clicked.getValue(SECTION) == 0 && clicked.getValue(FACING).getAxis() != side.getAxis()) {
                facing = clicked.getValue(FACING);
                part = clicked.getValue(PART);
            }
        }
        var state = defaultBlockState().setValue(FACING, facing).setValue(PART, part);
        // Prefer the clicked side if the new bed could join either neighbour.
        var right = facing.getClockWise();
        var first = side == right ? right.getOpposite() : right;
        for (var toward : new Direction[]{first, first.getOpposite()}) {
            var neighbor = world.getBlockState(pos.relative(toward));
            if (matches(state, neighbor)) return state.setValue(BEDDING, neighbor.getValue(BEDDING));
        }
        return state;
    }

    /** Check and place exactly the same five additional pieces, even when starting at the head. */
    static boolean extensions(BlockPos pos, BlockState state, BiPredicate<BlockPos, BlockState> visit) {
        var other = pos.relative(getConnectedDirection(state));
        for (int level = 0; level < 3; level++) {
            var piece = state.setValue(SECTION, level);
            if (level > 0 && !visit.test(pos.above(level), piece)) return false;
            if (!visit.test(other.above(level), piece.cycle(PART))) return false;
        }
        return true;
    }

    @Override
    public void setPlacedBy(Level world, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        // BedroomItem already installed all six cells. The vanilla implementation
        // assumes the clicked end was the foot and would add a spurious head.
    }

    // All six cells per sleeping place share the linen. Occupancy remains local.
    // Preflight the entire mattress before touching a single cell, including
    // both ends of each neighbouring bed and its canopy.
    static boolean dress(LevelAccessor world, BlockPos pos, BlockState state,
                         java.util.function.Predicate<BlockPos> allowed) {
        var base = pos.below(state.getValue(SECTION));
        var root = state.setValue(SECTION, 0);
        var side = root.getValue(FACING).getClockWise();
        var changes = new java.util.LinkedHashMap<BlockPos, BlockState>();
        BiPredicate<BlockPos, BlockState> check = (at, piece) -> {
            if (!allowed.test(at)) return false;
            var current = world.getBlockState(at);
            if (!matches(piece, current)) return false;
            if (current.getValue(BEDDING) != piece.getValue(BEDDING)) changes.put(at, current);
            return true;
        };
        if (!check.test(base, root) || !extensions(base, root, check)) return false;
        for (var dir : new Direction[]{side, side.getOpposite()}) {
            for (var at = base.relative(dir); ; at = at.relative(dir)) {
                if (world instanceof Level level && !level.hasChunkAt(at)) return false;
                if (!matches(root, world.getBlockState(at))) break;
                if (!check.test(at, root) || !extensions(at, root, check)) return false;
            }
        }
        final int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        var changed = new java.util.ArrayList<BlockPos>();
        for (var entry : changes.entrySet()) {
            var at = entry.getKey();
            var previous = entry.getValue();
            if (world.getBlockState(at) != previous
                    || !world.setBlock(at, previous.setValue(BEDDING, root.getValue(BEDDING)), flags)) {
                for (var revert : changed) {
                    var old = changes.get(revert);
                    if (world.getBlockState(revert) == old.setValue(BEDDING, root.getValue(BEDDING))) {
                        world.setBlock(revert, old, flags);
                    }
                }
                return false;
            }
            changed.add(at);
        }
        return true;
    }

    @Override
    public BlockState updateShape(BlockState state, Direction side, BlockState neighbor,
                                                LevelAccessor world, BlockPos pos, BlockPos neighborPos) {
        if (side.getAxis().isVertical()) {
            int level = state.getValue(SECTION) + side.getStepY();
            return level < 0 || level > 2 || matches(state.setValue(SECTION, level), neighbor)
                    ? state : Blocks.AIR.defaultBlockState();
        }
        if (side == getConnectedDirection(state)) {
            if (!matches(state.cycle(PART), neighbor)) return Blocks.AIR.defaultBlockState();
            // Only the mattress carries occupancy, independently for each sleeping place.
            return state.getValue(SECTION) == 0 ? state.setValue(OCCUPIED, neighbor.getValue(OCCUPIED)) : state;
        }
        return state;
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        InteractionHand hand = InteractionHand.MAIN_HAND;
        if (!PrimaryUse.available(state, player, hand)) return InteractionResult.PASS;
        var base = pos.below(state.getValue(SECTION));
        var mattress = world.getBlockState(base);
        if (!matches(state.setValue(SECTION, 0), mattress)) return InteractionResult.PASS;
        return super.useWithoutItem(mattress, world, base, player, hit);
    }

    @Override
    public BlockState playerWillDestroy(Level world, BlockPos pos, BlockState state, Player player) {
        // Vanilla already handles creative breaks at mattress level. For posts
        // and rails remove the only loot-bearing piece before updates cascade.
        if (!world.isClientSide && player.isCreative() && state.getValue(SECTION) > 0) {
            var head = pos.below(state.getValue(SECTION));
            if (state.getValue(PART) == FOOT) head = head.relative(state.getValue(FACING));
            if (matches(state.setValue(SECTION, 0).setValue(PART, HEAD), world.getBlockState(head))) {
                world.setBlock(head, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
            }
        }
        return super.playerWillDestroy(world, pos, state, player);
    }
}
