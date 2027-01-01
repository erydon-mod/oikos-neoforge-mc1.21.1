package com.oliver.oikos;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.InteractionHand;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

import static com.oliver.oikos.BookshelfDoorBlock.*;

/** A two-sided panel door. The leaf and casing share the same origin in 64ths. */
public final class PanelDoorBlock extends FurnitureBlock {
    public enum Mount implements StringRepresentable {
        // The owner sits outside the arch. ARCH aligns the front of the
        // timber with the jamb. REVEAL also tucks the projecting grip inside.
        CENTRE(32), FRONT(8), BACK(56), ARCH(68), REVEAL(73), ARCH_CENTRE(96);
        public final int depth;
        Mount(int depth) { this.depth = depth; }
        public boolean recessed() { return depth > 64; }
        public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    public static final EnumProperty<Mount> OFFSET = EnumProperty.create("offset", Mount.class);
    // Derived by the server after a structural edit. Keep the player's chosen
    // mount separately, so an incomplete arch can revert without losing it.
    // Keep the two original NBT values. The third records the projecting
    // Georgian face even where a wide arch has air behind the door.
    public enum Fit implements StringRepresentable {
        NONE("false"), STANDARD("true"), GEORGIAN("georgian");
        private final String id;
        Fit(String id) { this.id = id; }
        public String getSerializedName() { return id; }
    }
    public static final EnumProperty<Fit> FITTED = EnumProperty.create("fitted", Fit.class);

    public static boolean fitted(BlockState state) { return state.getValue(FITTED) != Fit.NONE; }

    public static final int RIM = 4, THICKNESS = 8;
    // Georgian plinths and crowns project four units beyond the block face.
    public static final int GEORGIAN_DEPTH = Mount.ARCH.depth - 4;
    // A single Georgian arch has two 9/64 shafts. Keep the hinge at 4/64
    // so the open leaf folds clear of the player's 0.6-block passage.
    public static int leafEdge(int depth, int mask, int rim) {
        return depth == GEORGIAN_DEPTH && (mask & (LEFT | RIGHT)) == (LEFT | RIGHT) ? 9 : rim;
    }
    private static final int GEORGIAN_SLOT = Mount.values().length;
    private static final VoxelShape[][][] SHAPES = new VoxelShape[4][GEORGIAN_SLOT + 1][];
    private static final java.util.concurrent.ConcurrentMap<Integer, VoxelShape[]> RECESSED =
            new java.util.concurrent.ConcurrentHashMap<>();

    static {
        for (var face : Direction.Plane.HORIZONTAL) {
            var rows = SHAPES[face.get2DDataValue()];
            for (var offset : Mount.values()) rows[offset.ordinal()] = frames(face, offset.depth, RIM);
            rows[GEORGIAN_SLOT] = frames(face, GEORGIAN_DEPTH, RIM);
        }
    }

    private static VoxelShape[] frames(Direction face, int depth, int rim) {
        var row = new VoxelShape[17];
        int z = depth - THICKNESS / 2;
        row[16] = box(face, 0, 64, 0, 64, z, z + THICKNESS);
        var left = box(face, 0, rim, 0, 64, z, z + THICKNESS);
        var right = box(face, 64 - rim, 64, 0, 64, z, z + THICKNESS);
        var lintel = box(face, 0, 64, 64 - RIM, 64, z, z + THICKNESS);
        for (int mask = 0; mask < 16; mask++) {
            var shape = Shapes.empty();
            if ((mask & TOP) != 0) shape = lintel;
            int edge = leafEdge(depth, mask, rim);
            if ((mask & LEFT) != 0) shape = Shapes.or(shape, edge == rim ? left :
                    box(face, 0, edge, 0, 64, z, z + THICKNESS));
            if ((mask & RIGHT) != 0) shape = Shapes.or(shape, edge == rim ? right :
                    box(face, 64 - edge, 64, 0, 64, z, z + THICKNESS));
            int sides = mask & (LEFT | RIGHT);
            if (sides != 0 && (rim == RIM || sides != (LEFT | RIGHT))) {
                int x = sides == RIGHT ? 64 - rim - THICKNESS : rim;
                int width = sides == (LEFT | RIGHT) ? 64 - edge * 2 : 64 - rim;
                int hinge = z - (edge - rim);
                int height = (mask & TOP) != 0 ? 64 - RIM : 64;
                shape = Shapes.or(shape, box(face, x, x + THICKNESS, 0, height, hinge - width, hinge));
            }
            row[mask] = shape;
        }
        return row;
    }

    public static Mount mount(BlockState state) {
        var choice = state.getValue(OFFSET);
        return choice == Mount.CENTRE && fitted(state) ? Mount.ARCH : choice;
    }

    private static BlockState behind(BlockGetter world, BlockPos pos, BlockState state) {
        if (world == null || pos == null || !mount(state).recessed()
                || world instanceof ServerLevel server && !server.getServer().isSameThread()) return null;
        return JoineryBlock.read(world, pos.relative(state.getValue(FACING).getOpposite()));
    }

    // Manual arch offsets can still follow the backing while the door is incomplete.
    private static boolean georgian(BlockState support, Direction front) {
        return "georgian".equals(ArchDoorFit.style(support)) && support.getValue(FACING).getAxis() == front.getAxis();
    }

    private static int depth(BlockState state, BlockState support) {
        var offset = mount(state);
        if (offset != Mount.ARCH) return offset.depth;
        return switch (state.getValue(FITTED)) {
            case GEORGIAN -> GEORGIAN_DEPTH;
            case STANDARD -> offset.depth;
            case NONE -> georgian(support, state.getValue(FACING)) ? GEORGIAN_DEPTH : offset.depth;
        };
    }

    public static int depth(BlockGetter world, BlockPos pos, BlockState state) {
        return depth(state, !fitted(state) && mount(state) == Mount.ARCH ? behind(world, pos, state) : null);
    }

    // Keep the ordinary rim for single leaves and for cells without a hinge.
    public static int rim(BlockGetter world, BlockPos pos, BlockState state, int mask) {
        int sides = mask & (LEFT | RIGHT);
        if (sides == 0 || sides == (LEFT | RIGHT)) return RIM;
        return rim(behind(world, pos, state), state.getValue(FACING));
    }

    private static int rim(BlockState support, Direction front) {
        if (support != null && support.getBlock() instanceof JoineryBlock frame
                && support.getValue(FACING).getAxis() == front.getAxis())
            return Math.max(RIM, Math.min(32, frame.jamb(support)));
        if (!ArchDoorFit.aligned(support, front)) return RIM;
        // The stone and timber versions share the same authored arch profiles.
        int width = ArchDoorFit.stoneWidth(support);
        return switch (ArchDoorFit.style(support)) {
            case "georgian" -> 11;
            case "modern", "gothic" -> width < 2 || width > 6 ? RIM :
                    JoineryLayout.forDesign(ArchDoorFit.style(support), "arch").baseJamb(width);
            default -> RIM;
        };
    }

    public static VoxelShape archShape(BlockGetter world, BlockPos at, Direction front) {
        var frame = JoineryBlock.read(world, at);
        if (!ArchDoorFit.aligned(frame, front)
                || frame.getBlock() instanceof JoineryBlock block && block.index(frame) < 0) return Shapes.empty();
        return frame.getCollisionShape(world, at);
    }

    // X runs from the viewer's left to right. Z is measured inwards from the front.
    private static VoxelShape box(Direction face, double x0, double x1, double y0, double y1, double z0, double z1) {
        return switch (face) {
            case NORTH -> Shapes.box(1-x1/64, y0/64, z0/64, 1-x0/64, y1/64, z1/64);
            case SOUTH -> Shapes.box(x0/64, y0/64, 1-z1/64, x1/64, y1/64, 1-z0/64);
            case WEST -> Shapes.box(z0/64, y0/64, x0/64, z1/64, y1/64, x1/64);
            case EAST -> Shapes.box(1-z1/64, y0/64, 1-x1/64, 1-z0/64, y1/64, 1-x0/64);
            default -> throw new IllegalArgumentException();
        };
    }

    private final String wood, style;
    PanelDoorBlock(Properties settings, String wood, String style) {
        super(settings.noOcclusion().dynamicShape().isSuffocating((s,w,p) -> false).isViewBlocking((s,w,p) -> false)
                .isRedstoneConductor((s,w,p) -> false).isValidSpawn((s,w,p,e) -> false));
        this.wood = wood;
        this.style = style;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(OPEN, false).setValue(OFFSET, Mount.CENTRE).setValue(FITTED, Fit.NONE).setValue(PanellingBlock.PART, PanellingBlock.Part.SINGLE));
    }

    public String path() { return wood + "_" + style + "_panel_door"; }
    public String wood() { return wood; }
    public String style() { return style; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(FACING, OPEN, OFFSET, PanellingBlock.PART, FITTED);
    }

    @Override public void setPlacedBy(Level world, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (world instanceof ServerLevel server && placer instanceof Player player)
            ArchDoorEvents.placed(server, pos, player);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var world = context.getLevel();
        var pos = context.getClickedPos();
        var state = placement(world, pos, context.getClickedFace(), context.getHorizontalDirection().getOpposite())
                .setValue(FITTED, Fit.NONE);
        if (mount(state).recessed()) {
            var reveal = pos.relative(state.getValue(FACING).getOpposite());
            if (!world.isInWorldBounds(reveal) || !world.hasChunkAt(reveal)
                    || context.getPlayer() != null && !world.mayInteract(context.getPlayer(), reveal)) return null;
        }
        return join(state, world, pos);
    }

    BlockState placement(BlockGetter world, BlockPos pos, Direction side, Direction front) {
        var support = world.getBlockState(pos.relative(side.getOpposite()));
        // A click on either broad face of a jamb is unambiguous, including
        // when the player is building from an oblique angle.
        if (side.getAxis().isHorizontal() && ArchDoorFit.aligned(support, side)) front = side;
        if (support.is(this) && support.getValue(FACING).getAxis() != side.getAxis()) return support;
        var left = front.getClockWise();
        for (var dir : new Direction[]{Direction.DOWN, Direction.UP, left, left.getOpposite()}) {
            var near = world.getBlockState(pos.relative(dir));
            if (near.is(this) && near.getValue(FACING).getAxis() == front.getAxis()) return near;
        }
        // A first piece can also be placed on the floor while looking along
        // the wall. Only infer a side if there is a single compatible arch.
        if (!ArchDoorFit.aligned(JoineryBlock.read(world, pos.relative(front.getOpposite())), front)) {
            Direction inferred = null;
            for (var sideToArch : Direction.Plane.HORIZONTAL) {
                if (!ArchDoorFit.aligned(JoineryBlock.read(world, pos.relative(sideToArch)), sideToArch)) continue;
                if (inferred != null) return defaultBlockState().setValue(FACING, front);
                inferred = sideToArch.getOpposite();
            }
            if (inferred != null) front = inferred;
        }
        return defaultBlockState().setValue(FACING, front);
    }

    private static BlockState join(BlockState state, BlockGetter world, BlockPos pos) {
        var above = world.getBlockState(pos.above());
        var below = world.getBlockState(pos.below());
        boolean up = samePanel(state, above), down = samePanel(state, below);
        return PanellingBlock.select(state, above, down, up,
                down && below.getValue(PanellingBlock.PART).hasBelow(), up && above.getValue(PanellingBlock.PART).hasAbove());
    }

    @Override public BlockState updateShape(BlockState state, Direction side, BlockState neighbour,
                                                         LevelAccessor world, BlockPos pos, BlockPos neighbourPos) {
        // Ordinary infill (stone to air or vice versa) is not an arch edit.
        // Queue only the affected door, with no world reads during the update.
        if (side == state.getValue(FACING).getOpposite() && world instanceof ServerLevel server)
            ArchDoorEvents.placed(server, pos, null);
        return side.getAxis().isVertical() ? join(state, world, pos) : state;
    }

    @Override public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override public BlockState mirror(BlockState state, Mirror mirror) {
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
    }

    public static VoxelShape closed(BlockState state) {
        return closed(state, null);
    }

    static VoxelShape closed(BlockState state, BlockState support) {
        int slot = depth(state, support) == GEORGIAN_DEPTH ? GEORGIAN_SLOT : mount(state).ordinal();
        return SHAPES[state.getValue(FACING).get2DDataValue()][slot][16];
    }

    public static VoxelShape closed(BlockGetter world, BlockPos pos, BlockState state) {
        return !fitted(state) && mount(state) == Mount.ARCH ? closed(state, behind(world, pos, state)) : closed(state);
    }

    @Override public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        if (!state.getValue(OPEN)) return closed(world, pos, state);
        if (world instanceof ServerLevel server && !server.getServer().isSameThread()) world = null;
        int mask = frameMask(state, world, pos);
        int sides = mask & (LEFT | RIGHT);
        boolean hinged = sides == LEFT || sides == RIGHT;
        var support = hinged || (!fitted(state) && mount(state) == Mount.ARCH) ? behind(world, pos, state) : null;
        var face = state.getValue(FACING);
        int rim = hinged ? rim(support, face) : RIM;
        int depth = depth(state, support);
        if (rim == RIM) {
            int slot = depth == GEORGIAN_DEPTH ? GEORGIAN_SLOT : mount(state).ordinal();
            return SHAPES[face.get2DDataValue()][slot][mask];
        }
        int key = ((depth * 64 + rim) * 4) + face.get2DDataValue();
        return RECESSED.computeIfAbsent(key, k -> frames(face, depth, rim))[mask];
    }

    @Override public VoxelShape getOcclusionShape(BlockState state, BlockGetter world, BlockPos pos) {
        return Shapes.empty();
    }
    @Override public boolean propagatesSkylightDown(BlockState state, BlockGetter world, BlockPos pos) { return true; }
    @Override public int getLightBlock(BlockState state, BlockGetter world, BlockPos pos) { return 0; }
    @Override public boolean isPathfindable(BlockState state, PathComputationType type) {
        return state.getValue(OPEN) && type != PathComputationType.WATER;
    }

    @Override public InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        InteractionHand hand = InteractionHand.MAIN_HAND;
        return useDoor(state, world, pos, player, hand, hit);
    }
}
