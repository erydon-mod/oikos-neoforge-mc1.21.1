package com.oliver.oikos;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** The front points into the room. The two walls of a corner can have independent depths. */
public final class CorniceBlock extends FurnitureBlock {
    public enum Turn { STRAIGHT, INNER, OUTER }

    // Canonical corner: a north-facing course turns onto an east-facing one.
    // Insets are multiples of the eighth-block pitch of both panels and ornament.
    public record Layout(Direction front, Turn turn, int inset, int crossInset) {
        public Direction cross() { return front.getClockWise(); }
        public VoxelShape shape() { return SHAPES.computeIfAbsent(this, Layout::build); }

        private VoxelShape build() {
            if (turn == Turn.OUTER) return box(0, 13, 3, 16);
            int x = -2 * crossInset, z = 16 + 2 * inset;
            var rail = box(x, z - 3, 16, z);
            return turn == Turn.STRAIGHT ? rail : Shapes.or(rail, box(x, 0, x + 3, z));
        }

        private VoxelShape box(int x, int z, int X, int Z) {
            return switch (front) {
                case NORTH -> Block.box(x, 12, z, X, 16, Z);
                case EAST -> Block.box(16-Z, 12, x, 16-z, 16, X);
                case SOUTH -> Block.box(16-X, 12, 16-Z, 16-x, 16, 16-z);
                case WEST -> Block.box(z, 12, 16-X, Z, 16, 16-x);
                default -> throw new IllegalArgumentException("Vertical cornice");
            };
        }
    }

    private static final Map<Layout, VoxelShape> SHAPES = new ConcurrentHashMap<>();
    private final String wood, style;

    CorniceBlock(Properties settings, String wood, String style) {
        super(settings.noOcclusion().dynamicShape());
        this.wood = wood;
        this.style = style;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    public String wood() { return wood; }
    public String style() { return style; }
    public String path() { return wood + "_" + style + "_cornice"; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var side = context.getClickedFace();
        var world = context.getLevel();
        var pos = context.getClickedPos();
        var clicked = world.getBlockState(pos.relative(side.getOpposite()));
        if (side.getAxis().isHorizontal()) {
            // Following an exposed end continues that rail, even on a corner.
            if (clicked.getBlock() instanceof CorniceBlock) {
                var along = clicked.getValue(FACING);
                if (along.getAxis() != side.getAxis()) return defaultBlockState().setValue(FACING, along);
                var fit = layout(world, pos.relative(side.getOpposite()), clicked);
                if (fit.turn != Turn.STRAIGHT) {
                    return defaultBlockState().setValue(FACING, fit.front == along ? fit.cross() : fit.front);
                }
            }
            return defaultBlockState().setValue(FACING, side);
        }
        // Clicking the ceiling fits the nearest wall. At a corner aim near
        // the edge to choose which run to start, or use the player's facing in free space.
        var hit = context.getClickLocation();
        Direction front = context.getHorizontalDirection().getOpposite();
        double best = Double.POSITIVE_INFINITY;
        for (var wall : Direction.Plane.HORIZONTAL) {
            var at = pos.relative(wall);
            var support = world.getBlockState(at);
            if (PanellingBlock.panelFace(support, wall.getOpposite()) == null
                    && !support.isFaceSturdy(world, at, wall.getOpposite())) continue;
            double distance = hit.distanceToSqr(at.getX()+.5, at.getY()+.5, at.getZ()+.5);
            if (distance < best) {
                best = distance;
                front = wall.getOpposite();
            }
        }
        return defaultBlockState().setValue(FACING, front);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
    }

    private static Direction perpendicular(BlockState state, BlockState neighbour) {
        if (!neighbour.is(state.getBlock())) return null;
        var turn = neighbour.getValue(FACING);
        return turn.getAxis() == state.getValue(FACING).getAxis() ? null : turn;
    }

    /** Read at mesh/shape time so bulk edits don't leave stale joins in the save. */
    public static Layout layout(BlockGetter world, BlockPos pos, BlockState state) {
        var front = state.getValue(FACING);
        if (world == null) return new Layout(front, Turn.STRAIGHT, 0, 0);
        var next = perpendicular(state, world.getBlockState(pos.relative(front)));
        if (next != null) {
            var first = next == front.getClockWise() ? front : next;
            return new Layout(first, Turn.INNER, PanellingBlock.insetEighths(world, pos, first),
                    PanellingBlock.insetEighths(world, pos, first.getClockWise()));
        }
        var behind = perpendicular(state, world.getBlockState(pos.relative(front.getOpposite())));
        if (behind != null) {
            return new Layout(behind == front.getClockWise() ? front : behind, Turn.OUTER, 0, 0);
        }
        return new Layout(front, Turn.STRAIGHT, PanellingBlock.insetEighths(world, pos, front), 0);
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
        return layout(world, pos, state).shape();
    }
}
