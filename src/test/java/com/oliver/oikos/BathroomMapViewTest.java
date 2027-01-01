package com.oliver.oikos;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** A map or model preview can return the state under inspection at every
 * coordinate. Fail on excess reads instead of hanging the test worker. */
class BathroomMapViewTest {
    @BeforeAll static void register() { BookshelfBlockTest.registerFurniture(); }

    static final class UniformView implements BlockGetter {
        final BlockState state;
        int reads;
        UniformView(BlockState state) { this.state = state; }
        public int getMinBuildHeight() { return 0; }
        public int getHeight() { return 16; }
        public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        public FluidState getFluidState(BlockPos pos) { return state.getFluidState(); }
        public BlockState getBlockState(BlockPos pos) {
            if (++reads > 140) fail("Unbounded neighbour search for " + state);
            return state;
        }
    }

    @Test void uniformMapViewHasFiniteOutlineAndCollisionQueries() {
        for (var block : Oikos.BATHROOMS) for (var state : block.getStateDefinition().getPossibleStates()) {
            assertNotNull(state.getShape(new UniformView(state), BlockPos.ZERO));
            assertNotNull(state.getCollisionShape(new UniformView(state), BlockPos.ZERO));
            if (block.fixture() == BathroomBlock.Fixture.BATH) {
                var view = new UniformView(state);
                assertEquals(BathroomBlock.BathTap.NONE, BathroomBlock.BathTap.at(view, BlockPos.ZERO, state));
            }
        }
    }
}
