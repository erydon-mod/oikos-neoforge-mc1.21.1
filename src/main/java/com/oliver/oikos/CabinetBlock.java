package com.oliver.oikos;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.InteractionHand;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.jetbrains.annotations.Nullable;

/** Decorative cabinets store their entire appearance in the ordinary block state. */
public class CabinetBlock extends FurnitureBlock {
    public enum Part implements StringRepresentable {
        SINGLE("single"), LOWER("lower"), UPPER("upper"),
        BASE("base"), EXTRA("extra"), MIDDLE("middle"), CROWN("crown");

        private final String name;

        Part(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }

        private boolean head() {
            return this == UPPER || this == CROWN;
        }

        private boolean hasAbove() {
            return this == LOWER || this == MIDDLE || this == BASE || this == EXTRA;
        }

        private boolean hasBelow() {
            return head() || this == EXTRA || this == MIDDLE;
        }
    }

    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    public static final IntegerProperty DISPLAY = IntegerProperty.create("display", 0, 9);
    public static final BooleanProperty INLAY = BooleanProperty.create("inlay");
    // Glassware is the fourth kitchen display but was added after the other nine.
    private static final int[] NEXT_IN_ROOM = {1, 2, 9, 4, 5, 3, 7, 8, 6, 0};
    private final String wood, style;

    static CabinetBlock create(Properties settings, String wood, String style) {
        return switch (style) {
            case "georgian", "gothic" -> new Inlaid(settings, wood, style);
            default -> new CabinetBlock(settings, wood, style);
        };
    }

    private CabinetBlock(Properties settings, String wood, String style) {
        super(settings.noOcclusion());
        this.wood = wood;
        this.style = style;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(PART, Part.SINGLE)
                .setValue(OPEN, false).setValue(DISPLAY, 0));
    }

    // Block calls appendProperties before the constructor can assign style.
    // Only carved doors need a second set of states for the optional veneer.
    private static final class Inlaid extends CabinetBlock {
        private Inlaid(Properties settings, String wood, String style) {
            super(settings, wood, style);
            registerDefaultState(defaultBlockState().setValue(INLAY, true));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(INLAY);
        }
    }

    public String wood() {
        return wood;
    }

    public String style() {
        return style;
    }

    public static boolean inlay(BlockState state) {
        return state.hasProperty(INLAY) && state.getValue(INLAY);
    }

    // Keep the saved 1.0.6/7 encoding. An upper block's own display number
    // denotes the next arrangement in its room, even after the pair is edited.
    public static int displayId(BlockState state) {
        int id = state.getValue(DISPLAY);
        return state.getValue(PART).head() ? NEXT_IN_ROOM[id] : id;
    }

    private static int previousInRoom(int id) {
        for (int i = 0; i < NEXT_IN_ROOM.length; i++) {
            if (NEXT_IN_ROOM[i] == id) return i;
        }
        throw new IllegalArgumentException("Unknown cabinet display " + id);
    }

    // When the stack changes shape, keep the same objects in this cell.
    public static BlockState withPart(BlockState state, Part part) {
        if (state.getValue(PART) == part) return state;
        int id = displayId(state);
        return state.setValue(PART, part).setValue(DISPLAY, part.head() ? previousInRoom(id) : id);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART, OPEN, DISPLAY);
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
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return placement(context.getLevel(), context.getClickedPos(), context.getHorizontalDirection());
    }

    BlockState placement(BlockGetter world, BlockPos pos, Direction playerFacing) {
        BlockState below = world.getBlockState(pos.below()), above = world.getBlockState(pos.above());
        Direction front = below.is(this) ? below.getValue(FACING)
                : above.is(this) ? above.getValue(FACING) : playerFacing.getOpposite();
        var placed = join(defaultBlockState().setValue(FACING, front), below, above);
        // Only a newly placed block takes a complementary display.
        return switch (placed.getValue(PART)) {
            case UPPER, CROWN -> copyFront(placed, below).setValue(DISPLAY, displayId(below));
            case LOWER, MIDDLE, BASE, EXTRA -> placed.setValue(DISPLAY, previousInRoom(displayId(above)));
            case SINGLE -> placed;
        };
    }

    @Override
    public BlockState updateShape(BlockState state, Direction side, BlockState neighbour,
                                                LevelAccessor world, BlockPos pos, BlockPos neighbourPos) {
        if (side.getAxis() != Direction.Axis.Y) return state;
        return join(state, world.getBlockState(pos.below()), world.getBlockState(pos.above()));
    }

    // As with panelling, each neighbour tells us whether the run continues
    // beyond it. A change never needs a scan down to the bottom cupboard.
    static BlockState join(BlockState state, BlockState below, BlockState above) {
        boolean down = matches(state, below), up = matches(state, above);
        return select(state, above, down, up, down && below.getValue(PART).hasBelow(), up && above.getValue(PART).hasAbove());
    }

    static BlockState select(BlockState state, BlockState above, boolean down, boolean up,
                             boolean twoBelow, boolean twoAbove) {
        if (!up) return withPart(state, !down ? Part.SINGLE : twoBelow ? Part.CROWN : Part.UPPER);
        if (twoAbove) return withPart(state, down ? Part.EXTRA : Part.BASE);
        // Only the two highest blocks form a pair. The head sets the
        // shared front and each block keeps its own visible display.
        return copyFront(withPart(state, down ? Part.MIDDLE : Part.LOWER), above);
    }

    static BlockState copyFront(BlockState state, BlockState source) {
        var copy = state.setValue(FACING, source.getValue(FACING)).setValue(OPEN, source.getValue(OPEN));
        return state.hasProperty(INLAY) ? copy.setValue(INLAY, source.getValue(INLAY)) : copy;
    }

    static boolean matches(BlockState state, BlockState other) {
        return other != null && other.is(state.getBlock()) && other.getValue(FACING) == state.getValue(FACING);
    }

    // A single door below the pair never forwards edits across the rail.
    @Nullable
    static BlockPos partner(BlockGetter world, BlockPos pos, BlockState state) {
        Part part = state.getValue(PART);
        Part mate = switch (part) {
            case LOWER -> Part.UPPER;
            case UPPER -> Part.LOWER;
            case MIDDLE -> Part.CROWN;
            case CROWN -> Part.MIDDLE;
            default -> null;
        };
        if (mate == null) return null;
        BlockPos other = part.head() ? pos.below() : pos.above();
        var neighbour = world.getBlockState(other);
        return matches(state, neighbour) && neighbour.getValue(PART) == mate ? other : null;
    }

    @Override
    public void onPlace(BlockState state, Level world, BlockPos pos, BlockState oldState, boolean notify) {
        // Vanilla's debug stick writes with FORCE_STATE, skipping neighbour
        // updates. Only changes to the physical doors need a partner update.
        if (world.isClientSide || !oldState.is(this) || oldState.getValue(PART) != state.getValue(PART)
                || copyFront(oldState, state) == oldState) return;
        BlockPos other = partner(world, pos, oldState);
        if (other == null) return;
        BlockState previous = world.getBlockState(other);
        BlockState mirrored = copyFront(previous, state);
        if (mirrored != previous) {
            world.setBlock(other, mirrored, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    @Nullable
    static BooleanProperty interaction(BlockState state, Direction face, boolean sneaking,
                                       ItemStack mainHand, ItemStack offHand) {
        // Minecraft tries the main hand first, even when the stick is in the offhand.
        if (PrimaryUse.reserved(mainHand) || PrimaryUse.reserved(offHand)) return null;
        if (sneaking) {
            return face.getAxis().isHorizontal() && state.hasProperty(INLAY) && mainHand.isEmpty() && offHand.isEmpty()
                    ? INLAY : null;
        }
        return face == state.getValue(FACING) ? OPEN : null;
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        InteractionHand hand = InteractionHand.MAIN_HAND;
        var property = interaction(state, hit.getDirection(), player.isShiftKeyDown(),
                player.getMainHandItem(), player.getOffhandItem());
        if (property == null) return InteractionResult.PASS;
        if (world.isClientSide) return InteractionResult.SUCCESS;
        BlockPos other = partner(world, pos, state);
        if (player.isSpectator() || !player.mayBuild() || !world.mayInteract(player, pos)
                || other != null && !world.mayInteract(player, other)) return InteractionResult.FAIL;

        var changed = state.cycle(property);
        if (!world.setBlock(pos, changed, Block.UPDATE_ALL)) return InteractionResult.FAIL;
        if (property == OPEN) {
            world.playSound(null, pos, changed.getValue(OPEN) ? SoundEvents.BARREL_OPEN : SoundEvents.BARREL_CLOSE,
                    SoundSource.BLOCKS, .5f, 1f);
        } else {
            player.displayClientMessage(Component.translatable(inlay(changed) ? "oikos.inlay.on" : "oikos.inlay.off"), true);
        }
        return InteractionResult.CONSUME;
    }
}
