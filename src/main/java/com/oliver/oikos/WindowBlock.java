package com.oliver.oikos;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.InteractionHand;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;

import java.util.ArrayList;

/** ERYDON casements in timber. Only the authored controls are saved. Each style
 * chooses its head, leaves and bottom rail from the local row at mesh time. */
public abstract class WindowBlock extends FurnitureBlock {
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    public static final EnumProperty<Glass> GLASS = EnumProperty.create("glass", Glass.class);
    public static final EnumProperty<SillSide> SILL_SIDE = EnumProperty.create("sill_side", SillSide.class);
    public static final int FRAME_DEPTH_PIXELS = 4;

    public enum SillSide implements StringRepresentable {
        OUTWARD("outward"), INWARD("inward"), NONE("none");
        private final String id;
        SillSide(String id) { this.id = id; }
        @Override public String getSerializedName() { return id; }
    }

    public enum Glass implements StringRepresentable {
        NORMAL("normal"), TWO_WAY("two_way"), TWO_WAY_REVERSED("two_way_reversed");
        private final String id;
        Glass(String id) { this.id = id; }
        @Override public String getSerializedName() { return id; }
        public boolean isTwoWay() { return this != NORMAL; }

        public boolean mirrorsFace(Direction outside, Direction face, int tintIndex) {
            return tintIndex == 0 && isTwoWay() && face == (this == TWO_WAY_REVERSED ? outside.getOpposite() : outside);
        }
    }

    static final ThreadLocal<BlockPos.MutableBlockPos> PROBE = ThreadLocal.withInitial(BlockPos.MutableBlockPos::new);
    private static final ThreadLocal<Boolean> SYNCING = new ThreadLocal<>();
    private static final Direction[] SIDES = Direction.values();
    public final String wood, style;

    WindowBlock(Properties settings, String wood, String style) {
        super(settings.noOcclusion().dynamicShape());
        this.wood = wood;
        this.style = style;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(OPEN, false)
                .setValue(GLASS, Glass.NORMAL).setValue(SILL_SIDE, SillSide.OUTWARD));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, OPEN, SILL_SIDE, GLASS);
    }

    @Override public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    // Lighting engines must never call into a neighbouring chunk for a dynamic outline.
    @Override public boolean propagatesSkylightDown(BlockState state, BlockGetter world, BlockPos pos) {
        return true;
    }

    /** Each turn occupies two wall planes. Connecting through a plane is only
     * possible along its width or height, never through the glass. */
    public static Direction secondaryFacing(BlockState state) {
        if (state.getBlock() instanceof WindowFrenchGeorgianBlock)
            return state.getValue(WindowFrenchGeorgianBlock.CORNER).secondaryFacing(state.getValue(FACING));
        return switch (state.getValue(WindowGothicBlock.JOIN)) {
            case CORNER_LEFT -> state.getValue(FACING).getCounterClockWise();
            case CORNER_RIGHT -> state.getValue(FACING).getClockWise();
            default -> null;
        };
    }

    // Chunk render snapshots are safe to read. Live server queries may only
    // inspect already loaded neighbours from the server thread.
    static BlockState read(BlockGetter view, BlockPos pos) {
        if (view instanceof ServerLevel server && server.getServer() != null) {
            if (!server.getServer().isSameThread()) return Blocks.AIR.defaultBlockState();
            var chunk = server.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            return chunk == null ? Blocks.AIR.defaultBlockState() : chunk.getBlockState(pos);
        }
        return view.getBlockState(pos);
    }

    static boolean matches(BlockState other, Block block, Direction face) {
        return other.is(block) && (other.getValue(FACING) == face || secondaryFacing(other) == face);
    }

    private static boolean joined(BlockState state, Direction side, BlockState other) {
        Direction primary = state.getValue(FACING), secondary = secondaryFacing(state);
        return (side.getAxis() != primary.getAxis() && matches(other, state.getBlock(), primary))
                || (secondary != null && side.getAxis() != secondary.getAxis() && matches(other, state.getBlock(), secondary));
    }

    abstract BlockState turn(BlockState state, boolean right);
    abstract BlockState hinged(BlockState state, BlockState source, boolean left);

    @Override public boolean canBeReplaced(BlockState state, BlockPlaceContext ctx) {
        return ctx.getItemInHand().is(asItem()) && corner(state, ctx) != null;
    }

    private BlockState corner(BlockState state, BlockPlaceContext ctx) {
        return corner(ctx.getLevel(), ctx.getClickedPos(), state, ctx.getClickedFace(), ctx.getHorizontalDirection().getOpposite(),
                ctx.replacingClickedOnBlock(), ctx.isSecondaryUseActive());
    }

    BlockState corner(BlockGetter world, BlockPos pos, BlockState state, Direction side, Direction preferred,
                      boolean direct, boolean sneaking) {
        if (sneaking || secondaryFacing(state) != null || direct && side.getAxis().isVertical()) return null;
        Direction requested = !direct && side.getAxis().isHorizontal() ? side : preferred;
        var face = state.getValue(FACING);
        if (requested.getAxis() == face.getAxis() || matches(read(world, pos.relative(requested)), this, face)) return null;
        return turn(state, requested == face.getClockWise());
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        var world = ctx.getLevel();
        var pos = ctx.getClickedPos();
        var current = world.getBlockState(pos);
        if (current.is(this)) return corner(current, ctx);
        return placement(world, pos, ctx.getClickedFace(), ctx.getHorizontalDirection().getOpposite(),
                ctx.getClickLocation(), world.hasNeighborSignal(pos));
    }

    BlockState placement(BlockGetter world, BlockPos pos, Direction side, Direction preferred, Vec3 hit, boolean powered) {
        var support = read(world, pos.relative(side.getOpposite()));
        var face = side.getAxis().isHorizontal() ? side : preferred;
        Direction layer = layerFace(support);
        if (layer != null && side.getAxis() != layer.getAxis()) face = layer;

        BlockState source = support;
        Direction plane = support.is(this) ? connectedFace(support, side, face) : null;
        if (plane == null) {
            for (Direction offset : SIDES) {
                var other = read(world, pos.relative(offset));
                if (!other.is(this)) continue;
                Direction candidate = connectedFace(other, offset, face);
                if (candidate != null && candidate.getAxis() == face.getAxis()) {
                    source = other;
                    plane = candidate;
                    break;
                }
            }
        }
        if (plane != null) face = plane;
        var state = defaultBlockState().setValue(FACING, face);
        if (plane != null && secondaryFacing(source) == null) return source;
        state = plane == null ? state.setValue(OPEN, powered) : controls(state, source);
        return hinged(state, plane == null ? null : source, leftHinge(world, pos, face, hit));
    }

    private static Direction connectedFace(BlockState other, Direction offset, Direction preferred) {
        var main = other.getValue(FACING);
        var secondary = secondaryFacing(other);
        if (offset.getAxis().isVertical())
            return secondary != null && preferred.getAxis() == secondary.getAxis() ? secondary : main;
        return offset.getAxis() == main.getAxis() ? secondary : main;
    }

    /** Window facing points to the occupied boundary. Panelling stores the opposite, growth direction. */
    static Direction layerFace(BlockState state) {
        if (LayerSupport.depth(state) * 2 != FRAME_DEPTH_PIXELS) return null;
        if (state.getBlock() instanceof PanellingBlock)
            return PanellingBlock.singleWall(state) ? state.getValue(FACING).getOpposite() : null;
        if (state.getBlock() instanceof WoodLayerBlock layer)
            return layer.kind() == WoodLayerBlock.Kind.VERTICAL ? state.getValue(FACING) : null;
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (!id.getNamespace().equals("erydon")) return null;
        if (id.getPath().endsWith("_layer_vertical") && state.hasProperty(FACING)) return state.getValue(FACING);
        if (!id.getPath().endsWith("_layer_multiface")) return null;
        Direction only = null;
        for (var side : SIDES) {
            var property = state.getBlock().getStateDefinition().getProperty(side.getSerializedName());
            if (!(property instanceof BooleanProperty face) || !state.getValue(face)) continue;
            if (only != null || side.getAxis().isVertical()) return null;
            only = side;
        }
        return only;
    }

    private static boolean leftHinge(BlockGetter world, BlockPos pos, Direction facing, Vec3 hit) {
        Direction right = facing.getClockWise();
        int score = 0;
        for (int i = 0; i < 2; i++) {
            var r = pos.above(i).relative(right);
            var l = pos.above(i).relative(right.getOpposite());
            if (read(world, r).isSolidRender(world, r)) score++;
            if (read(world, l).isSolidRender(world, l)) score--;
        }
        if (score != 0) return score > 0;
        double x = hit.x - pos.getX() - .5, z = hit.z - pos.getZ() - .5;
        return x * right.getStepX() + z * right.getStepZ() < 0;
    }

    @Override public void playerDestroy(Level world, Player player, BlockPos pos, BlockState state,
                                      BlockEntity entity, ItemStack tool) {
        super.playerDestroy(world, player, pos, state, entity, tool);
        if (!world.isClientSide && !player.getAbilities().instabuild && secondaryFacing(state) != null)
            popResource(world, pos, new ItemStack(this));
    }

    @Override public InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        InteractionHand hand = InteractionHand.MAIN_HAND;
        if (player.isShiftKeyDown() || hit.getDirection().getAxis().isVertical()
                || !PrimaryUse.available(state, player, hand)) return InteractionResult.PASS;
        if (world.isClientSide) return InteractionResult.SUCCESS;
        boolean open = !state.getValue(OPEN);
        if (player.isSpectator() || !player.mayBuild()
                || !edit(new BookshelfDoorBlock.ServerPanel(world, player, false), pos, state.setValue(OPEN, open)))
            return InteractionResult.FAIL;
        world.playSound(null, pos, open ? SoundEvents.WOODEN_DOOR_OPEN : SoundEvents.WOODEN_DOOR_CLOSE,
                SoundSource.BLOCKS, 1, 1);
        world.gameEvent(player, open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, pos);
        return InteractionResult.CONSUME;
    }

    private static BlockState controls(BlockState state, BlockState settings) {
        return state.setValue(OPEN, settings.getValue(OPEN)).setValue(GLASS, settings.getValue(GLASS)).setValue(SILL_SIDE, settings.getValue(SILL_SIDE));
    }

    @Override public void setPlacedBy(Level world, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(world, pos, state, placer, stack);
        if (world.isClientSide) return;
        // Most placements already inherit all controls. Walk the run only on a bridge.
        for (var side : SIDES) {
            var other = read(world, pos.relative(side));
            if (joined(state, side, other) && controls(other, state) != other) {
                change(new BookshelfDoorBlock.ServerPanel(world, placer instanceof Player p ? p : null, false),
                        pos, state, true, placer instanceof Player);
                break;
            }
        }
    }

    @Override public void onPlace(BlockState state, Level world, BlockPos pos, BlockState old, boolean notify) {
        super.onPlace(state, world, pos, old, notify);
        if (world.isClientSide || !old.is(this) || SYNCING.get() != null || controls(old, state) == old) return;
        change(new BookshelfDoorBlock.ServerPanel(world, null, true), pos, state, true, false);
    }

    @Override public void neighborChanged(BlockState state, Level world, BlockPos pos, Block block, BlockPos from, boolean notify) {
        // Redstone forces opening. Removing power leaves the manual setting alone.
        if (!world.isClientSide && !state.getValue(OPEN) && SYNCING.get() == null && world.hasNeighborSignal(pos))
            change(new BookshelfDoorBlock.ServerPanel(world, null, false), pos, state.setValue(OPEN, true), false, false);
    }

    static boolean edit(BookshelfDoorBlock.PanelAccess world, BlockPos seed, BlockState next) {
        return change(world, seed, next, false, true);
    }

    private record Cell(BlockPos pos, BlockState before) {}
    private record Edit(BlockState settings, int rotation, boolean open, boolean glass, boolean sill) {
        BlockState apply(BlockState state) {
            if (rotation != 0) state = state.setValue(FACING, Direction.from2DDataValue(state.getValue(FACING).get2DDataValue() + rotation));
            if (open) state = state.setValue(OPEN, settings.getValue(OPEN));
            if (glass) state = state.setValue(GLASS, settings.getValue(GLASS));
            if (sill) state = state.setValue(SILL_SIDE, settings.getValue(SILL_SIDE));
            return state;
        }
    }

    private static boolean change(BookshelfDoorBlock.PanelAccess world, BlockPos seed, BlockState next,
                                  boolean reconcile, boolean checkPermissions) {
        if (!world.inBounds(seed) || !world.loaded(seed) || SYNCING.get() != null) return false;
        var start = world.state(seed);
        if (!(start.getBlock() instanceof WindowBlock) || !next.is(start.getBlock())) return false;
        var cells = new ArrayList<Cell>();
        var seen = new LongOpenHashSet();
        cells.add(new Cell(seed.immutable(), start));
        seen.add(seed.asLong());
        var probe = new BlockPos.MutableBlockPos();
        boolean wide = false;
        for (int i = 0; i < cells.size(); i++) {
            var cell = cells.get(i);
            if (checkPermissions && !world.mayModify(cell.pos)) return false;
            for (var side : SIDES) {
                if (side.getAxis() == cell.before.getValue(FACING).getAxis() && secondaryFacing(cell.before) == null) continue;
                probe.setWithOffset(cell.pos, side);
                if (!world.inBounds(probe) || seen.contains(probe.asLong())) continue;
                if (!world.loaded(probe)) return false;
                var other = world.state(probe);
                // A corner rejected on one leg can be reached through its other leg later.
                if (!joined(cell.before, side, other)) continue;
                seen.add(probe.asLong());
                cells.add(new Cell(probe.immutable(), other));
                wide |= side.getAxis().isHorizontal();
            }
        }

        // A single column can turn by 90 degrees. A wider assembly must stay in
        // its plane. Preserve the relative orientation of each arm of a return.
        var front = start.getValue(FACING);
        var target = front == next.getValue(FACING) ? front : wide ? front.getOpposite() : next.getValue(FACING);
        int rotation = (target.get2DDataValue() - front.get2DDataValue()) & 3;
        var edit = new Edit(next, rotation, reconcile || start.getValue(OPEN) != next.getValue(OPEN),
                reconcile || start.getValue(GLASS) != next.getValue(GLASS), reconcile || start.getValue(SILL_SIDE) != next.getValue(SILL_SIDE));
        SYNCING.set(true);
        try {
            for (int i = 0; i < cells.size(); i++) {
                var cell = cells.get(i);
                var state = edit.apply(cell.before);
                if (world.loaded(cell.pos) && world.state(cell.pos) == cell.before
                        && (state == cell.before || world.set(cell.pos, state))) continue;
                // A neighbour callback can replace a cell. Restore only our own writes.
                for (int j = i - 1; j >= 0; j--) {
                    var original = cells.get(j);
                    var written = edit.apply(original.before);
                    if (written != original.before && world.loaded(original.pos) && world.state(original.pos) == written)
                        world.set(original.pos, original.before);
                }
                return false;
            }
            return true;
        } finally {
            SYNCING.remove();
        }
    }

    static int rotation(BlockState state) { return (state.getValue(FACING).get2DDataValue() + 2) & 3; }

    static VoxelShape turn(VoxelShape shape) {
        VoxelShape[] result = {Shapes.empty()};
        shape.forAllBoxes((x0, y0, z0, x1, y1, z1) -> result[0] = Shapes.or(result[0],
                Shapes.box(1 - z1, y0, x0, 1 - z0, y1, x1)));
        return result[0];
    }
}
