package com.oliver.oikos;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.LevelEvent;

import java.util.function.Function;

import static net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER;
import static net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER;

/** Decorative chairs. Both woods share the same rotated and translated shapes. */
public final class ChairBlock extends FurnitureBlock {
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
    public static final BooleanProperty TUCKED = BooleanProperty.create("tucked");

    enum Design {
        KLISMOS("klismos", 1.5, 1.5, 1.125, 26, ChairBlock::klismos),
        THRONOS("thronos", 1.5, 1.5, 1.4375, 5, ChairBlock::thronos),
        GEORGIAN("georgian", 1.5, 1.5, 1.5, 26, ChairBlock::georgian),
        GOTHIC("gothic", 1.5, 1.5, 1.5, 26, ChairBlock::gothic),
        SHELL("shell", .875, 1, 1, 26, ChairBlock::shell);

        private final String id;
        private final float travel;
        private final VoxelShape[][] shapes = new VoxelShape[2][4];
        private final VoxelShape[][] tucked = new VoxelShape[2][4];

        Design(String id, double width, double height, double depth, int travel, Function<Profile, VoxelShape> profile) {
            this.id = id;
            this.travel = travel / 64f;
            for (DoubleBlockHalf half : DoubleBlockHalf.values()) {
                for (Direction front : Direction.Plane.HORIZONTAL) {
                    var shape = profile.apply(new Profile(front, width, height, depth, half == UPPER ? 64 : 0));
                    shapes[half.ordinal()][front.get2DDataValue()] = shape;
                    tucked[half.ordinal()][front.get2DDataValue()] =
                            shape.move(front.getStepX() * this.travel, 0, front.getStepZ() * this.travel);
                }
            }
        }
    }

    private static VoxelShape klismos(Profile p) {
        VoxelShape shape = Shapes.or(
                p.part(14, 24.9375, 10.5, 50, 30, 46),
                p.part(14, 51, 47, 50, 61, 59),
                p.part(24, 61, 54, 40, 64, 59));
        for (int x : new int[]{14, 44}) {
            // Approximate each swept leg in two steps, with the back posts above.
            shape = Shapes.or(shape,
                    p.part(x, 0, 4, x + 6, 10, 13),
                    p.part(x, 10, 9, x + 6, 25, 16),
                    p.part(x, 0, 46, x + 6, 10, 55),
                    p.part(x, 10, 41, x + 6, 25, 50),
                    p.part(x, 30, 40.5, x + 6, 51, 52));
        }
        return shape;
    }

    private static VoxelShape thronos(Profile p) {
        // Broad seat, carved fan, upper rail and stepped cornice.
        VoxelShape shape = Shapes.or(
                p.part(12, 22, 13.5, 52, 30, 50.5),
                p.part(19, 31, 45, 45, 36, 50),
                p.part(21, 36, 45, 43, 42, 50),
                p.part(18, 42, 46, 46, 49, 51),
                p.part(16, 49, 47, 48, 57, 52),
                p.part(11, 57, 47, 53, 60.5, 53.5));
        for (int x : new int[]{12, 46}) {
            shape = Shapes.or(shape,
                    p.part(x, 0, 13.5, x + 6, 22, 19.5),
                    p.part(x, 0, 44.5, x + 6, 22, 50.5),
                    p.part(x, 30, 16, x + 6, 39, 21),
                    p.part(x, 38, 13.5, x + 6, 43, 49),
                    p.part(x, 30, 45, x + 6, 57, 52),
                    p.part(x + 1, 60.5, 48, x + 5, 64, 53));
        }
        return shape;
    }

    private static VoxelShape georgian(Profile p) {
        // Leave an opening through the vase splat below the crest.
        VoxelShape shape = Shapes.or(
                p.part(14, 21.5, 13, 50, 30, 45),
                p.part(25.5, 30, 41, 38.5, 40, 46),
                p.part(24, 40, 43, 30, 49, 48),
                p.part(34, 40, 43, 40, 49, 48),
                p.part(25, 49, 45, 39, 57, 50),
                p.part(14, 56, 45, 50, 62, 51),
                p.part(26, 62, 46, 38, 64, 51));
        for (int x : new int[]{14, 44}) {
            shape = Shapes.or(shape,
                    p.part(x, 0, 11, x + 6, 23, 18),
                    p.part(x, 0, 43, x + 6, 13, 50),
                    p.part(x, 13, 41, x + 6, 23, 46),
                    p.part(x, 30, 41, x + 6, 43, 47),
                    p.part(x, 43, 43, x + 6, 57, 49));
        }
        return shape;
    }

    private static VoxelShape gothic(Profile p) {
        // The side and rear stretchers connect the feet. The two lancets
        // have a narrow centre mullion beneath the pointed back.
        VoxelShape shape = Shapes.or(
                p.part(14, 22, 12.5, 50, 30, 45.5),
                p.part(17, 3, 42, 47, 5.5, 44),
                p.part(17, 31, 41, 47, 34.5, 45),
                p.part(30.5, 34, 42, 33.5, 42, 46),
                p.part(16, 41, 42, 48, 50, 48),
                p.part(19, 50, 44, 29.5, 55, 49),
                p.part(34.5, 50, 44, 45, 55, 49),
                p.part(21, 55, 44, 43, 59, 49.5),
                p.part(24, 59, 45, 40, 61, 49.5),
                p.part(27, 61, 45, 37, 64, 49.5));
        for (int x : new int[]{15, 44}) {
            shape = Shapes.or(shape,
                    p.part(x, 0, 13.5, x + 5, 23, 18),
                    p.part(x, 0, 41, x + 5, 23, 45),
                    p.part(x + 1, 3, 17, x + 4, 5.5, 42),
                    p.part(x, 30, 41, x + 5, 47, 47));
        }
        return shape;
    }

    private static VoxelShape shell(Profile p) {
        // The dished seat slopes down to the spine. Leave clear air either
        // side of it up to the lower edge of the reclined back.
        VoxelShape shape = Shapes.or(
                p.part(6, 37, 1, 58, 43, 10),
                p.part(1, 36, 10, 63, 43, 17),
                p.part(1, 36, 17, 63, 41, 26),
                p.part(1, 35, 26, 63, 40, 42),
                p.part(8, 35, 42, 56, 40, 48.5),
                p.part(26, 32, 14, 38, 37, 48),
                p.part(26, 34, 46, 38, 43, 55),
                p.part(26, 42, 51, 38, 64, 61),
                p.part(5, 49, 43, 59, 59, 56),
                p.part(3, 59, 43, 61, 73, 62),
                p.part(8, 73, 50, 56, 79, 63),
                p.part(10, 32, 9, 54, 38, 19),
                p.part(10, 29.5, 31, 54, 37, 42));
        for (int x : new int[]{3, 53}) {
            int knee = x == 3 ? 7 : 48;
            shape = Shapes.or(shape,
                    p.part(x, 0, 1, x + 8, 16, 13),
                    p.part(knee, 16, 6, knee + 9, 35, 18),
                    p.part(x, 0, 41, x + 8, 16, 58),
                    p.part(knee, 16, 32, knee + 9, 34, 49));
        }
        return shape;
    }

    // Match the final dimensions in tools/chairs before splitting and rotating.
    private record Profile(Direction front, double width, double height, double depth, int bottom) {
        VoxelShape part(double x, double y, double z, double x2, double y2, double z2) {
            y = Math.max(0, y * height - bottom) / 64;
            y2 = Math.min(64, y2 * height - bottom) / 64;
            if (y >= y2) return Shapes.empty();
            x = .5 + (x - 32) * width / 64;
            x2 = .5 + (x2 - 32) * width / 64;
            z = .5 + (z - 32) * depth / 64;
            z2 = .5 + (z2 - 32) * depth / 64;
            return switch (front) {
                case NORTH -> Shapes.box(x, y, z, x2, y2, z2);
                case EAST -> Shapes.box(1 - z2, y, x, 1 - z, y2, x2);
                case SOUTH -> Shapes.box(1 - x2, y, 1 - z2, 1 - x, y2, 1 - z);
                case WEST -> Shapes.box(z, y, 1 - x2, z2, y2, 1 - x);
                default -> throw new IllegalArgumentException("Chairs face horizontally");
            };
        }
    }

    private final String wood;
    private final Design design;

    ChairBlock(Properties settings, String wood, Design design) {
        super(settings.noOcclusion().dynamicShape().pushReaction(PushReaction.DESTROY));
        this.wood = wood;
        this.design = design;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(HALF, LOWER).setValue(TUCKED, false));
    }

    public String wood() {
        return wood;
    }

    public String design() {
        return design.id;
    }

    public String path() {
        return wood + "_" + design.id + "_chair";
    }

    public static float travel(BlockState state) {
        return state != null && state.getBlock() instanceof ChairBlock chair && state.getValue(TUCKED)
                ? chair.design.travel : 0;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, HALF, TUCKED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level world = context.getLevel();
        BlockPos above = context.getClickedPos().above();
        BlockState lower = placement(world, context.getClickedPos(), context.getHorizontalDirection(),
                context.replacingClickedOnBlock() ? Direction.UP : context.getClickedFace());
        var front = lower.getValue(FACING);
        var desk = world.getBlockState(context.getClickedPos().relative(front));
        if (facesDresser(desk, front) && !canTuck(world, context.getClickedPos(), lower)) return null;
        return BedroomItem.canExtend(context, above, lower.setValue(HALF, UPPER)) ? lower : null;
    }

    BlockState placement(BlockGetter world, BlockPos pos, Direction playerFacing, Direction clickedSide) {
        if (clickedSide.getAxis().isHorizontal()) {
            var front = clickedSide.getOpposite();
            var table = world.getBlockState(pos.relative(front));
            if (table.getBlock() instanceof TableBlock || facesDresser(table, front)) {
                return defaultBlockState().setValue(FACING, front);
            }
        }
        return defaultBlockState().setValue(FACING, playerFacing.getOpposite());
    }

    @Override
    public void setPlacedBy(Level world, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        world.setBlock(pos.above(), state.setValue(HALF, UPPER), Block.UPDATE_ALL);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction side, BlockState neighbor,
                                                LevelAccessor world, BlockPos pos, BlockPos neighborPos) {
        var half = state.getValue(HALF);
        var front = state.getValue(FACING);
        if (half == LOWER && side == front && !TableBlock.isFull(neighbor) && !facesDresser(neighbor, front)) {
            return state.setValue(TUCKED, false);
        }
        if (state.getValue(TUCKED) && side.getAxis().isHorizontal() && side.getAxis() != front.getAxis()
                && !neighbor.isAir() && world != null) {
            var seat = half == LOWER ? pos : pos.below();
            var table = world.getBlockState(seat.relative(front));
            if (facesDresser(table, front) && side == towardsCentre(world, seat, front, table)) {
                return state.setValue(TUCKED, false);
            }
        }
        if (side != (half == LOWER ? Direction.UP : Direction.DOWN)) return state;
        if (!neighbor.is(this) || neighbor.getValue(HALF) == half) return Blocks.AIR.defaultBlockState();
        return neighbor.setValue(HALF, half);
    }

    private static boolean facesDresser(BlockState table, Direction front) {
        return table.getBlock() instanceof DressingTableBlock && table.getValue(FACING) == front.getOpposite();
    }

    // Only ends share their knee opening with an adjacent cell. Single
    // consoles and all interior bays have a clear, centred opening.
    private static Direction towardsCentre(BlockGetter world, BlockPos seat, Direction front, BlockState table) {
        return switch (BedroomFurniture.run(world, seat.relative(front), table)) {
            case LEFT -> front.getClockWise();
            case RIGHT -> front.getCounterClockWise();
            default -> null;
        };
    }

    /** Half a block to the chair's right (+) or left (-) centres it over the knee opening.
     * Both the mesh and collision use the same position even with the seat pulled out. */
    public static float lateral(BlockGetter world, BlockPos pos, BlockState state) {
        if (world == null || pos == null || state == null) return 0;
        var front = state.getValue(FACING);
        var seat = state.getValue(HALF) == LOWER ? pos : pos.below();
        var table = world.getBlockState(seat.relative(front));
        if (!facesDresser(table, front)) return 0;
        var side = towardsCentre(world, seat, front, table);
        if (side == null) return 0;
        var next = seat.relative(side);
        if (!world.getBlockState(next).isAir() || !world.getBlockState(next.above()).isAir()) return 0;
        return side == front.getClockWise() ? .5f : -.5f;
    }

    public static boolean canTuck(BlockGetter world, BlockPos pos, BlockState state) {
        Direction front = state.getValue(FACING);
        BlockPos table = (state.getValue(HALF) == LOWER ? pos : pos.below()).relative(front);
        var support = world.getBlockState(table);
        if (facesDresser(support, front)) {
            return towardsCentre(world, table.relative(front.getOpposite()), front, support) == null
                    || lateral(world, pos, state) != 0;
        }
        if (!TableBlock.isFull(support)) return false;
        // The Thronos stops short of the table edge. The other chairs share
        // the table's corners with any seats tucked in from either side.
        return ((ChairBlock) state.getBlock()).design == Design.THRONOS
                || !occupied(world, table, front.getClockWise())
                && !occupied(world, table, front.getCounterClockWise());
    }

    private static boolean occupied(BlockGetter world, BlockPos table, Direction side) {
        var other = world.getBlockState(table.relative(side));
        return other.getBlock() instanceof ChairBlock chair && chair.design != Design.THRONOS
                && other.getValue(HALF) == LOWER && other.getValue(FACING) == side.getOpposite() && other.getValue(TUCKED);
    }

    @Override
    public void onPlace(BlockState state, Level world, BlockPos pos, BlockState oldState, boolean notify) {
        if (world.isClientSide || !oldState.is(this)) return;
        // Vanilla's debug stick skips neighbour updates. Mirror its changes
        // without letting a structural half edit detach the back or seat.
        var half = oldState.getValue(HALF);
        BlockPos other = half == LOWER ? pos.above() : pos.below();
        BlockState mate = world.getBlockState(other);
        if (!mate.is(this) || mate.getValue(HALF) == half) return;
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        if (state.getValue(HALF) != half) {
            // A malformed pasted stack can offer a mate in both directions.
            // Restoring each change in that case would recurse forever.
            var next = world.getBlockState(half == LOWER ? pos.below() : pos.above());
            if (!next.is(this) || next.getValue(HALF) == state.getValue(HALF)) {
                world.setBlock(pos, oldState, flags);
            }
        } else if (state.getValue(TUCKED) && !canTuck(world, pos, state)) {
            world.setBlock(pos, state.setValue(TUCKED, false), flags);
        } else {
            var aligned = state.setValue(HALF, mate.getValue(HALF));
            if (aligned != mate) world.setBlock(other, aligned, flags);
        }
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        InteractionHand hand = InteractionHand.MAIN_HAND;
        if (!PrimaryUse.available(state, player, hand)) return InteractionResult.PASS;
        if (!state.getValue(TUCKED) && !canTuck(world, pos, state)) return InteractionResult.PASS;
        if (world.isClientSide) return InteractionResult.SUCCESS;
        BlockPos other = state.getValue(HALF) == LOWER ? pos.above() : pos.below();
        if (player.isSpectator() || !player.mayBuild() || !world.mayInteract(player, pos)
                || !world.mayInteract(player, other)) return InteractionResult.FAIL;
        return world.setBlock(pos, state.cycle(TUCKED), Block.UPDATE_ALL)
                ? InteractionResult.CONSUME : InteractionResult.FAIL;
    }

    @Override
    public BlockState playerWillDestroy(Level world, BlockPos pos, BlockState state, Player player) {
        // Like a door, only the lower half has loot. In creative explicitly
        // remove it without drops before the upper half notifies neighbours.
        if (!world.isClientSide && player.isCreative() && state.getValue(HALF) == UPPER) {
            BlockPos below = pos.below();
            BlockState lower = world.getBlockState(below);
            if (lower.is(this) && lower.getValue(HALF) == LOWER) {
                world.setBlock(below, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                world.levelEvent(player, LevelEvent.PARTICLES_DESTROY_BLOCK, below, Block.getId(lower));
            }
        }
        return super.playerWillDestroy(world, pos, state, player);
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
    public boolean propagatesSkylightDown(BlockState state, BlockGetter world, BlockPos pos) {
        return state.getFluidState().isEmpty();
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        var shapes = state.getValue(TUCKED) ? design.tucked : design.shapes;
        var front = state.getValue(FACING);
        var shape = shapes[state.getValue(HALF).ordinal()][front.get2DDataValue()];
        float distance = lateral(world, pos, state);
        if (distance == 0) return shape;
        var right = front.getClockWise();
        return shape.move(right.getStepX() * distance, 0, right.getStepZ() * distance);
    }
}
