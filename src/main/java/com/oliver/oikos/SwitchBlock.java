package com.oliver.oikos;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** A momentary action avoids a stale on/off indication when several switches share a lamp. */
public final class SwitchBlock extends FurnitureBlock implements EntityBlock {
    public static final BooleanProperty PRESSED = BlockStateProperties.POWERED;
    public static final IntegerProperty COUNT = IntegerProperty.create("switches", 1, SwitchLayout.MAX);
    public static final IntegerProperty KEY = IntegerProperty.create("button", 0, SwitchLayout.MAX - 1);

    // Wood at the centre of the field in panelling/design.cjs and gothic.cjs.
    // A plate spans the raised tracery where it crosses the mounting point.
    private enum Seat {
        MODERN(8.2f), GEORGIAN(4.03f), GEORGIAN_BASE(4.25f),
        LANCET(3.31f), QUATREFOIL(3.68f), RIB(3.82f), LOZENGE(5.51f), FEET(0);

        final float texels;
        Seat(float texels) { this.texels = texels; }

        int index(int layers, boolean growingFace) {
            return ordinal() * 16 + (growingFace ? 8 : 0) + layers;
        }
    }

    // Slot zero is an ordinary wall. The remaining slots cover both faces
    // of every thickness, including relief on the anchored face.
    private static final float[] INSETS = new float[1 + 16 * Seat.values().length];
    static {
        for (Seat seat : Seat.values()) for (int layers = 1; layers <= 8; layers++) {
            float recess = PanellingBlock.recess(seat.texels / 64, layers, false);
            INSETS[seat.index(layers, false)] = recess;
            INSETS[seat.index(layers, true)] = recess + (8 - layers) / 8f;
        }
    }

    private final String style;
    private final VoxelShape[][] outlines = new VoxelShape[4][INSETS.length];
    private final VoxelShape[][][] banks = new VoxelShape[4][SwitchLayout.MAX - 1][8];

    public SwitchBlock(Properties settings, String style) {
        super(settings.noCollission().noOcclusion().dynamicShape().pushReaction(PushReaction.BLOCK));
        this.style = style;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(PRESSED, false)
                .setValue(COUNT, 1).setValue(KEY, 0));
        boolean gothic = style.equals("gothic"), rocker = style.equals("modern");
        double width = (gothic ? 8 : 6.25) / 64;
        double height = (rocker ? 7 : gothic ? 8 : 6.25) / 64;
        double depth = (rocker ? 4 : 8) / 64.0;
        for (var front : Direction.Plane.HORIZONTAL) {
            int dx = front.getStepX(), dz = front.getStepZ();
            var side = outlines[front.get2DDataValue()];
            var base = Shapes.or(box(front, width, .5, height, depth),
                    box(front, 13d/64, .5 + SwitchLayout.LABEL_Y/64, 4d/64, (SwitchLayout.LABEL_DEPTH + .35)/64));
            for (int i = 0; i < side.length; i++) {
                side[i] = base.move(-dx * INSETS[i], 0, -dz * INSETS[i]);
            }
            for (int count = 2; count <= SwitchLayout.MAX; count++) {
                var bank = Shapes.empty();
                for (int key = 0; key < count; key++) {
                    double x = SwitchLayout.x(count, key)/64d;
                    bank = Shapes.or(bank, base.move(dz*x, SwitchLayout.y(count, key)/64d, -dx*x));
                }
                for (int layer = 0; layer < 8; layer++) {
                    banks[front.get2DDataValue()][count - 2][layer] = bank.move(-dx*layer/8d, 0, -dz*layer/8d);
                }
            }
        }
    }

    private static VoxelShape box(Direction front, double width, double y, double height, double depth) {
        double centre = (depth - 1) / 2;
        double x = .5 + front.getStepX() * centre, z = .5 + front.getStepZ() * centre;
        double rx = front.getStepX() == 0 ? width : depth / 2;
        double rz = front.getStepZ() == 0 ? width : depth / 2;
        return Shapes.box(x-rx, y-height, z-rz, x+rx, y+height, z+rz);
    }

    public String style() { return style; }
    public String path() { return style + "_light_switch"; }

    @Override
    public SwitchBlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SwitchBlockEntity(pos, state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PRESSED, COUNT, KEY);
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
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var side = context.getClickedFace();
        return side.getAxis().isHorizontal() ? defaultBlockState().setValue(FACING, side) : null;
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader world, BlockPos pos) {
        var face = state.getValue(FACING);
        var support = pos.relative(face.getOpposite());
        return PictureLightBlock.supports(world.getBlockState(support), world, support, face);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction side, BlockState neighbour,
                                                LevelAccessor world, BlockPos pos, BlockPos neighbourPos) {
        return side == state.getValue(FACING).getOpposite() && !PictureLightBlock.supports(neighbour, world, neighbourPos, state.getValue(FACING))
                ? Blocks.AIR.defaultBlockState() : state;
    }

    private int mount(BlockGetter world, BlockPos pos, Direction front) {
        var support = pos.relative(front.getOpposite());
        var wall = world.getBlockState(support);
        var face = PanellingBlock.panelFace(wall, front);
        if (face == null || !(wall.getBlock() instanceof PanellingBlock panel)) return 0;
        // On the inside of a corner the carving is scaled into the opening.
        // Its centre shifts, so bridge the relief on feet just like a bank.
        int layers = wall.getValue(PanellingBlock.LAYERS);
        if (face != front && !PanellingBlock.singleWall(wall) && layers < 8) return Seat.FEET.index(layers, true);
        var part = PanellingBlock.profile(world, support, wall, face);
        var seat = switch (panel.style()) {
            case "georgian" -> part == PanellingBlock.Part.DADO || part == PanellingBlock.Part.EXTRA
                    ? Seat.GEORGIAN_BASE : Seat.GEORGIAN;
            case "gothic" -> switch (part) {
                // Only the wide points of the cross reach the flanking ribs.
                case DADO, EXTRA -> style.equals("gothic") ? Seat.RIB : Seat.LOZENGE;
                case TOP, CROWN -> Seat.QUATREFOIL;
                case SINGLE -> style.equals("modern") ? Seat.LANCET : Seat.QUATREFOIL;
                case BOTTOM, MIDDLE -> Seat.LANCET;
            };
            default -> Seat.MODERN;
        };
        return seat.index(layers, face != front);
    }

    float inset(BlockGetter world, BlockPos pos, BlockState state) {
        var front = state.getValue(FACING);
        // A bank can straddle a raised moulding. Its feet extend through the
        // relief, while the single centred switch still sits in the field.
        return state.getValue(COUNT) == 1 ? INSETS[mount(world, pos, front)]
                : PanellingBlock.insetEighths(world, pos, front) / 8f;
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
        var face = state.getValue(FACING);
        int count = state.getValue(COUNT);
        return count == 1 ? outlines[face.get2DDataValue()][mount(world, pos, face)]
                : banks[face.get2DDataValue()][count - 2][PanellingBlock.insetEighths(world, pos, face)];
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        InteractionHand hand = InteractionHand.MAIN_HAND;
        if (!PrimaryUse.available(state, player, hand)) return InteractionResult.PASS;
        if (world.isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer server) || player.isSpectator()
                || !player.mayBuild() || !world.mayInteract(player, pos)) return InteractionResult.FAIL;
        int key = SwitchLayout.pick(state, hit);
        if (player.isShiftKeyDown()) {
            SwitchNetwork.open(server, SwitchNetwork.PLACED, pos, key);
        } else if (SwitchNetwork.toggle(server, pos, key)) {
            world.setBlock(pos, state.setValue(KEY, key).setValue(PRESSED, true), Block.UPDATE_CLIENTS);
            world.scheduleTick(pos, this, 4);
            world.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, .3f, .82f);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void tick(BlockState state, ServerLevel world, BlockPos pos, RandomSource random) {
        world.setBlock(pos, state.setValue(PRESSED, false).setValue(KEY, 0), Block.UPDATE_CLIENTS);
    }

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        var drops = super.getDrops(state, builder);
        if (!(builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof SwitchBlockEntity plate)) return drops;
        return unpack(state, plate, drops);
    }

    List<ItemStack> unpack(BlockState state, SwitchBlockEntity plate, List<ItemStack> drops) {
        // Only expand a successful loot-table drop, preserving explosion conditions.
        var result = new ArrayList<ItemStack>();
        for (var stack : drops) {
            if (!stack.is(asItem())) {
                result.add(stack);
                continue;
            }
            for (int i = 0; i < state.getValue(COUNT); i++) {
                var item = stack.copy();
                if (plate.data(i) != null) plate.data(i).write(item);
                result.add(item);
            }
        }
        return result;
    }
}
