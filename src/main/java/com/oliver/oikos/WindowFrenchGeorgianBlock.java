package com.oliver.oikos;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.util.StringRepresentable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;

/** ERYDON French Georgian casement with a fixed fanlight, optional sill and moving bottom rails. */
public final class WindowFrenchGeorgianBlock extends WindowBlock {
    public static final EnumProperty<DoorHingeSide> HINGE = BlockStateProperties.DOOR_HINGE;
    public static final EnumProperty<Corner> CORNER = EnumProperty.create("corner", Corner.class);

    public WindowFrenchGeorgianBlock(Properties settings, String wood) {
        super(settings, wood, "georgian");
        registerDefaultState(defaultBlockState().setValue(HINGE, DoorHingeSide.LEFT).setValue(CORNER, Corner.NONE));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(HINGE, CORNER);
    }

    @Override BlockState turn(BlockState state, boolean right) {
        return state.setValue(CORNER, right ? Corner.RIGHT : Corner.LEFT);
    }

    @Override BlockState hinged(BlockState state, BlockState source, boolean left) {
        var hinge = left ? DoorHingeSide.LEFT : DoorHingeSide.RIGHT;
        return state.setValue(HINGE, source == null ? hinge : source.getValue(HINGE));
    }

    @Override public BlockState mirror(BlockState state, Mirror mirror) {
        if (mirror == Mirror.NONE) return state;
        Corner corner = switch (state.getValue(CORNER)) {
            case LEFT -> Corner.RIGHT;
            case RIGHT -> Corner.LEFT;
            default -> Corner.NONE;
        };
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING))).cycle(HINGE).setValue(CORNER, corner);
    }

    public enum Piece implements StringRepresentable {
        UPPER_SINGLE("upper_single"),
        LOWER_SINGLE("lower_single"),
        UPPER_MULTI_LH("upper_multi_lh"),
        UPPER_MULTI_MID("upper_multi_mid"),
        UPPER_MULTI_RH("upper_multi_rh"),
        LOWER_MULTI_LH("lower_multi_lh"),
        LOWER_MULTI_MID("lower_multi_mid"),
        LOWER_MULTI_RH("lower_multi_rh");
        private final String id;
        Piece(String id) { this.id = id; }
        @Override public String getSerializedName() { return id; }

        public Piece single() {
            return switch (this) {
                case UPPER_SINGLE, UPPER_MULTI_LH, UPPER_MULTI_MID, UPPER_MULTI_RH -> UPPER_SINGLE;
                case LOWER_SINGLE, LOWER_MULTI_LH, LOWER_MULTI_MID, LOWER_MULTI_RH -> LOWER_SINGLE;
            };
        }
    }

    public enum Corner implements StringRepresentable {
        NONE("none"), LEFT("left"), RIGHT("right");

        private final String id;

        Corner(String id) { this.id = id; }

        @Override public String getSerializedName() { return id; }

        public Direction secondaryFacing(Direction primary) {
            return switch (this) {
                case LEFT -> primary.getCounterClockWise();
                case RIGHT -> primary.getClockWise();
                case NONE -> null;
            };
        }

        public Piece pieceFor(Piece primaryPiece, boolean open) {
            boolean upper = primaryPiece.single() == Piece.UPPER_SINGLE;
            boolean left = (this == LEFT) != open;
            if (upper) return left ? Piece.UPPER_MULTI_LH : Piece.UPPER_MULTI_RH;
            return left ? Piece.LOWER_MULTI_LH : Piece.LOWER_MULTI_RH;
        }
    }

    public record Layout(Piece piece, boolean bottom) {}
    private static final Layout[] LAYOUTS = new Layout[16];
    static {
        for (Piece piece : Piece.values()) {
            LAYOUTS[2 * piece.ordinal()] = new Layout(piece, false);
            LAYOUTS[2 * piece.ordinal() + 1] = new Layout(piece, true);
        }
    }

    public static Layout layout(Piece piece, boolean bottom) {
        return LAYOUTS[2 * piece.ordinal() + (bottom ? 1 : 0)];
    }

    public static Layout layout(BlockState state, BlockGetter world, BlockPos pos) {
        return resolve(state, world, pos, true);
    }

    public static Layout renderLayout(BlockState state, BlockGetter world, BlockPos pos) {
        // Straight closed windows always have a single-width head, regardless of the run.
        return resolve(state, world, pos, state.getValue(OPEN) || state.getValue(CORNER) != Corner.NONE);
    }

    private static Layout resolve(BlockState state, BlockGetter world, BlockPos pos, boolean sides) {
        if (world == null || pos == null) return layout(Piece.UPPER_SINGLE, true);
        Block block = state.getBlock();
        Direction face = state.getValue(FACING);
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        var probe = PROBE.get();
        boolean top = !matches(read(world, probe.set(x, y + 1, z)), block, face);
        boolean bottom = !matches(read(world, probe.set(x, y - 1, z)), block, face);
        if (!sides) return layout(top ? Piece.UPPER_SINGLE : Piece.LOWER_SINGLE, bottom);
        Direction right = face.getClockWise();
        int dx = right.getStepX(), dz = right.getStepZ();
        boolean left = matches(read(world, probe.set(x - dx, y, z - dz)), block, face);
        boolean next = matches(read(world, probe.set(x + dx, y, z + dz)), block, face);
        return layout(rowPiece(top, left, next), bottom);
    }

    private static Piece rowPiece(boolean top, boolean left, boolean right) {
        if (!left && !right) return top ? Piece.UPPER_SINGLE : Piece.LOWER_SINGLE;
        if (!left) return top ? Piece.UPPER_MULTI_RH : Piece.LOWER_MULTI_RH;
        if (!right) return top ? Piece.UPPER_MULTI_LH : Piece.LOWER_MULTI_LH;
        return top ? Piece.UPPER_MULTI_MID : Piece.LOWER_MULTI_MID;
    }

    public static Piece cornerPiece(BlockState state, Layout layout) {
        return state.getValue(CORNER).pieceFor(layout.piece(), state.getValue(OPEN));
    }

    /** Closed tops stay one wide; open pieces retain the cluster's outer-edge placement. */
    public static Piece primaryPiece(BlockState state, Layout layout) {
        Piece saved = layout.piece();
        return state.getValue(CORNER) == Corner.NONE && !state.getValue(OPEN) ? saved.single() : saved;
    }

    public static boolean hasSill(BlockState state, Layout row) {
        return row.bottom() && state.getValue(SILL_SIDE) != SillSide.NONE;
    }

    // Share these across woods, glazing options and repeated rows. Coordinates
    // in the north-authored silhouettes below are in sixteenths of a block.
    private static final VoxelShape[][] FRAMES = new VoxelShape[3][];
    private static final VoxelShape[][] OPEN_CORNERS = new VoxelShape[8][];
    private static final VoxelShape[][] SASHES = new VoxelShape[8 * 2 * 2][];

    private static VoxelShape[] rotations(VoxelShape north) {
        var result = new VoxelShape[4];
        result[0] = north;
        for (int i = 1; i < 4; i++) result[i] = turn(result[i - 1]);
        return result;
    }

    private static int sashIndex(Piece piece, DoorHingeSide hinge, boolean sill) {
        return (piece.ordinal() * 2 + hinge.ordinal()) * 2 + (sill ? 1 : 0);
    }

    private static int cornerIndex(Corner corner, boolean upper, boolean sill) {
        return (corner == Corner.RIGHT ? 4 : 0) + (upper ? 2 : 0) + (sill ? 1 : 0);
    }

    static {
        var frame = box(0, 0, 0, 16, 16, FRAME_DEPTH_PIXELS);
        var sill = box(0, 0, 0, 16, 1.5, FRAME_DEPTH_PIXELS);
        var heads = rotations(box(0, 4.852, 0, 16, 16, FRAME_DEPTH_PIXELS));
        var sills = rotations(sill);
        FRAMES[Corner.NONE.ordinal()] = rotations(frame);
        for (var corner : new Corner[]{Corner.LEFT, Corner.RIGHT}) {
            int arm = corner == Corner.RIGHT ? 1 : 3;
            var post = corner == Corner.RIGHT ? box(12, 0, 0, 16, 16, 4)
                    : box(0, 0, 0, 4, 16, 4);
            FRAMES[corner.ordinal()] = rotations(Shapes.or(frame, FRAMES[0][arm]));
            var twoSills = Shapes.or(sill, sills[arm]);
            var twoHeads = Shapes.or(heads[0], heads[arm]);
            for (boolean upper : new boolean[]{false, true}) {
                var shape = upper ? Shapes.or(post, twoHeads) : post;
                OPEN_CORNERS[cornerIndex(corner, upper, false)] = rotations(shape);
                OPEN_CORNERS[cornerIndex(corner, upper, true)] = rotations(Shapes.or(shape, twoSills));
            }
        }
        for (var piece : Piece.values()) for (var hinge : DoorHingeSide.values()) {
            boolean single = piece == piece.single();
            boolean left = single ? hinge == DoorHingeSide.LEFT : piece == Piece.LOWER_MULTI_LH || piece == Piece.UPPER_MULTI_LH;
            var shape = sash(heads[0], piece, single, left);
            int i = sashIndex(piece, hinge, false);
            SASHES[i] = rotations(shape);
            SASHES[i + 1] = rotations(Shapes.or(shape, sill));
        }
    }

    private static VoxelShape sash(VoxelShape head, Piece piece, boolean single, boolean left) {
        if (piece == Piece.LOWER_MULTI_MID) return Shapes.empty();
        if (piece == Piece.UPPER_MULTI_MID) return head;
        boolean upper = piece.single() == Piece.UPPER_SINGLE;
        double x = left ? 13 : 0;
        var leaf = box(x, 0, 0, x + 3, upper ? 5.852 : 16, 16);
        if (single) {
            double jamb = left ? 0 : 14.5;
            leaf = Shapes.or(leaf, box(jamb, 0, 0, jamb + 1.5, 16, FRAME_DEPTH_PIXELS));
        }
        return upper ? Shapes.or(leaf, head) : leaf;
    }

    @Override public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        if (!state.getValue(OPEN)) return getOcclusionShape(state, world, pos);
        var corner = state.getValue(CORNER);
        var row = resolve(state, world, pos, corner == Corner.NONE);
        var sill = hasSill(state, row);
        if (corner != Corner.NONE) {
            boolean upper = row.piece().single() == Piece.UPPER_SINGLE;
            return OPEN_CORNERS[cornerIndex(corner, upper, sill)][rotation(state)];
        }
        return SASHES[sashIndex(row.piece(), state.getValue(HINGE), sill)][rotation(state)];
    }

    @Override public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        var shape = getCollisionShape(state, world, pos, context);
        // An empty opening remains selectable for closing the run.
        return shape.isEmpty() ? getOcclusionShape(state, world, pos) : shape;
    }

    @Override public VoxelShape getOcclusionShape(BlockState state, BlockGetter world, BlockPos pos) {
        return FRAMES[state.getValue(CORNER).ordinal()][rotation(state)];
    }
}
