package com.oliver.oikos;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.BlockItemStateProperties;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.jetbrains.annotations.Nullable;

/** A single wall keeps its original growth direction and saved profile.
 * A return shares the wood, thickness and inlay of the block it joins. */
public class PanellingBlock extends FurnitureBlock implements SimpleWaterloggedBlock {
    public enum Part implements StringRepresentable {
        SINGLE("single"), BOTTOM("bottom"), TOP("top"), DADO("dado"),
        EXTRA("extra"), MIDDLE("middle"), CROWN("crown");

        private final String name;

        Part(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }

        public boolean hasAbove() {
            return this == BOTTOM || this == DADO || this == EXTRA || this == MIDDLE;
        }

        public boolean hasBelow() {
            return this == TOP || this == EXTRA || this == MIDDLE || this == CROWN;
        }
    }

    // Doors use only the seven original profiles.
    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
    static final EnumProperty<PanelFaces.Layout> LAYOUT = EnumProperty.create("part", PanelFaces.Layout.class);
    public static final BooleanProperty INLAY = CabinetBlock.INLAY;
    public static final IntegerProperty LAYERS = BlockStateProperties.LAYERS;
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    public static int bit(Direction side) {
        return switch (side) {
            case NORTH -> 1;
            case SOUTH -> 2;
            case EAST -> 4;
            case WEST -> 8;
            case UP -> 16;
            case DOWN -> 32;
        };
    }

    public static int faceMask(BlockState state) {
        return state.getBlock() instanceof PanellingBlock
                ? state.getValue(LAYOUT).masks[state.getValue(FACING).get2DDataValue()] : 0;
    }

    public static boolean covers(BlockState state, Direction side) {
        return (faceMask(state) & bit(side)) != 0;
    }

    public static boolean singleWall(BlockState state) {
        return state.getBlock() instanceof PanellingBlock && state.getValue(LAYOUT).part != null;
    }

    public static BlockState withFaces(BlockState state, int mask) {
        return PanelFaces.withMask(state, mask);
    }

    public static Part storedPart(BlockState state) {
        return singleWall(state) ? state.getValue(LAYOUT).part : Part.SINGLE;
    }

    public static BlockState withPart(BlockState state, Part part) {
        return PanelFaces.withProfile(state, part);
    }

    private final String wood, style;

    static PanellingBlock create(Properties settings, String wood, String style) {
        return switch (style) {
            case "georgian", "gothic" -> new Inlaid(settings, wood, style);
            default -> new PanellingBlock(settings, wood, style);
        };
    }

    private PanellingBlock(Properties settings, String wood, String style) {
        super(settings.noOcclusion().dynamicShape());
        this.wood = wood;
        this.style = style;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(LAYOUT, PanelFaces.Layout.SINGLE)
                .setValue(LAYERS, 1).setValue(WATERLOGGED, false));
    }

    private static final class Inlaid extends PanellingBlock {
        private Inlaid(Properties settings, String wood, String style) {
            super(settings, wood, style);
            registerDefaultState(defaultBlockState().setValue(INLAY, true));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(INLAY);
        }
    }

    public String wood() {
        return wood;
    }

    public String style() {
        return style;
    }

    /** Distance from an adjacent fitting to the exposed face, measured in layers. */
    public static int insetEighths(BlockGetter world, BlockPos pos, Direction front) {
        return insetEighths(world.getBlockState(pos.relative(front.getOpposite())), front);
    }

    @Nullable
    public static Direction panelFace(BlockState wall, Direction front) {
        if (covers(wall, front)) return front;
        return covers(wall, front.getOpposite()) ? front.getOpposite() : null;
    }

    public static int insetEighths(BlockState wall, Direction front) {
        return panelFace(wall, front) == front.getOpposite() ? 8 - wall.getValue(LAYERS) : 0;
    }

    public static boolean inlay(BlockState state) {
        return state.hasProperty(INLAY) && state.getValue(INLAY);
    }

    /** Shared by the carved mesh and the switches seated on it. Preserve the
     * first 2.5 texels, compressing deeper cuts to fit both faces of thin walls. */
    public static float recess(float z, int layers, boolean inlay) {
        if (layers >= 3 || z <= 2.5f / 64) return z;
        float scale = layers == 1 ? .21875f : .90625f;
        float cut = 2.5f / 64 + (z - 2.5f / 64) * scale;
        if (!inlay) return cut;
        // Only the five original veneer planes in the frozen OIK1 bank
        // use the old clearance under thin-wall compression. New profiles
        // must fit the substrate instead of inheriting a depth adjustment.
        float units = z * 16384;
        boolean legacy = units == 922 || units == 1016 || units == 1018 || units == 1390 || units == 1976;
        return legacy ? cut - (1 - scale) / 1024 : cut;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LAYOUT, LAYERS, WATERLOGGED);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return PanelFaces.mirrored(state, mirror);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        // Offer ERYDON's central aiming post only while building. Otherwise
        // the empty corner stays clear for selecting switches and lights.
        boolean building = context.isHoldingItem(asItem()) || context instanceof EntityCollisionContext entities
                && entities.getEntity() instanceof Player player && player.getOffhandItem().is(asItem());
        return PanelFaces.shape(state, building);
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return PanelFaces.shape(state, false);
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    // Only the hit axis disambiguates the supporting surface at an edge.
    // A face on a neighbouring block covers the boundary touching that block.
    // An interior hit (including the post) selects the side the player hit.
    static Direction requestedFace(BlockPos pos, Direction side, Vec3 hit) {
        double coordinate = switch (side.getAxis()) {
            case X -> hit.x - pos.getX();
            case Y -> hit.y - pos.getY();
            case Z -> hit.z - pos.getZ();
        };
        int boundary = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 0 : 1;
        return Math.abs(coordinate - boundary) <= .001 ? side.getOpposite() : side;
    }

    @Nullable
    static BlockState edit(BlockState state, Direction face, ItemStack stack, boolean direct, boolean sneaking) {
        if (!stack.is(state.getBlock().asItem())) return null;
        if (sneaking) {
            // The second replaceability probe can target a different block.
            int layers = state.getValue(LAYERS);
            return direct && layers < 8 ? state.setValue(LAYERS, layers + 1) : null;
        }
        return covers(state, face) ? null : withFaces(state, faceMask(state) | bit(face));
    }

    @Nullable
    private static BlockState edit(BlockState state, BlockPlaceContext context) {
        return edit(state, requestedFace(context.getClickedPos(), context.getClickedFace(), context.getClickLocation()),
                context.getItemInHand(), context.replacingClickedOnBlock(),
                context.getPlayer() != null && context.getPlayer().isShiftKeyDown());
    }

    @Override
    public boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        return edit(state, context) != null;
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var world = context.getLevel();
        var pos = context.getClickedPos();
        var current = world.getBlockState(pos);
        if (current.is(this)) {
            var next = edit(current, context);
            return next == null ? null : join(next, world.getBlockState(pos.below()), world.getBlockState(pos.above()));
        }
        var face = requestedFace(pos, context.getClickedFace(), context.getClickLocation());
        return placement(world, pos, face, context.getHorizontalDirection(), context.getItemInHand());
    }

    BlockState placement(BlockGetter world, BlockPos pos, Direction face, Direction playerFacing, ItemStack stack) {
        var placed = withFaces(defaultBlockState().setValue(FACING, playerFacing.getOpposite()), bit(face))
                .setValue(WATERLOGGED, world.getFluidState(pos).getType() == Fluids.WATER);
        var tag = stack.get(DataComponents.BLOCK_STATE);
        if (tag != null) {
            placed = placed.setValue(FACING, FACING.getValue(tag.properties().getOrDefault("facing", "")).orElse(placed.getValue(FACING)))
                    .setValue(LAYOUT, LAYOUT.getValue(tag.properties().getOrDefault("part", "")).orElse(placed.getValue(LAYOUT)))
                    .setValue(LAYERS, LAYERS.getValue(tag.properties().getOrDefault("layers", "")).orElse(1));
            if (placed.hasProperty(INLAY)) placed = placed.setValue(INLAY, INLAY.getValue(tag.properties().getOrDefault("inlay", "")).orElse(true));
        }
        var below = world.getBlockState(pos.below());
        placed = join(placed, below, world.getBlockState(pos.above()));
        // A new head inherits the decoration of its foot.
        if (placed.hasProperty(INLAY) && (storedPart(placed) == Part.TOP || storedPart(placed) == Part.CROWN)) {
            return placed.setValue(INLAY, below.getValue(INLAY));
        }
        return placed;
    }

    public static ItemStack copyPanel(BlockState state) {
        var stack = new ItemStack(state.getBlock());
        var properties = BlockItemStateProperties.EMPTY.with(FACING, state)
                .with(LAYOUT, state).with(LAYERS, state);
        if (state.hasProperty(INLAY)) properties = properties.with(INLAY, state);
        stack.set(DataComponents.BLOCK_STATE, properties);
        return stack;
    }

    /** Stored column runs are uniform. Different layouts can still join on
     * individual sides, selected when those faces are emitted. */
    public static boolean matches(BlockState state, BlockState other) {
        if (!other.is(state.getBlock()) || !state.getValue(LAYERS).equals(other.getValue(LAYERS))) return false;
        if (!singleWall(state) || !singleWall(other)) return faceMask(state) == faceMask(other);
        return state.getValue(FACING) == other.getValue(FACING) || state.getValue(LAYERS) == 8
                && state.getValue(FACING).getAxis() == other.getValue(FACING).getAxis();
    }

    public static boolean matchesFace(BlockState state, BlockState other, Direction side) {
        if (!other.is(state.getBlock()) || !state.getValue(LAYERS).equals(other.getValue(LAYERS))) return false;
        int sides = bit(side);
        if (state.getValue(LAYERS) == 8) sides |= bit(side.getOpposite());
        return (faceMask(state) & sides) != 0 && (faceMask(other) & sides) != 0;
    }

    private static boolean connected(BlockState lower, BlockState upper, Direction face) {
        return matchesFace(lower, upper, face) && !covers(lower, Direction.UP) && !covers(upper, Direction.DOWN);
    }

    // A return can have a different height on each wall. Only the two nearest
    // cells in each direction can change a face's role, even on a very tall run.
    public static Part profile(BlockGetter world, BlockPos pos, BlockState state, Direction side) {
        if (side.getAxis().isVertical()) return Part.SINGLE;
        if (world == null || pos == null) return storedPart(state);
        var below = world.getBlockState(pos.below());
        var above = world.getBlockState(pos.above());
        boolean down = connected(below, state, side), up = connected(state, above, side);
        var lower = down && !up ? world.getBlockState(pos.below(2)) : null;
        var higher = up ? world.getBlockState(pos.above(2)) : null;
        if (singleWall(state) && (!down || singleWall(below)) && (!up || singleWall(above))
                && !multiNeighbour(state, lower) && !multiNeighbour(state, higher)) return storedPart(state);
        return role(down, up, lower != null && connected(lower, below, side),
                higher != null && connected(above, higher, side));
    }

    private static boolean multiNeighbour(BlockState state, @Nullable BlockState other) {
        return other != null && other.is(state.getBlock()) && !singleWall(other);
    }

    public static boolean inlay(BlockGetter world, BlockPos pos, BlockState state, Direction side) {
        if (!state.hasProperty(INLAY)) return false;
        if (world != null && pos != null && side.getAxis().isHorizontal()) {
            var above = world.getBlockState(pos.above());
            if (connected(state, above, side) && !connected(above, world.getBlockState(pos.above(2)), side)) {
                return inlay(above);
            }
        }
        return inlay(state);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction side, BlockState neighbour,
                                                LevelAccessor world, BlockPos pos, BlockPos neighbourPos) {
        if (state.getValue(WATERLOGGED)) world.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(world));
        if (side.getAxis() != Direction.Axis.Y || !singleWall(state)) return state;
        return join(state, world.getBlockState(pos.below()), world.getBlockState(pos.above()));
    }

    public static BlockState join(BlockState state, BlockState below, BlockState above) {
        if (!singleWall(state)) return state;
        boolean down = matches(state, below), up = matches(state, above);
        return select(state, above, down, up, down && storedPart(below).hasBelow(), up && storedPart(above).hasAbove());
    }

    private static Part role(boolean down, boolean up, boolean twoBelow, boolean twoAbove) {
        if (!down && !up) return Part.SINGLE;
        if (!down) return twoAbove ? Part.DADO : Part.BOTTOM;
        if (!up) return twoBelow ? Part.CROWN : Part.TOP;
        return twoAbove ? Part.EXTRA : Part.MIDDLE;
    }

    static BlockState select(BlockState state, BlockState above, boolean down, boolean up,
                             boolean twoBelow, boolean twoAbove) {
        var part = role(down, up, twoBelow, twoAbove);
        if (state.getBlock() instanceof PanelDoorBlock) return state.setValue(PART, part);
        if (!singleWall(state)) return state;
        var joined = withPart(state, part);
        if (state.hasProperty(INLAY) && (part == Part.BOTTOM || part == Part.MIDDLE)) {
            return joined.setValue(INLAY, above.getValue(INLAY));
        }
        return joined;
    }

    @Nullable
    static BlockPos partner(BlockGetter world, BlockPos pos, BlockState state) {
        if (!singleWall(state)) return null;
        return partner(world, pos, state, state.getValue(FACING).getOpposite());
    }

    @Nullable
    private static BlockPos partner(BlockGetter world, BlockPos pos, BlockState state, Direction face) {
        Part part = profile(world, pos, state, face);
        Part mate = switch (part) {
            case BOTTOM -> Part.TOP;
            case TOP -> Part.BOTTOM;
            case MIDDLE -> Part.CROWN;
            case CROWN -> Part.MIDDLE;
            default -> null;
        };
        if (mate == null) return null;
        var other = part == Part.BOTTOM || part == Part.MIDDLE ? pos.above() : pos.below();
        var candidate = world.getBlockState(other);
        return matchesFace(state, candidate, face) && profile(world, other, candidate, face) == mate ? other : null;
    }

    private static boolean rejoin(Level world, BlockPos pos, BlockState state) {
        var joined = join(state, world.getBlockState(pos.below()), world.getBlockState(pos.above()));
        return joined != state && world.setBlock(pos, joined, Block.UPDATE_CLIENTS);
    }

    @Override
    public void onPlace(BlockState state, Level world, BlockPos pos, BlockState oldState, boolean notify) {
        if (world.isClientSide) return;
        // The debug stick uses FORCE_STATE. Restore the edited cell's role,
        // or refresh its old and new neighbours if the role stayed the same.
        // Each actual role change propagates through normal vertical updates.
        if (oldState.is(this) && (faceMask(oldState) != faceMask(state)
                || !oldState.getValue(LAYERS).equals(state.getValue(LAYERS)))) {
            if (rejoin(world, pos, state)) return;
            for (var side : Direction.Plane.VERTICAL) {
                var at = pos.relative(side);
                var neighbour = world.getBlockState(at);
                if (matches(oldState, neighbour) || matches(state, neighbour)) rejoin(world, at, neighbour);
            }
        }
        // Check the resulting pair even when editing part or facing brings
        // the two halves back together.
        if (!state.hasProperty(INLAY)) return;
        BlockPos other = partner(world, pos, state);
        if (other == null) return;
        var previous = world.getBlockState(other);
        if (previous.getValue(INLAY) != state.getValue(INLAY)) {
            world.setBlock(other, previous.setValue(INLAY, state.getValue(INLAY)), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    public static boolean hasVeneer(BlockState state) {
        if (!(state.getBlock() instanceof Inlaid panel)) return false;
        Part part = storedPart(state);
        return panel.style().equals("gothic") || part != Part.DADO && part != Part.EXTRA;
    }

    static boolean canToggle(BlockState state, Direction face, boolean sneaking, ItemStack main, ItemStack off) {
        return hasVeneer(state) && panelFace(state, face) != null
                && PrimaryUse.available(state, sneaking, main, off);
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        InteractionHand hand = InteractionHand.MAIN_HAND;
        if (hand != InteractionHand.MAIN_HAND || !canToggle(state, hit.getDirection(), player.isShiftKeyDown(),
                player.getMainHandItem(), player.getOffhandItem())) {
            return InteractionResult.PASS;
        }
        if (world.isClientSide) return InteractionResult.SUCCESS;
        Direction covered = panelFace(state, hit.getDirection());
        BlockPos other = partner(world, pos, state, covered);
        if (player.isSpectator() || !player.mayBuild() || !world.mayInteract(player, pos)
                || other != null && !world.mayInteract(player, other)) return InteractionResult.FAIL;
        boolean next = !inlay(world, pos, state, covered);
        var changed = state.setValue(INLAY, next);
        if (other != null) {
            var mate = world.getBlockState(other);
            if (inlay(mate) != next) world.setBlock(other, mate.setValue(INLAY, next), Block.UPDATE_ALL);
        }
        // A matching head can have synchronised the foot already.
        if (world.getBlockState(pos) != changed && !world.setBlock(pos, changed, Block.UPDATE_ALL)) return InteractionResult.FAIL;
        player.displayClientMessage(Component.translatable(inlay(changed) ? "oikos.inlay.on" : "oikos.inlay.off"), true);
        return InteractionResult.CONSUME;
    }
}
