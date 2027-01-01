package com.oliver.oikos;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.function.BiConsumer;

/** The block stores one ERYDON section. Only structural edits reselect the
 * affected run. Terrain workers, light propagation and collision never scan it. */
public abstract class JoineryBlock extends FurnitureBlock {
    public final String wood, style, form;
    public static final IntegerProperty LAYERS = BlockStateProperties.LAYERS;
    public static final int LEFT = 1, RIGHT = 2, ABOVE = 4, BELOW = 8;
    // Keep 1.0.37's three jamb values readable until the run is next edited.
    private static final int FIRST = 3;
    private static final ThreadLocal<Set<BlockPos>> TURNING = new ThreadLocal<>();
    private final JoineryLayout layout;
    private final IntegerProperty section;

    static JoineryBlock create(Properties settings, String wood, String style, String kind) {
        boolean layered = kind.equals("arch_layer");
        String form = layered ? "arch" : kind;
        var layout = JoineryLayout.forDesign(style, form);
        var property = IntegerProperty.create("jamb", 0, FIRST + layout.size() - 1);
        return new JoineryBlock(settings, wood, style, form, layout, property) {
            @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
                builder.add(FACING, property);
                if (layered) builder.add(LAYERS);
            }
        };
    }

    private JoineryBlock(Properties settings, String wood, String style, String form,
                         JoineryLayout layout, IntegerProperty section) {
        super(settings.noOcclusion().dynamicShape());
        this.wood = wood;
        this.style = style;
        this.form = form;
        this.layout = layout;
        this.section = section;
        var initial = defaultBlockState().setValue(FACING, Direction.NORTH).setValue(section, 0);
        registerDefaultState(initial.hasProperty(LAYERS) ? initial.setValue(LAYERS, 1) : initial);
    }

    public static int depth(BlockState state) {
        return state.hasProperty(LAYERS) ? state.getValue(LAYERS) : 8;
    }

    @Nullable BlockState grow(BlockState state, Direction side, ItemStack item, boolean direct, boolean sneak) {
        // BlockItem also probes the next cell when the targeted face cannot grow.
        int layers = depth(state);
        if (sneak || !direct || layers >= 8 || !item.is(asItem()) || side != state.getValue(FACING)) return null;
        return state.setValue(LAYERS, layers + 1);
    }

    private @Nullable BlockState grow(BlockState state, BlockPlaceContext context) {
        return grow(state, context.getClickedFace(), context.getItemInHand(), context.replacingClickedOnBlock(),
                context.isSecondaryUseActive());
    }

    @Override public boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        return state.hasProperty(LAYERS) ? grow(state, context) != null : super.canBeReplaced(state, context);
    }

    @Override public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        var side = context.getClickedFace();
        var pos = context.getClickedPos();
        if (defaultBlockState().hasProperty(LAYERS)) {
            var existing = context.getLevel().getBlockState(pos);
            if (existing.is(this)) return grow(existing, context);
        }
        var support = context.getLevel().getBlockState(pos.relative(side.getOpposite()));
        return placement(side, context.getHorizontalDirection(), support);
    }

    BlockState placement(Direction side, Direction player, BlockState support) {
        var state = defaultBlockState();
        if (support.is(this) && support.getValue(FACING).getAxis() != side.getAxis())
            return state.setValue(FACING, support.getValue(FACING));
        if (state.hasProperty(LAYERS)) {
            // Arch facing points out of the wall. Vertical boards store their anchor instead.
            if (support.getBlock() instanceof WoodLayerBlock board && board.kind() == WoodLayerBlock.Kind.VERTICAL
                    && support.getValue(FACING).getAxis() != side.getAxis())
                return state.setValue(FACING, support.getValue(FACING).getOpposite());
            if (side.getAxis().isHorizontal()) return state.setValue(FACING, side);
        }
        return state.setValue(FACING, player.getOpposite());
    }

    @Override public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override public BlockState mirror(BlockState state, Mirror mirror) {
        if (mirror == Mirror.NONE || !state.hasProperty(LAYERS)) return super.mirror(state, mirror);
        int part = state.getValue(section);
        int reversed = part >= FIRST ? FIRST + layout.reflected(part - FIRST)
                : part == LEFT ? RIGHT : part == RIGHT ? LEFT : 0;
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING))).setValue(section, reversed);
    }

    private static boolean same(BlockState a, BlockState b) {
        return b != null && b.is(a.getBlock()) && a.getValue(FACING) == b.getValue(FACING);
    }

    static BlockState read(BlockGetter view, BlockPos pos) {
        if (view instanceof Level world && (!world.isInWorldBounds(pos) || !world.hasChunkAt(pos))) return null;
        return view.getBlockState(pos);
    }

    // The same Modern section can be a one-row niche or the crown of a taller run.
    // Only a free bottom edge needs a timber floor. A solid support owns its own top.
    public static VoxelShape exposedAlcoveBase(BlockGetter world, BlockPos pos, BlockState state) {
        if (world == null || pos == null) return Shapes.block();
        var below = pos.below();
        var support = read(world, below);
        if (support == null || support.isAir()) return Shapes.block();
        if (same(state, support)) return Shapes.empty();
        var cover = support.getFaceOcclusionShape(world, below, Direction.UP);
        if (cover.isEmpty()) return Shapes.block();
        if (Block.isShapeFullBlock(cover)) return Shapes.empty();
        return Shapes.join(Shapes.block(), cover, BooleanOp.ONLY_FIRST);
    }

    @Override public void onPlace(BlockState state, Level world, BlockPos pos, BlockState old, boolean notify) {
        if (world.isClientSide || same(state, old) || turning(pos)) return;
        reflow(world, pos, state, new HashSet<>(), (at, next) ->
                world.setBlock(at, next, UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE));
    }

    @Override public void onRemove(BlockState state, Level world, BlockPos pos, BlockState next, boolean moved) {
        super.onRemove(state, world, pos, next, moved);
        if (world.isClientSide || same(state, next) || turning(pos)) return;
        var visited = new HashSet<BlockPos>();
        var right = state.getValue(FACING).getCounterClockWise();
        for (var side : new Direction[]{right, right.getOpposite(), Direction.DOWN, Direction.UP}) {
            reflow(world, pos.relative(side), state, visited, (at, update) ->
                    world.setBlock(at, update, UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE));
        }
    }

    private static boolean turning(BlockPos pos) {
        var editing = TURNING.get();
        return editing != null && editing.contains(pos);
    }

    // A single pillar can turn by a quarter. Wider assemblies must reverse
    // in their own plane or every column would become an isolated pillar.
    boolean editFacing(BookshelfDoorBlock.PanelAccess world, BlockPos seed, Direction requested) {
        if (!world.inBounds(seed) || !world.loaded(seed)) return false;
        var start = world.state(seed);
        if (!start.is(this)) return false;
        var right = start.getValue(FACING).getCounterClockWise();
        var directions = new Direction[]{right, right.getOpposite(), Direction.UP, Direction.DOWN};
        var pending = new ArrayDeque<BlockPos>();
        var seen = new HashSet<BlockPos>();
        var before = new LinkedHashMap<BlockPos,BlockState>();
        pending.add(seed.immutable());
        boolean wide = false;
        while (!pending.isEmpty()) {
            var at = pending.remove();
            if (!seen.add(at) || !world.inBounds(at)) continue;
            if (!world.loaded(at)) return false;
            var state = world.state(at);
            if (!same(start,state)) continue;
            if (!world.mayModify(at)) return false;
            wide |= column(seed,at,right) != 0;
            before.put(at,state);
            for (var dir : directions) pending.add(at.relative(dir));
        }
        Direction front = wide ? start.getValue(FACING).getOpposite() : requested;
        var updates = new LinkedHashMap<BlockPos, BlockState>();
        arrange(before.keySet(),seed,front,(at, value) ->
                updates.put(at,before.get(at).setValue(FACING,front).setValue(section,FIRST+value)));
        var previous = TURNING.get();
        TURNING.set(before.keySet());
        try {
            for (var edit : updates.entrySet()) {
                var at = edit.getKey();
                if (world.loaded(at) && world.state(at) == before.get(at) && world.set(at,edit.getValue())) continue;
                for (var undo : updates.entrySet()) {
                    var pos = undo.getKey();
                    if (pos.equals(at)) break;
                    if (world.loaded(pos) && world.state(pos) == undo.getValue()) world.set(pos,before.get(pos));
                }
                return false;
            }
            return true;
        } finally {
            if (previous == null) TURNING.remove();
            else TURNING.set(previous);
        }
    }

    // Horizontal neighbours and the cells above/below share one wall plane.
    // Separate islands after a removal must each select their own edge sections.
    void reflow(BlockGetter world, BlockPos seed, BlockState state, Set<BlockPos> visited,
                BiConsumer<BlockPos,BlockState> write) {
        var right = state.getValue(FACING).getCounterClockWise();
        var directions = new Direction[]{right, right.getOpposite(), Direction.UP, Direction.DOWN};
        var pending = new ArrayDeque<BlockPos>();
        var cells = new HashSet<BlockPos>();
        pending.add(seed.immutable());
        while (!pending.isEmpty()) {
            var at = pending.remove();
            if (visited.contains(at) || !same(state, read(world,at))) continue;
            visited.add(at);
            cells.add(at);
            for (var dir : directions) pending.add(at.relative(dir));
        }
        if (cells.isEmpty()) return;
        arrange(cells,seed,state.getValue(FACING),(at, index) -> {
            var old = read(world, at);
            if (!same(state, old)) return;
            var next = old.setValue(section, FIRST + index);
            if (next != old) write.accept(at, next);
        });
    }

    private void arrange(Set<BlockPos> cells, BlockPos seed, Direction front, BiConsumer<BlockPos,Integer> select) {
        var right = front.getCounterClockWise();
        int first = 0, last = 0, bottom = seed.getY(), top = bottom;
        for (var at : cells) {
            int col = column(seed, at, right);
            first = Math.min(first, col);
            last = Math.max(last, col);
            top = Math.max(top, at.getY());
            bottom = Math.min(bottom, at.getY());
        }
        int width = last - first + 1, height = top - bottom + 1;
        boolean hearth = true;
        if (form.equals("surround") && width >= 3 && height >= 3) {
            for (int x = first; x <= last; x++) {
                if (!cells.contains(seed.relative(right, x).atY(bottom))) {
                    hearth = false;
                    break;
                }
            }
        }
        if (form.equals("alcove")) {
            // Alcoves partition each row independently. Leave a final pair
            // of doubles when a run of triples would end in a single.
            for (var at : cells) {
                if (cells.contains(at.relative(right.getOpposite()))) continue;
                int length = 1;
                while (cells.contains(at.relative(right, length))) length++;
                for (int i = 0; i < length; ) {
                    int remaining = length - i;
                    int span = remaining == 4 ? 2 : Math.min(3, remaining);
                    for (int x = 0; x < span; x++) {
                        var cell = at.relative(right, i + x);
                        int y = cells.contains(cell.above()) ? 1 : 0;
                        int h = y + (cells.contains(cell.below()) ? 2 : 1);
                        select.accept(cell, layout.select(span, h, x, y, true));
                    }
                    i += span;
                }
            }
            return;
        }
        for (var at : cells) {
            int x = column(seed, at, right) - first;
            int w = width;
            if (form.equals("arch")) {
                // Both families start another arch after six columns. Georgian
                // segments are counted from the opposite end of the run.
                boolean georgian = style.equals("georgian");
                if (georgian) x = width - 1 - x;
                w = Math.min(6, width - x / 6 * 6);
                x = georgian ? w - 1 - x % 6 : x % 6;
            }
            select.accept(at, layout.select(w, height, x, top - at.getY(), hearth));
        }
    }

    private static int column(BlockPos origin, BlockPos at, Direction right) {
        return (at.getX() - origin.getX()) * right.getStepX() + (at.getZ() - origin.getZ()) * right.getStepZ();
    }

    // Legacy and positionless previews use only the adjacent cells. This also
    // keeps old one-sided jambs usable before the first edit selects the run.
    private static int links(BlockGetter world, BlockPos pos, BlockState state) {
        var left = state.getValue(FACING).getClockWise();
        return (same(state, read(world, pos.relative(left))) ? LEFT : 0)
                | (same(state, read(world, pos.relative(left.getOpposite()))) ? RIGHT : 0);
    }

    @Override public BlockState updateShape(BlockState state, Direction side, BlockState neighbour,
                                                         LevelAccessor world, BlockPos pos, BlockPos neighbourPos) {
        if (state.getValue(section) >= FIRST || form.equals("alcove") || side == Direction.DOWN) return state;
        int code = links(world,pos,state);
        if (code == 0) {
            var above = read(world,pos.above());
            if (same(state, above) && above.getValue(section) < FIRST) code = above.getValue(section);
        }
        return state.setValue(section, code == 3 ? 0 : code);
    }

    public static int mask(BlockGetter world, BlockPos pos, BlockState state) {
        if (world == null || state == null || pos == null) return 0;
        var frame = (JoineryBlock) state.getBlock();
        int mask = links(world,pos,state);
        var above = read(world,pos.above());
        if (same(state, above)) {
            int old = above.getValue(frame.section);
            if (mask == 0 && old < FIRST && !frame.form.equals("alcove")) mask = old;
            mask |= ABOVE;
        }
        if (same(state, read(world,pos.below()))) mask |= BELOW;
        return mask;
    }

    public int index(BlockState state) { return state.getValue(section) - FIRST; }

    public int index(BlockState state, BlockGetter world, BlockPos pos) {
        int index = index(state);
        if (index >= 0) return index;
        int mask = mask(world,pos,state);
        int x = mask & LEFT, y = (mask & ABOVE) / ABOVE;
        return layout.select(1 + x + (mask & RIGHT) / RIGHT, 1 + y + (mask & BELOW) / BELOW, x, y, true);
    }

    int jamb(BlockState state) { return layout.jamb(index(state)); }

    public int sections() { return layout.size(); }
    public String[] meshes(int index) { return layout.meshes(index); }

    @Override public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return layout.shape(index(state,world,pos),state.getValue(FACING),false,depth(state));
    }

    public static VoxelShape shadow(BlockState state, BlockGetter world, BlockPos pos) {
        var frame = (JoineryBlock) state.getBlock();
        return frame.layout.shape(frame.index(state,world,pos), state.getValue(FACING),true,depth(state));
    }

    @Override
    public VoxelShape getOcclusionShape(BlockState state, BlockGetter world, BlockPos pos) {
        // Never resolve a legacy jamb from its neighbours during lighting.
        int fixed = index(state);
        return fixed < 0 ? Shapes.empty() : layout.shape(fixed, state.getValue(FACING), false, depth(state));
    }

    @Override public boolean propagatesSkylightDown(BlockState state, BlockGetter world, BlockPos pos) {
        // A few wide arch corners are completely solid. Neither those nor
        // the legacy preview path may query the world during light propagation.
        int fixed = index(state);
        return state.getFluidState().isEmpty() && (fixed < 0
                || !Block.isShapeFullBlock(layout.shape(fixed, state.getValue(FACING), false, depth(state))));
    }

    @Override public int getLightBlock(BlockState state, BlockGetter world, BlockPos pos) { return 0; }

    @Override public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        var shape = getCollisionShape(state,world,pos,context);
        // Void sections can be removed with the matching item or debug stick.
        // Leave the opening targetable through both faces of a recessed door.
        if (!shape.isEmpty() || !(context.isHoldingItem(asItem()) || context.isHoldingItem(Items.DEBUG_STICK))) return shape;
        return depth(state) == 8 ? Shapes.block() : box(state.getValue(FACING),0,0,0,64,64,8 * depth(state));
    }

    static VoxelShape box(Direction front, double x1, double y1, double z1, double x2, double y2, double z2) {
        return switch (front) {
            case NORTH -> Shapes.box(1-x2/64, y1/64, 1-z2/64, 1-x1/64, y2/64, 1-z1/64);
            case SOUTH -> Shapes.box(x1/64, y1/64, z1/64, x2/64, y2/64, z2/64);
            case WEST -> Shapes.box(1-z2/64, y1/64, x1/64, 1-z1/64, y2/64, x2/64);
            case EAST -> Shapes.box(z1/64, y1/64, 1-x2/64, z2/64, y2/64, 1-x1/64);
            default -> throw new IllegalArgumentException();
        };
    }
}
