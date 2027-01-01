package com.oliver.oikos;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;

import java.util.ArrayList;

/** A connected panel keeps its placement side and can be operated from either room. */
public final class BookshelfDoorBlock extends BookshelfBlock {
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    public static final BooleanProperty SWING_BACK = BooleanProperty.create("swing_back");
    public static final int LEFT = 1, RIGHT = 2, TOP = 4, BOTTOM = 8;
    private static final int ALL = LEFT | RIGHT | TOP | BOTTOM;
    private static final DoorFrames[] FRAMES = frames();
    private static final ThreadLocal<BlockPos.MutableBlockPos> FRAME_PROBE = ThreadLocal.withInitial(BlockPos.MutableBlockPos::new);
    private final BookshelfBlock shelf;

    public BookshelfDoorBlock(Properties settings) {
        this(settings, null);
    }

    public BookshelfDoorBlock(Properties settings, BookshelfBlock shelf) {
        // The rear of the cell is a passage even when the door is shut.
        super(settings.dynamicShape().noOcclusion()
                .isRedstoneConductor((state, world, pos) -> false)
                .isSuffocating((state, world, pos) -> false)
                .isViewBlocking((state, world, pos) -> false)
                .isValidSpawn((state, world, pos, type) -> false));
        this.shelf = shelf;
        registerDefaultState(defaultBlockState().setValue(OPEN, false).setValue(SWING_BACK, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(OPEN, SWING_BACK);
    }

    public boolean matches(Block block) {
        return shelf == block;
    }

    public static boolean isOpen(BlockState state) {
        return isDoor(state) && state.getValue(OPEN);
    }

    public static boolean isDoor(BlockState state) {
        return state != null && (state.getBlock() instanceof BookshelfDoorBlock || state.getBlock() instanceof PanelDoorBlock);
    }

    public static boolean reversed(BlockState state) {
        return state.hasProperty(SWING_BACK) && state.getValue(SWING_BACK);
    }

    public static Direction openingSide(BlockState state) {
        Direction front = state.getValue(FACING);
        return state.getValue(OPEN) && reversed(state) ? front.getOpposite() : front;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return alignPlacement(super.getStateForPlacement(context), context.getLevel(), context.getClickedPos(),
                context.getClickedFace());
    }

    static BlockState alignPlacement(BlockState placed, BlockGetter world, BlockPos pos, Direction clickedFace) {
        // A deliberate stack inherits the clicked door even when the player stands side-on.
        Direction first = clickedFace == Direction.DOWN ? Direction.UP : Direction.DOWN;
        Direction left = placed.getValue(FACING).getClockWise();
        var probe = new BlockPos.MutableBlockPos();
        for (Direction side : new Direction[]{first, first.getOpposite(), left, left.getOpposite()}) {
            probe.setWithOffset(pos, side);
            if (world instanceof Level level && (!level.isInWorldBounds(probe) || !level.hasChunkAt(probe))) continue;
            BlockState neighbour = world.getBlockState(probe);
            boolean stacked = side == first && clickedFace.getAxis().isVertical() && neighbour.is(placed.getBlock());
            if (stacked || samePanel(placed, neighbour)) return placed.setValue(FACING, openingSide(neighbour));
        }
        return placed;
    }

    public static boolean samePanel(BlockState a, BlockState b) {
        if (b == null || !isDoor(a) || !b.is(a.getBlock())) return false;
        if (a.getBlock() instanceof PanelDoorBlock) return a.getValue(FACING) == b.getValue(FACING)
                && a.getValue(PanelDoorBlock.OFFSET) == b.getValue(PanelDoorBlock.OFFSET);
        return a.getValue(FACING).getAxis() == b.getValue(FACING).getAxis();
    }

    /** Frame bits are relative to the chosen front, even for a reversed neighbour. */
    public static int frameMask(BlockState state, BlockGetter world, BlockPos pos) {
        if (world == null || pos == null) return ALL;
        Direction left = state.getValue(FACING).getClockWise();
        var probe = FRAME_PROBE.get();
        int mask = ALL;
        if (continues(state, world, probe.setWithOffset(pos, left))) mask &= ~LEFT;
        if (continues(state, world, probe.setWithOffset(pos, left.getOpposite()))) mask &= ~RIGHT;
        if (continues(state, world, probe.setWithOffset(pos, Direction.UP))) mask &= ~TOP;
        if (continues(state, world, probe.setWithOffset(pos, Direction.DOWN))) mask &= ~BOTTOM;
        return mask;
    }

    private static boolean continues(BlockState state, BlockGetter world, BlockPos pos) {
        if (world instanceof Level level && (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos))) return false;
        BlockState neighbour = world.getBlockState(pos);
        return samePanel(state, neighbour) && state.getValue(OPEN).equals(neighbour.getValue(OPEN));
    }

    private record Frame(VoxelShape casing, VoxelShape collision) {}
    private record DoorFrames(Frame closed, Frame[] open) {}

    public static int reversed(int mask) {
        return (mask & (TOP | BOTTOM)) | (mask & LEFT) << 1 | (mask & RIGHT) >> 1;
    }

    private static DoorFrames[] frames() {
        var frames = new DoorFrames[4];
        for (Direction front : Direction.Plane.HORIZONTAL) {
            var slab = part(front, 0, 0, 64, 64);
            var top = part(front, 0, 61, 64, 64);
            var bottom = part(front, 0, 0, 64, 3);
            boolean leftLow = front.getClockWise().getAxisDirection() == Direction.AxisDirection.NEGATIVE;
            var left = leftLow ? part(front, 0, 0, 3, 64) : part(front, 61, 0, 64, 64);
            var right = leftLow ? part(front, 61, 0, 64, 64) : part(front, 0, 0, 3, 64);
            // Both jambs in one cell put the single leaf on the left of the swing side.
            var leaves = new VoxelShape[]{Shapes.empty(), leaf(front, leftLow, DoorSwing.WIDE),
                    leaf(front, !leftLow, DoorSwing.WIDE), leaf(front, leftLow, DoorSwing.NARROW)};
            var open = new Frame[ALL + 1];
            for (int mask = 0; mask <= ALL; mask++) {
                var shape = Shapes.or(
                        (mask & LEFT) != 0 ? left : Shapes.empty(),
                        (mask & RIGHT) != 0 ? right : Shapes.empty(),
                        (mask & TOP) != 0 ? top : Shapes.empty(),
                        (mask & BOTTOM) != 0 ? bottom : Shapes.empty());
                var leaf = leaves[mask & (LEFT | RIGHT)];
                open[mask] = new Frame(shape, leaf.isEmpty() ? shape
                        : Shapes.joinUnoptimized(shape, leaf, BooleanOp.OR));
            }
            frames[front.get2DDataValue()] = new DoorFrames(new Frame(slab, slab), open);
        }
        return frames;
    }

    private static VoxelShape leaf(Direction side, boolean low, DoorSwing swing) {
        boolean ns = side.getAxis() == Direction.Axis.Z;
        boolean positive = side == Direction.EAST || side == Direction.SOUTH;
        if (swing == DoorSwing.NARROW) {
            // A 90-degree leaf sits completely outside the passage, flush with the jamb.
            double x = low ? 3 / 64.0 - DoorSwing.DEPTH : 61 / 64.0;
            double z = positive ? 1 : -swing.width;
            return ns ? Shapes.box(x, 0, z, x + DoorSwing.DEPTH, 1, z + swing.width)
                    : Shapes.box(z, 0, x, z + swing.width, 1, x + DoorSwing.DEPTH);
        }
        double end = swing.width * swing.sin + DoorSwing.DEPTH * swing.cos;
        var shape = Shapes.empty();
        // Intersect the rotated rectangle with 1/16-block strips parallel to the
        // wall. The extrema of across = cos*s - sin*t occur at maximum t and s.
        for (double d0 = 0; d0 < end; d0 += 1 / 16.0) {
            double d1 = Math.min(d0 + 1 / 16.0, end);
            double tMax = Math.min(DoorSwing.DEPTH, d1 / swing.cos);
            double sMax = Math.min(swing.width, d1 / swing.sin);
            double sMin = Math.max(0, (d0 - tMax * swing.cos) / swing.sin);
            double tMin = Math.max(0, (d0 - sMax * swing.sin) / swing.cos);
            double a = 3 / 64.0 + swing.cos * sMin - swing.sin * tMax;
            double b = 3 / 64.0 + swing.cos * sMax - swing.sin * tMin;
            double x0 = low ? a : 1 - b, x1 = low ? b : 1 - a;
            double z0 = positive ? 1 + d0 : -d1, z1 = positive ? 1 + d1 : -d0;
            var strip = ns ? Shapes.box(x0, 0, z0, x1, 1, z1)
                    : Shapes.box(z0, 0, x0, z1, 1, x1);
            shape = Shapes.joinUnoptimized(shape, strip, BooleanOp.OR);
        }
        return shape;
    }

    // The closed case and every strip of its frame occupy the same front quarter.
    private static VoxelShape part(Direction front, double x, double y, double x2, double y2) {
        double z = front.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 - DoorSwing.DEPTH : 0;
        double z2 = z + DoorSwing.DEPTH;
        return front.getAxis() == Direction.Axis.Z
                ? Shapes.box(x / 64, y / 64, z, x2 / 64, y2 / 64, z2)
                : Shapes.box(z, y / 64, x / 64, z2, y2 / 64, x2 / 64);
    }

    private static Frame frame(BlockState state, BlockGetter world, BlockPos pos) {
        DoorFrames frames = FRAMES[openingSide(state).get2DDataValue()];
        if (!state.getValue(OPEN)) return frames.closed;
        int mask = frameMask(state, world, pos);
        if (state.getValue(SWING_BACK)) mask = reversed(mask);
        return frames.open[mask];
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return frame(state, world, pos).collision;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return frame(state, world, pos).collision;
    }

    @Override
    public VoxelShape getOcclusionShape(BlockState state, BlockGetter world, BlockPos pos) {
        // Open strips depend on the adjacent doorway. Do not resolve them
        // from a lighting worker while the adjacent chunk is waiting for light.
        return state.getValue(OPEN) ? Shapes.empty() : FRAMES[state.getValue(FACING).get2DDataValue()].closed.casing;
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter world, BlockPos pos) {
        return true;
    }

    @Override
    public int getLightBlock(BlockState state, BlockGetter world, BlockPos pos) {
        return 0;
    }

    @Override
    public float getShadeBrightness(BlockState state, BlockGetter world, BlockPos pos) {
        return 1.0f;
    }

    @Override
    public boolean isPathfindable(BlockState state, PathComputationType type) {
        return state.getValue(OPEN) && type != PathComputationType.WATER;
    }

    @Override
    public boolean isPossibleToRespawnInThis(BlockState state) {
        return state.getValue(OPEN);
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        InteractionHand hand = InteractionHand.MAIN_HAND;
        return useDoor(state, world, pos, player, hand, hit);
    }

    static InteractionResult useDoor(BlockState state, Level world, BlockPos pos, Player player,
                                InteractionHand hand, BlockHitResult hit) {
        if (hit.getDirection().getAxis().isVertical() || !PrimaryUse.available(state, player, hand))
            return InteractionResult.PASS;
        if (world.isClientSide) return InteractionResult.SUCCESS;
        if (!player.mayBuild() || !togglePanel(new ServerPanel(world, player, false), pos)) {
            return InteractionResult.FAIL;
        }
        boolean opening = !state.getValue(OPEN);
        world.playSound(null, pos, opening ? SoundEvents.WOODEN_DOOR_OPEN : SoundEvents.WOODEN_DOOR_CLOSE,
                SoundSource.BLOCKS, 1.0f, 1.0f);
        world.gameEvent(player, opening ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, pos);
        return InteractionResult.CONSUME;
    }

    interface PanelAccess {
        boolean inBounds(BlockPos pos);
        boolean loaded(BlockPos pos);
        BlockState state(BlockPos pos);
        boolean mayModify(BlockPos pos);
        boolean occupied(AABB closing);
        boolean set(BlockPos pos, BlockState state);
    }

    record ServerPanel(Level world, Player player, boolean forced) implements PanelAccess {
        public boolean inBounds(BlockPos pos) { return world.isInWorldBounds(pos); }
        public boolean loaded(BlockPos pos) { return world.hasChunkAt(pos); }
        public BlockState state(BlockPos pos) { return world.getBlockState(pos); }
        public boolean mayModify(BlockPos pos) { return world.mayInteract(player, pos); }

        public boolean occupied(AABB closing) {
            return !world.getEntitiesOfClass(LivingEntity.class, closing,
                    entity -> entity.isAlive() && !entity.isSpectator()).isEmpty();
        }

        public boolean set(BlockPos pos, BlockState state) {
            return world.setBlock(pos, state, forced ? Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE : Block.UPDATE_ALL);
        }
    }

    record Cell(BlockPos pos, BlockState before) {
        BlockState after(boolean opening, Direction swing) {
            if (before.getBlock() instanceof PanelDoorBlock) return before.setValue(OPEN, opening);
            // Align any reversed cells from old saves when the panel settles shut.
            return opening ? before.setValue(OPEN, true).setValue(SWING_BACK, before.getValue(FACING) != swing)
                    : before.setValue(OPEN, false).setValue(FACING, swing).setValue(SWING_BACK, false);
        }
    }

    static boolean togglePanel(PanelAccess world, BlockPos pos) {
        return editPanel(world, pos, null);
    }

    // An arch mount places the physical leaf in the reveal one block behind
    // the owner. Check the destination too, including on a wide facing flip.
    private static boolean mayReachReveal(PanelAccess world, BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof PanelDoorBlock)
                || !PanelDoorBlock.mount(state).recessed()) return true;
        var reveal = pos.relative(state.getValue(FACING).getOpposite());
        return world.inBounds(reveal) && world.loaded(reveal) && world.mayModify(reveal);
    }

    // Both callers preflight the backing cell with mayReachReveal before reading it.
    private static VoxelShape closingPanel(PanelAccess world, BlockPos pos, BlockState target) {
        if (PanelDoorBlock.fitted(target) || PanelDoorBlock.mount(target) != PanelDoorBlock.Mount.ARCH)
            return PanelDoorBlock.closed(target);
        return PanelDoorBlock.closed(target, world.state(pos.relative(target.getValue(FACING).getOpposite())));
    }

    static boolean editPanel(PanelAccess world, BlockPos pos, BlockState edit) {
        if (!world.inBounds(pos) || !world.loaded(pos)) return false;
        BlockState start = world.state(pos);
        if (!isDoor(start)) return false;
        boolean opening = !start.getValue(OPEN);
        Direction front = start.getValue(FACING);
        Direction left = front.getClockWise();
        Direction[] plane = {Direction.UP, Direction.DOWN, left, left.getOpposite()};
        var seen = new LongOpenHashSet();
        var panel = new ArrayList<Cell>();
        seen.add(pos.asLong());
        Cell anchor = new Cell(pos.immutable(), start);
        panel.add(anchor);

        // The growing list is also the traversal queue. An unloaded edge could hide
        // more of the same door, so preflight every reachable cell before writing.
        var probe = new BlockPos.MutableBlockPos();
        for (int i = 0; i < panel.size(); i++) {
            Cell cell = panel.get(i);
            // Old saves and pasted panels can mix facings. Pick a stable bottom
            // corner (Y, then Z, then X) regardless of which piece was clicked.
            if (cell.pos.compareTo(anchor.pos) < 0) anchor = cell;
            if (!world.mayModify(cell.pos) || !mayReachReveal(world, cell.pos, cell.before)) return false;
            for (Direction side : plane) {
                probe.setWithOffset(cell.pos, side);
                if (!world.inBounds(probe) || !seen.add(probe.asLong())) continue;
                if (!world.loaded(probe)) return false;
                var state = world.state(probe);
                if (samePanel(start, state)) panel.add(new Cell(probe.immutable(), state));
            }
        }

        Direction swing = openingSide(anchor.before);
        if (edit != null && edit.getValue(OPEN).equals(start.getValue(OPEN))) {
            // A quarter turn would split a wide doorway into unrelated columns.
            boolean wide = panel.stream().anyMatch(c -> c.pos.getX() != pos.getX() || c.pos.getZ() != pos.getZ());
            var target = wide && edit.getValue(FACING) != front ? edit.setValue(FACING, front.getOpposite()) : edit;
            if (target.getBlock() instanceof PanelDoorBlock) return remount(world, panel, target.setValue(PanelDoorBlock.FITTED, PanelDoorBlock.Fit.NONE));
            if (!target.getValue(OPEN)) {
                var closing = FRAMES[target.getValue(FACING).get2DDataValue()].closed.collision;
                for (Cell cell : panel) {
                    if (world.occupied(closing.bounds().move(cell.pos))) return false;
                }
            }
            return writePanel(world, panel, cell -> target);
        }
        if (!opening) {
            boolean flush = start.getBlock() instanceof PanelDoorBlock
                    && PanelDoorBlock.mount(start) == PanelDoorBlock.Mount.ARCH;
            VoxelShape slab = start.getBlock() instanceof PanelDoorBlock
                    ? closingPanel(world, pos, start)
                    : FRAMES[swing.get2DDataValue()].closed.collision;
            AABB closing = slab.bounds();
            // The slab fills each cell horizontally along the panel and vertically.
            // A solid rectangle needs just one entity query. Keep exact per-cell
            // checks for irregular doors so occupants in gaps never block closure.
            int x0 = pos.getX(), x1 = x0, z0 = pos.getZ(), z1 = z0;
            int y0 = anchor.pos.getY(), y1 = y0;
            boolean sameDepth = true;
            for (Cell cell : panel) {
                // A partial or mixed arch can seat the adjoining cells on different planes.
                if (flush && sameDepth && !cell.pos.equals(pos))
                    sameDepth = closingPanel(world, cell.pos, start) == slab;
                x0 = Math.min(x0, cell.pos.getX());
                x1 = Math.max(x1, cell.pos.getX());
                z0 = Math.min(z0, cell.pos.getZ());
                z1 = Math.max(z1, cell.pos.getZ());
                y1 = Math.max(y1, cell.pos.getY());
            }
            if (sameDepth && (long) (x1 - x0 + 1) * (y1 - y0 + 1) * (z1 - z0 + 1) == panel.size()) {
                if (world.occupied(new AABB(x0 + closing.minX, y0 + closing.minY, z0 + closing.minZ,
                        x1 + closing.maxX, y1 + closing.maxY, z1 + closing.maxZ))) return false;
            } else {
                for (Cell cell : panel) {
                    AABB box = sameDepth ? closing : closingPanel(world, cell.pos, start).bounds();
                    if (world.occupied(box.move(cell.pos))) return false;
                }
            }
        }
        return writePanel(world, panel, cell -> cell.after(opening, swing));
    }

    // A new offset or facing can join previously separate doors. The stick
    // uses FORCE_STATE, so include the new neighbours and reselect the vertical
    // carving from the final layout before committing any part of the edit.
    private static boolean remount(PanelAccess world, ArrayList<Cell> panel, BlockState target) {
        var left = target.getValue(FACING).getClockWise();
        var plane = new Direction[]{Direction.UP, Direction.DOWN, left, left.getOpposite()};
        var positions = new LongOpenHashSet();
        for (Cell cell : panel) positions.add(cell.pos.asLong());
        for (int i = 0; i < panel.size(); i++) {
            var pos = panel.get(i).pos;
            if (!mayReachReveal(world, pos, target)) return false;
            if (!target.getValue(OPEN) && world.occupied(closingPanel(world, pos, target).bounds().move(pos))) return false;
            for (var side : plane) {
                var at = pos.relative(side);
                if (!world.inBounds(at) || positions.contains(at.asLong())) continue;
                if (!world.loaded(at)) return false;
                var other = world.state(at);
                if (!samePanel(target, other)) continue;
                if (!world.mayModify(at)) return false;
                positions.add(at.asLong());
                panel.add(new Cell(at, other));
            }
        }
        return writePanel(world, panel, cell -> {
            var pos = cell.pos;
            boolean down = positions.contains(pos.below().asLong()), up = positions.contains(pos.above().asLong());
            return PanellingBlock.select(target, target, down, up,
                    down && positions.contains(pos.below(2).asLong()), up && positions.contains(pos.above(2).asLong()));
        });
    }

    static boolean writePanel(PanelAccess world, ArrayList<Cell> panel,
                                      java.util.function.Function<Cell, BlockState> next) {
        for (int i = 0; i < panel.size(); i++) {
            Cell cell = panel.get(i);
            BlockState after = next.apply(cell);
            if (world.loaded(cell.pos) && world.state(cell.pos) == cell.before
                    && (cell.before == after || world.set(cell.pos, after))) {
                continue;
            }
            // A neighbour update or write refusal must not leave half a panel toggled.
            // Only undo our own writes, preserving unrelated replacements.
            for (int j = i - 1; j >= 0; j--) {
                Cell old = panel.get(j);
                BlockState written = next.apply(old);
                if (old.before != written && world.loaded(old.pos) && world.state(old.pos) == written) {
                    world.set(old.pos, old.before);
                }
            }
            return false;
        }
        return true;
    }
}
