package com.oliver.oikos;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.util.StringRepresentable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;

/** Single-column timber casements. Each fixed head stays in place as the leaves below it open. */
public final class WindowGothicBlock extends WindowBlock {
    static final java.util.List<String> STYLES = java.util.List.of("gothic", "modern", "romanesque", "byzantine");
    public static final EnumProperty<Join> JOIN = EnumProperty.create("join", Join.class);
    private final Ledge ledge;

    public enum Join implements StringRepresentable {
        HINGE_LEFT("hinge_left"), HINGE_RIGHT("hinge_right"),
        CORNER_LEFT("corner_left"), CORNER_RIGHT("corner_right");

        private final String name;
        Join(String name) { this.name = name; }
        @Override public String getSerializedName() { return name; }

        private Join mirrored() {
            return switch (this) {
                case HINGE_LEFT -> HINGE_RIGHT;
                case HINGE_RIGHT -> HINGE_LEFT;
                case CORNER_LEFT -> CORNER_RIGHT;
                case CORNER_RIGHT -> CORNER_LEFT;
            };
        }
    }

    public enum Wing { NONE, LH, RH }
    /** Only the original Gothic pattern has an opposite jamb on an isolated leaf. */
    public record Layout(boolean top, boolean bottom, boolean single, Wing wing, Wing topRail) {}

    // No persisted piece/sill flags and no per-position cache. The furthest read is
    // one block down and one across, inside the normal section rebuild neighbourhood.
    private static final Layout[] LAYOUTS = new Layout[24];
    static {
        for (int mask = 0; mask < 8; mask++) {
            boolean top = (mask & 1) != 0;
            for (Wing wing : Wing.values()) {
                LAYOUTS[mask * 3 + wing.ordinal()] = new Layout(top, (mask & 2) != 0, (mask & 4) != 0,
                        top ? Wing.NONE : wing, top ? wing : Wing.NONE);
            }
        }
    }

    public WindowGothicBlock(Properties settings, String wood) {
        this(settings, wood, "gothic");
    }

    WindowGothicBlock(Properties settings, String wood, String style) {
        super(settings, wood, style);
        ledge = switch (style) {
            case "modern" -> Ledge.MODERN;
            case "romanesque" -> Ledge.ROMANESQUE;
            case "byzantine" -> Ledge.BYZANTINE;
            case "gothic" -> Ledge.GOTHIC;
            default -> throw new IllegalArgumentException(style);
        };
        registerDefaultState(defaultBlockState().setValue(JOIN, Join.HINGE_LEFT));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(JOIN);
    }

    @Override BlockState turn(BlockState state, boolean right) {
        return state.setValue(JOIN, right ? Join.CORNER_RIGHT : Join.CORNER_LEFT);
    }

    @Override BlockState hinged(BlockState state, BlockState source, boolean left) {
        return state.setValue(JOIN, left ? Join.HINGE_LEFT : Join.HINGE_RIGHT);
    }

    @Override public BlockState mirror(BlockState state, Mirror mirror) {
        if (mirror == Mirror.NONE) return state;
        return rotate(state, mirror.getRotation(state.getValue(FACING))).setValue(JOIN, state.getValue(JOIN).mirrored());
    }

    /** A detached editor or inventory model is an isolated one-block head. */
    public static Layout layout(BlockState state, BlockGetter world, BlockPos pos) {
        if (world == null || pos == null) return LAYOUTS[7 * 3];
        Block block = state.getBlock();
        Direction face = state.getValue(FACING);
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        BlockPos.MutableBlockPos p = PROBE.get();
        boolean top = !matches(read(world, p.set(x, y + 1, z)), block, face);
        BlockState below = read(world, p.set(x, y - 1, z));
        boolean bottom = !matches(below, block, face);
        int mask = (top ? 1 : 0) | (bottom ? 2 : 0);
        if (top && bottom) return LAYOUTS[7 * 3];
        if (!state.getValue(OPEN) || secondaryFacing(state) != null) return LAYOUTS[mask * 3];

        // A stepped head takes its rail from the actual moving panel below.
        // Counting neighbours at the head instead can leave a floating rail.
        BlockState panel = top ? below : state;
        int row = top ? y - 1 : y;
        Direction right = face.getClockWise();
        int dx = right.getStepX(), dz = right.getStepZ();
        boolean l = matches(read(world, p.set(x - dx, row, z - dz)), block, face);
        boolean r = matches(read(world, p.set(x + dx, row, z + dz)), block, face);
        if (!l && !r) mask |= 4;
        Wing wing = Wing.NONE;
        if (panel.getValue(OPEN) && secondaryFacing(panel) == null && !(l && r)) {
            wing = l ? Wing.LH : r ? Wing.RH : panel.getValue(JOIN) == Join.HINGE_LEFT ? Wing.LH : Wing.RH;
        }
        return LAYOUTS[mask * 3 + wing.ordinal()];
    }

    // North-authored silhouettes. All shapes and rotations are shared by every
    // material, with no shape unions or allocation in movement or raycasts.
    private enum Shape {
        FRAME(box(0, 0, 0, 16, 16, 4)),
        TURN_LEFT(Shapes.or(FRAME.north(), box(0, 0, 0, 4, 16, 16))),
        TURN_RIGHT(Shapes.or(FRAME.north(), box(12, 0, 0, 16, 16, 16))),
        HEAD_LH(Shapes.or(FRAME.north(), box(13, 0, 4, 16, 1.52, 16))),
        HEAD_RH(Shapes.or(FRAME.north(), box(0, 0, 4, 3, 1.52, 16))),
        LEAF_LH(box(13, 0, 0, 16, 16, 16)),
        LEAF_RH(box(0, 0, 0, 3, 16, 16)),
        SINGLE_LH(Shapes.or(LEAF_LH.north(), box(0, 0, 0, 1.5, 16, 4))),
        SINGLE_RH(Shapes.or(LEAF_RH.north(), box(14.5, 0, 0, 16, 16, 4))),
        POST_LEFT(box(0, 0, 0, 4, 16, 4)),
        POST_RIGHT(box(12, 0, 0, 16, 16, 4)),
        MODERN_HEAD_LH(wing(0, 3, true, true)),
        MODERN_HEAD_RH(wing(0, 3, false, true)),
        ROMAN_HEAD_LH(wing(0, 3.75, true, true)),
        ROMAN_HEAD_RH(wing(0, 3.75, false, true)),
        ROMAN_LH(wing(0, 3.75, true, false)),
        ROMAN_RH(wing(0, 3.75, false, false)),
        FAN_HEAD_LH(wing(1.65, 2.75, true, true)),
        FAN_HEAD_RH(wing(1.65, 2.75, false, true)),
        FAN_LH(wing(1.65, 2.75, true, false)),
        FAN_RH(wing(1.65, 2.75, false, false)),
        EMPTY(Shapes.empty());

        private final VoxelShape[] rotations = new VoxelShape[4];
        private final VoxelShape[] withSill = new VoxelShape[4];

        Shape(VoxelShape north) {
            rotations[0] = north;
            for (int i = 1; i < 4; i++) rotations[i] = turn(rotations[i - 1]);
        }

        static {
            for (Shape shape : values()) {
                shape.withSill[0] = Shapes.or(shape.north(), sill(shape.corner(), 0, 4, 0, 1.5));
                for (int i = 1; i < 4; i++) {
                    shape.withSill[i] = turn(shape.withSill[i - 1]);
                }
            }
        }

        VoxelShape north() { return rotations[0]; }

        int corner() {
            return this == TURN_LEFT || this == POST_LEFT ? 3
                    : this == TURN_RIGHT || this == POST_RIGHT ? 1 : 0;
        }

        // Match the moving sash, fixed jamb and top rail of the stone casements.
        private static VoxelShape wing(double jamb, double depth, boolean left, boolean head) {
            double x = left ? 16 - jamb - depth : jamb;
            VoxelShape leaf = box(x, 0, 0, x + depth, head ? .85 : 16, 16 - jamb);
            if (head) return Shapes.or(FRAME.north(), leaf);
            if (jamb == 0) return leaf;
            double base = left ? 16 - jamb : 0;
            return Shapes.or(leaf, box(base, 0, 0, base + jamb, 16, 4));
        }

        private static VoxelShape sill(int corner, double z0, double z1, double y0, double y1) {
            VoxelShape primary = box(0, y0, z0, 16, y1, z1);
            if (corner == 0) return primary;
            VoxelShape secondary = primary;
            for (int i = 0; i < corner; i++) secondary = turn(secondary);
            return Shapes.or(primary, secondary);
        }

        private static VoxelShape box(double x0, double y0, double z0, double x1, double y1, double z1) {
            return Block.box(x0, y0, z0, x1, y1, z1);
        }

        static Shape frame(BlockState state) {
            return switch (state.getValue(JOIN)) {
                case CORNER_LEFT -> TURN_LEFT;
                case CORNER_RIGHT -> TURN_RIGHT;
                default -> FRAME;
            };
        }

        static Shape select(BlockState state, Layout row) {
            if (!state.getValue(OPEN)) return frame(state);
            Wing wing = row.top() ? row.topRail() : row.wing();
            if (wing != Wing.NONE) {
                boolean left = wing == Wing.LH;
                switch (((WindowGothicBlock) state.getBlock()).style) {
                    case "modern" -> {
                        if (row.top()) return left ? MODERN_HEAD_LH : MODERN_HEAD_RH;
                        return left ? LEAF_LH : LEAF_RH;
                    }
                    case "romanesque" -> {
                        if (row.top()) return left ? ROMAN_HEAD_LH : ROMAN_HEAD_RH;
                        return left ? ROMAN_LH : ROMAN_RH;
                    }
                    case "byzantine" -> {
                        if (row.top()) return left ? FAN_HEAD_LH : FAN_HEAD_RH;
                        return left ? FAN_LH : FAN_RH;
                    }
                }
            }
            if (row.top()) return switch (row.topRail()) {
                case LH -> HEAD_LH;
                case RH -> HEAD_RH;
                case NONE -> frame(state);
            };
            return switch (state.getValue(JOIN)) {
                case CORNER_LEFT -> POST_LEFT;
                case CORNER_RIGHT -> POST_RIGHT;
                default -> switch (row.wing()) {
                    case LH -> row.single() ? SINGLE_LH : LEAF_LH;
                    case RH -> row.single() ? SINGLE_RH : LEAF_RH;
                    case NONE -> EMPTY;
                };
            };
        }
    }

    /** Only the Gothic moulding hangs below the block. Projecting tips are selectable, not solid. */
    private enum Ledge {
        GOTHIC(2.25, -.875, .75, Shape.LEAF_LH, Shape.LEAF_RH, Shape.SINGLE_LH, Shape.SINGLE_RH),
        MODERN(2.27, 0, 1.5, Shape.LEAF_LH, Shape.LEAF_RH),
        ROMANESQUE(2.4, 0, 1.5, Shape.ROMAN_LH, Shape.ROMAN_RH),
        BYZANTINE(2.29, 0, 1.5, Shape.FAN_LH, Shape.FAN_RH);

        private final VoxelShape[][] outlines = new VoxelShape[Shape.values().length][];

        Ledge(double projection, double bottom, double top, Shape... leaves) {
            for (var shape : new Shape[]{Shape.FRAME, Shape.TURN_LEFT, Shape.TURN_RIGHT,
                    Shape.POST_LEFT, Shape.POST_RIGHT, Shape.EMPTY}) {
                build(shape, projection, bottom, top);
            }
            for (var leaf : leaves) build(leaf, projection, bottom, top);
        }

        private void build(Shape shape, double projection, double bottom, double top) {
            var variants = outlines[shape.ordinal()] = new VoxelShape[8];
            variants[0] = Shapes.or(shape.withSill[0], Shape.sill(shape.corner(), -projection, 0, bottom, top));
            variants[4] = Shapes.or(shape.withSill[0], Shape.sill(shape.corner(), 4, 4 + projection, bottom, top));
            for (int turn = 1; turn < 4; turn++) {
                variants[turn] = WindowBlock.turn(variants[turn - 1]);
                variants[turn + 4] = WindowBlock.turn(variants[turn + 3]);
            }
        }
    }

    @Override public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        if (!state.getValue(OPEN)) return Shape.frame(state).rotations[rotation(state)];
        Layout row = layout(state, world, pos);
        Shape shape = Shape.select(state, row);
        return (row.bottom() && state.getValue(SILL_SIDE) != SillSide.NONE ? shape.withSill : shape.rotations)[rotation(state)];
    }

    @Override public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        Layout row = layout(state, world, pos);
        Shape shape = Shape.select(state, row);
        int index = rotation(state);
        if (row.bottom() && state.getValue(SILL_SIDE) != SillSide.NONE) {
            return ledge.outlines[shape.ordinal()][index + (state.getValue(SILL_SIDE) == SillSide.INWARD ? 4 : 0)];
        }
        // Even with no glass or collision, the run can still be closed from its centre.
        return (shape == Shape.EMPTY ? Shape.FRAME : shape).rotations[index];
    }

    @Override public VoxelShape getOcclusionShape(BlockState state, BlockGetter world, BlockPos pos) {
        // Vanilla may cache culling by state alone. An open centre can be empty.
        return state.getValue(OPEN) ? Shapes.empty() : Shape.frame(state).rotations[rotation(state)];
    }
}
