package com.oliver.oikos;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;

import java.util.ArrayList;

/** Both glazed faces swing together, independently of the recessed lights. */
public final class WineRackBlock extends FurnitureBlock {
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private static final VoxelShape NORTH = box(0, 0, 8, 16, 16, 16);
    private static final VoxelShape SOUTH = box(0, 0, 0, 16, 16, 8);
    private static final VoxelShape EAST = box(0, 0, 0, 8, 16, 16);
    private static final VoxelShape WEST = box(8, 0, 0, 16, 16, 16);

    WineRackBlock(Properties settings) {
        super(settings.noOcclusion().lightLevel(state -> state.getValue(LIT) ? 12 : 0));
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(OPEN, false).setValue(LIT, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, OPEN, LIT);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return placement(context.getLevel(), context.getClickedPos(), context.getClickedFace(),
                context.getHorizontalDirection().getOpposite());
    }

    public static boolean matches(BlockState rack, BlockState neighbour) {
        return rack != null && rack.getBlock() instanceof WineRackBlock && neighbour != null
                && neighbour.is(rack.getBlock()) && rack.getValue(FACING) == neighbour.getValue(FACING);
    }

    private static Direction[] edges(Direction front) {
        var side = front.getClockWise();
        return new Direction[]{Direction.DOWN, Direction.UP, side, side.getOpposite()};
    }

    BlockState placement(BlockGetter world, BlockPos pos, Direction side, Direction front) {
        // Extending a side or a column works even when standing behind it.
        var support = JoineryBlock.read(world, pos.relative(side.getOpposite()));
        if (support != null && support.is(this) && support.getValue(FACING).getAxis() != side.getAxis()) {
            return support;
        }
        var state = defaultBlockState().setValue(FACING, front);
        for (var edge : edges(front)) {
            var neighbour = JoineryBlock.read(world, pos.relative(edge));
            if (matches(state, neighbour)) return neighbour;
        }
        return state;
    }

    static boolean interaction(BlockState state, BlockHitResult hit, InteractionHand hand, boolean sneaking,
                               ItemStack main, ItemStack off) {
        if (hand != InteractionHand.MAIN_HAND || sneaking || PrimaryUse.reserved(main) || PrimaryUse.reserved(off))
            return false;
        var front = state.getValue(FACING);
        if (hit.getDirection().getAxis() == front.getAxis()) return true;
        var rack = state.getBlock().asItem();
        if (!main.is(rack) && !off.is(rack)) return true;
        // Reserve the case ends and top/bottom for extending a run. The
        // glass itself faces sideways when open and still closes on click.
        if (!state.getValue(OPEN)) return false;
        var p = hit.getLocation();
        var pos = hit.getBlockPos();
        double depth = (p.x-pos.getX()-.5)*front.getStepX() + (p.z-pos.getZ()-.5)*front.getStepZ();
        return depth > 0 || depth < -.5;
    }

    @Override public InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        InteractionHand hand = InteractionHand.MAIN_HAND;
        if (!interaction(state, hit, hand, player.isShiftKeyDown(), player.getMainHandItem(), player.getOffhandItem()))
            return InteractionResult.PASS;
        if (player.isSpectator() || !player.mayBuild()) return InteractionResult.FAIL;
        if (world.isClientSide) return InteractionResult.SUCCESS;
        var next = state.cycle(OPEN);
        if (!edit(new BookshelfDoorBlock.ServerPanel(world, player, true), pos, next)) return InteractionResult.FAIL;
        boolean opening = next.getValue(OPEN);
        world.playSound(null, pos, opening ? SoundEvents.BARREL_OPEN : SoundEvents.BARREL_CLOSE,
                SoundSource.BLOCKS, .5f, 1f);
        world.gameEvent(player, opening ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, pos);
        return InteractionResult.CONSUME;
    }

    private record Cell(BlockPos pos, BlockState before) {
        BlockState target(Direction turn, BooleanProperty property, BlockState next) {
            return turn == null ? before.setValue(property, next.getValue(property)) : before.setValue(FACING, turn);
        }
    }

    boolean edit(BookshelfDoorBlock.PanelAccess world, BlockPos seed, BlockState next) {
        if (!next.is(this) || !world.inBounds(seed) || !world.loaded(seed)) return false;
        var start = world.state(seed);
        if (!start.is(this)) return false;
        var front = start.getValue(FACING);
        var plane = edges(front);
        var cells = new ArrayList<Cell>();
        var seen = new LongOpenHashSet();
        cells.add(new Cell(seed.immutable(), start));
        seen.add(seed.asLong());
        var probe = new BlockPos.MutableBlockPos();
        boolean wide = false;
        // An unloaded edge could conceal more of this run. Preflight the whole
        // wall, including any pasted sections whose panes are out of step.
        for (int i = 0; i < cells.size(); i++) {
            var cell = cells.get(i);
            if (!world.mayModify(cell.pos)) return false;
            for (var edge : plane) {
                probe.setWithOffset(cell.pos, edge);
                if (!world.inBounds(probe) || !seen.add(probe.asLong())) continue;
                if (!world.loaded(probe)) return false;
                var other = world.state(probe);
                if (!matches(start, other)) continue;
                wide |= edge.getAxis().isHorizontal();
                cells.add(new Cell(probe.immutable(), other));
            }
        }
        // The stick can turn a column, but a wide run must stay in its plane.
        Direction turn = null;
        if (next.getValue(FACING) != front) {
            turn = wide ? front.getOpposite() : next.getValue(FACING);
            var box = shape(turn).bounds();
            for (var cell : cells) if (world.occupied(box.move(cell.pos))) return false;
        }
        // The debug stick may change the lights while a pasted section has its
        // doors in a different position. Synchronise only the edited property.
        var property = start.getValue(LIT) != next.getValue(LIT) ? LIT : OPEN;
        for (int i = 0; i < cells.size(); i++) {
            var cell = cells.get(i);
            var target = cell.target(turn, property, next);
            if (world.loaded(cell.pos) && world.state(cell.pos) == cell.before
                    && (target == cell.before || world.set(cell.pos, target))) continue;
            // Restore only our writes if another update refused or replaced a cell.
            for (int j = i - 1; j >= 0; j--) {
                var old = cells.get(j);
                var written = old.target(turn, property, next);
                if (written != old.before && world.loaded(old.pos) && world.state(old.pos) == written)
                    world.set(old.pos, old.before);
            }
            return false;
        }
        return true;
    }

    @Override public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override public BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    @Override public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos,
                                                CollisionContext context) {
        var front = state.getValue(FACING);
        if (!state.getValue(OPEN)) return shape(front);
        int mask = 0;
        if (world != null && pos != null) {
            var left = front.getClockWise();
            if (matches(state, JoineryBlock.read(world, pos.relative(left)))) mask |= 1;
            if (matches(state, JoineryBlock.read(world, pos.relative(left.getOpposite())))) mask |= 2;
            if (matches(state, JoineryBlock.read(world, pos.below()))) mask |= 4;
            if (matches(state, JoineryBlock.read(world, pos.above()))) mask |= 8;
        }
        return OpenOutlines.SHAPES[front.get2DDataValue()][mask];
    }

    // Only picking follows the glass. Collision, camera and support checks
    // keep the fixed half-block case and never need neighbouring states.
    @Override public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos,
                                                  CollisionContext context) {
        return shape(state.getValue(FACING));
    }

    private static final class OpenOutlines {
        static final VoxelShape[][] SHAPES = new VoxelShape[4][16];

        static {
            for (var front : Direction.Plane.HORIZONTAL) for (int mask=0; mask<16; mask++) {
                var left = front.getClockWise();
                double y = ((mask & 4) == 0 ? 6 : .75)/64;
                double top = 1 - ((mask & 8) == 0 ? 2.4 : .75)/64;
                var outline = shape(front);
                for (int i=0; i<4; i++) {
                    // Same front-view hinge order as tools/wine/glazing.cjs.
                    boolean right = (i & 1) != 0, rear = (i & 2) != 0;
                    double reach = .5 - ((mask & (right ? 2 : 1)) == 0 ? 2.4 : .75)/64;
                    var side = right ? left.getOpposite() : left;
                    var hinge = new Vec3(.5,y,.5).relative(side,reach).relative(front,rear ? -.5 : 0);
                    var end = hinge.relative(side,-1./64).relative(front,rear ? -reach : reach).add(0,top-y,0);
                    outline = Shapes.or(outline, Shapes.create(new AABB(hinge,end)));
                }
                SHAPES[front.get2DDataValue()][mask] = outline;
            }
        }
    }

    private static VoxelShape shape(Direction facing) {
        return switch (facing) {
            case NORTH -> NORTH;
            case SOUTH -> SOUTH;
            case EAST -> EAST;
            case WEST -> WEST;
            default -> throw new IllegalArgumentException("Rack must face horizontally");
        };
    }

    @Override public VoxelShape getOcclusionShape(BlockState state, BlockGetter world, BlockPos pos) {
        return Shapes.empty();
    }

    @Override public boolean propagatesSkylightDown(BlockState state, BlockGetter world, BlockPos pos) {
        return true;
    }

    @Override public int getLightBlock(BlockState state, BlockGetter world, BlockPos pos) {
        return 0;
    }
}
