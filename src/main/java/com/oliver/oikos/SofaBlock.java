package com.oliver.oikos;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** A single seat owns one cell. No neighbour metadata survives a cut, paste or rotation. */
public final class SofaBlock extends FurnitureBlock {
    public static final EnumProperty<SilkColour> SILK = EnumProperty.create("silk", SilkColour.class);
    private static final Map<String, VoxelShape[][]> SHAPES = new ConcurrentHashMap<>();
    private final String wood, style;
    private final VoxelShape[][] shapes;

    SofaBlock(Properties settings, String wood, String style) {
        super(settings.noOcclusion().dynamicShape());
        this.wood = wood;
        this.style = style;
        shapes = SHAPES.computeIfAbsent(style, SofaBlock::profiles);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(SILK, SilkColour.forStyle(style)));
    }

    public String path() { return wood + "_" + style + "_sofa"; }
    public String wood() { return wood; }
    public String style() { return style; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, SILK);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return placement(context.getLevel(), context.getClickedPos(), context.getHorizontalDirection().getOpposite(),
                context.replacingClickedOnBlock() ? null : context.getClickedFace().getOpposite());
    }

    // Clicking a sofa end has priority. Placing on the floor beside the
    // same sofa also inherits its facing and colour, even from the side.
    BlockState placement(BlockGetter world, BlockPos pos, Direction front, Direction clicked) {
        BlockState candidate = null;
        for (var side : Direction.Plane.HORIZONTAL) {
            var other = world.getBlockState(pos.relative(side));
            if (!other.is(this) || other.getValue(FACING).getAxis() == side.getAxis()) continue;
            if (side == clicked) return other;
            if (candidate == null || other.getValue(FACING) == front) candidate = other;
        }
        return candidate == null ? defaultBlockState().setValue(FACING, front) : candidate;
    }

    public enum Section {
        SINGLE("single", true, true), PAIR_LEFT("pair_left", true, false), PAIR_RIGHT("pair_right", false, true),
        LEFT("left", true, false), MIDDLE("middle", false, false), RIGHT("right", false, true);

        public final String mesh;
        final boolean leftArm, rightArm;
        Section(String mesh, boolean leftArm, boolean rightArm) {
            this.mesh = mesh;
            this.leftArm = leftArm;
            this.rightArm = rightArm;
        }
    }

    // Facing and silk are the only state properties. Interned state identity
    // therefore tests wood, style, direction and dye in one comparison.
    // Only an end needs the third read, to distinguish a pair from a longer run.
    public static Section section(BlockGetter world, BlockPos pos, BlockState state) {
        if (world == null || pos == null || state == null) return Section.SINGLE;
        Direction left = state.getValue(FACING).getClockWise();
        Direction right = left.getOpposite();
        boolean before = world.getBlockState(pos.relative(left)) == state;
        boolean after = world.getBlockState(pos.relative(right)) == state;
        if (before && after) return Section.MIDDLE;
        if (before) return world.getBlockState(pos.relative(left, 2)) == state ? Section.RIGHT : Section.PAIR_RIGHT;
        if (after) return world.getBlockState(pos.relative(right, 2)) == state ? Section.LEFT : Section.PAIR_LEFT;
        return Section.SINGLE;
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public VoxelShape getOcclusionShape(BlockState state, BlockGetter world, BlockPos pos) {
        return Shapes.empty();
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter world, BlockPos pos) { return true; }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return shapes[section(world, pos, state).ordinal()][state.getValue(FACING).get2DDataValue()];
    }

    private static VoxelShape[][] profiles(String style) {
        var result = new VoxelShape[Section.values().length][4];
        boolean modern = style.equals("modern"), gothic = style.equals("gothic");
        int width = modern ? 10 : gothic ? 16 : 19;
        int underside = modern ? 12 : gothic ? 17 : 8;
        int seat = modern || gothic ? 35 : 30;
        int arm = modern || gothic ? 53 : 57;
        for (var section : Section.values()) {
            int a = section.leftArm ? 2 : 0, b = section.rightArm ? 62 : 64;
            for (var front : Direction.Plane.HORIZONTAL) {
                var shape = Shapes.or(box(front, a, underside, 2, b, seat, 60),
                        box(front, a, seat, modern ? 41 : 42, b, modern ? 66 : gothic ? 79 : 57, 63));
                if (gothic) {
                    boolean high = section == Section.SINGLE || section == Section.MIDDLE;
                    shape = Shapes.or(shape, box(front, a, 79, 49, b, 88, 59));
                    if (high) shape = Shapes.or(shape, box(front, 9, 88, 52, 55, 100, 59));
                    else if (section == Section.PAIR_LEFT || section == Section.PAIR_RIGHT) {
                        shape = Shapes.or(shape, box(front, section.leftArm ? 40 : 0, 88, 52,
                                section.leftArm ? 64 : 24, 100, 59));
                    }
                }
                if (section.leftArm) shape = Shapes.or(shape, box(front, 0, seat, 3, width, arm, 56));
                if (section.rightArm) shape = Shapes.or(shape, box(front, 64-width, seat, 3, 64, arm, 56));
                for (int side = 0; side < 2; side++) {
                    boolean outer = side == 0 ? section.leftArm : section.rightArm;
                    if (!outer && !gothic && (modern || section != Section.MIDDLE || side != 0)) continue;
                    int foot = outer ? modern ? 6 : 10 : gothic ? 0 : 32;
                    if (side == 1) foot = 64-foot;
                    int low = Math.max(0, foot-4), high = Math.min(64, foot+4);
                    shape = Shapes.or(shape, box(front, low, 0, 4, high, underside, 13),
                            box(front, low, 0, 50, high, underside, 59));
                }
                result[section.ordinal()][front.get2DDataValue()] = shape;
            }
        }
        return result;
    }

    // The bank is authored in 64ths, left to right when viewed from the front.
    private static VoxelShape box(Direction front, int x0, int y0, int z0, int x1, int y1, int z1) {
        return switch (front) {
            case NORTH -> Shapes.box(1-x1/64.,y0/64.,z0/64.,1-x0/64.,y1/64.,z1/64.);
            case EAST -> Shapes.box(1-z1/64.,y0/64.,1-x1/64.,1-z0/64.,y1/64.,1-x0/64.);
            case SOUTH -> Shapes.box(x0/64.,y0/64.,1-z1/64.,x1/64.,y1/64.,1-z0/64.);
            case WEST -> Shapes.box(z0/64.,y0/64.,x0/64.,z1/64.,y1/64.,x1/64.);
            default -> throw new IllegalArgumentException("Not a horizontal facing");
        };
    }
}
