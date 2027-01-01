package com.oliver.oikos;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.LevelEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.function.Function;

/** The valve and the toilet lid are saved in the block state. Water is decorative. */
public class BathroomBlock extends FurnitureBlock {
    public static final BooleanProperty ON = BooleanProperty.create("on");
    public static final BooleanProperty SECONDARY = BooleanProperty.create("secondary");
    public static final BooleanProperty MIDDLE = BooleanProperty.create("middle");
    public static final BooleanProperty EXTENSION = BooleanProperty.create("extension");
    public static final BooleanProperty OPEN_BACK = BooleanProperty.create("open_back");
    public static final BooleanProperty PEDESTAL = BooleanProperty.create("pedestal");
    public static final BooleanProperty BRONZE = BooleanProperty.create("bronze");
    public static final BooleanProperty LARGE = BooleanProperty.create("large");
    /** Horizontal half-block shifts, as seen from in front of the basin. */
    public enum Offset implements StringRepresentable {
        CENTRE(0), LEFT(-32), RIGHT(32);
        final int units;
        Offset(int units) { this.units = units; }
        @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }
    public static final EnumProperty<Offset> OFFSET = EnumProperty.create("offset", Offset.class);
    public static int offsetUnits(BlockState state) { return state.getValue(OFFSET).units; }

    static final List<BooleanProperty> CONTROLS = List.of(ON, BRONZE, PEDESTAL, LARGE);
    public static final int LEFT = 1, RIGHT = 2, FRONT = 4, BACK = 8, COUNTER_DROP = 49;

    public enum Fixture {
        SHOWER("shower_cubicle"), BATH("bath"), SINK("sink"),
        TOILET("toilet"), BIDET("bidet");

        private final String id;

        Fixture(String id) {
            this.id = id;
        }

        private boolean expandable() {
            return this == SHOWER || this == BATH;
        }
    }

    private final String path;
    private final Fixture fixture;

    static BathroomBlock create(String style, Fixture fixture) {
        String path = style + "_" + fixture.id;
        Properties settings = Properties.of().noOcclusion().pushReaction(PushReaction.DESTROY)
                .mapColor(state -> state.hasProperty(BRONZE) && state.getValue(BRONZE) ? MapColor.GOLD : MapColor.SNOW)
                .sound(SoundType.CALCITE).strength(1.5f, 6f);
        return switch (fixture) {
            case BATH -> style.equals("georgian") ? new GeorgianBath(settings.dynamicShape(), path)
                    : new Pair(settings.dynamicShape(), path, fixture);
            case SHOWER -> new Shower(settings.dynamicShape(), path);
            case SINK -> new Sink(settings, path);
            default -> new BathroomBlock(settings, path, fixture);
        };
    }

    private BathroomBlock(Properties settings, String path, Fixture fixture) {
        super(settings);
        this.path = path;
        this.fixture = fixture;
        var state = defaultBlockState().setValue(FACING, Direction.NORTH).setValue(ON, false);
        if (state.hasProperty(SECONDARY)) state = state.setValue(SECONDARY, false);
        if (state.hasProperty(PEDESTAL)) state = state.setValue(PEDESTAL, true).setValue(LARGE, false).setValue(OFFSET, Offset.CENTRE);
        if (state.hasProperty(BRONZE)) state = state.setValue(BRONZE, false);
        if (state.hasProperty(MIDDLE)) state = state.setValue(MIDDLE, false).setValue(EXTENSION, false).setValue(OPEN_BACK, false);
        registerDefaultState(state);
    }

    public String path() {
        return path;
    }

    public Fixture fixture() {
        return fixture;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ON);
    }

    // Block builds its state manager before fixture is assigned.
    private static final class Sink extends BathroomBlock {
        Sink(Properties settings, String path) {
            super(settings, path, Fixture.SINK);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(PEDESTAL, LARGE, OFFSET);
        }
    }

    private static final class Shower extends Pair {
        Shower(Properties settings, String path) {
            super(settings, path, Fixture.SHOWER);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(MIDDLE, EXTENSION, OPEN_BACK);
        }

        // A section surrounded by taller panels can have no exposed geometry.
        // Keep its top selectable for placing and breaking, with no solid ceiling.
        private static final VoxelShape TARGET = Shapes.box(0, 63 / 64d, 0, 1, 1, 1);

        @Override
        public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
            var shape = super.getShape(state, world, pos, context);
            return shape.isEmpty() && !state.getValue(MIDDLE) ? TARGET : shape;
        }

        @Override
        public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
            return super.getShape(state, world, pos, context);
        }
    }

    private static final class GeorgianBath extends Pair {
        GeorgianBath(Properties settings, String path) {
            super(settings, path, Fixture.BATH);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(BRONZE);
        }
    }

    public static boolean isPaired(BlockState state) {
        return state.hasProperty(SECONDARY);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        var mirrored = rotate(state, mirror.getRotation(state.getValue(FACING)));
        // A reflection swaps viewer-left and viewer-right.
        if (fixture != Fixture.SINK || mirror == Mirror.NONE) return mirrored;
        return mirrored.setValue(OFFSET, switch (state.getValue(OFFSET)) {
            case LEFT -> Offset.RIGHT;
            case RIGHT -> Offset.LEFT;
            case CENTRE -> Offset.CENTRE;
        });
    }

    /** Local mesh and hitbox connections. Baths widen, showers also join front to back. */
    public static int joins(BlockGetter world, BlockPos pos, BlockState state) {
        if (world == null || pos == null || state == null || !(state.getBlock() instanceof BathroomBlock block)
                || !block.fixture.expandable()) return 0;
        var front = state.getValue(FACING);
        var left = front.getClockWise();
        int mask = (connects(state, read(world, pos.relative(left))) ? LEFT : 0)
                | (connects(state, read(world, pos.relative(left.getOpposite()))) ? RIGHT : 0);
        if (block.fixture == Fixture.SHOWER) {
            if (connects(state, read(world, pos.relative(front)))) mask |= FRONT;
            if (state.getValue(SECONDARY) && state.getValue(OPEN_BACK)
                    || connects(state, read(world, pos.relative(front.getOpposite())))) mask |= BACK;
        }
        return mask;
    }

    private static BlockState read(BlockGetter world, BlockPos pos) {
        if (world instanceof Level level) {
            if (!level.isInWorldBounds(pos)) return Blocks.AIR.defaultBlockState();
            if (level instanceof net.minecraft.server.level.ServerLevel server) {
                // Never wait on a queued chunk load, including during off-thread map renders.
                if (!server.getServer().isSameThread()) return null;
                var chunk = server.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
                return chunk == null ? null : chunk.getBlockState(pos);
            }
            if (!level.hasChunkAt(pos)) return null;
        }
        return world.getBlockState(pos);
    }

    private static boolean connects(BlockState state, BlockState other) {
        return other != null && other.is(state.getBlock()) && isPaired(state) && isPaired(other)
                && other.getValue(FACING) == state.getValue(FACING)
                && other.getValue(SECONDARY) == state.getValue(SECONDARY);
    }

    /** The middle bay owns the tap. For even widths the left middle bay
     * renders it over the seam, with each side owning half the hitbox. */
    public enum BathTap {
        NONE, CENTRE, RIGHT_EDGE, LEFT_EDGE;

        public boolean outlet() { return this == CENTRE || this == RIGHT_EDGE; }

        public static BathTap at(BlockGetter world, BlockPos pos, BlockState state) {
            if (world == null || pos == null) return CENTRE;
            return locate(p -> read(world, p), pos, state, world instanceof Level ? 4096 : 64);
        }

        public static BathTap locate(Function<BlockPos, BlockState> lookup, BlockPos pos, BlockState state, int radius) {
            Direction left = state.getValue(FACING).getClockWise(), right = left.getOpposite();
            BlockPos.MutableBlockPos l = pos.mutable(), r = pos.mutable();
            // Map and model previews can return this very state at every
            // coordinate. Never assume that a run in a BlockView has an end.
            for (int distance = 1; distance <= radius; distance++) {
                boolean a = connects(state, lookup.apply(l.move(left)));
                boolean b = connects(state, lookup.apply(r.move(right)));
                if (a && b) continue;
                if (!a && !b) return CENTRE;
                if (a) return connects(state, lookup.apply(l.move(left))) ? NONE : LEFT_EDGE;
                return connects(state, lookup.apply(r.move(right))) ? NONE : RIGHT_EDGE;
            }
            // Without an edge there is no evidence of a centre.
            return NONE;
        }
    }

    /** Direction to the other cell of a shower or bath. */
    public static Direction partnerSide(BlockState state) {
        Direction front = state.getValue(FACING);
        Direction axis = switch (((BathroomBlock) state.getBlock()).fixture) {
            case SHOWER -> Direction.UP;
            case BATH -> front.getOpposite();
            default -> throw new IllegalArgumentException("Not a two-block fixture");
        };
        return state.getValue(SECONDARY) ? axis.getOpposite() : axis;
    }

    private static boolean matches(BlockState state, BlockState other) {
        return connects(state.cycle(SECONDARY), other);
    }

    // No fixture fills a cube. Lighting must never follow a joined bath or shower
    // across a chunk boundary to compute the neighbour-dependent outline.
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
        Profile profile = Profile.FACING_SHAPES[state.getValue(FACING).get2DDataValue()];
        return switch (fixture) {
            case SHOWER -> profile.showers[state.getValue(MIDDLE) ? 2 : state.getValue(SECONDARY) ? 1 : 0][joins(world, pos, state)];
            case BATH -> state.getValue(SECONDARY)
                    ? profile.rear[BathTap.at(world, pos, state).ordinal()][joins(world, pos, state)]
                    : profile.baths[state.hasProperty(BRONZE) ? 1 : 0][joins(world, pos, state)];
            case SINK -> profile.sinks[state.getValue(LARGE) ? 1 : 0][state.getValue(OFFSET).ordinal()][state.getValue(PEDESTAL) ? 1 : 0];
            case TOILET -> profile.toilets[state.getValue(ON) ? 1 : 0];
            case BIDET -> profile.bidet;
        };
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var world = new Server(context.getLevel(), context.getPlayer());
        var pos = context.getClickedPos();
        var facing = context.getHorizontalDirection().getOpposite();
        if (fixture == Fixture.SHOWER && context.getClickedFace().getAxis().isHorizontal()) {
            var side = world.state(pos.relative(context.getClickedFace().getOpposite()));
            if (side != null && side.is(this) && !side.getValue(SECONDARY)) facing = side.getValue(FACING);
        }
        return placement(world, pos, facing);
    }

    BlockState placement(Access world, BlockPos pos, Direction facing) {
        var state = defaultBlockState().setValue(FACING, facing);
        if (state.hasProperty(PEDESTAL)) {
            var below = world.state(pos.below());
            boolean counter = below != null && (below.getBlock() instanceof TableBlock
                    || below.getBlock() instanceof CabinetBlock);
            return state.setValue(PEDESTAL, !counter);
        }
        if (fixture == Fixture.TOILET && !world.clear(pos, state)) return null;
        if (fixture == Fixture.SHOWER) {
            var changes = ShowerColumn.add(world, pos, state);
            return changes == null ? null : changes.get(0).after();
        }
        if (!fixture.expandable()) return state;
        var extension = extension(world, pos, state);
        return extension == null ? null : extension.state;
    }

    private record Extension(BlockState state, List<Change> changes) {}

    private static boolean joinsAlong(BlockState state, Direction side) {
        return state.getValue(FACING).getAxis() != side.getAxis();
    }

    // A new bay inherits any water or bronze finish. Only a bridge between
    // differently set neighbours needs to preflight the whole connected group.
    private static Extension extension(Access world, BlockPos pos, BlockState state) {
        boolean wet = false, dry = false, bronze = false, white = false;
        var mateSide = partnerSide(state);
        for (var side : Direction.Plane.HORIZONTAL) {
            if (!joinsAlong(state, side)) continue;
            var next = pos.relative(side);
            var adjacent = world.state(next);
            var mate = world.state(next.relative(mateSide));
            if (adjacent == null || mate == null || connects(state, adjacent) != matches(state, mate)) return null;
            if (!connects(state, adjacent)) continue;
            wet |= adjacent.getValue(ON);
            dry |= !adjacent.getValue(ON);
            if (state.hasProperty(BRONZE)) {
                bronze |= adjacent.getValue(BRONZE);
                white |= !adjacent.getValue(BRONZE);
            }
        }
        state = state.setValue(ON, wet);
        if (state.hasProperty(BRONZE)) state = state.setValue(BRONZE, bronze);
        List<Change> changes = wet && dry || bronze && white ? plan(world, pos, state, null) : List.of();
        return changes == null ? null : new Extension(state, changes);
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        InteractionHand hand = InteractionHand.MAIN_HAND;
        // Matching fittings use placement. PairItem resolves shower ends and the tray.
        if (!PrimaryUse.available(state, player, hand)) return InteractionResult.PASS;
        BooleanProperty property = ON;
        if (player.isShiftKeyDown()) {
            if (!state.hasProperty(PEDESTAL) || !player.getMainHandItem().isEmpty()
                    || !player.getOffhandItem().isEmpty()) return InteractionResult.PASS;
            property = PEDESTAL;
        }
        return operate(world, pos, state, player, property);
    }

    private static InteractionResult operate(Level world, BlockPos pos, BlockState state, Player player,
                                        BooleanProperty property) {
        if (world.isClientSide) return InteractionResult.SUCCESS;
        if (!toggle(world, pos, state, player, property)) return InteractionResult.FAIL;
        world.playSound(null, pos, SoundEvents.LEVER_CLICK,
                SoundSource.BLOCKS, .25f, state.getValue(property) ? .65f : .8f);
        return InteractionResult.CONSUME;
    }

    /** Normal interaction and vanilla debug-stick edits use the same group preflight. */
    public static boolean toggle(Level world, BlockPos pos, BlockState state, Player player,
                                 BooleanProperty property) {
        if (property == null || player.isSpectator() || !player.mayBuild()) return false;
        return toggle(new Server(world, player), pos, state, property);
    }

    static boolean toggle(Access world, BlockPos pos, BlockState state, BooleanProperty property) {
        return property != null && apply(world, plan(world, pos, state, property));
    }

    static boolean headroom(BlockGetter world, BlockPos pos, BlockState target) {
        // Like a Daedalon decoration, a basin owns only its anchor. The rim and
        // taps may project into other cells without checking or claiming them.
        if (((BathroomBlock) target.getBlock()).fixture != Fixture.TOILET) return true;
        var up = pos.above();
        if (world instanceof Level level && !level.isInWorldBounds(up)) return false;
        var above = read(world, up);
        return above != null && (above.isAir() || !Shapes.joinIsNotEmpty(
                target.getCollisionShape(world, pos).move(0, -1, 0), above.getCollisionShape(world, up),
                BooleanOp.AND));
    }

    interface Access {
        BlockState state(BlockPos pos); // null when unloaded
        boolean mayModify(BlockPos pos);
        boolean clear(BlockPos pos, BlockState target);
        boolean set(BlockPos pos, BlockState target);
        boolean stage(BlockPos pos, BlockState target);
        void publish(BlockPos pos, BlockState before);
    }

    private record Server(Level world, Player player) implements Access {
        public BlockState state(BlockPos pos) { return read(world, pos); }
        public boolean mayModify(BlockPos pos) {
            return world.isInWorldBounds(pos) && world.getWorldBorder().isWithinBounds(pos) && world.hasChunkAt(pos)
                    && (player == null || world.mayInteract(player, pos));
        }
        public boolean clear(BlockPos pos, BlockState target) {
            return headroom(world, pos, target) && world.isUnobstructed(target, pos, CollisionContext.empty());
        }
        public boolean set(BlockPos pos, BlockState target) {
            return world.setBlock(pos, target, Block.UPDATE_ALL);
        }
        // As for BedroomItem, notify neighbours only once all pieces exist.
        public boolean stage(BlockPos pos, BlockState target) {
            return world.setBlock(pos, target, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_IMMEDIATE);
        }
        public void publish(BlockPos pos, BlockState before) {
            world.blockUpdated(pos, before.getBlock());
            before.updateIndirectNeighbourShapes(world, pos, Block.UPDATE_CLIENTS);
            world.getBlockState(pos).updateNeighbourShapes(world, pos, Block.UPDATE_CLIENTS);
        }
    }

    record Change(BlockPos pos, BlockState before, BlockState after) {}

    // Inspect every cell and both ends before writing. A missing chunk could
    // conceal more of the run. For a new bridge (null property), propagate
    // its inherited settings without toggling or touching the new section.
    static List<Change> plan(Access world, BlockPos pos, BlockState state, BooleanProperty property) {
        if (property != null && !state.hasProperty(property)) return null;
        return plan(world, pos, state, property, property == null ? state : state.cycle(property));
    }

    static boolean applyOptions(Level world, net.minecraft.server.level.ServerPlayer player, BlockPos pos, BlockState old, BlockState next) {
        if (!isPaired(old) && !old.hasProperty(MIDDLE)) {
            return headroom(world, pos, next) && world.setBlock(pos, next, Block.UPDATE_ALL);
        }
        var access = new Server(world, player);
        for (var control : CONTROLS) {
            if (old.hasProperty(control) && old.getValue(control) != next.getValue(control))
                return apply(access, plan(access, pos, old, control, next));
        }
        return false;
    }

    private static List<Change> plan(Access world, BlockPos pos, BlockState state, BooleanProperty property, BlockState target) {
        if (property != null && (!CONTROLS.contains(property) || !state.hasProperty(property)
                || world.state(pos) != state)) return null;
        if (state.hasProperty(MIDDLE)) return property == ON ? ShowerColumn.water(world, pos, state) : null;
        var changes = new ArrayList<Change>();
        if (property != null && !checkSection(world, changes, pos, state, target)) return null;
        if (!((BathroomBlock) state.getBlock()).fixture.expandable()) return changes;
        // Only baths reach this step. Their sections join across the width.
        var seen = new HashSet<BlockPos>();
        var pending = new ArrayDeque<BlockPos>();
        seen.add(pos);
        pending.add(pos);
        var mateSide = partnerSide(state);
        while (!pending.isEmpty()) {
            var current = pending.removeFirst();
            for (var side : Direction.Plane.HORIZONTAL) {
                if (!joinsAlong(state, side)) continue;
                var next = current.relative(side);
                if (!seen.add(next)) continue;
                var section = world.state(next);
                if (section == null) return null;
                if (!connects(state, section)) {
                    var edge = world.state(next.relative(mateSide));
                    if (edge == null || matches(state, edge)) return null;
                    continue;
                }
                if (!checkSection(world, changes, next, section, target)) return null;
                pending.addLast(next);
            }
        }
        return changes;
    }

    private static boolean checkSection(Access world, List<Change> changes, BlockPos pos, BlockState state,
                                        BlockState target) {
        if (!checkCell(world, changes, pos, state, target)) return false;
        if (!isPaired(state)) return true;
        var other = pos.relative(partnerSide(state));
        var mate = world.state(other);
        return matches(state, mate) && checkCell(world, changes, other, mate, target.cycle(SECONDARY));
    }

    private static boolean checkCell(Access world, List<Change> changes, BlockPos pos, BlockState state,
                                     BlockState target) {
        if (!world.mayModify(pos)) return false;
        if (state != target) changes.add(new Change(pos, state, target));
        return true;
    }

    static boolean apply(Access world, List<Change> changes) {
        if (changes == null) return false;
        if (!changes.isEmpty() && changes.get(0).before().hasProperty(MIDDLE)) {
            return ShowerColumn.commit(world, changes);
        }
        for (int i = 0; i < changes.size(); i++) {
            var c = changes.get(i);
            var now = world.state(c.pos);
            // A normal neighbour update may already have switched the mate.
            if (now == c.after || now == c.before && world.set(c.pos, c.after)) continue;
            for (int j = i - 1; j >= 0; j--) {
                var old = changes.get(j);
                if (world.state(old.pos) == old.after) world.set(old.pos, old.before);
            }
            return false;
        }
        return true;
    }

    BlockItem item(Item.Properties settings) {
        return this instanceof Pair || fixture == Fixture.SINK ? new PairItem(this, settings) : new BlockItem(this, settings);
    }

    static final class PairItem extends BlockItem {
        private PairItem(BathroomBlock block, Item.Properties settings) {
            super(block, settings);
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            var player = context.getPlayer();
            if (((BathroomBlock) getBlock()).fixture == Fixture.SHOWER) {
                var world = new Server(context.getLevel(), player);
                var pos = context.getClickedPos();
                var clicked = world.state(pos);
                var side = context.getClickedFace();
                if (clicked != null && clicked.is(getBlock()) && side != Direction.DOWN) {
                    // The tray remains a usable upward target even where the
                    // head is out of reach. Side clicks place a new tray.
                    var anchor = side == Direction.UP ? ShowerColumn.top(world, pos, clicked)
                            : ShowerColumn.floor(world, pos, clicked);
                    if (anchor == null || !world.mayModify(anchor.relative(side))) return InteractionResult.FAIL;
                    var next = BlockPlaceContext.at(new BlockPlaceContext(context), anchor.relative(side), side);
                    return next.replacingClickedOnBlock() ? place(next) : InteractionResult.FAIL;
                }
            }
            return super.useOn(context);
        }

        @Override
        protected boolean placeBlock(BlockPlaceContext context, BlockState state) {
            // Vanilla would apply these overrides only to the first half after placement.
            var tag = context.getItemInHand().get(net.minecraft.core.component.DataComponents.BLOCK_STATE);
            if (tag != null) {
                for (var property : state.getProperties()) {
                    String name = property.getName();
                    if (tag.properties().containsKey(name) && !state.getValue(property).toString().equals(tag.properties().get(name))) return false;
                }
            }
            if (!isPaired(state)) return super.placeBlock(context, state);
            var world = context.getLevel();
            return assemble(new Server(world, context.getPlayer()), context.getClickedPos(), state, !world.isClientSide);
        }
    }

    // A failed placement must leave no half fixture and must not consume the item.
    static boolean assemble(Access world, BlockPos pos, BlockState state, boolean propagate) {
        if (state.hasProperty(MIDDLE)) {
            var changes = ShowerColumn.add(world, pos, state);
            return changes != null && changes.get(0).after() == state && ShowerColumn.commit(world, changes);
        }
        if (!isPaired(state) || state.getValue(SECONDARY)) return false;
        var other = pos.relative(partnerSide(state));
        var first = world.state(pos);
        var second = world.state(other);
        if (first == null || second == null || !world.mayModify(pos) || !world.mayModify(other)) return false;
        List<Change> changes = List.of();
        if (propagate && ((BathroomBlock) state.getBlock()).fixture.expandable()) {
            var extension = extension(world, pos, state);
            if (extension == null || extension.state != state) return false;
            changes = extension.changes;
        }
        return writePair(world, new Change(pos, first, state),
                new Change(other, second, state.cycle(SECONDARY)), changes);
    }

    private static boolean writePair(Access world, Change a, Change b, List<Change> changes) {
        if (world.state(a.pos) != a.before || !world.stage(a.pos, a.after)) return false;
        boolean placed = world.state(b.pos) == b.before && world.stage(b.pos, b.after);
        if (!placed || world.state(a.pos) != a.after || world.state(b.pos) != b.after || !apply(world, changes)) {
            if (placed && world.state(b.pos) == b.after) world.stage(b.pos, b.before);
            if (world.state(a.pos) == a.after) world.stage(a.pos, a.before);
            return false;
        }
        world.publish(a.pos, a.before);
        world.publish(b.pos, b.before);
        return true;
    }

    private static class Pair extends BathroomBlock {
        Pair(Properties settings, String path, Fixture fixture) {
            super(settings, path, fixture);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(SECONDARY);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            BlockState primary = super.getStateForPlacement(context);
            if (primary == null || !isPaired(primary) || primary.getValue(SECONDARY)) return primary;
            Level world = context.getLevel();
            BlockPos other = context.getClickedPos().relative(partnerSide(primary));
            return world.hasChunkAt(other) && BedroomItem.canExtend(context, other, primary.cycle(SECONDARY))
                    ? primary : null;
        }

        @Override
        public BlockState updateShape(BlockState state, Direction side, BlockState neighbor,
                                                    LevelAccessor world, BlockPos pos, BlockPos neighborPos) {
            if (state.hasProperty(MIDDLE)) return ShowerColumn.neighbour(state, side, neighbor);
            if (!isPaired(state)) return state.setValue(SECONDARY, false);
            if (side != partnerSide(state)) return state;
            return matches(state, neighbor) ? neighbor.cycle(SECONDARY) : Blocks.AIR.defaultBlockState();
        }

        @Override
        public void onPlace(BlockState state, Level world, BlockPos pos, BlockState oldState, boolean notify) {
            // A shower can have several layers. Never mirror its structural flags onto another layer.
            if (state.hasProperty(MIDDLE)) return;
            // External tools can skip normal neighbour updates. Mirror the valve
            // but avoid detaching a half from an existing partner.
            if (world.isClientSide || !oldState.is(this) || !isPaired(oldState) || !isPaired(state)) return;
            BlockPos other = pos.relative(partnerSide(oldState));
            if (!world.hasChunkAt(other)) return;
            BlockState mate = world.getBlockState(other);
            if (!matches(oldState, mate)) return;
            int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            if (partnerSide(state) != partnerSide(oldState)) {
                if (!matches(state, read(world, pos.relative(partnerSide(state))))) {
                    world.setBlock(pos, oldState, flags);
                }
            } else if (mate != state.cycle(SECONDARY)) {
                world.setBlock(other, state.cycle(SECONDARY), flags);
            }
        }

        @Override
        public BlockState playerWillDestroy(Level world, BlockPos pos, BlockState state, Player player) {
            if (!world.isClientSide && player.isCreative() && state.hasProperty(MIDDLE)) {
                ShowerColumn.creativeBreak(new Server(world, player), pos, state);
            } else if (!world.isClientSide && player.isCreative() && isPaired(state) && state.getValue(SECONDARY)) {
                // Prevent the other half of a bath dropping in creative.
                BlockPos other = pos.relative(partnerSide(state));
                BlockState primary = world.getBlockState(other);
                if (matches(state, primary)) {
                    world.setBlock(other, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                    world.levelEvent(player, LevelEvent.PARTICLES_DESTROY_BLOCK, other, Block.getId(primary));
                }
            }
            return super.playerWillDestroy(world, pos, state, player);
        }
    }

    /** The same north-facing profile is rotated once and shared across the three styles. */
    private static final class Profile {
        static final Profile[] FACING_SHAPES = new Profile[4];
        static {
            for (var front : Direction.Plane.HORIZONTAL) FACING_SHAPES[front.get2DDataValue()] = new Profile(front);
        }

        private final Direction front;
        private final VoxelShape[][] showers = new VoxelShape[3][16];
        private final VoxelShape[][] baths = new VoxelShape[2][4];
        private final VoxelShape[][] rear = new VoxelShape[BathTap.values().length][4];
        private final VoxelShape[][][] sinks = new VoxelShape[2][Offset.values().length][2];
        private final VoxelShape[] toilets = new VoxelShape[2];
        private final VoxelShape bidet;

        Profile(Direction front) {
            this.front = front;
            for (int mask = 0; mask < 16; mask++) {
                showers[0][mask] = shower(false, false, mask);
                showers[1][mask] = shower(true, false, mask);
                showers[2][mask] = shower(true, true, mask);
            }
            for (int mask = 0; mask < 4; mask++) {
                baths[0][mask] = bath(false, false, mask);
                baths[1][mask] = bath(false, true, mask);
                var shell = bath(true, false, mask);
                for (var tap : BathTap.values()) {
                    int x = tap == BathTap.RIGHT_EDGE ? 64 : tap == BathTap.LEFT_EDGE ? 0 : 32;
                    rear[tap.ordinal()][mask] = tap == BathTap.NONE ? shell : Shapes.or(shell,
                            box(Math.max(0, x - 12), 38, 51, Math.min(64, x + 12), 45, 62),
                            box(Math.max(0, x - 3), 44, 42, Math.min(64, x + 3), 52, 61));
                }
            }
            for (int i = 0; i < 2; i++) {
                for (var offset : Offset.values()) {
                    sinks[0][offset.ordinal()][i] = sink(32 + offset.units, 28, 9, i == 1);
                    sinks[1][offset.ordinal()][i] = sink(32 + offset.units, 48, 14, i == 1);
                }
                toilets[i] = toilet(i == 1);
            }
            bidet = bidet();
        }

        // The model runs left to right as seen by the player. Looking south
        // at a north-facing fixture, this means decreasing world X.
        VoxelShape box(double left, double y, double z, double right, double y2, double z2) {
            double x = 1 - right / 64;
            double x2 = 1 - left / 64;
            y /= 64;
            z /= 64;
            y2 /= 64;
            z2 /= 64;
            return switch (front) {
                case NORTH -> Shapes.box(x, y, z, x2, y2, z2);
                case EAST -> Shapes.box(1 - z2, y, x, 1 - z, y2, x2);
                case SOUTH -> Shapes.box(1 - x2, y, 1 - z2, 1 - x, y2, 1 - z);
                case WEST -> Shapes.box(z, y, 1 - x2, z2, y2, 1 - x);
                default -> throw new IllegalArgumentException("Fixtures face horizontally");
            };
        }

        VoxelShape shower(boolean upper, boolean middle, int mask) {
            boolean rear = (mask & BACK) == 0;
            int end = rear ? 61 : 64;
            var walls = rear ? box(0, 0, 61, 64, 64, 64) : Shapes.empty();
            if ((mask & LEFT) == 0) walls = Shapes.or(walls, box(0, 0, 0, 3, 64, end));
            if ((mask & RIGHT) == 0) walls = Shapes.or(walls, box(61, 0, 0, 64, 64, end));
            if (middle) return rear ? Shapes.or(walls, box(30, 0, 55, 34, 64, 61)) : walls;
            if (upper) {
                return rear ? Shapes.or(walls, box(21, 57, 19, 43, 60, 41),
                        box(30, 0, 55, 34, 63, 61), box(30, 59, 30, 34, 63, 55)) : walls;
            }
            var tray = Shapes.or(walls, box(0, 0, 0, 64, 4, end));
            if ((mask & FRONT) == 0) tray = Shapes.or(tray, box(0, 4, 0, 64, 5, 4));
            return rear ? Shapes.or(tray, box(21, 59, 52, 43, 67, 61)) : tray;
        }

        VoxelShape bath(boolean back, boolean rolled, int mask) {
            boolean left = (mask & LEFT) == 0, right = (mask & RIGHT) == 0;
            int x = left ? 2 : 0, endX = right ? 62 : 64;
            int z = back ? 0 : 2, endZ = back ? 62 : 64;
            var shell = Shapes.or(box(x, 0, z, endX, 11, endZ),
                    back ? box(x, 11, 56, endX, 38, 62) : box(x, 11, 2, endX, rolled ? 41 : 38, 8));
            if (back) shell = Shapes.or(shell, box(x, 34, 53, endX, 38, 56));
            if (left) shell = Shapes.or(shell, box(2, 11, z, 8, 38, endZ));
            if (right) shell = Shapes.or(shell, box(56, 11, z, 62, 38, endZ));
            if (rolled && left) shell = Shapes.or(shell, box(2, 38, 8, 8, 41, 13));
            if (rolled && right) shell = Shapes.or(shell, box(56, 38, 8, 62, 41, 13));
            return shell;
        }

        VoxelShape sink(int center, int width, int base, boolean pedestal) {
            int drop = pedestal ? 0 : COUNTER_DROP;
            int handles = width == 48 ? 18 : 14;
            var basin = Shapes.or(box(center - width, 49 - drop, 15, center + width, 64 - drop, 61),
                    box(center - handles, 64 - drop, 51, center + handles, 70 - drop, 59),
                    box(center - 3, 70 - drop, 34, center + 3, 76 - drop, 58));
            return pedestal ? Shapes.or(basin, box(center - base, 0, 30, center + base, 49, 48)) : basin;
        }

        VoxelShape bowl(int rise) {
            return Shapes.or(box(21, 0, 18, 43, 15 + rise, 60), box(15, 15 + rise, 6, 49, 29 + rise, 61));
        }

        VoxelShape toilet(boolean open) {
            var lid = open ? box(16, 52, 41, 48, 86, 45) : box(16, 52, 6, 48, 55, 45);
            return Shapes.or(bowl(23), box(14, 52, 46, 50, 85.15, 61),
                    box(29, 85.15, 50, 35, 86, 56), lid);
        }

        VoxelShape bidet() {
            return Shapes.or(bowl(23), box(21, 52, 49, 43, 58, 56), box(29, 58, 28, 35, 64, 55));
        }
    }
}
