package com.oliver.oikos.options;

import com.oliver.oikos.PanellingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;

import java.util.List;

/** Six virtual controls over the existing compact layout and rotation.
 * A side denotes the covered boundary, independent of the preview camera. */
enum PanelSides {
    NORTH(Direction.NORTH), SOUTH(Direction.SOUTH), EAST(Direction.EAST), WEST(Direction.WEST),
    CEILING(Direction.UP), FLOOR(Direction.DOWN);

    private static final PanelSides[] SIDES = values();
    private final Direction side;
    final BooleanProperty property;

    PanelSides(Direction side) {
        this.side = side;
        property = BooleanProperty.create(name().toLowerCase(java.util.Locale.ROOT));
    }

    // Draft.reset takes the first legal choice for a virtual property. Enable
    // the default wall first, so even an isolated floor can reset in one pass.
    private static final List<Property<?>> PLAIN = List.of(SOUTH.property, NORTH.property, EAST.property,
            WEST.property, CEILING.property, FLOOR.property, PanellingBlock.LAYERS);
    private static final List<Property<?>> INLAID = List.of(SOUTH.property, NORTH.property, EAST.property,
            WEST.property, CEILING.property, FLOOR.property, PanellingBlock.INLAY, PanellingBlock.LAYERS);

    static List<Property<?>> controls(BlockState state) {
        return state.hasProperty(PanellingBlock.INLAY) ? INLAID : PLAIN;
    }

    static PanelSides of(Property<?> property) {
        for (var side : SIDES) if (side.property == property) return side;
        return null;
    }

    boolean selected(BlockState state) {
        return PanellingBlock.covers(state, side);
    }

    boolean required(BlockState state) {
        return PanellingBlock.faceMask(state) == PanellingBlock.bit(side);
    }

    List<BlockState> choices(BlockGetter world, BlockPos pos, BlockState state) {
        if (required(state)) return List.of(state);
        int mask = PanellingBlock.faceMask(state) ^ PanellingBlock.bit(side);
        BlockState original = world.getBlockState(pos);
        // Symmetric layouts have multiple equivalent rotations. Use the saved
        // one on a round trip so reversing a toggle cancels the edit exactly.
        BlockState next = PanellingBlock.withFaces(state, mask);
        if (state.is(original.getBlock()) && mask == PanellingBlock.faceMask(original)) {
            next = original.setValue(PanellingBlock.LAYERS, state.getValue(PanellingBlock.LAYERS));
            if (state.hasProperty(PanellingBlock.INLAY)) next = next.setValue(PanellingBlock.INLAY, state.getValue(PanellingBlock.INLAY));
        } else if (PanellingBlock.singleWall(next)) {
            next = PanellingBlock.join(next, world.getBlockState(pos.below()), world.getBlockState(pos.above()));
        }
        return selected(state) == selected(state.getBlock().defaultBlockState())
                ? List.of(state, next) : List.of(next, state);
    }
}
